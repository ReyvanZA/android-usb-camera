package com.greenlight.usbcam

import android.Manifest
import android.annotation.SuppressLint
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.SurfaceTexture
import android.hardware.usb.UsbDevice
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import android.util.Rational
import android.view.GestureDetector
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.view.HapticFeedbackConstants
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updateLayoutParams
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.greenlight.usbcam.databinding.ActivityMainBinding
import com.herohan.uvcapp.CameraException
import com.herohan.uvcapp.CameraHelper
import com.herohan.uvcapp.ICameraHelper
import com.herohan.uvcapp.IImageCapture
import com.herohan.uvcapp.VideoCapture
import com.serenegiant.usb.Size
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class MainActivity : AppCompatActivity(), CaptureTools.Camera {
    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: Prefs
    private lateinit var tools: CaptureTools
    private val location by lazy { LocationTagger(this, prefs) }

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private fun background(task: () -> Unit) {
        try { worker.execute(task) } catch (e: RejectedExecutionException) { Log.w(TAG, "screen closed, skipped background task", e) }
    }

    private var cameraHelper: ICameraHelper? = null
    private var selectedDevice: UsbDevice? = null
    private var currentDevice: UsbDevice? = null
    private var currentSize: Size? = null
    private var controls: CameraControls? = null

    private var triedFallback = false
    private var recordAfterOpen = false

    private var releaseAfterRecording = false

    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private var transformWarned = false
    private var recordingStartedAt = 0L
    private var smallWindow = false
    private var openingScreen = false
    private var taggingVideo = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        tools = CaptureTools(this, binding, prefs, this)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        padForSystemBars(binding.overlay)
        padForSystemBars(binding.adjustPanel, extra = dp(12))

        setUpPreview()
        setUpButtons()
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (binding.adjustMode.visibility == View.VISIBLE) exitAdjustMode() else finish()
            }
        })

        setControlsEnabled(false)
        showIdleStatus()
        if (savedInstanceState == null) openRemoteIfStillsCameraAttached(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        openRemoteIfStillsCameraAttached(intent)
    }

    private fun openRemoteIfStillsCameraAttached(intent: Intent?) {
        if (intent?.action != android.hardware.usb.UsbManager.ACTION_USB_DEVICE_ATTACHED) return
        val device = androidx.core.content.IntentCompat.getParcelableExtra(intent, android.hardware.usb.UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        if (device != null && com.greenlight.usbcam.ptp.PtpConnection.isPtpCamera(device)) openRemote()
    }

    override fun onStart() {
        super.onStart()
        hideSystemBars()
        ContextCompat.registerReceiver(this, usbChangeReceiver,
            android.content.IntentFilter(android.hardware.usb.UsbManager.ACTION_USB_DEVICE_DETACHED), ContextCompat.RECEIVER_EXPORTED)
        tools.start()
        location.start()
        refreshGalleryThumb()

        releaseAfterRecording = false
        main.removeCallbacks(lateRelease)
        val missing = requiredPermissions().filterNot(::hasPermission)
        if (missing.isEmpty()) startCamera() else permissionLauncher.launch(missing.toTypedArray())
        binding.root.postDelayed({
            if (currentDevice == null) ptpCameraAttached()?.let { ptp ->
                showStillsCamera(ptp)
            }
        }, 1000)
    }

    private val usbChangeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            binding.root.postDelayed({ refreshIdleStatus() }, 400)
        }
    }

    private fun refreshIdleStatus() {
        if (currentDevice == null && !isFinishing && !isDestroyed) showIdleStatus()
    }

    private val hasUsbHost get() = packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)

    private fun showIdleStatus() {
        val ptp = ptpCameraAttached()
        when {
            !hasUsbHost -> showStatus(getString(R.string.no_usb_host))
            ptp != null -> showStillsCamera(ptp)
            !hasPermission(Manifest.permission.CAMERA) -> showPermissionStatus()
            else -> showStatus(getString(R.string.no_camera) + "\n\n" + getString(R.string.no_camera_hint))
        }
    }

    private fun showPermissionStatus() = showStatus(getString(R.string.camera_permission), R.drawable.ic_remote, getString(R.string.open_app_settings)) {
        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
    }

    private val lateRelease = Runnable { if (releaseAfterRecording) releaseCamera() }

    override fun onStop() {
        super.onStop()
        try { unregisterReceiver(usbChangeReceiver) } catch (_: Throwable) {}
        location.stop()
        val savingVideo = recording
        tools.stop()
        if (savingVideo) {
            releaseAfterRecording = true
            if (cameraHelper?.isRecording == true) cameraHelper?.stopRecording()

            main.postDelayed(lateRelease, 8000)
        } else {
            releaseCamera()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!releaseAfterRecording) releaseCamera()
        tools.close()
        worker.shutdown()
    }

    override fun onResume() {
        super.onResume()
        openingScreen = false
    }

    @Suppress("OVERRIDE_DEPRECATION", "DEPRECATION")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        openingScreen = true
        super.startActivityForResult(intent, requestCode, options)
    }

    override fun startActivity(intent: Intent, options: Bundle?) {
        openingScreen = true
        super.startActivity(intent, options)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S && prefs.pipOnLeave && !openingScreen && ready) enterSmallWindow()
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        smallWindow = isInPictureInPictureMode
        if (binding.adjustMode.visibility == View.VISIBLE) exitAdjustMode()
        binding.overlay.visibility = if (smallWindow) View.GONE else View.VISIBLE
        tools.smallWindowChanged(smallWindow)
        updatePreviewTransform()
    }

    private val canShrink get() = packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    private fun windowParams(): PictureInPictureParams {
        val size = currentSize
        val shape = if (size == null) Rational(16, 9) else PreviewGeometry.windowShape(size.width, size.height, prefs.rotation).let { (w, h) -> Rational(w, h) }
        return PictureInPictureParams.Builder().setAspectRatio(shape).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) setAutoEnterEnabled(prefs.pipOnLeave && ready)
        }.build()
    }

    private fun updateSmallWindow() {
        if (canShrink) safe("picture-in-picture settings") { setPictureInPictureParams(windowParams()) }
    }

    private fun enterSmallWindow(): Boolean = canShrink && try {
        enterPictureInPictureMode(windowParams())
    } catch (t: Throwable) {
        Log.w(TAG, "picture-in-picture refused", t)
        false
    }

    override fun smallWindow() {
        if (!ready) toast(getString(R.string.camera_not_ready))
        else if (!enterSmallWindow()) toast(getString(R.string.pip_unavailable), long = true)
    }

    override val ready get() = currentSize != null && cameraHelper?.isCameraOpened == true
    override val recording get() = cameraHelper?.isRecording == true || binding.record.isActivated
    override var capturing = false
    override val pictureAspect get() = currentSize?.let { it.width.toFloat() / it.height }
    override fun photo(quiet: Boolean, done: (Boolean) -> Unit) = takePhoto(quiet, done)
    override fun frame(done: (ByteArray?) -> Unit) = takeFrame(done)
    override fun startVideo() = startRecording()
    override fun stopVideo() = stopRecording()
    override fun say(text: String) = toast(text, long = true)

    override fun canRecordHere(): Boolean {
        val size = currentSize ?: return false
        if (!VideoEncoder.available) { toast(getString(R.string.no_encoder), long = true); return false }
        if (!VideoEncoder.supports(size.width, size.height)) { offerRecordableSize(size); return false }
        return true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val handled = ready && ShutterKeys.handle(event, prefs.volumeKeys, currentFocus == null,
            photo = { tools.shutterPressed() },
            video = { if (binding.record.isEnabled) toggleRecording() })
        return handled || super.dispatchKeyEvent(event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() = WindowInsetsControllerCompat(window, binding.root).run {
        hide(WindowInsetsCompat.Type.systemBars())
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private fun requiredPermissions() = buildList {
        add(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
    }

    private fun hasPermission(p: String) = ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            when {
                !hasPermission(Manifest.permission.CAMERA) -> showPermissionStatus()
                else -> {
                    if (requiredPermissions().any { !hasPermission(it) }) {
                        toast(getString(R.string.storage_refused), long = true)
                    }
                    startCamera()
                }
            }
        }

    private val audioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) toast(getString(R.string.microphone_refused), long = true)
            startRecording()
        }

    private fun startCamera() {
        if (cameraHelper != null) return
        triedFallback = false
        val helper = CameraHelper()
        cameraHelper = helper
        helper.apply {
            setStateCallback(CameraEvents(this))
            imageCaptureConfig = imageCaptureConfig
                .setCaptureMode(IImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setJpegCompressionQuality(prefs.jpegQuality)

            videoCaptureConfig = videoCaptureConfig.setAudioCaptureEnable(false)

            val found = videoCameraOf(this)
            if (found != null) {
                showStatus(getString(R.string.waiting_permission))
                select(this, found)
            } else showIdleStatus()
        }
    }

    private fun videoCameraOf(helper: ICameraHelper, except: UsbDevice? = null) =
        helper.deviceList?.firstOrNull { it != except && !com.greenlight.usbcam.ptp.PtpConnection.isPtpCamera(it) }

    private fun select(helper: ICameraHelper, device: UsbDevice) {
        selectedDevice = device
        helper.selectDevice(device)
    }

    private fun releaseCamera() {
        releaseAfterRecording = false
        recordAfterOpen = false
        selectedDevice = null
        main.removeCallbacks(recordingDidNotStart)
        cameraHelper?.release()
        cameraHelper = null
        onCameraGone()
    }

    private fun restartCamera() {
        releaseCamera()
        startCamera()
    }

    private inner class CameraEvents(private val helper: ICameraHelper) : ICameraHelper.StateCallback {
        private val replaced get() = cameraHelper !== helper

        override fun onAttach(device: UsbDevice) {
            if (replaced) return
            if (com.greenlight.usbcam.ptp.PtpConnection.isPtpCamera(device)) {
                Log.i(TAG, "ignoring stills camera ${device.productName} on the video camera screen")
                return
            }
            if (currentDevice != null || (selectedDevice != null && selectedDevice != device)) {
                Log.i(TAG, "${device.productName} waits, another camera is in use")
                return
            }
            Log.i(TAG, "attach ${device.productName} ${Prefs.deviceId(device)}")
            showStatus(getString(R.string.waiting_permission))
            select(helper, device)
        }

        override fun onDeviceOpen(device: UsbDevice, isFirstOpen: Boolean) {
            if (replaced) return
            currentDevice = device
            prefs.activeCamera = Prefs.deviceId(device)

            val chosen = if (triedFallback) null else chooseSize(prefs.cameraSizes())
            Log.i(TAG, "opening ${chosen?.let { "${it.width}x${it.height}@${it.fps}" } ?: "at camera default"}")
            if (chosen != null) helper.openCamera(chosen) else helper.openCamera()
        }

        override fun onCameraOpen(device: UsbDevice) {
            if (replaced) return
            currentDevice = device
            helper.startPreview()
            val size = helper.previewSize
            currentSize = size

            val sizes = helper.supportedSizeList.orEmpty()
            val firstTime = prefs.cameraSizes().isEmpty()
            if (sizes.isNotEmpty()) prefs.rememberCamera(device, sizes)
            val wanted = chooseSize(sizes)
            if (firstTime && !triedFallback && wanted != null && size != null &&
                (Prefs.sizeKey(wanted) != Prefs.sizeKey(size) || wanted.fps != size.fps)) {
                Log.i(TAG, "first use of this camera: reopening at ${wanted.width}x${wanted.height}@${wanted.fps}")
                binding.preview.post { if (!replaced) restartCamera() }
                return
            }

            binding.preview.surfaceTexture?.let { helper.addSurface(it, false) }
            val name = device.productName ?: getString(R.string.usb_camera)
            binding.info.text = size?.let { getString(R.string.camera_info, name, "${it.width}×${it.height}", Prefs.formatName(it.type), it.fps) } ?: name
            binding.info.visibility = if (prefs.showInfo) View.VISIBLE else View.GONE
            binding.status.visibility = View.GONE
            setControlsEnabled(true)
            tools.cameraReady()
            updateSmallWindow()

            controls = helper.uvcControl?.let { control ->
                CameraControls(control, prefs.sp, Prefs.deviceId(device)).also { c -> background { c.restoreSaved() } }
            }
            zoom = prefs.zoom; panX = prefs.panX; panY = prefs.panY
            setZoom(zoom)
            updatePreviewTransform()

            binding.preview.postDelayed({ applyRendererTransform() }, 400)
            binding.preview.postDelayed({ applyRendererTransform() }, 1200)

            if (recordAfterOpen) {
                recordAfterOpen = false
                binding.record.post { toggleRecording() }
            }
        }

        override fun onCameraClose(device: UsbDevice) {
            if (replaced) return
            binding.preview.surfaceTexture?.let { helper.removeSurface(it) }
            onCameraGone()
        }

        override fun onDeviceClose(device: UsbDevice) {}

        override fun onDetach(device: UsbDevice) {
            if (replaced) return
            if (selectedDevice != null && selectedDevice != device) {
                Log.i(TAG, "${device.productName} unplugged, it was not in use")
                return
            }
            if (helper.isRecording) toast(getString(R.string.unplugged_recording), long = true)
            selectedDevice = null
            triedFallback = false
            onCameraGone()
            if (videoCameraOf(helper, except = device) != null) binding.preview.post { if (!replaced && selectedDevice == null) restartCamera() }
        }

        override fun onCancel(device: UsbDevice) {
            if (replaced || currentDevice != null) return
            selectedDevice = null
            recordAfterOpen = false
            showStatus(getString(R.string.usb_declined))
        }

        override fun onError(device: UsbDevice, e: CameraException) {
            Log.e(TAG, "camera error ${e.code}", e)
            if (replaced) return
            if (!triedFallback) {
                triedFallback = true
                toast(getString(R.string.resolution_fallback), long = true)
                helper.openCamera()
            } else {
                recordAfterOpen = false
                val why = if (e.code == CameraException.CAMERA_OPEN_ERROR_BUSY) getString(R.string.open_busy) else getString(R.string.error_number, e.code)
                showStatus(getString(R.string.open_failed, why))
            }
        }
    }

    private fun chooseSize(sizes: List<Size>): Size? = Prefs.pickMode(sizes, prefs.resolution, prefs.fps)

    private fun takePhoto(quiet: Boolean, finished: (Boolean) -> Unit) {
        val helper = cameraHelper ?: return finished(false)
        val takenAt = Date()
        val shots = prefs.burstShots
        val rotation = prefs.rotation
        val sharpen = prefs.sharpenAmount
        val stamp = if (prefs.dateStamp) SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(takenAt) else null
        val quality = prefs.jpegQuality
        val frames = mutableListOf<ByteArray>()
        showCapturing(true)

        fun done(error: String?) = runOnUiThread {
            showCapturing(false)
            if (error != null) toast(getString(R.string.photo_not_saved, error), long = true)
            finished(error == null)
        }

        fun save() = background {
            try {
                val best = if (frames.size == 1) frames[0] else frames.maxBy(PhotoProcessor::sharpnessScore)
                val jpeg = edited(best, sharpen, stamp, rotation, quality)
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaFiles.photoValues())
                    ?: throw ExplainedException(R.string.err_gallery_refused, "the gallery refused to create a new file")
                try {
                    contentResolver.openOutputStream(uri)!!.use { it.write(jpeg) }
                } catch (t: Throwable) {
                    contentResolver.delete(uri, null, null)
                    throw t
                }
                safe("tag photo") { MediaTags.tagPhoto(contentResolver, uri, rotation, takenAt, LocationTagger.current(prefs)) }
                runOnUiThread {
                    flash()
                    refreshGalleryThumb()
                    if (!quiet) binding.gallery.announceForAccessibility(getString(R.string.photo_saved, MediaFiles.PHOTO_DIR))
                }
                done(null)
            } catch (t: Throwable) {
                Log.e(TAG, "photo save failed", t)
                done(userMessage(t, texts))
            }
        }

        fun shoot() {
            val buffer = ByteArrayOutputStream()
            helper.takePicture(IImageCapture.OutputFileOptions.Builder(buffer).build(), object : IImageCapture.OnImageCaptureCallback {
                override fun onImageSaved(results: IImageCapture.OutputFileResults) {
                    frames += buffer.toByteArray()
                    if (frames.size < shots && cameraHelper === helper) runOnUiThread { shoot() } else save()
                }
                override fun onError(code: Int, message: String, cause: Throwable?) {
                    Log.e(TAG, "capture failed $code $message", cause)
                    if (frames.isNotEmpty()) save() else done(getString(R.string.err_no_picture, message))
                }
            })
        }
        shoot()
    }

    private fun takeFrame(finished: (ByteArray?) -> Unit) {
        val helper = cameraHelper ?: return finished(null)
        val rotation = prefs.rotation
        val sharpen = prefs.sharpenAmount
        val stamp = if (prefs.dateStamp) SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date()) else null
        val quality = prefs.jpegQuality
        showCapturing(true)

        fun done(jpeg: ByteArray?) = runOnUiThread {
            showCapturing(false)
            finished(jpeg)
        }

        val buffer = ByteArrayOutputStream()
        helper.takePicture(IImageCapture.OutputFileOptions.Builder(buffer).build(), object : IImageCapture.OnImageCaptureCallback {
            override fun onImageSaved(results: IImageCapture.OutputFileResults) {
                val raw = buffer.toByteArray()
                background { done(edited(raw, sharpen, stamp, rotation, quality)) }
            }
            override fun onError(code: Int, message: String, cause: Throwable?) {
                Log.e(TAG, "capture failed $code $message", cause)
                done(null)
            }
        })
    }

    private fun edited(jpeg: ByteArray, sharpen: Float, stamp: String?, rotation: Int, quality: Int): ByteArray = try {
        PhotoProcessor.edit(jpeg, sharpen, stamp, rotation, quality)
    } catch (t: Throwable) {
        Log.w(TAG, "editing the photo failed, saving the photo as the camera delivered it", t)
        toast(getString(R.string.edit_memory), long = true)
        jpeg
    }

    private fun flash() {
        binding.gallery.scaleX = 0.7f
        binding.gallery.scaleY = 0.7f
        binding.gallery.animate().scaleX(1f).scaleY(1f).setDuration(220).start()
        binding.preview.animate().alpha(0.3f).setDuration(60).withEndAction {
            binding.preview.animate().alpha(1f).setDuration(120).start()
        }.start()
    }

    private fun toggleRecording() {
        val helper = cameraHelper ?: return
        if (helper.isRecording) { stopRecording(); return }
        if (!canRecordHere()) return

        if (prefs.recordAudio && !hasPermission(Manifest.permission.RECORD_AUDIO)) {
            openingScreen = true
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            startRecording()
        }
    }

    private fun offerRecordableSize(size: Size) {
        val fit = prefs.cameraSizes().firstOrNull { VideoEncoder.supports(it.width, it.height) }
        if (fit == null) {
            toast(getString(R.string.no_recordable_size), long = true); return
        }
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.too_high_title)
            .setMessage(getString(R.string.too_high_text, "${size.width}×${size.height}", "${fit.width}×${fit.height}"))
            .setPositiveButton(R.string.switch_and_record) { _, _ ->
                prefs.resolution = Prefs.sizeKey(fit)
                restartCamera()
                recordAfterOpen = true
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    @SuppressLint("MissingPermission")
    private fun startRecording() {
        val helper = cameraHelper ?: return
        val size = currentSize ?: return
        val withAudio = prefs.recordAudio && hasPermission(Manifest.permission.RECORD_AUDIO)

        helper.videoCaptureConfig = helper.videoCaptureConfig
            .setVideoFrameRate(size.fps.coerceAtLeast(1))
            .setBitRate(prefs.videoBitrateMbps?.let { it * 1_000_000 } ?: VideoEncoder.autoBitrate(size))
            .setIFrameInterval(1)
            .setAudioCaptureEnable(withAudio)
            .setAudioSampleRate(prefs.audioSampleRate)
            .setAudioChannelCount(prefs.audioChannels)
            .setAudioBitRate(if (prefs.audioChannels == 2) 192_000 else 128_000)

        val rotation = prefs.rotation
        val stamp = MediaFiles.stamp()
        val finalValues = MediaFiles.videoValues(stamp)
        val place = LocationTagger.current(prefs)
        val plain = rotation == 0 && place == null
        val recordValues = if (plain) finalValues else MediaFiles.videoValues(stamp, "_original")
        val options = VideoCapture.OutputFileOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, recordValues).build()

        binding.record.isEnabled = false
        main.removeCallbacks(recordingDidNotStart)
        main.postDelayed(recordingDidNotStart, 5000)
        helper.startRecording(options, object : VideoCapture.OnVideoCaptureCallback {
            override fun onStart() = runOnUiThread {
                main.removeCallbacks(recordingDidNotStart)
                binding.record.isEnabled = true
                binding.record.isActivated = true
                recordingStartedAt = SystemClock.elapsedRealtime()
                binding.timer.visibility = View.VISIBLE
                binding.timer.removeCallbacks(tickTimer)
                tickTimer.run()
            }

            override fun onVideoSaved(results: VideoCapture.OutputFileResults) {
                val saved = results.savedUri
                if (plain || saved == null) { runOnUiThread { onVideoFinished(null) }; return }
                runOnUiThread { showTagging(true) }
                val resolver = applicationContext.contentResolver
                Thread({
                    val ok = MediaTags.tagVideo(resolver, saved, rotation, place, finalValues)
                    runOnUiThread {
                        showTagging(false)
                        onVideoFinished(if (ok) null else getString(R.string.video_untagged))
                    }
                }, "tag-video").start()
            }

            override fun onError(code: Int, message: String, cause: Throwable?) = runOnUiThread {
                Log.e(TAG, "video failed $code $message", cause)
                main.removeCallbacks(recordingDidNotStart)
                onRecordingEnded()
                tools.stopMotion()
                val reason = cause?.let { userMessage(it, texts) } ?: message
                toast(getString(R.string.video_not_saved, reason), long = true)
                if (releaseAfterRecording) releaseCamera()
            }
        })
    }

    private fun onVideoFinished(warning: String?) {
        onRecordingEnded()
        refreshGalleryThumb()
        toast(warning ?: getString(R.string.video_saved, MediaFiles.VIDEO_DIR), long = warning != null)
        if (releaseAfterRecording) releaseCamera()
    }

    private val recordingDidNotStart = Runnable {
        Log.w(TAG, "the recorder gave no answer")
        if (cameraHelper?.isRecording == true) binding.record.isEnabled = true
        else {
            onRecordingEnded()
            tools.stopMotion()
            toast(getString(R.string.video_not_saved, getString(R.string.err_unexpected, "recorder")), long = true)
        }
    }

    private fun stopRecording() {
        val helper = cameraHelper ?: return
        if (!helper.isRecording) return
        helper.stopRecording()
        binding.record.isEnabled = false
        binding.timer.removeCallbacks(tickTimer)
    }

    private fun onRecordingEnded() {
        binding.record.isActivated = false
        binding.record.isEnabled = cameraHelper?.isCameraOpened == true
        binding.timer.visibility = View.GONE
    }

    private val tickTimer = object : Runnable {
        override fun run() {
            if (!binding.record.isActivated) return
            val s = (SystemClock.elapsedRealtime() - recordingStartedAt) / 1000
            binding.timer.text = String.format(Locale.US, "● %d:%02d", s / 60, s % 60)
            binding.timer.postDelayed(this, 500)
        }
    }

    private var activeControl: SliderControl? = null

    private fun openAdjustments() {
        val c = controls ?: run { toast(getString(R.string.camera_not_ready)); return }
        CameraControlsSheet(this, c, onPickSlider = ::enterAdjustMode, onPickMode = ::pickVideoMode).show()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun enterAdjustMode(c: SliderControl) {
        activeControl = c
        val slider = binding.adjustSlider
        slider.clearOnChangeListeners()
        slider.valueFrom = c.min.toFloat(); slider.valueTo = c.max.toFloat(); slider.stepSize = 1f
        fun showCurrent() {
            slider.value = (runCatching { c.get() }.getOrNull() ?: c.min).coerceIn(c.min, c.max).toFloat()
            updateAdjustLabel()
        }
        showCurrent()
        slider.addOnChangeListener { _, v, fromUser -> if (fromUser) setActiveValue(v) }

        var startX = 0f
        var startValue = 0f
        binding.adjustMode.setOnTouchListener { _, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { startX = e.x; startValue = slider.value }
                MotionEvent.ACTION_MOVE -> {
                    val range = slider.valueTo - slider.valueFrom
                    val v = (startValue + (e.x - startX) / binding.adjustMode.width * range).coerceIn(slider.valueFrom, slider.valueTo)
                    slider.value = Math.round(v).toFloat()
                    setActiveValue(slider.value)
                }
            }
            true
        }
        binding.adjustBack.setOnClickListener { exitAdjustMode(); openAdjustments() }
        binding.adjustDone.setOnClickListener { exitAdjustMode() }
        binding.adjustReset.setOnClickListener { safe("reset ${c.key}") { c.reset() }; showCurrent() }

        binding.overlay.visibility = View.GONE
        binding.adjustMode.visibility = View.VISIBLE
    }

    private fun setActiveValue(v: Float) {
        activeControl?.let { c -> safe("set ${c.key}") { c.set(v.toInt()) } }
        updateAdjustLabel()
    }

    private fun updateAdjustLabel() {
        val c = activeControl ?: return
        binding.adjustLabel.text = getString(R.string.adjust_live, getString(c.label))
        binding.adjustValue.text = percent(c.percent(binding.adjustSlider.value.toInt()))
    }

    private fun exitAdjustMode() {
        activeControl = null
        binding.adjustMode.visibility = View.GONE
        binding.overlay.visibility = View.VISIBLE
    }

    private fun pickVideoMode() {
        if (cameraHelper?.isRecording == true) { toast(getString(R.string.stop_recording_first)); return }
        val sizes = prefs.cameraSizes()
        if (sizes.isEmpty()) { toast(getString(R.string.no_resolutions)); return }
        val labels = listOf(getString(R.string.highest_native)) + sizes.map { Prefs.sizeLabel(it, texts) }
        val keys = listOf("auto") + sizes.map(Prefs::sizeKey)
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.resolution)
            .setSingleChoiceItems(labels.toTypedArray(), keys.indexOf(prefs.resolution).coerceAtLeast(0)) { d, which ->
                d.dismiss()
                prefs.resolution = keys[which]
                pickFrameRate(if (which == 0) sizes.first() else sizes[which - 1])
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun pickFrameRate(size: Size) {
        val rates = Prefs.fpsOf(size).distinct().sortedDescending()
        val labels = listOf(getString(R.string.highest_available)) + rates.map { getString(R.string.fps_value, it) }
        val current = prefs.fps?.let { rates.indexOf(it) + 1 } ?: 0
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.frame_rate)
            .setSingleChoiceItems(labels.toTypedArray(), current.coerceAtLeast(0)) { d, which ->
                d.dismiss()
                prefs.fps = if (which == 0) null else rates[which - 1]
                restartCamera()
            }
            .setNegativeButton(R.string.keep_current) { _, _ -> restartCamera() }
            .show()
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setUpPreview() {
        binding.preview.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                if (cameraHelper?.isCameraOpened == true) cameraHelper?.addSurface(st, false)
                updatePreviewTransform()
            }
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) = updatePreviewTransform()
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { cameraHelper?.removeSurface(st); return true }
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
        binding.preview.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> updatePreviewTransform() }
        arrangeWhenSizeChanges(binding.overlay, binding.bottomBar, ::arrangeControls)

        val pinch = ScaleGestureDetector(this, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: ScaleGestureDetector): Boolean { setZoom(zoom * d.scaleFactor); return true }
        })
        val gestures = GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent) = true
            override fun onScroll(e1: MotionEvent?, e2: MotionEvent, distanceX: Float, distanceY: Float): Boolean {
                if (zoom <= 1f || pinch.isInProgress) return false
                pan(-distanceX, -distanceY); return true
            }
            override fun onDoubleTap(e: MotionEvent): Boolean { setZoom(if (zoom > 1f) 1f else 2f); return true }
        })
        binding.preview.setOnTouchListener { _, e -> pinch.onTouchEvent(e); gestures.onTouchEvent(e); true }
    }

    private fun geometry(): PreviewGeometry? {
        val size = currentSize ?: return null
        val v = binding.preview
        if (v.width == 0 || v.height == 0) return null
        return PreviewGeometry(size.width.toFloat(), size.height.toFloat(), v.width.toFloat(), v.height.toFloat(),
            prefs.rotation, prefs.fillScreen && !smallWindow)
    }

    private fun setZoom(z: Float) {
        zoom = z.coerceIn(PreviewGeometry.MIN_ZOOM, PreviewGeometry.MAX_ZOOM)
        clampPan()
        binding.zoom.value = (Math.round(zoom * 10) / 10f).coerceIn(PreviewGeometry.MIN_ZOOM, PreviewGeometry.MAX_ZOOM)
        binding.zoomLabel.text = String.format(Locale.US, "%.1f×", zoom)
        onViewChanged()
    }

    private fun pan(dx: Float, dy: Float) {
        val (ddx, ddy) = geometry()?.panDelta(dx, dy, zoom, prefs.mirror) ?: return
        panX += ddx; panY += ddy
        clampPan()
        onViewChanged()
    }

    private fun clampPan() {
        val limit = PreviewGeometry.panLimit(zoom)
        panX = panX.coerceIn(-limit, limit)
        panY = panY.coerceIn(-limit, limit)
    }

    private fun onViewChanged() {
        if (currentSize == null) return
        prefs.saveView(zoom, panX, panY)
        applyRendererTransform()
        updateMiniMap()
        tools.viewMoved()
    }

    private fun applyRendererTransform() {
        if (currentSize == null) return
        val ok = ViewTransform.apply(cameraHelper, zoom, panX, panY, prefs.mirror)
        if (!ok && !transformWarned && (zoom > 1f || prefs.mirror)) {
            transformWarned = true
            toast(getString(R.string.zoom_unavailable), long = true)
        }
    }

    private fun updatePreviewTransform() {
        binding.fit.setImageResource(if (prefs.fillScreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen)
        val g = geometry() ?: return
        val matrix = g.previewMatrix()
        binding.preview.setTransform(matrix)
        binding.assist.follow(matrix)
        tools.viewMoved()
        updateMiniMap()
    }

    private fun updateMiniMap() {
        val g = geometry()
        if (g == null || zoom <= 1.01f) { binding.minimap.visibility = View.GONE; return }
        binding.minimap.visibility = View.VISIBLE
        binding.minimap.update(g.shownAspect, g.visibleArea(zoom, panX, panY, prefs.mirror))
    }

    private fun arrangeControls(width: Int, height: Int) {
        val wide = placeCaptureBar(binding.overlay, binding.bottomBar, width, height)
        noticesAbove = if (wide) null else binding.bottomBar
        val edge = if (wide) resources.getDimensionPixelSize(R.dimen.capture_bar) else 0
        binding.status.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginEnd = edge / 2; bottomMargin = if (wide) 0 else dp(56) }
        binding.topBar.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginEnd = maxOf(edge, dp(4)) }
        binding.infoColumn.updateLayoutParams<ViewGroup.MarginLayoutParams> { topMargin = dp(if (width >= dp(600)) 12 else 56) }
        binding.sideBar.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            marginEnd = maxOf(edge, dp(6))
            topMargin = if (wide) dp(24) else 0
        }
        val length = (height - dp(if (wide) 205 else 400)).coerceIn(dp(88), dp(200))
        binding.zoomHolder.updateLayoutParams { this.height = length }
        binding.zoom.updateLayoutParams { this.width = length }
    }

    private fun setUpButtons() {
        binding.shutter.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            tools.shutterPressed()
        }
        binding.tools.setOnClickListener { tools.openSheet() }
        binding.toolStatus.setOnClickListener { tools.openSheet() }
        binding.record.setOnClickListener { toggleRecording() }
        binding.gallery.setOnClickListener { startActivity(Intent(this, GalleryActivity::class.java)) }
        binding.adjust.setOnClickListener { openAdjustments() }
        binding.settings.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        binding.remote.setOnClickListener { openRemote() }
        binding.rotate.setOnClickListener {
            prefs.rotation = (prefs.rotation + 90) % 360
            updatePreviewTransform()
            updateSmallWindow()
            toast(getString(R.string.rotated, prefs.rotation))
        }
        binding.fit.setOnClickListener {
            prefs.fillScreen = !prefs.fillScreen
            updatePreviewTransform()
            toast(if (prefs.fillScreen) getString(R.string.fill_screen) else getString(R.string.fit_picture))
        }
        binding.zoom.addOnChangeListener { _, v, fromUser -> if (fromUser) setZoom(v) }
    }

    private fun refreshGalleryThumb() = background {
        val thumb = Gallery.latest(this)?.let { Gallery.thumbnail(this, it) }
        runOnUiThread { binding.gallery.setImageBitmap(thumb) }
    }

    private fun setControlsEnabled(on: Boolean) {
        binding.shutter.isEnabled = on
        binding.record.isEnabled = on
        binding.adjust.isEnabled = on
        binding.adjust.alpha = if (on) 1f else 0.4f
        binding.sideBar.visibility = if (on) View.VISIBLE else View.INVISIBLE
    }

    private fun showCapturing(on: Boolean) {
        capturing = on
        showBusy()
        binding.shutter.isEnabled = tools.seriesRunning || (!on && cameraHelper?.isCameraOpened == true)
    }

    private fun showTagging(on: Boolean) {
        taggingVideo = on
        showBusy()
    }

    private fun showBusy() { binding.busy.visibility = if (capturing || taggingVideo) View.VISIBLE else View.GONE }

    private fun onCameraGone() {
        if (activeControl != null) exitAdjustMode()
        controls = null
        currentDevice = null
        currentSize = null
        zoom = 1f; panX = 0f; panY = 0f
        binding.zoom.value = 1f
        binding.zoomLabel.text = getString(R.string.zoom_one)
        binding.minimap.visibility = View.GONE
        binding.info.visibility = View.GONE
        setControlsEnabled(false)
        showCapturing(false)
        tools.cameraGone()
        updateSmallWindow()
        onRecordingEnded()
        showIdleStatus()
    }

    private fun showStillsCamera(camera: UsbDevice) =
        showStatus(getString(R.string.stills_connected, camera.productName ?: getString(R.string.stills_camera)), R.drawable.ic_remote, getString(R.string.open_remote)) { openRemote() }

    private fun openRemote() = startActivity(Intent(this, com.greenlight.usbcam.remote.RemoteActivity::class.java))

    private fun ptpCameraAttached(): UsbDevice? =
        (getSystemService(USB_SERVICE) as? android.hardware.usb.UsbManager)?.deviceList?.values
            ?.firstOrNull { com.greenlight.usbcam.ptp.PtpConnection.isPtpCamera(it) }

    private fun showStatus(text: String, icon: Int = R.drawable.ic_usb, button: String? = null, onTap: (() -> Unit)? = null) =
        runOnUiThread { binding.status.show(icon, text, button, onTap) }

    private var noticesAbove: View? = null

    private fun toast(text: String, long: Boolean = false) = runOnUiThread { notice(binding.overlay, noticesAbove, text, long) }
}
