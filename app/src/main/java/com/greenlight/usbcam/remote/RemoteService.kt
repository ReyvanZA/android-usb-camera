package com.greenlight.usbcam.remote

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.greenlight.usbcam.R
import com.greenlight.usbcam.TAG

class RemoteService : Service(), Remote.Listener {
    private var wakeLock: PowerManager.WakeLock? = null
    private var wakeLockAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Camera remote", NotificationManager.IMPORTANCE_LOW))
        Remote.addListener(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { Remote.stopProgram(); return START_NOT_STICKY }
        try {
            ServiceCompat.startForeground(this, ID, notification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0)
        } catch (t: Throwable) {
            Log.w(TAG, "foreground service refused", t)
        }
        if (wakeLock == null) {
            wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "UsbCam:remote").apply { setReferenceCounted(false) }
        }
        keepAwake()
        return START_NOT_STICKY
    }

    override fun onStateChanged() {
        if (!Remote.running) return
        keepAwake()
        getSystemService(NotificationManager::class.java).notify(ID, notification())
    }

    private fun keepAwake() {
        val lock = wakeLock ?: return
        val now = SystemClock.elapsedRealtime()
        if (!lock.isHeld || KeepAwake.needsRefresh(wakeLockAt, now)) {
            lock.acquire(KeepAwake.HOLD_MS)
            wakeLockAt = now
        }
    }

    private fun notification(): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, RemoteActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(this, 1, Intent(this, RemoteService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_remote)
            .setContentTitle("Camera remote running")
            .setContentText(Remote.progress ?: "Working…")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, "Stop", stop)
            .build()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        Remote.disconnect()
        stopSelf()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        Remote.removeListener(this)
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        wakeLockAt = 0L
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "remote"
        private const val ID = 7
        private const val ACTION_STOP = "stop"

        fun start(context: Context) {
            try { ContextCompat.startForegroundService(context, Intent(context, RemoteService::class.java)) }
            catch (t: Throwable) { Log.w(TAG, "couldn't start remote service", t) }
        }

        fun stop(context: Context) { context.stopService(Intent(context, RemoteService::class.java)) }
    }
}
