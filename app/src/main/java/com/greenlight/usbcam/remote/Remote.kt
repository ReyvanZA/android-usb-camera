package com.greenlight.usbcam.remote

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import android.util.Log
import com.greenlight.usbcam.MediaFiles
import com.greenlight.usbcam.TAG
import com.greenlight.usbcam.safe
import com.greenlight.usbcam.ptp.CameraDriver
import com.greenlight.usbcam.ptp.Choice
import com.greenlight.usbcam.ptp.DeviceInfo
import com.greenlight.usbcam.ptp.Labels
import com.greenlight.usbcam.ptp.NewObject
import com.greenlight.usbcam.ptp.Ptp
import com.greenlight.usbcam.ptp.PtpConnection
import com.greenlight.usbcam.ptp.PtpException
import com.greenlight.usbcam.ptp.SettingKey
import java.io.File
import java.io.IOException
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import kotlin.math.pow

object Remote {

    interface Listener {
        fun onStateChanged()
        fun onFrame(frame: Bitmap) {}
        fun onMessage(text: String) {}
    }

    private val main = Handler(Looper.getMainLooper())
    private var cam: ScheduledExecutorService? = null
    private var appContext: Context? = null
    private val listeners = mutableSetOf<Listener>()

    @Volatile var driver: CameraDriver? = null; private set
    @Volatile var connecting = false; private set
    @Volatile var error: String? = null; private set
    val device get() = driver?.ptp?.device

    @Volatile var liveViewWanted = false; private set
    @Volatile var liveViewOn = false; private set
    @Volatile private var visible = false
    @Volatile var liveViewFps = 0f; private set

    @Volatile var lastThumb: Bitmap? = null; private set
    @Volatile var lastPreview: Bitmap? = null; private set
    @Volatile var lastName: String? = null; private set
    @Volatile var lastSavedUri: Uri? = null; private set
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

    val status: String? get() = progress ?: if (fetching) "Fetching photo…" else null

    fun addListener(l: Listener) { listeners += l }
    fun removeListener(l: Listener) { listeners -= l }
    private fun changed() = main.post { listeners.toList().forEach { it.onStateChanged() } }
    private fun message(text: String) = main.post { listeners.toList().forEach { it.onMessage(text) } }

    fun connect(context: Context, device: UsbDevice) {
        if (driver?.ptp?.device?.deviceName == device.deviceName || connecting) return
        disconnect()
        appContext = context.applicationContext
        connecting = true; error = null; changed()
        val exec = Executors.newSingleThreadScheduledExecutor { Thread(it, "ptp").apply { priority = Thread.MAX_PRIORITY - 1 } }
        cam = exec
        exec.execute {
            try {
                closing?.let { if (it.await(8, TimeUnit.SECONDS)) Thread.sleep(300) else Log.w(TAG, "previous session did not close in time") }
                val usb = context.getSystemService(Context.USB_SERVICE) as UsbManager
                link.ok()
                val ptp = openWithRetry(usb, device, exec) ?: return@execute
                try {
                    val info = DeviceInfo(ptp.transact(Ptp.OC_GetDeviceInfo).data)
                    Log.i(TAG, "PTP camera ${info.manufacturer} ${info.model} ${info.version} ext=${info.vendorExtensionId} " +
                        "ops=${info.operations.sorted().joinToString { "%04X".format(it) }}")
                    val d = CameraDriver.create(ptp, info)
                    d.start()
                    if (cam !== exec) {
                        safe("stop abandoned driver") { d.stop() }
                        safe("close abandoned session") { ptp.transact(Ptp.OC_CloseSession, check = false, timeoutMs = 2000) }
                        ptp.close()
                        return@execute
                    }
                    driver = d
                    Log.i(TAG, "driver ${d.family}: ${d.settings.values.joinToString { "${it.key}=${it.current?.label}(${it.choices.size})" }}")
                } catch (t: Throwable) { ptp.close(); throw t }
                connecting = false
                changed()
                exec.scheduleWithFixedDelay(::pollOnce, 700, 700, TimeUnit.MILLISECONDS)
                if (liveViewWanted) startLiveView()
            } catch (t: Throwable) {
                Log.e(TAG, "PTP connect failed", t)
                if (cam !== exec) return@execute
                cam = null
                exec.shutdown()
                connecting = false
                error = "Couldn't talk to the camera (${t.message}).\n\nSwitch the camera off, wait 5 seconds and switch it on again (cameras like the D70s sometimes need this after an interrupted connection), check its USB setting is PTP, then plug it in again."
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
        throw last ?: IOException("couldn't open a session")
    }

    fun disconnect() {
        stopProgram()
        handBulb = false; progress = null; connecting = false
        lastPreview = null
        val exec = cam ?: return
        cam = null
        val d = driver
        driver = null
        liveViewOn = false; movieOn = false; bulbOpenSince = 0
        val latch = java.util.concurrent.CountDownLatch(1)
        closing = latch
        exec.execute {
            try {
                if (d != null) {
                    try { d.stop() } catch (t: Throwable) { Log.w(TAG, "driver stop", t) }
                    try { d.ptp.transact(Ptp.OC_CloseSession, check = false, timeoutMs = 2000) } catch (_: Throwable) {}
                    d.ptp.close()
                }
            } finally {
                latch.countDown()
            }
        }
        exec.shutdown()
        changed()
    }

    fun clearError() { if (driver == null && !connecting) error = null }

    fun detached(device: UsbDevice) {
        val d = driver ?: return
        if (d.ptp.device.deviceName != device.deviceName) return
        stopRequested = true
        d.ptp.close()
        disconnect()
        error = null
    }

    fun setVisible(v: Boolean) { visible = v; if (v && liveViewWanted && !liveViewOn) startLiveView() }

    fun run(what: String, block: (CameraDriver) -> Unit) {
        val exec = cam ?: return
        exec.execute {
            val d = driver ?: return@execute
            try { block(d) } catch (t: Throwable) {
                Log.w(TAG, "$what failed", t)
                message("$what didn't work: ${reason(t)}")
            }
            changed()
        }
    }

    private fun <T> onCamera(timeoutMs: Long = 120_000, block: (CameraDriver) -> T): T {
        val exec = cam ?: throw IOException("camera disconnected")
        val f = exec.submit(Callable { block(driver ?: throw IOException("camera disconnected")) })
        return try {
            f.get(timeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS)
        } catch (e: java.util.concurrent.ExecutionException) {
            throw e.cause ?: e
        } catch (e: java.util.concurrent.TimeoutException) {
            f.cancel(true)
            throw IOException("the camera stopped answering")
        }
    }

    private fun reason(t: Throwable): String = when {
        t is PtpException && t.code == Ptp.RC_DeviceBusy -> "the camera is busy"
        t is PtpException && t.code == Ptp.RC_OperationNotSupported -> "this camera doesn't support it"
        t is PtpException && t.code == Ptp.RC_InvalidDevicePropValue -> "the camera refused that value"
        t is PtpException && t.code == Ptp.RC_AccessDenied -> "the camera won't allow it in this mode"
        t is PtpException && t.code == Ptp.RC_StoreNotAvailable -> "the camera's card wasn't ready (it may still be saving the picture)"
        t is PtpException && t.code == Ptp.RC_NikonOutOfFocus -> "the camera couldn't focus on the subject"
        t is PtpException && t.code == Ptp.RC_NikonWrongCameraMode -> "the camera is in the wrong mode for this (check its mode dial)"
        t is PtpException && (t.code == Ptp.RC_NikonWrongCameraState || t.code == Ptp.RC_NikonInvalidStatus) -> "the camera isn't ready (finish what it's doing, or wake it)"
        t is UnsupportedOperationException -> "this camera doesn't support it"
        else -> t.message ?: t.javaClass.simpleName
    }

    private val link = LinkHealth()

    private fun linkLost() {
        Log.e(TAG, "camera link lost, giving up")
        disconnect()
        error = "The connection to the camera was lost.\n\nSwitch the camera off, wait 5 seconds, switch it on, then plug it in again."
        message("Camera link lost")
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
            if (name == null || jpeg == null) {
                val oi = d.objectInfo(f.handle)
                if (oi == null) Log.w(TAG, "no object info for ${"%X".format(f.handle)}; ${d.describeStorage()}")
                oi?.let { name = name ?: it.filename; jpeg = jpeg ?: it.isJpeg }
            }
            lastName = name
            var thumb: Bitmap? = d.thumbnail(f.handle)?.let { decode(it, 1) }
            val isJpeg = jpeg == true
            val wantPreview = !d.canLiveView && isJpeg
            val transfer = d.mustDownload || Transfer.wants(transferMode, isJpeg)
            if (transfer || wantPreview) {
                try {
                    val bytes = d.download(f.handle)
                    if (transfer) {
                        lastSavedUri = save(name ?: "remote_${System.currentTimeMillis()}.${if (isJpeg) "jpg" else "raw"}", bytes, isJpeg)
                    }
                    if (isJpeg) {
                        val full = decodeFit(bytes, 2048)
                        if (wantPreview && full != null) lastPreview = full
                        if (thumb == null) thumb = full
                    }
                } catch (t: Throwable) {
                    Log.w(TAG, "download failed", t)
                    message("Couldn't copy $name to the phone: ${reason(t)}")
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

    private fun save(name: String, bytes: ByteArray, jpeg: Boolean): Uri? {
        val ctx = appContext ?: return null
        val cr = ctx.contentResolver
        if (!jpeg && Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "USB Cam").apply { mkdirs() }
            val file = File(dir, name)
            file.writeBytes(bytes)
            return Uri.fromFile(file)
        }
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, if (jpeg) "image/jpeg" else "application/octet-stream")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
                put(MediaStore.MediaColumns.RELATIVE_PATH, if (jpeg) MediaFiles.PHOTO_DIR else "Download/USB Cam")
        }
        val collection = if (jpeg) MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            else MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val uri = cr.insert(collection, values) ?: throw IOException("the phone refused to create the file")
        try { cr.openOutputStream(uri)!!.use { it.write(bytes) } } catch (t: Throwable) { cr.delete(uri, null, null); throw t }
        return uri
    }

    fun setLiveView(on: Boolean) {
        liveViewWanted = on
        if (on) startLiveView() else run("Live view") { if (liveViewOn) { liveViewOn = false; it.liveViewStop() } }
        changed()
    }

    private fun startLiveView() {
        val exec = cam ?: return
        exec.execute {
            val d = driver ?: return@execute
            if (liveViewOn || !d.canLiveView) return@execute
            try {
                d.liveViewStart()
                liveViewOn = true
                changed()
                exec.execute { frameLoop(exec) }
            } catch (t: Throwable) {
                Log.w(TAG, "live view start", t)
                liveViewWanted = false
                message("Live view didn't start: ${reason(t)}")
                changed()
            }
        }
    }

    private var frameTimes = ArrayDeque<Long>()
    private var misses = 0

    private fun frameLoop(exec: ScheduledExecutorService) {
        if (exec !== cam || !liveViewOn) return
        val d = driver ?: return
        if (!visible) { exec.schedule({ frameLoop(exec) }, 300, TimeUnit.MILLISECONDS); return }
        var delay = 15L
        try {
            val jpeg = d.liveViewFrame()
            val bmp = jpeg?.let { decode(it, 1) }
            if (bmp != null) {
                misses = 0
                val now = SystemClock.elapsedRealtime()
                frameTimes.addLast(now)
                while (frameTimes.size > 1 && now - frameTimes.first() > 2000) frameTimes.removeFirst()
                liveViewFps = if (frameTimes.size > 1) (frameTimes.size - 1) * 1000f / (now - frameTimes.first()) else 0f
                main.post { listeners.toList().forEach { it.onFrame(bmp) } }
            } else {
                delay = 100
                if (++misses > 100) { misses = 0; Log.w(TAG, "no live view frames") }
            }
        } catch (t: Throwable) {
            Log.w(TAG, "live view frame", t)
            if (d.ptp.closed) return
            delay = 500
        }
        exec.schedule({ frameLoop(exec) }, delay, TimeUnit.MILLISECONDS)
    }

    fun set(key: SettingKey, choice: Choice) = run(key.title) { it.set(key, choice) }
    fun autofocus() = run("Autofocus") { it.autofocus() }
    fun focus(steps: Int) = run("Focus") { it.focusDrive(steps) }
    fun toggleMovie() = run("Movie recording") {
        if (movieOn) { it.movieStop(); movieOn = false } else {
            if (!liveViewOn && it.canLiveView) { it.liveViewStart(); liveViewOn = true; liveViewWanted = true; cam?.let { e -> e.execute { frameLoop(e) } } }
            it.movieStart(); movieOn = true
        }
    }

    fun shutter(context: Context, program: Program) {
        if (running) { stopProgram(); return }
        val d = driver ?: return
        val bulbSet = d.settings[SettingKey.SHUTTER]?.current?.isBulb == true
        if (program.isSingle && bulbSet && d.canBulb) { toggleHandBulb(); return }
        startProgram(context, program)
    }

    @Volatile private var handBulb = false

    val busy get() = running || handBulb || movieOn

    private fun toggleHandBulb() {
        if (!handBulb) {
            handBulb = true
            run("Bulb") {
                try {
                    it.bulbStart()
                    bulbOpenSince = SystemClock.elapsedRealtime()
                } catch (t: Throwable) {
                    handBulb = false
                    progress = null
                    throw t
                }
            }
            main.removeCallbacks(tickHandBulbRunnable)
            tickHandBulb()
        } else {
            handBulb = false
            run("Bulb") { bulbOpenSince = 0; it.bulbEnd(); progress = "Saving…"; changed(); handleNewFiles(it, it.waitCaptureDone(15_000)); progress = null }
        }
    }

    private val tickHandBulbRunnable = Runnable { tickHandBulb() }

    private fun tickHandBulb() {
        if (!handBulb) return
        val since = bulbOpenSince
        progress = if (since > 0) "Bulb open ${Labels.seconds(((SystemClock.elapsedRealtime() - since) / 1000).toDouble())} · tap to close"
                   else "Opening shutter…"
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
        appContext?.let { RemoteService.stop(it) }
        changed()
    }

    private fun fetchAsync(files: List<NewObject>) {
        if (files.isEmpty()) return
        cam?.execute {
            val d = driver ?: return@execute
            fetching = true; changed()
            try {
                val t0 = SystemClock.elapsedRealtime()
                handleNewFiles(d, files)
                Log.i(TAG, "fetched ${files.size} file(s) in ${SystemClock.elapsedRealtime() - t0} ms")
            } catch (t: Throwable) {
                Log.w(TAG, "fetch failed", t)
                message("Couldn't fetch the photo: ${reason(t)}")
            } finally {
                fetching = false; changed()
            }
        }
    }

    private fun startProgram(context: Context, p: Program) {
        val d = driver ?: return
        running = true; stopRequested = false
        val id = ++programId
        progress = "Starting…"; changed()
        if (p.isLong) RemoteService.start(context.applicationContext)
        programThread = Thread({
            try {
                runProgram(d, p)
                if (!stopRequested && !p.isSingle) message("Finished: ${p.summary()}")
            } catch (t: InterruptedException) {
                Log.i(TAG, "program interrupted")
            } catch (t: Throwable) {
                Log.w(TAG, "program failed", t)
                message("Stopped: ${reason(t)}")
            } finally {
                if (programId == id) {
                    running = false; progress = null; stopRequested = false
                    RemoteService.stop(context.applicationContext)
                    changed()
                }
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
            if (!waitUntil(until) { "Starting in ${(it + 999) / 1000} s" }) return
        }
        val bulb = p.bulbS > 0
        if (bulb) {
            if (!d.canBulb) throw UnsupportedOperationException("bulb")
            val bulbChoice = d.bulbChoice() ?: throw IOException("set the camera to M or B so bulb can be used")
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
                    val br = if (offsets.size > 1) " · bracket ${i + 1}/${offsets.size}" else ""
                    if (bulb) {
                        shootBulb(p.bulbS * 2.0.pow(ev), "Frame $of$br")
                    } else {
                        if (offsets.size > 1) base.apply(ev)
                        status("Frame $of$br")
                        val wait = Bracket.captureTimeoutMs(base.seconds, ev)
                        val t0 = SystemClock.elapsedRealtime()
                        val files = onCamera(wait + 30_000) { captureFrame(it, wait) }
                        Log.i(TAG, "capture finished in ${SystemClock.elapsedRealtime() - t0} ms, ${files.size} new file(s)")
                        fetchAsync(files)
                    }
                }
                if (offsets.size > 1 && !bulb) base.restore()
                frame++
                if (p.frames != 0 && frame >= p.frames) break
                if (p.focusSteps > 0) {
                    status("Moving focus")
                    repeat(p.focusSteps) { onCamera { it.focusDrive(p.focusSize) } ; Thread.sleep(150) }
                }
                if (p.intervalS > 0) {
                    val next = start + (p.intervalS * 1000).toLong()
                    if (!waitUntil(next) { "Frame $frame done · next in ${Labels.seconds(((it + 999) / 1000).toDouble())}" }) return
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
                message("Frame skipped: the camera couldn't focus")
                return emptyList()
            }
        }
        val before = try { d.switchToManualFocus() } catch (e: UnsupportedOperationException) {
            throw IOException("the camera couldn't focus, and it won't let the phone switch to manual focus. Set the lens or camera to M, or aim at something with more contrast")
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
        onCamera { it.bulbStart() }
        val opened = SystemClock.elapsedRealtime()
        bulbOpenSince = opened
        try {
            waitUntil(opened + (seconds * 1000).toLong()) {
                "$label · exposing ${Labels.seconds(((SystemClock.elapsedRealtime() - opened) / 1000).toDouble())} of ${Labels.seconds(seconds)}"
            }
        } finally {
            bulbOpenSince = 0
            onCamera { it.bulbEnd() }
        }
        status("$label · saving")
        val files = onCamera { it.waitCaptureDone(15_000 + (seconds * 1000).toLong().coerceAtMost(60_000)) }
        fetchAsync(files)
    }

    private class Base(val d: CameraDriver) {
        private val shutter = d.settings[SettingKey.SHUTTER]
        private val ev = d.settings[SettingKey.EV]
        private val useShutter = shutter?.canChange == true && shutter.current?.number != null
        val seconds: Double? = shutter?.current?.number

        fun apply(stops: Double) {
            val shutterNow = shutter?.current?.number
            val evNow = ev?.current?.number
            when {
                useShutter && shutterNow != null -> Bracket.nearestShutter(shutter.choices, shutterNow * 2.0.pow(stops))
                    ?.let { c -> onCamera { it.set(SettingKey.SHUTTER, c) } }
                ev?.canChange == true && evNow != null -> Bracket.nearestEv(ev.choices, evNow + stops)
                    ?.let { c -> onCamera { it.set(SettingKey.EV, c) } }
                else -> throw IOException("bracketing needs a shutter speed or exposure compensation the camera lets the phone change")
            }
        }

        fun restore() {
            if (useShutter) shutter!!.current?.let { c -> onCamera { it.set(SettingKey.SHUTTER, c) } }
            else ev?.current?.let { c -> if (ev.canChange) onCamera { it.set(SettingKey.EV, c) } }
        }
    }
}
