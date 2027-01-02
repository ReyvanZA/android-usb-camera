package com.greenlight.usbcam

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.CheckBox
import android.widget.EditText
import android.widget.Spinner
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.greenlight.usbcam.databinding.ActivityMainBinding
import com.greenlight.usbcam.remote.Program
import java.io.ByteArrayOutputStream
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class CaptureTools(
    private val activity: AppCompatActivity,
    private val binding: ActivityMainBinding,
    private val prefs: Prefs,
    private val camera: Camera,
) {
    interface Camera {
        val ready: Boolean
        val recording: Boolean
        val capturing: Boolean
        val pictureAspect: Float?
        fun photo(quiet: Boolean, done: (Boolean) -> Unit)
        fun frame(done: (ByteArray?) -> Unit)
        fun canRecordHere(): Boolean
        fun startVideo()
        fun stopVideo()
        fun smallWindow()
        fun say(text: String)
    }

    private val main = Handler(Looper.getMainLooper())
    private val analysis = Executors.newSingleThreadExecutor()
    private val encoding = Executors.newSingleThreadExecutor()
    private val writing = Executors.newSingleThreadExecutor()
    private var timeLapse: TimeLapseVideo? = null
    private var looping = false
    private var visible = false

    private var series: ShotSeries? = null
    private var seriesText: String? = null
    private var motion: MotionRule? = null
    private var motionPhotos = 0
    @Volatile private var detector: MotionDetector? = null
    @Volatile private var server: StreamServer? = null
    private val level by lazy {
        LevelSensor(activity, { ViewCompat.getDisplay(binding.root)?.rotation ?: 0 }) { binding.assist.tilt = it }
    }

    val seriesRunning get() = series != null
    private val working get() = series != null || motion != null || server != null
    private val marking get() = prefs.peaking > 0 || prefs.zebra > 0
    private val needsFrames get() = marking || motion != null || server?.wantsFrames == true

    private fun queue(executor: ExecutorService, task: () -> Unit): Boolean =
        try { executor.execute(task); true } catch (e: RejectedExecutionException) { Log.w(TAG, "screen closed, skipped a frame", e); false }

    private val markTap = FrameTap(960, 120, { queue(analysis, it) }, ::markFrame)
    private val motionTap = FrameTap(160, 250, { queue(analysis, it) }, ::lookForMotion)
    private val streamTap = FrameTap(1280, 80, { queue(encoding, it) }, ::encodeFrame)

    fun start() {
        visible = true
        binding.assist.grid = prefs.grid
        if (prefs.level) level.start()
        refresh()
    }

    fun stop() {
        visible = false
        level.stop()
        stopSeries()
        stopMotion()
        stopStream()
        binding.assist.showMarks(null)
        refresh()
    }

    fun close() {
        main.removeCallbacksAndMessages(null)
        analysis.shutdown()
        encoding.shutdown()
        writing.shutdown()
    }

    fun cameraGone() {
        stopSeries()
        stopMotion()
        binding.assist.follow(null)
        binding.assist.showMarks(null)
        refresh()
    }

    fun cameraReady() = refresh()

    fun viewMoved() { detector?.reset() }

    fun smallWindowChanged(small: Boolean) { binding.assist.visibility = if (small) View.GONE else View.VISIBLE }

    fun shutterPressed() {
        when {
            series != null -> stopSeries()
            !camera.ready || camera.capturing -> return
            prefs.series.isSingle || motion != null -> camera.photo(false) {}
            else -> {
                series = ShotSeries(prefs.series, SystemClock.elapsedRealtime())
                timeLapse = if (prefs.seriesVideo && prefs.series.frames != 1) TimeLapseVideo(activity.applicationContext) else null
                refresh()
            }
        }
    }

    private fun refresh() {
        val awake = prefs.keepScreenOn || working
        if (awake) activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        binding.shutterLabel.visibility = if (seriesRunning) View.VISIBLE else View.GONE
        if (seriesRunning) binding.shutter.isEnabled = true
        showStatus()
        if (!looping && visible && (working || marking)) { looping = true; main.post(loop) }
    }

    private val loop = object : Runnable {
        override fun run() {
            if (!visible || !(working || marking)) { looping = false; return }
            safe("capture tools") { tick(SystemClock.elapsedRealtime()) }
            main.postDelayed(this, if (needsFrames) TICK_MS else SLOW_TICK_MS)
        }
    }

    private fun tick(now: Long) {
        series?.let { advance(it, now) }
        val aspect = camera.pictureAspect
        if (camera.ready && aspect != null) {
            if (marking && binding.assist.visibility == View.VISIBLE) markTap.offer(binding.preview, aspect, now)
            if (motion != null) motionTap.offer(binding.preview, aspect, now)
            if (server?.wantsFrames == true) streamTap.offer(binding.preview, aspect, now)
        }
        server?.let { checkAddress(it, now) }
        showStatus()
    }

    private fun showStatus() {
        val lines = mutableListOf<String>()
        val waiting = prefs.series
        if (series != null) seriesText?.let { lines += it }
        else if (!waiting.isSingle && camera.ready) lines += waiting.summary(activity.texts)
        motion?.let {
            lines += activity.getString(R.string.motion_watching) +
                if (motionPhotos > 0) " · " + activity.texts.count(R.plurals.photo_count, motionPhotos) else ""
        }
        server?.let { lines += it.url + " · " + activity.texts.count(R.plurals.viewer_count, it.viewers) }
        val text = lines.joinToString("\n")
        if (binding.toolStatus.text.toString() != text) binding.toolStatus.text = text
        binding.toolStatus.visibility = if (text.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun advance(s: ShotSeries, now: Long) {
        val step = s.step(now)
        when (step) {
            ShotSeries.Step.Done -> { finishSeries(R.string.finished); return }
            ShotSeries.Step.Busy -> {}
            ShotSeries.Step.Shoot -> if (camera.ready && !camera.capturing) {
                s.shotStarted(now)
                val video = timeLapse
                if (video == null) camera.photo(s.program.frames != 1) { ok -> s.shotFinished(ok) }
                else camera.frame { jpeg ->
                    if (jpeg == null) s.shotFinished(false) else addFrame(video, jpeg) { s.shotFinished(true) }
                }
            }
            is ShotSeries.Step.Wait -> {}
        }
        val frame = "${s.attempts}" + if (s.program.frames > 0) "/${s.program.frames}" else ""
        seriesText = when {
            step is ShotSeries.Step.Wait && s.attempts == 0 -> activity.getString(R.string.status_starting_in, step.seconds)
            step is ShotSeries.Step.Wait -> activity.getString(R.string.status_next_in, s.attempts, "${step.seconds} s")
            else -> activity.getString(R.string.status_frame, frame)
        }
    }

    private fun stopSeries() { if (series != null) finishSeries(R.string.stopped) }

    private fun finishSeries(text: Int) {
        val s = series ?: return
        series = null
        seriesText = null
        val video = timeLapse
        timeLapse = null
        if (video != null) saveVideo(video)
        else if (s.program.frames != 1 || text == R.string.stopped)
            toast(activity.getString(text, activity.texts.count(R.plurals.photo_count, s.saved)))
        binding.shutter.isEnabled = camera.ready && !camera.capturing
        refresh()
    }

    private fun addFrame(video: TimeLapseVideo, jpeg: ByteArray, done: () -> Unit) {
        val rotation = prefs.rotation
        queue(writing) {
            if (video.failed) return@queue
            try {
                video.add(jpeg, rotation)
                main.post(done)
            } catch (t: Throwable) {
                Log.e(TAG, "time-lapse video failed", t)
                video.failed = true
                main.post {
                    toast(activity.getString(R.string.video_not_saved, userMessage(t, activity.texts)))
                    if (timeLapse === video) stopSeries()
                }
            }
        }
    }

    private fun saveVideo(video: TimeLapseVideo) {
        queue(writing) {
            try {
                if (video.finish()) main.post { toast(activity.getString(R.string.video_saved, MediaFiles.VIDEO_DIR)) }
            } catch (t: Throwable) {
                Log.e(TAG, "couldn't save the time-lapse video", t)
                main.post { toast(activity.getString(R.string.video_not_saved, userMessage(t, activity.texts))) }
            }
        }
    }

    private fun startMotion() {
        if (!camera.ready) { toast(activity.getString(R.string.camera_not_ready)); return }
        if (prefs.motionVideo && !camera.canRecordHere()) return
        stopSeries()
        motionPhotos = 0
        detector = MotionDetector(prefs.motionSensitivity)
        motion = MotionRule(prefs.motionVideo, prefs.motionGapS * 1000L, SystemClock.elapsedRealtime())
        refresh()
    }

    fun stopMotion() {
        val rule = motion ?: return
        motion = null
        detector = null
        if (rule.ownsVideo && camera.recording) camera.stopVideo()
        refresh()
    }

    private fun lookForMotion(frame: Bitmap) {
        val moving = detector?.moving(PhotoProcessor.grey(pixels(frame))) ?: return
        main.post { react(moving) }
    }

    private fun react(moving: Boolean) {
        val rule = motion ?: return
        if (!camera.ready) return
        when (rule.next(moving, SystemClock.elapsedRealtime(), camera.capturing, camera.recording)) {
            MotionRule.Action.PHOTO -> camera.photo(true) { ok -> if (ok) motionPhotos++ }
            MotionRule.Action.START_VIDEO -> camera.startVideo()
            MotionRule.Action.STOP_VIDEO -> camera.stopVideo()
            MotionRule.Action.NONE -> {}
        }
    }

    private fun pixels(frame: Bitmap) = IntArray(frame.width * frame.height).also { frame.getPixels(it, 0, frame.width, 0, 0, frame.width, frame.height) }

    private val overlays = arrayOfNulls<Bitmap>(2)
    private var overlayTurn = 0

    private fun markFrame(frame: Bitmap) {
        val w = frame.width; val h = frame.height
        val out = IntArray(w * h)
        FocusAid.paint(PhotoProcessor.grey(pixels(frame)), w, h, FocusAid.peakLimit(prefs.peaking), FocusAid.zebraLimit(prefs.zebra), out)
        overlayTurn = 1 - overlayTurn
        val target = overlays[overlayTurn]?.takeIf { it.width == w && it.height == h }
            ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { overlays[overlayTurn] = it }
        target.setPixels(out, 0, w, 0, 0, w, h)
        main.post { binding.assist.showMarks(target.takeIf { marking && camera.ready }) }
    }

    private fun encodeFrame(frame: Bitmap) {
        val target = server ?: return
        val rotation = prefs.rotation
        val shown = if (rotation == 0) frame else turned(frame, rotation)
        val out = ByteArrayOutputStream(128 * 1024)
        shown.compress(Bitmap.CompressFormat.JPEG, STREAM_QUALITY, out)
        target.publish(out.toByteArray())
        if (shown !== frame) shown.recycle()
    }

    private fun turned(frame: Bitmap, rotation: Int): Bitmap {
        val side = rotation % 180 != 0
        val out = Bitmap.createBitmap(if (side) frame.height else frame.width, if (side) frame.width else frame.height, Bitmap.Config.ARGB_8888)
        Canvas(out).drawBitmap(frame, Matrix().apply {
            setTranslate(-frame.width / 2f, -frame.height / 2f)
            postRotate(rotation.toFloat())
            postTranslate(out.width / 2f, out.height / 2f)
        }, null)
        return out
    }

    private fun openStream() {
        if (server == null) {
            val address = StreamServer.localAddress()
            if (address == null) { toast(activity.getString(R.string.stream_no_network)); return }
            val fresh = StreamServer(address)
            try {
                fresh.start()
            } catch (t: Throwable) {
                Log.w(TAG, "couldn't start sharing the picture", t)
                fresh.stop()
                toast(activity.getString(R.string.stream_failed, t.message ?: t.javaClass.simpleName))
                return
            }
            server = fresh
            addressMissing = 0
            refresh()
        }
        val url = server?.url ?: return
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.stream_title)
            .setMessage(activity.getString(R.string.stream_note, url))
            .setPositiveButton(android.R.string.ok, null)
            .setNeutralButton(R.string.stream_share) { _, _ -> share(url) }
            .setNegativeButton(R.string.action_stop) { _, _ -> stopStream(); refresh() }
            .show()
    }

    private fun share(url: String) = safe("share address") {
        activity.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url), null))
    }

    private var addressCheckedAt = 0L
    private var addressMissing = 0

    private fun checkAddress(sharing: StreamServer, now: Long) {
        if (now - addressCheckedAt < ADDRESS_CHECK_MS) return
        addressCheckedAt = now
        queue(analysis) {
            val there = sharing.addressStillOurs()
            main.post { if (server === sharing) addressSeen(there) }
        }
    }

    private fun addressSeen(there: Boolean) {
        addressMissing = if (there) 0 else addressMissing + 1
        if (addressMissing < 2) return
        Log.i(TAG, "the network used for sharing is gone, sharing stopped")
        stopStream()
        refresh()
        toast(activity.getString(R.string.stream_failed, activity.getString(R.string.stream_no_network)))
    }

    private fun stopStream() {
        server?.stop()
        server = null
    }

    private fun castScreen() {
        try { activity.startActivity(Intent(Settings.ACTION_CAST_SETTINGS)) }
        catch (t: Throwable) { Log.w(TAG, "no cast settings", t); toast(activity.getString(R.string.cast_unavailable)) }
    }

    fun openSheet() = OptionsSheet(activity, activity.getString(R.string.tools)).apply {
        fun text(id: Int) = activity.getString(id)
        heading(text(R.string.section_capture))
        row(R.drawable.ic_tools, text(R.string.timer_title), prefs.series.summary(activity.texts), ::editTimer)
        row(R.drawable.ic_motion, text(R.string.motion_title), text(if (motion != null) R.string.label_on else R.string.label_off)) { if (motion != null) stopMotion() else editMotion() }
        heading(text(R.string.section_aids))
        row(R.drawable.ic_grid, text(R.string.grid), text(GRIDS[prefs.grid.coerceIn(GRIDS.indices)])) {
            choose(R.string.grid, GRIDS.map(::text), prefs.grid) { prefs.grid = it; binding.assist.grid = it }
        }
        row(R.drawable.ic_focus, text(R.string.peaking), text(STRENGTHS[prefs.peaking.coerceIn(STRENGTHS.indices)])) {
            choose(R.string.peaking, STRENGTHS.map(::text), prefs.peaking) { prefs.peaking = it; marksChanged() }
        }
        val zebras = ZEBRAS.map { if (it == 0) text(R.string.label_off) else activity.getString(R.string.zebra_from, it) }
        val zebra = ZEBRAS.indexOf(prefs.zebra).coerceAtLeast(0)
        row(R.drawable.ic_zebra, text(R.string.zebra), zebras[zebra]) { choose(R.string.zebra, zebras, zebra) { prefs.zebra = ZEBRAS[it]; marksChanged() } }
        if (level.available) switch(R.drawable.ic_level, text(R.string.level), prefs.level, text(R.string.level_summary)) { on ->
            prefs.level = on
            if (on) level.start() else level.stop()
        }
        heading(text(R.string.section_share))
        row(R.drawable.ic_wifi, text(R.string.stream_title), text(if (server != null) R.string.label_on else R.string.label_off), ::openStream)
        row(R.drawable.ic_cast, text(R.string.cast_title), null, ::castScreen)
        row(R.drawable.ic_pip, text(R.string.pip_title), null) { camera.smallWindow() }
    }.show()

    private fun marksChanged() {
        if (!marking) binding.assist.showMarks(null)
        refresh()
    }

    private fun choose(title: Int, items: List<String>, current: Int, onPick: (Int) -> Unit) {
        MaterialAlertDialogBuilder(activity)
            .setTitle(title)
            .setSingleChoiceItems(items.toTypedArray(), current) { d, which -> d.dismiss(); onPick(which) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun editTimer() {
        val v = activity.layoutInflater.inflate(R.layout.dialog_timer, null)
        val delay = v.findViewById<EditText>(R.id.delay)
        val frames = v.findViewById<EditText>(R.id.frames)
        val interval = v.findViewById<EditText>(R.id.interval)
        fun fill(p: Program) {
            delay.setText(p.delayS.toString())
            frames.setText(p.frames.toString())
            interval.setText(if (p.intervalS % 1.0 == 0.0) p.intervalS.toInt().toString() else p.intervalS.toString())
        }
        fill(prefs.series)
        val asVideo = v.findViewById<CheckBox>(R.id.asVideo)
        asVideo.isChecked = prefs.seriesVideo
        val presets = v.findViewById<ChipGroup>(R.id.presets)
        listOf(
            R.string.preset_single to Program(),
            R.string.preset_timer to Program(delayS = 10),
            R.string.preset_timelapse to Program(frames = 300, intervalS = 5.0),
        ).forEach { (name, p) -> presets.addPreset(name) { fill(p) } }
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.timer_title)
            .setView(v)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                stopSeries()
                prefs.seriesVideo = asVideo.isChecked
                prefs.series = Program(
                    delayS = delay.text.toString().toIntOrNull()?.coerceIn(0, 24 * 3600) ?: 0,
                    frames = frames.text.toString().toIntOrNull()?.coerceIn(0, 100_000) ?: 1,
                    intervalS = Program.number(interval.text.toString())?.coerceIn(0.0, 24.0 * 3600) ?: 0.0,
                )
                refresh()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun editMotion() {
        val v = activity.layoutInflater.inflate(R.layout.dialog_motion, null)
        fun spinner(id: Int, items: List<Int>, current: Int) = v.findViewById<Spinner>(id).apply {
            adapter = ArrayAdapter(activity, android.R.layout.simple_spinner_dropdown_item, items.map { activity.getString(it) })
            setSelection(current.coerceIn(items.indices))
        }
        val action = spinner(R.id.motionAction, listOf(R.string.motion_photo, R.string.motion_video), if (prefs.motionVideo) 1 else 0)
        val sensitivity = spinner(R.id.motionSensitivity, STRENGTHS.drop(1), prefs.motionSensitivity)
        val gap = v.findViewById<EditText>(R.id.motionGap).apply { setText(prefs.motionGapS.toString()) }
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.motion_title)
            .setView(v)
            .setPositiveButton(R.string.motion_start) { _, _ ->
                prefs.motionVideo = action.selectedItemPosition == 1
                prefs.motionSensitivity = sensitivity.selectedItemPosition
                prefs.motionGapS = gap.text.toString().toIntOrNull()?.coerceIn(1, 3600) ?: 5
                startMotion()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun toast(text: String) = camera.say(text)

    companion object {
        private const val TICK_MS = 40L
        private const val SLOW_TICK_MS = 100L
        private const val ADDRESS_CHECK_MS = 5000L
        private const val STREAM_QUALITY = 75
        private val GRIDS = listOf(R.string.label_off, R.string.grid_thirds, R.string.grid_cross)
        private val STRENGTHS = listOf(R.string.label_off, R.string.strength_low, R.string.strength_medium, R.string.strength_high)
        private val ZEBRAS = listOf(0, 100, 95, 90, 80, 70)
    }
}
