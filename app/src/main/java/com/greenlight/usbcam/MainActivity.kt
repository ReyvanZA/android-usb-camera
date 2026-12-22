package com.greenlight.usbcam

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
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
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.greenlight.usbcam.databinding.ActivityMainBinding
import com.herohan.uvcapp.CameraException
import com.herohan.uvcapp.CameraHelper
import com.herohan.uvcapp.ICameraHelper
import com.herohan.uvcapp.IImageCapture
import com.herohan.uvcapp.VideoCapture
import com.serenegiant.usb.Size
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: Prefs

    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private fun background(task: () -> Unit) {
        try { worker.execute(task) } catch (e: RejectedExecutionException) { Log.w(TAG, "screen closed, skipped background task", e) }
    }

    private var cameraHelper: ICameraHelper? = null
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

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

        if (!packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)) {
            showStatus("This phone doesn't support USB devices (USB host / OTG), so it can't use a USB camera.")
        }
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
        if (prefs.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        refreshGalleryThumb()

        releaseAfterRecording = false
        val missing = requiredPermissions().filterNot(::hasPermission)
        if (missing.isEmpty()) startCamera() else permissionLauncher.launch(missing.toTypedArray())
        binding.root.postDelayed({
            if (currentDevice == null) ptpCameraAttached()?.let { ptp ->
                showStatus("${ptp.productName ?: "A stills camera"} is connected.\n\nTap here to open the camera remote.") { openRemote() }
            }
        }, 1000)
    }

    private val usbChangeReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: Intent) {
            binding.root.postDelayed({ refreshIdleStatus() }, 400)
        }
    }

    private fun refreshIdleStatus() {
        if (currentDevice != null || isFinishing || isDestroyed) return
        val ptp = ptpCameraAttached()
        if (ptp != null) showStatus("${ptp.productName ?: "A stills camera"} is connected.\n\nTap here to open the camera remote.") { openRemote() }
        else showStatus(getString(R.string.no_camera))
    }

    override fun onStop() {
        super.onStop()
        try { unregisterReceiver(usbChangeReceiver) } catch (_: Throwable) {}
        if (cameraHelper?.isRecording == true) {
            releaseAfterRecording = true
            cameraHelper?.stopRecording()

            main.postDelayed({ if (releaseAfterRecording) releaseCamera() }, 8000)
        } else {
            releaseCamera()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (!releaseAfterRecording) releaseCamera()
        worker.shutdown()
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
                !hasPermission(Manifest.permission.CAMERA) ->
                    showStatus("Camera permission is needed to use a USB camera.\n\nTap here to open the app's settings and allow it.") {
                        startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                    }
                else -> {
                    if (requiredPermissions().any { !hasPermission(it) }) {
                        toast("Storage permission was refused, so photos and videos can't be saved.", long = true)
                    }
                    startCamera()
                }
            }
        }

    private val audioPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (!granted) toast("Microphone not allowed, so this video will have no sound.", long = true)
            startRecording()
        }

    private fun startCamera() {
        if (cameraHelper != null) return
        triedFallback = false
        cameraHelper = CameraHelper().apply {
            setStateCallback(stateCallback)
            imageCaptureConfig = imageCaptureConfig
                .setCaptureMode(IImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setJpegCompressionQuality(prefs.jpegQuality)

            videoCaptureConfig = videoCaptureConfig.setAudioCaptureEnable(false)

            deviceList?.firstOrNull { !com.greenlight.usbcam.ptp.PtpConnection.isPtpCamera(it) }?.let { selectDevice(it) }
        }
    }

    private fun releaseCamera() {
        releaseAfterRecording = false
        cameraHelper?.release()
        cameraHelper = null
        onCameraGone()
    }

    private fun restartCamera() {
        releaseCamera()
        startCamera()
    }

    private val stateCallback = object : ICameraHelper.StateCallback {
        override fun onAttach(device: UsbDevice) {
            if (com.greenlight.usbcam.ptp.PtpConnection.isPtpCamera(device)) {
                Log.i(TAG, "ignoring stills camera ${device.productName} on the video camera screen")
                return
            }
            Log.i(TAG, "attach ${device.productName} ${Prefs.deviceId(device)}")
            showStatus("Camera found. Waiting for USB permission…")
            cameraHelper?.selectDevice(device)
        }

        override fun onDeviceOpen(device: UsbDevice, isFirstOpen: Boolean) {
            currentDevice = device
            prefs.activeCamera = Prefs.deviceId(device)

            val chosen = if (triedFallback) null else chooseSize(prefs.cameraSizes())
            Log.i(TAG, "opening ${chosen?.let { "${it.width}x${it.height}@${it.fps}" } ?: "at camera default"}")
            if (chosen != null) cameraHelper?.openCamera(chosen) else cameraHelper?.openCamera()
        }

        override fun onCameraOpen(device: UsbDevice) {
            val helper = cameraHelper ?: return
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
                binding.preview.post { restartCamera() }
                return
            }

            binding.preview.surfaceTexture?.let { helper.addSurface(it, false) }
            val name = device.productName ?: "USB camera"
            binding.info.text = size?.let { "$name  ·  ${it.width}×${it.height} ${Prefs.formatName(it.type)} @ ${it.fps} fps" } ?: name
            binding.info.visibility = if (prefs.showInfo) View.VISIBLE else View.GONE
            binding.status.visibility = View.GONE
            setControlsEnabled(true)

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
            binding.preview.surfaceTexture?.let { cameraHelper?.removeSurface(it) }
            onCameraGone()
        }

        override fun onDeviceClose(device: UsbDevice) {}

        override fun onDetach(device: UsbDevice) {
            if (cameraHelper?.isRecording == true) toast("Camera unplugged. Recording stopped.", long = true)
            onCameraGone()
        }

        override fun onCancel(device: UsbDevice) {
            showStatus("USB permission was declined.\n\nUnplug the camera and plug it back in to be asked again.")
        }

        override fun onError(device: UsbDevice, e: CameraException) {
            Log.e(TAG, "camera error ${e.code}", e)
            if (!triedFallback) {
                triedFallback = true
                toast("That resolution didn't work with this phone, so the camera's default is being used.", long = true)
                cameraHelper?.openCamera()
            } else {
                val why = if (e.code == CameraException.CAMERA_OPEN_ERROR_BUSY) "it's busy or another app is using it" else "error ${e.code}"
                showStatus("Couldn't open the camera ($why).\n\nUnplug it, plug it back in, and try again.")
            }
        }
    }

    private fun chooseSize(sizes: List<Size>): Size? = Prefs.pickMode(sizes, prefs.resolution, prefs.fps)

    private fun takePhoto() {
        val helper = cameraHelper ?: return
        val shots = prefs.burstShots
        val rotation = prefs.rotation
        val sharpen = prefs.sharpenAmount
        val quality = prefs.jpegQuality
        val frames = mutableListOf<ByteArray>()
        setBusy(true)

        fun done(error: String?) = runOnUiThread {
            setBusy(false)
            if (error != null) toast("Photo not saved: $error", long = true)
        }

        fun save() = background {
            try {
                val best = if (frames.size == 1) frames[0] else frames.maxBy(PhotoProcessor::sharpnessScore)
                val jpeg = if (sharpen > 0f) sharpened(best, sharpen, quality) else best
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaFiles.photoValues())
                    ?: error("the gallery refused to create a new file")
                try {
                    contentResolver.openOutputStream(uri)!!.use { it.write(jpeg) }
                } catch (t: Throwable) {
                    contentResolver.delete(uri, null, null)
                    throw t
                }
                safe("tag photo rotation") { Rotation.tagPhoto(contentResolver, uri, rotation) }
                runOnUiThread {
                    flash()
                    refreshGalleryThumb()
                    toast("Photo saved to ${MediaFiles.PHOTO_DIR}")
                }
                done(null)
            } catch (t: Throwable) {
                Log.e(TAG, "photo save failed", t)
                done(userMessage(t))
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
                    if (frames.isNotEmpty()) save() else done("the camera didn't deliver a picture ($message)")
                }
            })
        }
        shoot()
    }

    private fun sharpened(jpeg: ByteArray, amount: Float, quality: Int): ByteArray = try {
        PhotoProcessor.sharpen(jpeg, amount, quality)
    } catch (t: Throwable) {
        Log.w(TAG, "sharpening failed, saving the photo as the camera delivered it", t)
        toast("Not enough memory for extra sharpening, so the photo was saved without it.", long = true)
        jpeg
    }

    private fun flash() {
        binding.preview.animate().alpha(0.3f).setDuration(60).withEndAction {
            binding.preview.animate().alpha(1f).setDuration(120).start()
        }.start()
    }

    private fun toggleRecording() {
        val helper = cameraHelper ?: return
        if (helper.isRecording) { stopRecording(); return }
        val size = currentSize ?: return

        if (!VideoEncoder.available) {
            toast("This phone has no H.264 video encoder, so it can't record video.", long = true); return
        }
        if (!VideoEncoder.supports(size.width, size.height)) { offerRecordableSize(size); return }

        if (prefs.recordAudio && !hasPermission(Manifest.permission.RECORD_AUDIO)) {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        } else {
            startRecording()
        }
    }

    private fun offerRecordableSize(size: Size) {
        val fit = prefs.cameraSizes().firstOrNull { VideoEncoder.supports(it.width, it.height) }
        if (fit == null) {
            toast("This phone can't record video from this camera at any of its resolutions.", long = true); return
        }
        AlertDialog.Builder(this)
            .setTitle("Resolution too high for video")
            .setMessage("This phone can't record video at ${size.width}×${size.height}. " +
                "Switch the camera to ${fit.width}×${fit.height} and start recording?\n\n" +
                "Photos will use the new size too. You can change it back under Camera adjustments › Resolution and frame rate.")
            .setPositiveButton("Switch and record") { _, _ ->
                prefs.resolution = Prefs.sizeKey(fit)
                recordAfterOpen = true
                restartCamera()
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
        val recordValues = if (rotation == 0) finalValues else MediaFiles.videoValues(stamp, "_unrotated")
        val options = VideoCapture.OutputFileOptions.Builder(contentResolver, MediaStore.Video.Media.EXTERNAL_CONTENT_URI, recordValues).build()

        binding.record.isEnabled = false
        helper.startRecording(options, object : VideoCapture.OnVideoCaptureCallback {
            override fun onStart() = runOnUiThread {
                binding.record.isEnabled = true
                binding.record.isActivated = true
                recordingStartedAt = SystemClock.elapsedRealtime()
                binding.timer.visibility = View.VISIBLE
                tickTimer()
            }

            override fun onVideoSaved(results: VideoCapture.OutputFileResults) {
                val saved = results.savedUri
                if (rotation == 0 || saved == null) { runOnUiThread { onVideoFinished(null) }; return }
                runOnUiThread { setBusy(true) }
                val resolver = applicationContext.contentResolver
                Thread({
                    val ok = Rotation.tagVideo(resolver, saved, rotation, finalValues)
                    runOnUiThread {
                        setBusy(false)
                        onVideoFinished(if (ok) null else "Video saved, but without the rotation (it will play unrotated).")
                    }
                }, "rotate-video").start()
            }

            override fun onError(code: Int, message: String, cause: Throwable?) = runOnUiThread {
                Log.e(TAG, "video failed $code $message", cause)
                onRecordingEnded()
                val reason = cause?.let(::userMessage) ?: message
                toast("Video not saved: $reason", long = true)
                if (releaseAfterRecording) releaseCamera()
            }
        })
    }

    private fun onVideoFinished(warning: String?) {
        onRecordingEnded()
        refreshGalleryThumb()
        toast(warning ?: "Video saved to ${MediaFiles.VIDEO_DIR}", long = warning != null)
        if (releaseAfterRecording) releaseCamera()
    }

    private fun stopRecording() {
        cameraHelper?.stopRecording()
        binding.record.isEnabled = false
    }

    private fun onRecordingEnded() {
        binding.record.isActivated = false
        binding.record.isEnabled = cameraHelper?.isCameraOpened == true
        binding.timer.visibility = View.GONE
    }

    private fun tickTimer() {
        if (!binding.record.isActivated) return
        val s = (SystemClock.elapsedRealtime() - recordingStartedAt) / 1000
        binding.timer.text = String.format(Locale.US, "● %d:%02d", s / 60, s % 60)
        binding.timer.postDelayed({ tickTimer() }, 500)
    }

    private var activeControl: SliderControl? = null

    private fun openAdjustments() {
        val c = controls ?: run { toast("Camera not ready yet"); return }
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
        binding.adjustLabel.text = "${c.label}: ${c.percent(binding.adjustSlider.value.toInt())}%   ·   drag left or right anywhere"
    }

    private fun exitAdjustMode() {
        activeControl = null
        binding.adjustMode.visibility = View.GONE
        binding.overlay.visibility = View.VISIBLE
    }

    private fun pickVideoMode() {
        if (cameraHelper?.isRecording == true) { toast("Stop recording first"); return }
        val sizes = prefs.cameraSizes()
        if (sizes.isEmpty()) { toast("This camera hasn't reported its resolutions"); return }
        val labels = listOf("Highest available (native)") + sizes.map(Prefs::sizeLabel)
        val keys = listOf("auto") + sizes.map(Prefs::sizeKey)
        AlertDialog.Builder(this)
            .setTitle("Resolution")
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
        val labels = listOf("Highest available") + rates.map { "$it fps" }
        val current = prefs.fps?.let { rates.indexOf(it) + 1 } ?: 0
        AlertDialog.Builder(this)
            .setTitle("Frame rate")
            .setSingleChoiceItems(labels.toTypedArray(), current.coerceAtLeast(0)) { d, which ->
                d.dismiss()
                prefs.fps = if (which == 0) null else rates[which - 1]
                restartCamera()
            }
            .setNegativeButton("Keep current") { _, _ -> restartCamera() }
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
            prefs.rotation, prefs.fillScreen)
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
    }

    private fun applyRendererTransform() {
        if (currentSize == null) return
        val ok = ViewTransform.apply(cameraHelper, zoom, panX, panY, prefs.mirror)
        if (!ok && !transformWarned && (zoom > 1f || prefs.mirror)) {
            transformWarned = true
            toast("Zoom and mirror aren't available with this camera setup.", long = true)
        }
    }

    private fun updatePreviewTransform() {
        binding.fit.setImageResource(if (prefs.fillScreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_fullscreen)
        val g = geometry() ?: return
        binding.preview.setTransform(g.previewMatrix())
        updateMiniMap()
    }

    private fun updateMiniMap() {
        val g = geometry()
        if (g == null || zoom <= 1.01f) { binding.minimap.visibility = View.GONE; return }
        binding.minimap.visibility = View.VISIBLE
        binding.minimap.update(g.shownAspect, g.visibleArea(zoom, panX, panY, prefs.mirror))
    }

    private fun setUpButtons() {
        binding.shutter.setOnClickListener { takePhoto() }
        binding.record.setOnClickListener { toggleRecording() }
        binding.gallery.setOnClickListener { startActivity(Intent(this, GalleryActivity::class.java)) }
        binding.adjust.setOnClickListener { openAdjustments() }
        binding.settings.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
        binding.remote.setOnClickListener { openRemote() }
        binding.logBtn.setOnClickListener { startActivity(Intent(this, LogActivity::class.java)) }
        binding.rotate.setOnClickListener {
            prefs.rotation = (prefs.rotation + 90) % 360
            updatePreviewTransform()
            toast("Rotated ${prefs.rotation}°")
        }
        binding.fit.setOnClickListener {
            prefs.fillScreen = !prefs.fillScreen
            updatePreviewTransform()
            toast(if (prefs.fillScreen) "Fill screen" else "Fit whole picture")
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

    private fun setBusy(busy: Boolean) {
        binding.busy.visibility = if (busy) View.VISIBLE else View.GONE
        binding.shutter.isEnabled = !busy && cameraHelper?.isCameraOpened == true
    }

    private fun onCameraGone() {
        if (activeControl != null) exitAdjustMode()
        controls = null
        currentDevice = null
        currentSize = null
        zoom = 1f; panX = 0f; panY = 0f
        binding.zoom.value = 1f
        binding.zoomLabel.text = "1.0×"
        binding.minimap.visibility = View.GONE
        binding.info.visibility = View.GONE
        setControlsEnabled(false)
        setBusy(false)
        onRecordingEnded()
        val ptp = ptpCameraAttached()
        if (ptp != null) showStatus("${ptp.productName ?: "A stills camera"} is connected.\n\nTap here to open the camera remote.") { openRemote() }
        else showStatus(getString(R.string.no_camera))
    }

    private fun openRemote() = startActivity(Intent(this, com.greenlight.usbcam.remote.RemoteActivity::class.java))

    private fun ptpCameraAttached(): UsbDevice? =
        (getSystemService(USB_SERVICE) as android.hardware.usb.UsbManager).deviceList.values
            .firstOrNull { com.greenlight.usbcam.ptp.PtpConnection.isPtpCamera(it) }

    private fun showStatus(text: String, onTap: (() -> Unit)? = null) = runOnUiThread {
        binding.status.text = text
        binding.status.visibility = View.VISIBLE
        binding.status.setOnClickListener(onTap?.let { { _: View -> it() } })
        binding.status.isClickable = onTap != null
    }

    private fun toast(text: String, long: Boolean = false) = runOnUiThread {
        Toast.makeText(this, text, if (long) Toast.LENGTH_LONG else Toast.LENGTH_SHORT).show()
    }
}
