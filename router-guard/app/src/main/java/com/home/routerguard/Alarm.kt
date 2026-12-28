package com.home.routerguard

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat

object Notify {
    const val MONITOR = "monitor"
    const val ALARM = "alarm"
    const val MONITOR_ID = 1
    const val ALARM_ID = 2

    fun createChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(MONITOR, "حالة المراقبة", NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(ALARM, "المنبه", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(null, null) // الصوت يشغّله المنبه نفسه على قناة صوت المنبهات
            enableVibration(false)
            setBypassDnd(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
    }

    fun activity(ctx: Context, cls: Class<*>, code: Int): PendingIntent = PendingIntent.getActivity(
        ctx, code, Intent(ctx, cls).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun monitor(ctx: Context, st: AppState): Notification {
        val names = st.guard.present.values.joinToString("، ") { st.nameOf(it) }
        val title = if (st.status.ok || st.status == Status.NEVER) "${st.count} نشط الآن (الحد ${st.settings.limit})" else "المراقبة لا ترى الشبكة"
        val text = if (st.status.ok) names else statusText(st)
        return NotificationCompat.Builder(ctx, MONITOR)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false)
            .setContentIntent(activity(ctx, MainActivity::class.java, 1))
            .build()
    }
}

/** يرن على قناة صوت المنبهات، فيُسمع حتى والهاتف صامت، إلى أن تُوقفه أو تمر خمس دقائق. */
object Alarm {
    private const val MAX_RING_MS = 5 * 60_000L
    private val main = Handler(Looper.getMainLooper())
    private var autoStop: Runnable? = null
    private var player: MediaPlayer? = null
    private var tone: ToneGenerator? = null
    private var savedVolume: Int? = null
    private var wake: PowerManager.WakeLock? = null

    fun fire(ctx: Context, reason: AlarmReason) {
        val app = ctx.applicationContext
        main.post { start(app, reason) }
    }

    @SuppressLint("MissingPermission")
    private fun start(app: Context, reason: AlarmReason) {
        val prev = Repo.now.ringing
        val merged = if (prev == null) reason else AlarmReason(
            (prev.strangers + reason.strangers).distinctBy { it.mac }, maxOf(prev.overCount, reason.overCount),
        )
        Repo.update { it.copy(ringing = merged) }
        val st = Repo.now
        if (prev == null) {
            sound(app, st.settings)
            vibrate(app)
            wake = app.getSystemService(PowerManager::class.java)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "guard:alarm").apply { acquire(MAX_RING_MS + 10_000) }
        }
        autoStop?.let(main::removeCallbacks)
        autoStop = Runnable { stop(app) }.also { main.postDelayed(it, MAX_RING_MS) }

        val body = merged.strangers.joinToString("\n") { "${it.mac}  ${it.ip}" }
            .ifEmpty { st.guard.present.values.joinToString("، ") { s -> st.nameOf(s) } }
        val open = Notify.activity(app, AlarmActivity::class.java, 2)
        val stop = PendingIntent.getBroadcast(app, 3, Intent(app, StopAlarmReceiver::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(app, Notify.ALARM)
            .setSmallIcon(R.drawable.ic_stat).setContentTitle(alarmTitle(merged, st.settings.limit)).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX).setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC).setOngoing(true)
            .setContentIntent(open).setFullScreenIntent(open, true)
            .addAction(0, "إيقاف المنبه", stop)
            .build()
        runCatching { NotificationManagerCompat.from(app).notify(Notify.ALARM_ID, n) }
    }

    fun stop(ctx: Context) {
        val app = ctx.applicationContext
        autoStop?.let(main::removeCallbacks)
        autoStop = null
        player?.let { runCatching { it.stop() }; it.release() }
        player = null
        tone?.release(); tone = null
        savedVolume?.let { runCatching { app.getSystemService(AudioManager::class.java).setStreamVolume(AudioManager.STREAM_ALARM, it, 0) } }
        savedVolume = null
        vibrator(app).cancel()
        wake?.let { if (it.isHeld) it.release() }
        wake = null
        NotificationManagerCompat.from(app).cancel(Notify.ALARM_ID)
        Repo.update { it.copy(ringing = null) }
    }

    private fun sound(app: Context, s: Settings) {
        val am = app.getSystemService(AudioManager::class.java)
        if (s.maxVolume) runCatching {
            savedVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
            am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
        }
        val choices = listOfNotNull(
            s.ringtone?.let(Uri::parse),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE),
        )
        for (uri in choices) {
            val p = MediaPlayer()
            try {
                p.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                p.setDataSource(app, uri)
                p.isLooping = true
                p.prepare()
                p.start()
                player = p
                return
            } catch (_: Exception) {
                p.release()
            }
        }
        // لا نغمة صالحة على الهاتف: صفير متواصل أفضل من منبه صامت
        tone = runCatching { ToneGenerator(AudioManager.STREAM_ALARM, 100).apply { startTone(ToneGenerator.TONE_CDMA_EMERGENCY_RINGBACK) } }.getOrNull()
    }

    @Suppress("DEPRECATION")
    private fun vibrator(app: Context) = app.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator

    @Suppress("DEPRECATION")
    private fun vibrate(app: Context) {
        val pattern = longArrayOf(0, 700, 400)
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        if (Build.VERSION.SDK_INT >= 26) vibrator(app).vibrate(VibrationEffect.createWaveform(pattern, 0), attrs)
        else vibrator(app).vibrate(pattern, 0, attrs)
    }
}

class StopAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = Alarm.stop(context)
}
