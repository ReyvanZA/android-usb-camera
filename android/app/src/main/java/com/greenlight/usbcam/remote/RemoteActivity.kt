package com.greenlight.usbcam.remote

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Spinner
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updateLayoutParams
import androidx.preference.PreferenceManager
import com.google.android.material.chip.ChipGroup
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.greenlight.usbcam.GalleryActivity
import com.greenlight.usbcam.LocationTagger
import com.greenlight.usbcam.LogActivity
import com.greenlight.usbcam.OptionsSheet
import com.greenlight.usbcam.Prefs
import com.greenlight.usbcam.R
import com.greenlight.usbcam.SettingsActivity
import com.greenlight.usbcam.ShutterKeys
import com.greenlight.usbcam.databinding.ActivityRemoteBinding
import com.greenlight.usbcam.addPreset
import com.greenlight.usbcam.arrangeWhenSizeChanges
import com.greenlight.usbcam.dp
import com.greenlight.usbcam.notice
import com.greenlight.usbcam.padForSystemBars
import com.greenlight.usbcam.placeCaptureBar
import com.greenlight.usbcam.texts
import com.greenlight.usbcam.ptp.Ptp
import com.greenlight.usbcam.ptp.CameraTexts
import com.greenlight.usbcam.ptp.PtpConnection
import com.greenlight.usbcam.ptp.Setting
import com.greenlight.usbcam.ptp.SettingKey
import java.util.Locale

class RemoteActivity : AppCompatActivity(), Remote.Listener {
    private lateinit var binding: ActivityRemoteBinding
    private lateinit var prefs: Prefs
    private val usb by lazy { getSystemService(Context.USB_SERVICE) as UsbManager }
    private val location by lazy { LocationTagger(this, prefs) }
    private var program = Program()
    private var shownSettings = ""
    private var askedFor: String? = null
    private var started = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        binding = ActivityRemoteBinding.inflate(layoutInflater)
        setContentView(binding.root)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        padForSystemBars(binding.overlay)
        arrangeWhenSizeChanges(binding.overlay, binding.captureBar, ::arrangeControls)

        program = Program.load(prefs.sp)
        histMode = prefs.sp.getInt("remote_histogram", 1)
        Remote.focusFailMode = prefs.sp.getInt("remote_focus_fail", 2)
        loadTransferMode()
        setUpButtons()

        ContextCompat.registerReceiver(this, usbReceiver, IntentFilter(ACTION_USB_PERMISSION), ContextCompat.RECEIVER_NOT_EXPORTED)
        ContextCompat.registerReceiver(this, usbReceiver, IntentFilter(UsbManager.ACTION_USB_DEVICE_DETACHED), ContextCompat.RECEIVER_EXPORTED)
        ContextCompat.registerReceiver(this, usbReceiver, IntentFilter(UsbManager.ACTION_USB_DEVICE_ATTACHED), ContextCompat.RECEIVER_EXPORTED)
    }

    private val rescan = object : Runnable {
        override fun run() {
            Remote.targetName?.let { name -> if (usb.deviceList.values.none { it.deviceName == name }) Remote.detached(name) }
            if (Remote.driver == null && !Remote.connecting && Remote.error == null) findCamera()
            binding.root.postDelayed(this, 2000)
        }
    }

    override fun onStart() {
        super.onStart()
        started = true
        hideSystemBars()
        if (prefs.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        loadTransferMode()
        location.start()
        Remote.addListener(this)
        Remote.setVisible(true)
        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        findCamera()
        render()
        binding.root.removeCallbacks(rescan)
        binding.root.postDelayed(rescan, 2000)
    }

    override fun onStop() {
        super.onStop()
        started = false
        location.stop()
        binding.root.removeCallbacks(rescan)
        Remote.setVisible(false)
        Remote.removeListener(this)

        if (!Remote.busy && !isChangingConfigurations) Remote.disconnect()
    }

    override fun onDestroy() {
        super.onDestroy()
        try { unregisterReceiver(usbReceiver) } catch (_: Throwable) {}
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        findCamera()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun hideSystemBars() = WindowInsetsControllerCompat(window, binding.root).run {
        hide(WindowInsetsCompat.Type.systemBars())
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    private val storagePermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    private fun findCamera() {
        if (Remote.driver != null || Remote.connecting) return
        val devices = usb.deviceList.values
        val cam = devices.firstOrNull { PtpConnection.isPtpCamera(it) }
        if (cam == null) {
            val other = devices.firstOrNull { it.vendorId in PtpConnection.KNOWN_VENDORS }
            val seen = if (devices.isEmpty()) getString(R.string.no_usb_seen)
                else getString(R.string.usb_seen) + "\n" + devices.joinToString("\n") { PtpConnection.describe(it, getString(R.string.usb_device_line)) }
            showStatus(if (other != null)
                getString(R.string.not_ptp_mode, other.productName ?: getString(R.string.the_camera)) + "\n\n" + seen
                else getString(R.string.no_ptp_title) + "\n\n" + getString(R.string.no_ptp_camera) + "\n\n" + seen)
            return
        }
        if (usb.hasPermission(cam)) {
            showStatus(cam.productName?.let { getString(R.string.connecting_to, it) } ?: getString(R.string.connecting))
            Remote.connect(this, cam)
        } else if (askedFor != cam.deviceName) {
            askedFor = cam.deviceName
            showStatus(getString(R.string.waiting_permission))
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
            val pi = PendingIntent.getBroadcast(this, 0, Intent(ACTION_USB_PERMISSION).setPackage(packageName), flags)
            usb.requestPermission(cam, pi)
        }
    }

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val device = IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            when (intent.action) {
                ACTION_USB_PERMISSION ->
                    if (intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) && device != null) {
                        if (started) Remote.connect(this@RemoteActivity, device)
                    } else {
                        showStatus(getString(R.string.usb_declined))
                    }
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
                    askedFor = null
                    if (started && Remote.driver == null && !Remote.connecting) { Remote.clearError(); findCamera(); render() }
                }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> if (device != null) {
                    val wasOurs = Remote.device?.deviceName == device.deviceName
                    Remote.detached(device.deviceName)
                    Remote.clearError()
                    askedFor = null
                    if (started) {
                        if (wasOurs) toast(getString(R.string.disconnected))
                        findCamera()
                        render()
                    }
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val camera = Remote.driver
        val handled = camera != null && ShutterKeys.handle(event, prefs.volumeKeys, currentFocus == null,
            photo = { binding.shutter.performClick() },
            video = { if (camera.canMovie) Remote.toggleMovie() else binding.shutter.performClick() })
        return handled || super.dispatchKeyEvent(event)
    }

    override fun onStateChanged() = render()

    private var frameCount = 0

    override fun onFrame(frame: Bitmap) {
        if (!Remote.liveViewOn) return
        binding.liveView.setImageBitmap(frame)
        if (histMode != 0 && frameCount++ % 3 == 0) showHistogram(frame)
    }

    private var histMode = 1

    private fun showHistogram(bmp: Bitmap?) {
        val view = binding.histogram
        if (histMode == 0 || bmp == null) { view.visibility = View.GONE; return }
        view.mode = if (histMode == 2) HistogramView.Mode.RGB else HistogramView.Mode.LUMA
        view.histogram = Histogram.fromBitmap(bmp)
        view.visibility = View.VISIBLE
    }

    override fun onMessage(text: String) = toast(text, long = true)

    private fun render() {
        val d = Remote.driver
        val connected = d != null
        when {
            Remote.connecting -> showStatus(getString(R.string.connecting))
            Remote.error != null -> showStatus(Remote.error!!)
            connected && !d!!.canLiveView ->
                if (Remote.lastPreview == null) showStatus(getString(R.string.ready_no_live_view))
                else binding.status.visibility = View.GONE
            connected && !Remote.liveViewOn -> showStatus(getString(R.string.live_view_is_off))
            connected -> binding.status.visibility = View.GONE
            else -> findCamera()
        }
        if (d != null && !d.canLiveView) {
            val preview = Remote.lastPreview
            if (binding.liveView.tag !== preview) {
                binding.liveView.setImageBitmap(preview); binding.liveView.tag = preview
                showHistogram(preview)
            }
        } else if (!Remote.liveViewOn) {
            binding.liveView.setImageDrawable(null); binding.liveView.tag = null
            binding.histogram.visibility = View.GONE
        }
        if (!connected) binding.histogram.visibility = View.GONE

        binding.info.visibility = if (connected) View.VISIBLE else View.GONE
        if (d != null) {
            val bits = mutableListOf(d.model)
            d.battery?.let { bits += getString(R.string.battery, it) }
            d.shotsLeft?.let { if (it > 0) bits += texts.count(R.plurals.shots_left, it) }
            if (Remote.liveViewOn && Remote.liveViewFps > 0) bits += getString(R.string.live_fps, String.format(Locale.US, "%.0f", Remote.liveViewFps))
            binding.info.text = bits.joinToString("  ·  ")
        }

        binding.progress.text = Remote.status
        binding.progress.visibility = if (Remote.status != null) View.VISIBLE else View.GONE

        binding.captureBar.visibility = if (connected || Remote.lastThumb != null) View.VISIBLE else View.INVISIBLE
        binding.shutter.isEnabled = connected
        binding.shutterLabel.text = when {
            Remote.running -> getString(R.string.stop_label)
            Remote.bulbOpenSince > 0 -> getString(R.string.bulb_close)
            d?.settings?.get(SettingKey.SHUTTER)?.current?.isBulb == true && program.isSingle -> getString(R.string.bulb_short)
            else -> ""
        }
        binding.program.text = program.summary(texts)
        binding.program.visibility = if (connected) View.VISIBLE else View.INVISIBLE

        binding.liveToggle.visibility = if (d?.canLiveView == true) View.VISIBLE else View.GONE
        binding.liveToggle.setImageResource(if (Remote.liveViewWanted) R.drawable.ic_visibility else R.drawable.ic_visibility_off)
        binding.liveToggle.contentDescription = getString(if (Remote.liveViewWanted) R.string.live_view_off else R.string.live_view_on)
        binding.liveToggle.tooltipText = binding.liveToggle.contentDescription
        val focus = d?.canFocus == true
        listOf(binding.focusFar1, binding.focusFar3, binding.focusNear1, binding.focusNear3)
            .forEach { it.visibility = if (focus) View.VISIBLE else View.GONE }
        binding.af.visibility = if (d?.canAutofocus == true) View.VISIBLE else View.GONE
        if (d != null && Remote.liveViewOn && !d.liveViewTested) noteUntestedLiveView(d.model)
        binding.movie.visibility = if (d?.canMovie == true) View.VISIBLE else View.GONE
        binding.focusRow.visibility = if (focus || d?.canAutofocus == true || d?.canMovie == true) View.VISIBLE else View.GONE
        binding.movie.text = if (Remote.movieOn) getString(R.string.rec_stop) else getString(R.string.rec)

        Remote.lastThumb?.let { if (binding.thumb.tag !== it) { binding.thumb.setImageBitmap(it); binding.thumb.tag = it } }
        binding.thumb.visibility = if (connected || Remote.lastThumb != null) View.VISIBLE else View.INVISIBLE

        val flash = d?.settings?.get(SettingKey.FLASH)
        binding.flash.visibility = if (flash != null) View.VISIBLE else View.GONE
        if (flash != null) {
            binding.flash.setImageResource(if (flash.current?.label == "Off") R.drawable.ic_flash_off else R.drawable.ic_flash)
            binding.flash.alpha = if (flash.canChange) 1f else 0.5f
        }

        renderSettings(d?.settings?.values?.toList().orEmpty(), d?.isoAuto == true)
    }

    private var noticesAbove: View? = null

    private fun arrangeControls(width: Int, height: Int) {
        val wide = placeCaptureBar(binding.overlay, binding.captureBar, width, height)
        noticesAbove = if (wide) null else binding.controls
        val bar = resources.getDimensionPixelSize(R.dimen.capture_bar)
        val edge = if (wide) bar else 0
        val roomBesideBack = width >= dp(600)
        binding.status.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginEnd = edge / 2 }
        binding.topBar.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginEnd = maxOf(edge, dp(4)) }
        binding.controls.updateLayoutParams<ViewGroup.MarginLayoutParams> { marginEnd = edge; bottomMargin = if (wide) dp(12) else bar }
        binding.focusRow.updateLayoutParams { this.width = minOf(width - edge, dp(520)) }
        binding.infoColumn.updateLayoutParams<ViewGroup.MarginLayoutParams> {
            topMargin = dp(if (roomBesideBack) 16 else 56)
            marginStart = dp(if (roomBesideBack) 56 else 12)
        }
        binding.info.maxWidth = if (roomBesideBack) width - edge - dp(56 + 3 * 48 + 16) else width - dp(24)
    }

    private fun noteUntestedLiveView(model: String) {
        val key = "live_view_note_$model"
        if (prefs.sp.getBoolean(key, false)) return
        prefs.sp.edit { putBoolean(key, true) }
        toast(getString(R.string.live_view_untested), long = true)
    }

    private fun renderSettings(list: List<Setting>, isoAuto: Boolean) {
        val key = list.joinToString("|") { "${it.key}=${it.current?.label}/${it.canChange}" } + "|$isoAuto"
        if (key == shownSettings) return
        shownSettings = key
        val row = binding.settingsRow
        row.removeAllViews()
        for (s in list.filter { it.key != SettingKey.FLASH }) {
            val chip = TextView(this).apply {
                val value = s.current?.let { CameraTexts.label(texts, it.label) } ?: "–"
                val auto = s.key == SettingKey.ISO && isoAuto && s.current?.number != null
                text = chipText(getString(s.key.text), if (auto) getString(R.string.auto_suffix, value) else value)
                gravity = Gravity.CENTER
                setTextColor(if (s.canChange) 0xFFFFFFFF.toInt() else 0x99FFFFFF.toInt())
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
                setBackgroundResource(R.drawable.chip_bg)
                setPadding(dp(12), dp(6), dp(12), dp(6))
                minWidth = dp(72)
                layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                    .apply { marginStart = dp(3); marginEnd = dp(3) }
                setOnClickListener {
                    if (s.canChange) pickSetting(s)
                    else toast(getString(R.string.set_on_camera, getString(s.key.text)))
                }
            }
            row.addView(chip)
        }
    }

    private fun chipText(name: String, value: String) = SpannableStringBuilder(name).apply {
        setSpan(RelativeSizeSpan(0.75f), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(ForegroundColorSpan(ContextCompat.getColor(this@RemoteActivity, R.color.on_surface_dim)), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        append("\n").append(value)
    }

    private fun pickSetting(s: Setting) {
        val labels = s.choices.map { CameraTexts.label(texts, it.label) }.toTypedArray()
        val current = s.choices.indexOfFirst { it.raw == s.current?.raw }
        MaterialAlertDialogBuilder(this)
            .setTitle(s.key.text)
            .setSingleChoiceItems(labels, current) { dlg, which ->
                Remote.set(s.key, s.choices[which])
                dlg.dismiss()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun showStatus(text: String) {
        binding.status.show(R.drawable.ic_remote, text)
    }

    private fun toast(text: String, long: Boolean = false) = notice(binding.overlay, noticesAbove, text, long)

    @SuppressLint("ClickableViewAccessibility")
    private fun setUpButtons() {
        binding.shutter.setOnClickListener {
            it.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
            if (program.isLong && Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
                !prefs.sp.getBoolean("asked_notifications", false)) {
                prefs.sp.edit { putBoolean("asked_notifications", true) }
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            Remote.shutter(program)
        }
        binding.program.setOnClickListener { editProgram() }
        binding.liveToggle.setOnClickListener { Remote.setLiveView(!Remote.liveViewWanted) }
        binding.af.setOnClickListener { Remote.autofocus() }
        binding.focusFar1.setOnClickListener { Remote.focus(1) }
        binding.focusFar3.setOnClickListener { Remote.focus(3) }
        binding.focusNear1.setOnClickListener { Remote.focus(-1) }
        binding.focusNear3.setOnClickListener { Remote.focus(-3) }

        binding.focusFar1.setOnLongClickListener { Remote.focus(2); true }
        binding.focusNear1.setOnLongClickListener { Remote.focus(-2); true }
        binding.movie.setOnClickListener { Remote.toggleMovie() }
        binding.thumb.setOnClickListener {
            val uri = Remote.lastSavedUri
            if (uri != null) {
                try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                catch (t: Throwable) { startActivity(Intent(this, GalleryActivity::class.java)) }
            } else Remote.lastThumb?.let { showPicture(it) }
        }
        binding.menu.setOnClickListener { showOptions() }
        binding.back.setOnClickListener { goBack() }
        binding.flash.setOnClickListener {
            val s = Remote.driver?.settings?.get(SettingKey.FLASH) ?: return@setOnClickListener
            if (s.canChange) pickSetting(s)
            else toast(getString(R.string.flash_on_camera))
        }
        binding.histogram.setOnClickListener { setHistogramMode((histMode + 1) % 3) }
    }

    private fun setHistogramMode(mode: Int) {
        histMode = mode
        prefs.sp.edit { putInt("remote_histogram", mode) }
        val d = Remote.driver
        showHistogram(if (d != null && !d.canLiveView) Remote.lastPreview else (binding.liveView.drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap)
    }

    private fun goBack() {
        if (isTaskRoot) startActivity(Intent(this, com.greenlight.usbcam.MainActivity::class.java))
        finish()
    }

    private fun showPicture(bmp: Bitmap) {
        val iv = ImageView(this).apply { setImageBitmap(bmp); adjustViewBounds = true }
        MaterialAlertDialogBuilder(this).setTitle(Remote.lastName ?: getString(R.string.last_shot)).setView(iv)
            .setPositiveButton(android.R.string.ok, null).show()
    }

    private fun loadTransferMode() {
        Remote.transferMode = Transfer.parse(prefs.sp.getString("remote_transfer", null), prefs.sp.getBoolean("remote_copy_jpegs", false))
    }

    private fun shown(@StringRes text: Int) = getString(text).replaceFirstChar { it.titlecase(Locale.getDefault()) }

    private fun showOptions() = OptionsSheet(this, getString(R.string.remote_options)).apply {
        row(R.drawable.ic_transfer, getString(R.string.transfer), shown(Transfer.label(Remote.transferMode))) {
            choose(R.string.transfer, TRANSFERS.map(Transfer::label), TRANSFERS.indexOf(Remote.transferMode)) {
                Remote.transferMode = TRANSFERS[it]
                prefs.sp.edit { putString("remote_transfer", Transfer.key(Remote.transferMode)) }
            }
        }
        row(R.drawable.ic_focus, getString(R.string.focus_fail_title), shown(FOCUS_FAILS[Remote.focusFailMode] ?: R.string.focus_fail_stop)) {
            choose(R.string.focus_fail_title, FOCUS_FAILS.values.toList(), FOCUS_FAILS.keys.indexOf(Remote.focusFailMode)) {
                Remote.focusFailMode = FOCUS_FAILS.keys.elementAt(it)
                prefs.sp.edit { putInt("remote_focus_fail", Remote.focusFailMode) }
            }
        }
        row(R.drawable.ic_histogram, getString(R.string.histogram), shown(HISTOGRAMS[histMode.coerceIn(HISTOGRAMS.indices)])) {
            choose(R.string.histogram, HISTOGRAMS, histMode, ::setHistogramMode)
        }
        row(R.drawable.ic_photos, getString(R.string.menu_gallery)) { startActivity(Intent(this@RemoteActivity, GalleryActivity::class.java)) }
        row(R.drawable.ic_info, getString(R.string.about_camera)) { aboutCamera() }
        row(R.drawable.ic_video, getString(R.string.menu_video_screen)) { goBack() }
        row(R.drawable.ic_log, getString(R.string.log)) { startActivity(Intent(this@RemoteActivity, LogActivity::class.java)) }
        row(R.drawable.ic_settings, getString(R.string.settings)) { startActivity(Intent(this@RemoteActivity, SettingsActivity::class.java)) }
    }.show()

    private fun choose(@StringRes title: Int, items: List<Int>, current: Int, onPick: (Int) -> Unit) {
        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setSingleChoiceItems(items.map(::shown).toTypedArray(), current) { d, which -> d.dismiss(); onPick(which) }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun aboutCamera() {
        val d = Remote.driver ?: return toast(getString(R.string.no_camera_connected))
        val text = buildString {
            appendLine("${d.info.manufacturer} ${d.model}")
            appendLine(getString(R.string.about_firmware, d.info.version))
            appendLine(getString(R.string.about_protocol, d.family))
            appendLine(getString(R.string.about_usb_id, "%04X:%04X".format(d.ptp.device.vendorId, d.ptp.device.productId)))
            appendLine()
            appendLine(getString(R.string.about_live_view, if (d.canLiveView && !d.liveViewTested) getString(R.string.yes_untested) else yes(d.canLiveView)) + "   " + getString(R.string.about_focus, yes(d.canFocus)))
            appendLine(getString(R.string.about_bulb, yes(d.canBulb)) + "   " + getString(R.string.about_movie, yes(d.canMovie)))
            appendLine(getString(R.string.about_thumbnails, yes(d.info.supports(Ptp.OC_GetThumb))))
            appendLine(getString(R.string.about_shots, Remote.shotsThisSession))
        }
        MaterialAlertDialogBuilder(this).setTitle(R.string.about_camera).setMessage(text).setPositiveButton(android.R.string.ok, null).show()
    }

    private fun yes(b: Boolean) = getString(if (b) R.string.yes else R.string.no)

    private fun editProgram() {
        val v = layoutInflater.inflate(R.layout.dialog_program, null)
        val delay = v.findViewById<EditText>(R.id.delay)
        val frames = v.findViewById<EditText>(R.id.frames)
        val interval = v.findViewById<EditText>(R.id.interval)
        val bulb = v.findViewById<EditText>(R.id.bulb)
        val bracket = v.findViewById<Spinner>(R.id.bracket)
        val step = v.findViewById<Spinner>(R.id.bracketStep)
        val focusSteps = v.findViewById<Spinner>(R.id.focusSteps)
        val focusSize = v.findViewById<Spinner>(R.id.focusSize)

        val bracketCounts = listOf(1, 3, 5, 7, 9)
        val steps = listOf(1 / 3.0, 2 / 3.0, 1.0, 4 / 3.0, 5 / 3.0, 2.0, 3.0)
        val focusCounts = listOf(0, 1, 2, 3, 5, 8, 12, 20)
        fun spinner(s: Spinner, items: List<String>) {
            s.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, items)
        }
        spinner(bracket, bracketCounts.map { if (it == 1) getString(R.string.label_off) else texts.count(R.plurals.shot_count, it) })
        spinner(step, steps.map { getString(R.string.ev_steps, com.greenlight.usbcam.ptp.Labels.ev(it).removePrefix("+")) })
        spinner(focusSteps, focusCounts.map { if (it == 0) getString(R.string.label_off) else texts.count(R.plurals.step_count, it) })
        spinner(focusSize, listOf(getString(R.string.size_fine), getString(R.string.size_medium), getString(R.string.size_coarse)))
        v.findViewById<View>(R.id.focusNote).visibility = if (Remote.driver?.canFocus == false) View.GONE else View.VISIBLE
        if (Remote.driver?.canFocus == false) { focusSteps.isEnabled = false; focusSize.isEnabled = false }

        fun fill(p: Program) {
            delay.setText(p.delayS.toString())
            frames.setText(p.frames.toString())
            interval.setText(num(p.intervalS))
            bulb.setText(num(p.bulbS))
            bracket.setSelection(bracketCounts.indexOf(p.bracket).coerceAtLeast(0))
            step.setSelection(steps.indexOfFirst { kotlin.math.abs(it - p.bracketStepEv) < 0.01 }.coerceAtLeast(0))
            focusSteps.setSelection(focusCounts.indexOf(p.focusSteps).coerceAtLeast(0))
            focusSize.setSelection((p.focusSize - 1).coerceIn(0, 2))
        }
        fill(program)

        val presets = v.findViewById<ChipGroup>(R.id.presets)
        val cam = Remote.driver
        if (cam?.canBulb == false) { bulb.isEnabled = false; bulb.setText("0") }
        listOfNotNull(
            R.string.preset_single to Program(),
            R.string.preset_timer to Program(delayS = 10),
            R.string.preset_timelapse to Program(frames = 300, intervalS = 5.0),
            R.string.preset_hdr to Program(bracket = 5, bracketStepEv = 1.0),
            (R.string.preset_stars to Program(frames = 0, intervalS = 32.0, bulbS = 30.0)).takeIf { cam?.canBulb != false },
            (R.string.preset_stack to Program(frames = 15, focusSteps = 3, focusSize = 1)).takeIf { cam?.canFocus != false },
        ).forEach { (name, p) ->
            presets.addPreset(name) { fill(p) }
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.program)
            .setView(v)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                program = Program(
                    delayS = delay.text.toString().toIntOrNull()?.coerceIn(0, 24 * 3600) ?: 0,
                    frames = frames.text.toString().toIntOrNull()?.coerceIn(0, 100_000) ?: 1,
                    intervalS = Program.number(interval.text.toString())?.coerceIn(0.0, 24.0 * 3600) ?: 0.0,
                    bulbS = Program.number(bulb.text.toString())?.coerceIn(0.0, 4.0 * 3600) ?: 0.0,
                    bracket = bracketCounts[bracket.selectedItemPosition],
                    bracketStepEv = steps[step.selectedItemPosition],
                    focusSteps = focusCounts[focusSteps.selectedItemPosition],
                    focusSize = focusSize.selectedItemPosition + 1,
                )
                program.save(prefs.sp)
                render()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    private fun num(d: Double) = if (d == Math.floor(d)) d.toLong().toString() else d.toString()

    companion object {
        private val TRANSFERS = listOf(Transfer.ALL, Transfer.JPEG, Transfer.OFF)
        private val FOCUS_FAILS = linkedMapOf(2 to R.string.focus_fail_shoot, 1 to R.string.focus_fail_skip, 0 to R.string.focus_fail_stop)
        private val HISTOGRAMS = listOf(R.string.label_off, R.string.brightness, R.string.histogram_colours)
        private const val ACTION_USB_PERMISSION = "com.greenlight.usbcam.USB_PERMISSION"
    }
}
