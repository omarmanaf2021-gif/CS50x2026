package com.home.routerguard

import android.content.Context
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/** يقرأ الأجهزة، ويحدّث الحضور، ويسجّل التغييرات، ويطلق المنبه إن لزم. */
object Engine {
    private const val QUICK_GAP_MS = 5_000L
    private const val RETRY_GAP_MS = 15_000L
    private const val DOUBT_GAP_MS = 1_500L

    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var emptyPageReads = 0
    private var lastFull = 0L

    /** فحص كامل بزر "افحص الآن"، يعمل حتى والمراقبة متوقفة. */
    fun scanNow(ctx: Context) {
        if (!Repo.now.scanning) scope.launch { runCatching { scanOnce(ctx.applicationContext, full = true) } }
    }

    /**
     * متابعة حية بلا توقف: فحص سريع متواصل للأجهزة المعروفة يلتقط المغادرة والعودة،
     * وفحص كامل كل intervalSec يلتقط الأجهزة الجديدة.
     */
    suspend fun watch(ctx: Context, wakeUp: ReceiveChannel<Unit>) {
        while (true) {
            var woken = false
            try {
                val st = Repo.now
                val sinceFull = SystemClock.elapsedRealtime() - lastFull
                val full = lastFull == 0L || sinceFull >= st.settings.intervalSec * 1000L || !st.status.ok
                scanOnce(ctx, full)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("Guard", "scan failed", e)
            }
            val st = Repo.now
            val gap = when {
                st.settings.source == Source.PAGE -> st.settings.intervalSec * 1000L
                !st.status.ok -> RETRY_GAP_MS
                st.guard.present.values.any { it.misses > 0 } -> DOUBT_GAP_MS // أحدهم لا يرد: تأكّد بسرعة
                else -> QUICK_GAP_MS
            }
            withTimeoutOrNull(gap) { wakeUp.receive(); woken = true }
            if (woken) lastFull = 0
        }
    }

    private suspend fun scanOnce(ctx: Context, full: Boolean) {
        if (full) Repo.update { it.copy(scanning = true) }
        try {
            mutex.withLock {
                val result = detect(ctx.applicationContext, full) ?: return // قراءة فارغة واحدة لا تكفي للحكم
                if (full) lastFull = SystemClock.elapsedRealtime()
                val before = Repo.now.status
                if (before != result.status) Repo.update { it.copy(status = result.status) }
                if (result.status.ok) apply(ctx.applicationContext, result)
                else if (before != result.status) Repo.log(LogKind.INFO, "توقفت الرؤية: ${statusText(Repo.now)}")
            }
        } finally {
            if (full) Repo.update { it.copy(scanning = false) }
        }
    }

    private suspend fun detect(ctx: Context, full: Boolean): ScanResult? {
        val s = Repo.now.settings
        val lan = LanScanner.bindToLan(ctx) ?: return ScanResult(Status.NO_WIFI)
        val routerIp = lan.routerIp(s.routerIp)
        if (s.source == Source.PAGE) {
            if (!Subnet.contains(lan.ownIp, lan.prefix, routerIp)) return ScanResult(Status.OTHER_NETWORK)
            if (RouterPage.cutting) return null
            val macs = RouterPage.read(refresh = true).filter { it != s.homeRouterMac }
            if (macs.isEmpty()) return if (++emptyPageReads >= 2) ScanResult(Status.PAGE_EMPTY) else null
            emptyPageReads = 0
            return ScanResult(Status.OK, macs.associateWith { "" }, selfMac = s.selfMac ?: lan.ownMac)
        }
        val g = Repo.now.guard
        val targets = if (full) null else (g.present.values.map { it.ip } + g.lastKnown.values.map { it.ip }).filter { it.isNotEmpty() }.toSet()
        val r = LanScanner.scan(lan, routerIp, s.selfMac, targets, g.present.keys)
        if (r.status.ok) {
            if (s.homeRouterMac == null) Repo.settings { it.copy(homeRouterMac = r.routerMac) }
            // شبكة أخرى تستخدم العنوان نفسه (مقهى مثلاً): كل من فيها "غرباء"، فلا نرنّ.
            else if (s.homeRouterMac != r.routerMac) return ScanResult(Status.OTHER_ROUTER)
        }
        return r
    }

    private fun apply(ctx: Context, r: ScanResult) {
        val st = Repo.now
        val step = Guard.step(st.guard, r.found, r.selfMac, System.currentTimeMillis(), st.byMac, st.rules, st.settings.monitoring,
            r.ages, undecided = { r.partial || it in r.undecided })
        Repo.update { it.copy(guard = step.state) }
        val cur = Repo.now
        step.joined.forEach { Repo.log(LogKind.JOIN, "اتصل ${label(cur, it)}") }
        step.left.forEach { Repo.log(LogKind.LEAVE, "غادر ${label(cur, it)}") }
        if (!step.alarm.isEmpty) {
            Repo.log(LogKind.ALARM, "رنّ المنبه: ${alarmTitle(step.alarm, cur.settings.limit)}")
            Alarm.fire(ctx, step.alarm)
        }
    }

    private fun label(st: AppState, s: Seen) = if (s.self || s.mac in st.byMac) st.nameOf(s) else "${st.nameOf(s)} (${s.mac})"
}

fun alarmTitle(a: AlarmReason, limit: Int) = listOfNotNull(
    when (a.strangers.size) { 0 -> null; 1 -> "جهاز غريب على الشبكة"; 2 -> "جهازان غريبان على الشبكة"; else -> "${devicesWord(a.strangers.size)} غريبة على الشبكة" },
    if (a.overCount > 0) "العدد ${a.overCount} تجاوز الحد $limit" else null,
).joinToString("، و")

/** صيغة العدد العربية: جهازان، 3 أجهزة، 11 جهازاً. */
private fun devicesWord(n: Int) = if (n in 3..10) "$n أجهزة" else "$n جهازاً"

fun activeWord(n: Int) = when (n) { 1 -> "جهاز نشط"; 2 -> "جهازان نشطان"; in 3..10 -> "أجهزة نشطة"; 0 -> "جهاز نشط"; else -> "جهازاً نشطاً" }

fun statusText(st: AppState) = when (st.status) {
    Status.NEVER -> "لم يُفحص بعد"
    Status.OK -> "متصل بالراوتر"
    Status.NO_WIFI -> "الهاتف غير متصل بالواي فاي"
    Status.OTHER_NETWORK -> if (st.settings.routerIp.isEmpty()) "لا يوجد راوتر على هذه الشبكة" else "الهاتف على شبكة ليس فيها ${st.settings.routerIp}"
    Status.OTHER_ROUTER -> "هذه شبكة أخرى، ليست راوتر البيت المحفوظ"
    Status.ROUTER_SILENT -> "الراوتر ${st.settings.routerIp} لا يرد".replace("  ", " ")
    Status.BLOCKED -> "هذا الهاتف يمنع قراءة الماكات من الشبكة"
    Status.PAGE_EMPTY -> "لا توجد ماكات في صفحة الراوتر، غالباً انتهت الجلسة"
}
