/*
 * USB Cam - Android app for UVC USB cameras
 * Copyright (C) 2026 ReyvanZA
 * Based on USB Cam by ReyvanZA - https://github.com/ReyvanZA/android-usb-camera
 *
 * SPDX-License-Identifier: GPL-3.0-or-later
 * Licensed under the GNU GPL v3 or later, with an additional attribution term
 * (GPL section 7(b)). See the LICENSE and NOTICE files.
 */

package com.greenlight.usbcam

import android.Manifest
import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.SurfaceTexture
import android.hardware.usb.UsbDevice
import android.net.Uri
import android.os.Build
import android.os.Bundle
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

/**
 * The camera screen: live preview, photos, video, zoom/pan, rotation, fit/fill and live adjustments.
 *
 * Camera life cycle (UVCAndroid): attach → (USB permission) → device open → camera open → preview.
 * The camera is released whenever the screen is not visible and reopened when it returns, which is
 * also how changed settings are applied.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: Prefs
    /** Saving, image processing and gallery queries run here, off the UI thread, in order. */
    private val worker = Executors.newSingleThreadExecutor()

    // Camera state
    private var cameraHelper: ICameraHelper? = null
    private var currentDevice: UsbDevice? = null
    private var currentSize: Size? = null
    private var controls: CameraControls? = null
    /** Set after the chosen mode failed once, so the next open uses the camera's default. */
    private var triedFallback = false
    private var recordAfterOpen = false
    /** The screen was left mid-recording: release the camera once the video has been saved. */
    private var releaseAfterRecording = false

    // View state
    private var zoom = 1f
    private var panX = 0f
    private var panY = 0f
    private var transformWarned = false
    private var recordingStartedAt = 0L

    // ================================================================ lifecycle

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Full screen: draw behind the system bars and the notch; controls stay clear of them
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
    }

    override fun onStart() {
        super.onStart()
        hideSystemBars()
        if (prefs.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        refreshGalleryThumb()

        releaseAfterRecording = false
        val missing = requiredPermissions().filterNot(::hasPermission)
        if (missing.isEmpty()) startCamera() else permissionLauncher.launch(missing.toTypedArray())
    }

    override fun onStop() {
        super.onStop()
        if (cameraHelper?.isRecording == true) {
            // Let the recorder finish writing the file before the camera is released
            releaseAfterRecording = true
            cameraHelper?.stopRecording()
            // Don't keep the camera open in the background if the recorder never reports back
            binding.root.postDelayed({ if (releaseAfterRecording) releaseCamera() }, 8000)
        } else {
            releaseCamera()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        releaseCamera()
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

    // ================================================================ permissions

    private fun requiredPermissions() = buildList {
        add(Manifest.permission.CAMERA) // Android 9+ needs it to open USB video devices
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

    // ================================================================ camera life cycle

    private fun startCamera() {
        if (cameraHelper != null) return
        triedFallback = false
        cameraHelper = CameraHelper().apply {
            setStateCallback(stateCallback)
            imageCaptureConfig = imageCaptureConfig
                .setCaptureMode(IImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
                .setJpegCompressionQuality(prefs.jpegQuality)
            // Don't touch the microphone until a recording asks for it
            videoCaptureConfig = videoCaptureConfig.setAudioCaptureEnable(false)
            // A camera that was plugged in before the app started
            deviceList?.firstOrNull()?.let { selectDevice(it) }
        }
    }

    private fun releaseCamera() {
        releaseAfterRecording = false
        cameraHelper?.release()
        cameraHelper = null
        onCameraGone()
    }

    /** Close and reopen the camera so changed settings take effect. */
    private fun restartCamera() {
        releaseCamera()
        startCamera()
    }

    private val stateCallback = object : ICameraHelper.StateCallback {
        override fun onAttach(device: UsbDevice) {
            Log.i(TAG, "attach ${device.productName} ${Prefs.deviceId(device)}")
            showStatus("Camera found. Waiting for USB permission…")
            cameraHelper?.selectDevice(device) // asks for USB permission if needed
        }

        override fun onDeviceOpen(device: UsbDevice, isFirstOpen: Boolean) {
            currentDevice = device
            prefs.activeCamera = Prefs.deviceId(device)
            // A camera's modes can only be read once it's open. If this camera has been seen before we
            // use the saved list; otherwise we open at its default and switch once we know (onCameraOpen).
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

            // Bring back this camera's adjustments and the last zoom/pan
            controls = CameraControls(helper.uvcControl, prefs.sp, Prefs.deviceId(device)).also { c ->
                worker.execute { c.restoreSaved() }
            }
            zoom = prefs.zoom; panX = prefs.panX; panY = prefs.panY
            setZoom(zoom)
            updatePreviewTransform()
            // The renderer resets its matrix as it finishes starting, so apply ours again shortly after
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
                // The chosen mode didn't work with this phone and camera: try the camera's default
                triedFallback = true
                toast("That resolution didn't work with this phone, so the camera's default is being used.", long = true)
                cameraHelper?.openCamera()
            } else {
                val why = if (e.code == CameraException.CAMERA_OPEN_ERROR_BUSY) "it's busy or another app is using it" else "error ${e.code}"
                showStatus("Couldn't open the camera ($why).\n\nUnplug it, plug it back in, and try again.")
            }
        }
    }

    /** The saved resolution for this camera, or its largest; then the saved frame rate, or its highest. */
    private fun chooseSize(sizes: List<Size>): Size? {
        val base = sizes.firstOrNull { Prefs.sizeKey(it) == prefs.resolution }
            ?: sizes.minWithOrNull(Prefs.LARGEST_FIRST) ?: return null
        return base.clone().apply {
            val rates = Prefs.fpsOf(this)
            val want = prefs.fps
            fps = if (want == null) rates.max() else rates.filter { it <= want }.maxOrNull() ?: rates.min()
        }
    }

    // ================================================================ photos

    /** Takes a burst (if anti-blur is on), keeps the sharpest frame, optionally sharpens it, then saves it. */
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

        fun save() = worker.execute {
            try {
                val best = if (frames.size == 1) frames[0] else frames.maxBy(PhotoProcessor::sharpnessScore)
                val jpeg = if (sharpen > 0f) PhotoProcessor.sharpen(best, sharpen, quality) else best
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, MediaFiles.photoValues())
                    ?: error("the gallery refused to create a new file")
                try {
                    contentResolver.openOutputStream(uri)!!.use { it.write(jpeg) }
                } catch (t: Throwable) {
                    contentResolver.delete(uri, null, null) // don't leave an empty file behind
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

    private fun flash() {
        binding.preview.animate().alpha(0.3f).setDuration(60).withEndAction {
            binding.preview.animate().alpha(1f).setDuration(120).start()
        }.start()
    }

    // ================================================================ video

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

    /** The camera's current mode is too big for the phone's encoder: offer the largest one that works. */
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

    @SuppressLint("MissingPermission") // audio is only enabled when the permission is held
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

        // A rotated video is recorded under a temporary name, then copied with a rotation flag
        val rotation = prefs.rotation
        val finalValues = MediaFiles.videoValues()
        val recordValues = if (rotation == 0) finalValues else ContentValues(finalValues).apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, finalValues.getAsString(MediaStore.MediaColumns.DISPLAY_NAME).replace(".mp4", "_unrotated.mp4"))
        }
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
                worker.execute {
                    val ok = Rotation.tagVideo(contentResolver, saved, rotation, finalValues)
                    runOnUiThread {
                        setBusy(false)
                        onVideoFinished(if (ok) null else "Video saved, but without the rotation (it will play unrotated).")
                    }
                }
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
        binding.record.isEnabled = false // re-enabled once the file is saved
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

    // ================================================================ camera adjustments

    private var activeControl: SliderControl? = null

    private fun openAdjustments() {
        val c = controls ?: run { toast("Camera not ready yet"); return }
        CameraControlsSheet(this, c, onPickSlider = ::enterAdjustMode, onPickMode = ::pickVideoMode).show()
    }

    /** Hides everything except one slider at the bottom; a left/right drag anywhere changes it. */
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
                    // One full screen-width drag covers the whole range
                    val range = slider.valueTo - slider.valueFrom
                    val v = (startValue + (e.x - startX) / binding.adjustMode.width * range).coerceIn(slider.valueFrom, slider.valueTo)
                    slider.value = Math.round(v).toFloat()
                    setActiveValue(slider.value)
                }
            }
            true // lifting the finger leaves the value where it is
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

    /** Resolution then frame rate, saved for this camera. */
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

    // ================================================================ preview: zoom, pan, rotate, fit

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

    /** Zoom or pan changed: update the picture, the position square, and remember it. */
    private fun onViewChanged() {
        if (currentSize == null) return
        prefs.saveView(zoom, panX, panY)
        applyRendererTransform()
        updateMiniMap()
    }

    /** Zoom, pan and mirror happen in the renderer, so photos and videos match the preview. */
    private fun applyRendererTransform() {
        if (currentSize == null) return
        val ok = ViewTransform.apply(cameraHelper, zoom, panX, panY, prefs.mirror)
        if (!ok && !transformWarned && (zoom > 1f || prefs.mirror)) {
            transformWarned = true
            toast("Zoom and mirror aren't available with this camera setup.", long = true)
        }
    }

    /** Rotation and fit/fill only change the on-screen preview (files get a rotation tag instead). */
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

    // ================================================================ buttons, gallery, status

    private fun setUpButtons() {
        binding.shutter.setOnClickListener { takePhoto() }
        binding.record.setOnClickListener { toggleRecording() }
        binding.gallery.setOnClickListener { startActivity(Intent(this, GalleryActivity::class.java)) }
        binding.adjust.setOnClickListener { openAdjustments() }
        binding.settings.setOnClickListener { startActivity(Intent(this, SettingsActivity::class.java)) }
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

    private fun refreshGalleryThumb() = worker.execute {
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
        zoom = 1f; panX = 0f; panY = 0f // the saved values are restored when the camera reopens
        binding.zoom.value = 1f
        binding.zoomLabel.text = "1.0×"
        binding.minimap.visibility = View.GONE
        binding.info.visibility = View.GONE
        setControlsEnabled(false)
        setBusy(false)
        onRecordingEnded()
        showStatus(getString(R.string.no_camera))
    }

    /** Message in the middle of the screen; [onTap] makes it a button. */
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
