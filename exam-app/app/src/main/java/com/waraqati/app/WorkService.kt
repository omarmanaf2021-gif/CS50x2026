package com.waraqati.app

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

/** Keeps reading and downloading alive while the phone is locked or another app is open. */
class WorkService : Service() {
    private var lock: PowerManager.WakeLock? = null
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("work", getString(R.string.channel), NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val n = (if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "work") else @Suppress("DEPRECATION") Notification.Builder(this)).setSmallIcon(R.drawable.ic_stat).setContentTitle(getString(R.string.working)).setContentIntent(open).setOngoing(true).build()
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(1, n)
        }
        if (lock == null) lock = (getSystemService(POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "waraqati:work").apply { acquire(3 * 60 * 60 * 1000L) }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) = stopSelf()
    override fun onDestroy() { lock?.takeIf { it.isHeld }?.release(); super.onDestroy() }

    companion object {
        fun start(c: Context) { runCatching { androidx.core.content.ContextCompat.startForegroundService(c, Intent(c, WorkService::class.java)) } }
        fun stop(c: Context) { c.stopService(Intent(c, WorkService::class.java)) }
    }
}
