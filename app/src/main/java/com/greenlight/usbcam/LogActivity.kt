package com.greenlight.usbcam

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Button
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.greenlight.usbcam.ptp.PtpConnection
import java.util.concurrent.Executors

class LogActivity : AppCompatActivity() {

    private val io = Executors.newSingleThreadExecutor()
    private lateinit var text: TextView
    private lateinit var scroll: ScrollView
    private var shown = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setUpToolbarScreen(getString(R.string.log_title))
        layoutInflater.inflate(R.layout.activity_log, findViewById(R.id.content), true)
        text = findViewById(R.id.logText)
        scroll = findViewById(R.id.logScroll)
        findViewById<Button>(R.id.logRefresh).setOnClickListener { load() }
        findViewById<Button>(R.id.logCopy).setOnClickListener { copy() }
        findViewById<Button>(R.id.logShare).setOnClickListener { share() }
        findViewById<Button>(R.id.logClear).setOnClickListener { AppLog.clear(); load() }
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdownNow()
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }

    private fun header(): String {
        val version = try { packageManager.getPackageInfo(packageName, 0).versionName } catch (t: Throwable) { "?" }
        val usb = getSystemService(Context.USB_SERVICE) as UsbManager
        val devices = usb.deviceList.values.joinToString("\n") { PtpConnection.dump(it) + if (usb.hasPermission(it)) "\n  (permission granted)" else "\n  (no permission yet)" }
        return "USB Cam $version · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}\n" +
            "USB devices now:\n" + devices.ifEmpty { "  none" } + "\n\n"
    }

    private fun load() {
        if (io.isShutdown) return
        io.execute {
            val body = AppLog.read().joinToString("\n").ifEmpty { getString(R.string.log_empty) }
            val full = header() + body
            runOnUiThread {
                shown = full
                text.text = full
                scroll.post { scroll.fullScroll(ScrollView.FOCUS_DOWN) }
            }
        }
    }

    private fun copy() {
        try {
            (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("USB Cam log", AppLog.clip(shown)))
            Toast.makeText(this, R.string.log_copied, Toast.LENGTH_SHORT).show()
        } catch (t: Throwable) {
            Log.w(TAG, "copy log failed", t)
            Toast.makeText(this, R.string.log_copy_failed, Toast.LENGTH_SHORT).show()
        }
    }

    private fun share() {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "USB Cam log").putExtra(Intent.EXTRA_TEXT, AppLog.clip(shown))
        try { startActivity(Intent.createChooser(send, getString(R.string.log_share))) } catch (t: Throwable) {
            Log.w(TAG, "share log failed", t)
            Toast.makeText(this, R.string.log_share_failed, Toast.LENGTH_SHORT).show()
        }
    }
}
