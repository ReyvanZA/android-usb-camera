package com.greenlight.usbcam.remote

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import androidx.annotation.StringRes
import com.greenlight.usbcam.ExplainedException
import com.greenlight.usbcam.LocationTagger
import com.greenlight.usbcam.MediaFiles
import com.greenlight.usbcam.MediaTags
import com.greenlight.usbcam.Prefs
import com.greenlight.usbcam.R
import com.greenlight.usbcam.TAG
import com.greenlight.usbcam.Texts
import com.greenlight.usbcam.texts
import com.greenlight.usbcam.safe
import com.greenlight.usbcam.ptp.CameraDriver
import com.greenlight.usbcam.ptp.CameraTexts
import com.greenlight.usbcam.ptp.Choice
import com.greenlight.usbcam.ptp.DeviceInfo
import com.greenlight.usbcam.ptp.Labels
import com.greenlight.usbcam.ptp.NewObject
import com.greenlight.usbcam.ptp.Ptp
import com.greenlight.usbcam.ptp.PtpConnection
import com.greenlight.usbcam.ptp.PtpException
import com.greenlight.usbcam.ptp.SettingKey
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.pow

object Remote {

    interface Listener {
        fun onStateChanged()
        fun onFrame(frame: Bitmap) {}
        fun onMessage(text: String) {}
    }

    private val main = Handler(Looper.getMainLooper())
    private val lock = Any()
    @Volatile private var cam: ScheduledExecutorService? = null
    @Volatile private var appContext: Context? = null
    private val listeners = mutableSetOf<Listener>()

    private val texts: Texts? get() = appContext?.texts
    private fun str(@StringRes id: Int, vararg args: Any): String = texts?.get(id, *args).orEmpty()

    @Volatile var driver: CameraDriver? = null; private set
    @Volatile var connecting = false; private set
    @Volatile var error: String? = null; private set
    val device get() = driver?.ptp?.device
    @Volatile private var pendingName: String? = null
    val targetName: String? get() = driver?.ptp?.device?.deviceName ?: pendingName.takeIf { connecting }

    @Volatile var liveViewWanted = false; private set
    @Volatile var liveViewOn = false; private set
    @Volatile private var visible = false
    @Volatile var liveViewFps = 0f; private set

    @Volatile var lastThumb: Bitmap? = null; private set
    @Volatile var lastPreview: Bitmap? = null; private set
    @Volatile var lastName: String? = null; private set
    @Volatile var lastSavedUri: Uri? = null; private set
    private var lastSavedShot: String? = null
    @Volatile var shotsThisSession = 0; private set

    @Volatile var progress: String? = null; private set
    @Volatile var running = false; private set
    @Volatile private var stopRequested = false
    @Volatile var bulbOpenSince = 0L; private set
    @Volatile var movieOn = false; private set
    @Volatile var transferMode = Transfer.OFF
    @Volatile var fetching = false; private set
    @Volatile var focusFailMode = 2
    @Volatile private var closing: java.util.concurrent.CountDownLatch? = null
    @Volatile private var programId = 0
    @Volatile private var programThread: Thread? = null

    val status: String? get() = progress ?: if (fetching) str(R.string.status_fetching) else null

    fun addListener(l: Listener) { listeners += l }
    fun removeListener(l: Listener) { listeners -= l }
    private fun changed() = main.post { listeners.toList().forEach { it.onStateChanged() } }
    private fun message(text: String) = main.post { listeners.toList().forEach { it.onMessage(text) } }

    private fun post(exec: ScheduledExecutorService?, task: () -> Unit): Boolean {
        exec ?: return false
        return try { exec.execute(task); true } catch (e: RejectedExecutionException) {
            Log.w(TAG, "camera thread already closed, task skipped")
            false
        }
    }

    fun connect(context: Context, device: UsbDevice) {
        val app = context.applicationContext
        val exec: ScheduledExecutorService
        synchronized(lock) {
            if (driver?.ptp?.device?.deviceName == device.deviceName || connecting) return
            disconnect()
            appContext = app.applicationContext
            pendingName = device.deviceName
            connecting = true; error = null
            exec = Executors.newSingleThreadScheduledExecutor { Thread(it, "ptp").apply { priority = Thread.MAX_PRIORITY - 1 } }
            cam = exec
        }
        changed()
        post(exec) {
            try {
                closing?.let { if (it.await(8, TimeUnit.SECONDS)) Thread.sleep(300) else Log.w(TAG, "previous session did not close in time") }
                val usb = app.getSystemService(Context.USB_SERVICE) as UsbManager
                link.ok()
                val ptp = openWithRetry(usb, device, exec) ?: return@post
                try {
                    val info = DeviceInfo(ptp.transact(Ptp.OC_GetDeviceInfo).data)
                    Log.i(TAG, "PTP camera ${info.manufacturer} ${info.model} ${info.version} ext=${info.vendorExtensionId} " +
                        "ops=${info.operations.sorted().joinToString { "%04X".format(it) }}")
                    val d = CameraDriver.create(ptp, info)
                    d.start()
                    val published = synchronized(lock) {
                        if (cam === exec) { driver = d; connecting = false }
                        cam === exec
                    }
                    if (!published) {
                        safe("stop abandoned driver") { d.stop() }
                        safe("close abandoned session") { ptp.transact(Ptp.OC_CloseSession, check = false, timeoutMs = 2000) }
                        ptp.close()
                        return@post
                    }
                    Log.i(TAG, "driver ${d.family}: ${d.settings.values.joinToString { "${it.key}=${it.current?.label}(${it.choices.size})" }}")
                } catch (t: Throwable) {
                    if (!ptp.closed) safe("close the session after a failed start") { ptp.transact(Ptp.OC_CloseSession, check = false, timeoutMs = 2000) }
                    ptp.close()
                    throw t
                }
                changed()
                exec.scheduleWithFixedDelay(::pollOnce, 700, 700, TimeUnit.MILLISECONDS)
                if (liveViewWanted) startLiveView()
            } catch (t: Throwable) {
                Log.e(TAG, "PTP connect failed", t)
                synchronized(lock) {
                    if (cam !== exec) return@post
                    cam = null
                    connecting = false
                    error = str(R.string.connect_failed, reason(t))
                }
                exec.shutdown()
                changed()
            }
        }
    }

    private fun openSession(ptp: PtpConnection, wait: Int) {
        val r = ptp.transact(Ptp.OC_OpenSession, 1, check = false, timeoutMs = wait)
        if (r.code == Ptp.RC_SessionAlreadyOpen) {
            ptp.transact(Ptp.OC_CloseSession, check = false, timeoutMs = wait)
            ptp.transact(Ptp.OC_OpenSession, 1, timeoutMs = wait)
        } else if (!r.ok) throw PtpException(r.code, Ptp.OC_OpenSession)
    }

    private fun openWithRetry(usb: UsbManager, device: UsbDevice, exec: ScheduledExecutorService): PtpConnection? {
        var last: IOException? = null
        for (attempt in 0 until 3) {
            if (cam !== exec) return null
            var ptp: PtpConnection? = null
            try {
                ptp = PtpConnection.open(usb, device, attempt)
                openSession(ptp, if (attempt == 0) 4000 else 8000)
                return ptp
            } catch (e: PtpException) {
                ptp?.close()
                throw e
            } catch (e: IOException) {
                Log.w(TAG, "connect attempt ${attempt + 1} failed: ${e.message}")
                last = e
                ptp?.close()
                Thread.sleep(1500L * (attempt + 1))
            }
        }
        throw last ?: ExplainedException(R.string.err_session, "couldn't open a session")
    }

    fun disconnect() {
        stopProgram()
        val exec: ScheduledExecutorService
        val d: CameraDriver?
        val movie: Boolean
        val latch = java.util.concurrent.CountDownLatch(1)
        synchronized(lock) {
            handBulb = false; bulbClosing = false; progress = null; connecting = false; pendingName = null
            lastPreview = null
            exec = cam ?: return
            cam = null
            d = driver
            driver = null
            movie = movieOn
            liveViewOn = false; movieOn = false; bulbOpenSince = 0
            closing = latch
        }
        pendingFrame.set(null)
        val queued = post(exec) {
            try {
                if (d != null) {
                    if (bulbHeld) safe("close the shutter before disconnecting") { d.bulbEnd() }
                    if (movie || movieOn) safe("stop the movie before disconnecting") { d.movieStop() }
                    bulbHeld = false; movieOn = false
                    try { d.stop() } catch (t: Throwable) { Log.w(TAG, "driver stop", t) }
                    try { d.ptp.transact(Ptp.OC_CloseSession, check = false, timeoutMs = 2000) } catch (_: Throwable) {}
                    d.ptp.close()
                }
            } finally {
                latch.countDown()
            }
        }
        if (!queued) latch.countDown()
        exec.shutdown()
        changed()
    }

    fun clearError() { if (driver == null && !connecting) error = null }

    fun detached(deviceName: String) {
        val d = driver
        if (d == null) {
            if (connecting && pendingName == deviceName) { disconnect(); error = null }
            return
        }
        if (d.ptp.device.deviceName != deviceName) return
        stopRequested = true
        d.ptp.abandon()
        disconnect()
        error = null
    }

    fun setVisible(v: Boolean) { visible = v; if (v && liveViewWanted && !liveViewOn) startLiveView() }

    private fun releaseIfUnused() {
        if (visible || busy || driver == null) return
        Log.i(TAG, "nothing left to do and the remote screen is closed, disconnecting")
        disconnect()
    }

    private fun keepAlive() {
        val context = appContext ?: return
        val target = device ?: return
        val usb = context.getSystemService(Context.USB_SERVICE) as UsbManager
        if (usb.hasPermission(target)) RemoteService.start(context)
    }

    fun stopAll() {
        if (running) stopProgram()
        if (handBulb && !bulbClosing) toggleHandBulb()
        if (movieOn) toggleMovie()
    }

    fun run(what: String, @StringRes name: Int, block: (CameraDriver) -> Unit) {
        post(cam) {
            val d = driver ?: return@post
            try { block(d) } catch (t: Throwable) {
                Log.w(TAG, "$what failed", t)
                message(str(R.string.action_failed, str(name), reason(t)))
            }
            changed()
        }
    }

    private fun <T> onCamera(timeoutMs: Long = 120_000, block: (CameraDriver) -> T): T {
        val exec = cam ?: throw ExplainedException(R.string.err_disconnected, "camera disconnected")
        val f = try {
            exec.submit(Callable { block(driver ?: throw ExplainedException(R.string.err_disconnected, "camera disconnected")) })
        } catch (e: RejectedExecutionException) {
            throw ExplainedException(R.string.err_disconnected, "camera disconnected")
        }
        return try {
            f.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (e: java.util.concurrent.ExecutionException) {
            throw e.cause ?: e
        } catch (e: java.util.concurrent.TimeoutException) {
            f.cancel(true)
            throw ExplainedException(R.string.err_stopped_answering, "the camera stopped answering")
        } catch (e: InterruptedException) {
            f.cancel(false)
            throw e
        }
    }

    private fun reason(t: Throwable): String = texts?.let { CameraTexts.reason(it, t) }.orEmpty()

    private val link = LinkHealth()

    private fun linkLost() {
        Log.e(TAG, "camera link lost, giving up")
        disconnect()
        error = str(R.string.link_lost_status)
        message(str(R.string.link_lost))
        changed()
    }

    private fun pollOnce() {
        val d = driver ?: return
        try {
            val files = d.poll()
            link.ok()
            if (files.isNotEmpty()) handleNewFiles(d, files)
            changed()
        } catch (t: Throwable) {
            Log.w(TAG, "poll failed", t)
            if (d.ptp.closed) disconnect()
            else if (link.failed()) linkLost()
        }
    }

    private fun handleNewFiles(d: CameraDriver, files: List<NewObject>) {
        for (f in files) {
            shotsThisSession++
            var name = f.name
            var jpeg = f.jpeg
            var size: Long? = null
            var format: Int? = null
            val mayCopyRaw = jpeg == false && transferMode == Transfer.ALL && !d.mustDownload
            if (name == null || jpeg == null || mayCopyRaw) {
                val oi = d.objectInfo(f.handle)
                if (oi == null) Log.w(TAG, "no object info for ${"%X".format(f.handle)}; ${d.describeStorage()}")
                else { name = name ?: oi.filename; jpeg = jpeg ?: oi.isJpeg; size = oi.size; format = oi.format }
            }
            lastName = name
            var thumb: Bitmap? = d.thumbnail(f.handle)?.let { decode(it, 1) }
            val isJpeg = jpeg == true
            val wantPreview = !d.canLiveView && isJpeg
            var transfer = d.mustDownload || (Transfer.wants(transferMode, isJpeg) && (isJpeg || Transfer.isStill(name, format)))
            if (transfer && !d.mustDownload && size != null && !Transfer.fits(size, Runtime.getRuntime().maxMemory())) {
                transfer = false
                message(str(R.string.file_too_large, name ?: str(R.string.a_file), Transfer.megabytes(size)))
            }
            val shot = name?.substringBeforeLast('.')
            if (shot == null || shot != lastSavedShot) lastSavedUri = null
            if (transfer || wantPreview) {
                try {
                    val bytes = d.download(f.handle)
                    if (transfer) {
                        lastSavedUri = save(name, bytes, isJpeg)
                        lastSavedShot = shot
                    }
                    if (isJpeg) {
                        val full = decodeFit(bytes, 2048)
                        if (wantPreview && full != null) lastPreview = full
                        if (thumb == null) thumb = full
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "download failed", t)
                    message(str(R.string.copy_failed, name ?: str(R.string.the_photo), reason(t)))
                }
            }
            if (thumb != null) {
                lastThumb = thumb
                if (!d.canLiveView && !(wantPreview && lastPreview != null)) lastPreview = thumb
            }
        }
    }

    private fun decodeFit(bytes: ByteArray, maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
        return decode(bytes, sample)
    }

    private fun decode(bytes: ByteArray, sample: Int): Bitmap? = try {
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (t: Throwable) { null }

    private fun save(reported: String?, bytes: ByteArray, jpeg: Boolean): Uri? {
        val ctx = appContext ?: return null
        val cr = ctx.contentResolver
        val name = Transfer.fileName(reported, "remote_${System.currentTimeMillis()}.${if (jpeg) "jpg" else "raw"}")
        if (!jpeg && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val file = MediaFiles.legacyFile(MediaFiles.RAW_DIR, name)
            file.writeBytes(bytes)
            return Uri.fromFile(file)
        }
        val values = MediaFiles.values(name, if (jpeg) "image/jpeg" else "application/octet-stream",
            if (jpeg) MediaFiles.PHOTO_DIR else MediaFiles.RAW_DIR)
        val collection = if (jpeg) MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val uri = cr.insert(collection, values) ?: throw ExplainedException(R.string.err_phone_refused_file, "the phone refused to create the file")
        try { cr.openOutputStream(uri)!!.use { it.write(bytes) } } catch (t: Throwable) { cr.delete(uri, null, null); throw t }
        if (jpeg) LocationTagger.current(Prefs(ctx), cameraTiedDown = running)?.let { place -> safe("add location") { MediaTags.addLocation(cr, uri, place) } }
        return uri
    }

    fun setLiveView(on: Boolean) {
        liveViewWanted = on
        if (on) startLiveView() else run("Live view", R.string.live_view_on) { if (liveViewOn) { liveViewOn = false; it.liveViewStop() } }
        changed()
    }

    private fun startLiveView() {
        val exec = cam ?: return
        post(exec) {
            val d = driver ?: return@post
            if (liveViewOn || !d.canLiveView) return@post
            try {
                d.liveViewStart()
                liveViewOn = true
                liveStartedAt = SystemClock.elapsedRealtime()
                liveFrames = 0
                changed()
                val run = ++frameRun
                post(exec) { frameLoop(exec, run) }
            } catch (t: Throwable) {
                Log.w(TAG, "live view start", t)
                liveViewWanted = false
                message(str(R.string.live_view_failed, reason(t)))
                changed()
            }
        }
    }

    private val pendingFrame = AtomicReference<Bitmap?>()
    private val deliverFrame = Runnable {
        val frame = pendingFrame.getAndSet(null)
        if (frame != null) listeners.toList().forEach { it.onFrame(frame) }
    }

    private var frameTimes = ArrayDeque<Long>()
    private var misses = 0
    private const val LIVE_FIRST_FRAME_MS = 5000L
    private var liveStartedAt = 0L
    private var liveFrames = 0
    @Volatile private var frameRun = 0

    private fun liveViewGaveNothing(d: CameraDriver): Boolean {
        if (liveFrames > 0 || running || SystemClock.elapsedRealtime() - liveStartedAt < LIVE_FIRST_FRAME_MS) return false
        Log.w(TAG, "no live view frame in $LIVE_FIRST_FRAME_MS ms, switching live view off")
        liveViewOn = false
        liveViewWanted = false
        safe("live view stop") { d.liveViewStop() }
        message(str(R.string.live_view_nothing, d.family))
        changed()
        return true
    }

    private fun frameLoop(exec: ScheduledExecutorService, run: Int) {
        if (exec !== cam || !liveViewOn || run != frameRun) return
        val d = driver ?: return
        if (!visible) {
            if (liveFrames == 0) liveStartedAt = SystemClock.elapsedRealtime()
            try { exec.schedule({ frameLoop(exec, run) }, 300, TimeUnit.MILLISECONDS) } catch (e: RejectedExecutionException) {}
            return
        }
        var delay = 15L
        try {
            val jpeg = d.liveViewFrame()
            val bmp = jpeg?.let { decode(it, 1) }
            if (bmp != null) {
                misses = 0
                if (liveFrames++ == 0) Log.i(TAG, "first live view frame: ${jpeg.size} B, ${bmp.width}x${bmp.height}")
                val now = SystemClock.elapsedRealtime()
                frameTimes.addLast(now)
                while (frameTimes.size > 1 && now - frameTimes.first() > 2000) frameTimes.removeFirst()
                liveViewFps = if (frameTimes.size > 1) (frameTimes.size - 1) * 1000f / (now - frameTimes.first()) else 0f
                if (pendingFrame.getAndSet(bmp) == null) main.post(deliverFrame)
            } else {
                delay = 100
                if (jpeg != null && liveFrames == 0 && misses == 0)
                    Log.w(TAG, "live view data is not a picture: ${jpeg.size} B, starts ${jpeg.take(16).joinToString(" ") { "%02X".format(it) }}")
                if (++misses > 100) { misses = 0; Log.w(TAG, "no live view frames") }
                if (liveViewGaveNothing(d)) return
            }
        } catch (t: Throwable) {
            Log.w(TAG, "live view frame", t)
            if (d.ptp.closed) return
            delay = 500
        }
        try { exec.schedule({ frameLoop(exec, run) }, delay, TimeUnit.MILLISECONDS) } catch (e: RejectedExecutionException) {}
    }

    fun set(key: SettingKey, choice: Choice) = run(key.name, key.text) { it.set(key, choice) }
    fun autofocus() = run("Autofocus", R.string.auto_focus) { it.autofocus() }
    fun focus(steps: Int) = run("Focus", R.string.focus) { it.focusDrive(steps) }
    fun toggleMovie() = run("Movie recording", R.string.movie_recording) {
        if (movieOn) {
            try {
                it.movieStop()
                movieOn = false
            } catch (t: Throwable) {
                if (!(t is PtpException && t.code == Ptp.RC_DeviceBusy)) movieOn = false
                throw t
            } finally {
                releaseIfUnused()
            }
        } else {
            if (!liveViewOn && it.canLiveView) { it.liveViewStart(); liveViewOn = true; liveViewWanted = true; liveStartedAt = SystemClock.elapsedRealtime(); liveFrames = 0; cam?.let { e -> val run = ++frameRun; post(e) { frameLoop(e, run) } } }
            it.movieStart(); movieOn = true
            keepAlive()
        }
    }

    fun shutter(program: Program) {
        if (running) { stopProgram(); return }
        if (handBulb) { toggleHandBulb(); return }
        val d = driver ?: return
        val bulbSet = d.settings[SettingKey.SHUTTER]?.current?.isBulb == true
        if (program.isSingle && bulbSet && d.canBulb) { toggleHandBulb(); return }
        startProgram(program)
    }

    @Volatile private var handBulb = false
    @Volatile private var bulbClosing = false
    @Volatile private var bulbHeld = false

    private fun openBulb(d: CameraDriver) { d.bulbStart(); bulbHeld = true }
    private fun closeBulb(d: CameraDriver) { d.bulbEnd(); bulbHeld = false }

    val busy get() = running || handBulb || movieOn

    private fun toggleHandBulb() {
        if (!handBulb) {
            handBulb = true
            run("Bulb", R.string.bulb) {
                try {
                    openBulb(it)
                    bulbOpenSince = SystemClock.elapsedRealtime()
                    keepAlive()
                } catch (t: Throwable) {
                    handBulb = false
                    progress = null
                    throw t
                }
            }
            main.removeCallbacks(tickHandBulbRunnable)
            tickHandBulb()
        } else if (!bulbClosing) {
            bulbClosing = true
            run("Bulb", R.string.bulb) {
                try {
                    closeBulb(it)
                    handBulb = false; bulbOpenSince = 0
                    progress = str(R.string.status_saving); changed()
                    try { handleNewFiles(it, it.waitCaptureDone(15_000)) } finally { progress = null }
                } finally {
                    bulbClosing = false
                    releaseIfUnused()
                }
            }
        }
    }

    private val tickHandBulbRunnable = Runnable { tickHandBulb() }

    private fun tickHandBulb() {
        if (!handBulb) return
        val since = bulbOpenSince
        progress = when {
            bulbClosing -> str(R.string.status_closing)
            since > 0 -> str(R.string.status_bulb_open, Labels.seconds(((SystemClock.elapsedRealtime() - since) / 1000).toDouble()))
            else -> str(R.string.status_opening)
        }
        changed()
        main.postDelayed(tickHandBulbRunnable, 500)
    }

    fun stopProgram() {
        stopRequested = true
        val id = programId
        main.postDelayed({ if (running && programId == id && stopRequested) forceStop() }, 3000)
    }

    private fun forceStop() {
        Log.w(TAG, "program did not stop in time, forcing")
        programThread?.interrupt()
        running = false; progress = null
        changed()
    }

    private fun fetchAsync(files: List<NewObject>) {
        if (files.isEmpty()) return
        post(cam) {
            val d = driver ?: return@post
            fetching = true; changed()
            try {
                val t0 = SystemClock.elapsedRealtime()
                handleNewFiles(d, files)
                Log.i(TAG, "fetched ${files.size} file(s) in ${SystemClock.elapsedRealtime() - t0} ms")
            } catch (t: Throwable) {
                Log.w(TAG, "fetch failed", t)
                message(str(R.string.fetch_failed, reason(t)))
            } finally {
                fetching = false; changed()
            }
        }
    }

    private fun startProgram(p: Program) {
        val d = driver ?: return
        running = true; stopRequested = false
        val id = ++programId
        progress = str(R.string.status_starting); changed()
        if (p.isLong) keepAlive()
        programThread = Thread({
            try {
                runProgram(d, p)
                if (!stopRequested && !p.isSingle) texts?.let { message(it.get(R.string.finished, p.summary(it))) }
            } catch (t: InterruptedException) {
                Log.i(TAG, "program interrupted")
            } catch (t: Throwable) {
                Log.w(TAG, "program failed", t)
                message(str(R.string.stopped, reason(t)))
            } finally {
                post(cam) {
                    val now = driver
                    if (now != null && bulbHeld && !handBulb) safe("close the shutter after the program") { closeBulb(now) }
                }
                if (programId == id) {
                    running = false; progress = null; stopRequested = false
                    changed()
                }
                post(cam) { releaseIfUnused() }
            }
        }, "remote-program").also { it.start() }
    }

    private fun status(text: String) { progress = text; changed() }

    private fun waitUntil(untilMs: Long, label: (Long) -> String): Boolean {
        while (true) {
            if (stopRequested) return false
            val left = untilMs - SystemClock.elapsedRealtime()
            if (left <= 0) return true
            status(label(left))
            Thread.sleep(minOf(left, 250))
        }
    }

    private fun runProgram(d: CameraDriver, p: Program) {
        if (p.delayS > 0) {
            val until = SystemClock.elapsedRealtime() + p.delayS * 1000L
            if (!waitUntil(until) { str(R.string.status_starting_in, (it + 999) / 1000) }) return
        }
        val bulb = p.bulbS > 0
        if (bulb) {
            if (!d.canBulb) throw UnsupportedOperationException("bulb")
            val bulbChoice = d.bulbChoice() ?: throw ExplainedException(R.string.err_set_bulb, "set the camera to M or B so bulb can be used")
            if (d.settings[SettingKey.SHUTTER]?.current?.isBulb != true) onCamera { it.set(SettingKey.SHUTTER, bulbChoice) }
        }
        val base = Base(d)
        var frame = 0
        try {
            while (p.frames == 0 || frame < p.frames) {
                if (stopRequested) return
                val start = SystemClock.elapsedRealtime()
                val of = if (p.frames == 0) "${frame + 1}" else "${frame + 1}/${p.frames}"
                val offsets = if (p.bracket > 1) Program.bracketOffsets(p.bracket, p.bracketStepEv) else listOf(0.0)
                for ((i, ev) in offsets.withIndex()) {
                    if (stopRequested) return
                    val label = str(R.string.status_frame, of) + if (offsets.size > 1) " · " + str(R.string.status_bracket, i + 1, offsets.size) else ""
                    if (bulb) {
                        shootBulb(p.bulbS * 2.0.pow(ev), label)
                    } else {
                        if (offsets.size > 1) base.apply(ev)
                        status(label)
                        val wait = Bracket.captureTimeoutMs(base.seconds, ev)
                        val t0 = SystemClock.elapsedRealtime()
                        val count = onCamera(wait + 30_000) { c -> captureFrame(c, wait).also { fetchAsync(it) }.size }
                        Log.i(TAG, "capture finished in ${SystemClock.elapsedRealtime() - t0} ms, $count new file(s)")
                    }
                }
                if (offsets.size > 1 && !bulb) base.restore()
                frame++
                if (p.frames != 0 && frame >= p.frames) break
                if (p.focusSteps > 0) {
                    status(str(R.string.status_moving_focus))
                    repeat(p.focusSteps) { onCamera { it.focusDrive(p.focusSize) } ; Thread.sleep(150) }
                }
                if (p.intervalS > 0) {
                    val next = start + (p.intervalS * 1000).toLong()
                    if (!waitUntil(next) { str(R.string.status_next_in, frame, Labels.seconds(((it + 999) / 1000).toDouble())) }) return
                }
            }
        } finally {
            if (p.bracket > 1 && !bulb) try { base.restore() } catch (_: Throwable) {}
        }
    }

    private fun captureFrame(d: CameraDriver, wait: Long): List<NewObject> {
        repeat(2) { attempt ->
            try {
                d.capture()
                return d.waitCaptureDone(wait)
            } catch (e: PtpException) {
                if (e.code != Ptp.RC_NikonOutOfFocus) throw e
                Log.w(TAG, "camera could not focus (attempt ${attempt + 1})")
                Thread.sleep(400)
            }
        }
        when (focusFailMode) {
            0 -> throw PtpException(Ptp.RC_NikonOutOfFocus, Ptp.OC_InitiateCapture)
            1 -> {
                message(str(R.string.frame_skipped))
                return emptyList()
            }
        }
        val before = try { d.switchToManualFocus() } catch (e: UnsupportedOperationException) {
            throw ExplainedException(R.string.err_manual_focus, "no focus, and the camera refused manual focus")
        }
        Log.i(TAG, "shooting without autofocus")
        try {
            d.capture()
            return d.waitCaptureDone(wait)
        } finally {
            if (before != null) try { d.set(SettingKey.FOCUS, before) } catch (t: Throwable) { Log.w(TAG, "couldn't restore focus mode", t) }
        }
    }

    private fun shootBulb(seconds: Double, label: String) {
        onCamera { openBulb(it) }
        val opened = SystemClock.elapsedRealtime()
        bulbOpenSince = opened
        try {
            waitUntil(opened + (seconds * 1000).toLong()) {
                label + " · " + str(R.string.status_exposing, Labels.seconds(((SystemClock.elapsedRealtime() - opened) / 1000).toDouble()), Labels.seconds(seconds))
            }
        } finally {
            bulbOpenSince = 0
            onCamera { closeBulb(it) }
        }
        status(label + " · " + str(R.string.status_frame_saving))
        onCamera { c -> fetchAsync(c.waitCaptureDone(15_000 + (seconds * 1000).toLong().coerceAtMost(60_000))) }
    }

    private class Base(val d: CameraDriver) {
        private val shutter = d.settings[SettingKey.SHUTTER]
        private val ev = d.settings[SettingKey.EV]
        private val mode = d.settings[SettingKey.MODE]?.current?.label
        private val isoAuto = d.isoAuto
        private val by = Bracket.method(mode, isoAuto,
            shutterOk = shutter?.canChange == true && shutter.current?.number != null,
            evOk = ev?.canChange == true && ev.current?.number != null)
        val seconds: Double? = shutter?.current?.number

        fun apply(stops: Double) {
            val shutterNow = shutter?.current?.number
            val evNow = ev?.current?.number
            when {
                by == Bracket.By.SHUTTER && shutter != null && shutterNow != null ->
                    Bracket.nearestShutter(shutter.choices, shutterNow * 2.0.pow(stops))?.let { c -> onCamera { it.set(SettingKey.SHUTTER, c) } }
                by == Bracket.By.EV && ev != null && evNow != null ->
                    Bracket.nearestEv(ev.choices, evNow + stops)?.let { c -> onCamera { it.set(SettingKey.EV, c) } }
                else -> throw ExplainedException(Bracket.unavailable(mode, isoAuto), "bracketing unavailable in mode $mode, auto ISO $isoAuto")
            }
        }

        fun restore() {
            when (by) {
                Bracket.By.SHUTTER -> shutter?.current?.let { c -> onCamera { it.set(SettingKey.SHUTTER, c) } }
                Bracket.By.EV -> ev?.current?.let { c -> onCamera { it.set(SettingKey.EV, c) } }
                null -> {}
            }
        }
    }
}
