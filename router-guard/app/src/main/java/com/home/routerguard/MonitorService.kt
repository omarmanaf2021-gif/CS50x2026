package com.home.routerguard

import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** خدمة أمامية تفحص الشبكة دورياً والشاشة مطفأة. */
class MonitorService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val wakeUp = Channel<Unit>(Channel.CONFLATED)
    private var loop: Job? = null
    private var cpu: PowerManager.WakeLock? = null
    private var wifi: WifiManager.WifiLock? = null

    private val onWifi = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) { wakeUp.trySend(Unit) }
        override fun onLost(network: Network) { wakeUp.trySend(Unit) }
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(Notify.MONITOR_ID, Notify.monitor(this, Repo.now))
        if (!Repo.now.settings.monitoring) { stopSelf(); return START_NOT_STICKY }
        Watchdog.schedule(this)
        if (loop == null) begin()
        return START_STICKY
    }

    @SuppressLint("WakelockTimeout")
    private fun begin() {
        cpu = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "guard:scan").apply { acquire() }
        @Suppress("DEPRECATION")
        wifi = (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "guard:wifi").apply { acquire() }
        getSystemService(ConnectivityManager::class.java).registerNetworkCallback(
            NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build(), onWifi,
        )
        loop = scope.launch {
            while (true) {
                try {
                    Engine.scanOnce(this@MonitorService)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.e("Guard", "scan failed", e)
                }
                withTimeoutOrNull(Repo.now.settings.intervalSec * 1000L) { wakeUp.receive() }
            }
        }
        scope.launch {
            Repo.state.map { Triple(it.guard.present.keys, it.status, it.settings.limit to it.devices) }.distinctUntilChanged().collect {
                if (Repo.now.settings.monitoring)
                    getSystemService(NotificationManager::class.java).notify(Notify.MONITOR_ID, Notify.monitor(this@MonitorService, Repo.now))
            }
        }
    }

    override fun onDestroy() {
        scope.cancel()
        if (loop != null) runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(onWifi) }
        cpu?.let { if (it.isHeld) it.release() }
        wifi?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        fun start(ctx: Context) {
            Repo.settings { it.copy(monitoring = true) }
            ContextCompat.startForegroundService(ctx, Intent(ctx, MonitorService::class.java))
        }

        fun stop(ctx: Context) {
            Repo.settings { it.copy(monitoring = false) }
            Watchdog.cancel(ctx)
            ctx.stopService(Intent(ctx, MonitorService::class.java))
        }
    }
}

/** بعض الشركات (شاومي، هواوي...) تقتل الخدمات؛ هذا يعيد تشغيلها كل ربع ساعة. */
object Watchdog {
    private fun intent(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 9, Intent(ctx, WakeReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun schedule(ctx: Context) = ctx.getSystemService(AlarmManager::class.java)
        .setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + 15 * 60_000L, intent(ctx))

    fun cancel(ctx: Context) = ctx.getSystemService(AlarmManager::class.java).cancel(intent(ctx))
}

/** بعد إعادة تشغيل الهاتف، أو تحديث التطبيق، أو نبضة الحارس. */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Repo.now.settings.monitoring) MonitorService.start(context)
    }
}
