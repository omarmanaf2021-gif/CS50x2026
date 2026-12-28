package com.home.routerguard

import android.content.Context
import android.net.ConnectivityManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** فحص واحد كامل: اقرأ الأجهزة، حدّث الحضور، سجّل التغييرات، وأطلق المنبه إن لزم. */
object Engine {
    private val mutex = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var emptyPageReads = 0

    /** فحص يدوي بزر "افحص الآن"، يعمل حتى والمراقبة متوقفة. */
    fun scanNow(ctx: Context) {
        if (!Repo.now.scanning) scope.launch { runCatching { scanOnce(ctx.applicationContext) } }
    }

    suspend fun scanOnce(ctx: Context) = mutex.withLock {
        Repo.update { it.copy(scanning = true) }
        try {
            val result = detect(ctx.applicationContext)
            if (result == null) return@withLock // قراءة فارغة واحدة لا تكفي للحكم
            val wasOk = Repo.now.status
            Repo.update { it.copy(status = result.status) }
            if (result.status.ok) apply(ctx.applicationContext, result)
            else if (wasOk != result.status) Repo.log(LogKind.INFO, "توقفت الرؤية: ${statusText(Repo.now)}")
        } finally {
            Repo.update { it.copy(scanning = false) }
        }
    }

    private suspend fun detect(ctx: Context): ScanResult? {
        val s = Repo.now.settings
        val lan = LanScanner.findLan(ctx) ?: return ScanResult(Status.NO_WIFI)
        // الراوتر بلا إنترنت؟ أندرويد يحوّل التطبيقات للبيانات، فنثبّت أنفسنا على الواي فاي.
        ctx.getSystemService(ConnectivityManager::class.java).bindProcessToNetwork(lan.network)
        if (s.source == Source.PAGE) {
            if (!Subnet.contains(lan.ownIp, lan.prefix, s.routerIp)) return ScanResult(Status.OTHER_NETWORK)
            val macs = RouterPage.read(refresh = true).filter { it != s.homeRouterMac }
            if (macs.isEmpty()) return if (++emptyPageReads >= 2) ScanResult(Status.PAGE_EMPTY) else null
            emptyPageReads = 0
            return ScanResult(Status.OK, macs.associateWith { "" }, selfMac = s.selfMac ?: lan.ownMac)
        }
        val r = LanScanner.scan(lan, s.routerIp, s.selfMac)
        if (r.status.ok) {
            if (s.homeRouterMac == null) Repo.settings { it.copy(homeRouterMac = r.routerMac) }
            // شبكة أخرى تستخدم العنوان نفسه (مقهى مثلاً): كل من فيها "غرباء"، فلا نرنّ.
            else if (s.homeRouterMac != r.routerMac) return ScanResult(Status.OTHER_ROUTER)
        }
        return r
    }

    private fun apply(ctx: Context, r: ScanResult) {
        val st = Repo.now
        val step = Guard.step(st.guard, r.found, r.selfMac, System.currentTimeMillis(), st.byMac, st.settings.rules, st.settings.monitoring)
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
    Status.OTHER_NETWORK -> "الهاتف على شبكة ليس فيها ${st.settings.routerIp}"
    Status.OTHER_ROUTER -> "هذه شبكة أخرى، ليست راوتر البيت المحفوظ"
    Status.ROUTER_SILENT -> "الراوتر ${st.settings.routerIp} لا يرد"
    Status.BLOCKED -> "هذا الهاتف يمنع قراءة الماكات من الشبكة"
    Status.PAGE_EMPTY -> "لا توجد ماكات في صفحة الراوتر، غالباً انتهت الجلسة"
}
