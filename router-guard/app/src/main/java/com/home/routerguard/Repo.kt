package com.home.routerguard

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import org.json.JSONArray
import org.json.JSONObject

enum class Source { SCAN, PAGE }

data class Settings(
    val monitoring: Boolean = false,
    /** فارغ = تلقائي: بوابة شبكة الواي فاي الحالية. */
    val routerIp: String = "",
    val homeRouterMac: String? = null,
    val source: Source = Source.SCAN,
    val limit: Int = 7,
    val limitAlarm: Boolean = true,
    val strangerAlarm: Boolean = true,
    val repeatMin: Int = 0,
    val intervalSec: Int = 60,
    val leaveSec: Int = 60,
    val maxVolume: Boolean = true,
    val ringtone: String? = null,
    val selfMac: String? = null,
) {
    val rules get() = Rules(limit, limitAlarm, strangerAlarm, repeatMin, intervalSec * 1000L, leaveSec * 1000L)
}

enum class Status(val ok: Boolean = false) {
    NEVER, OK(true), NO_WIFI, OTHER_NETWORK, OTHER_ROUTER, ROUTER_SILENT, BLOCKED, PAGE_EMPTY
}

enum class LogKind { JOIN, LEAVE, ALARM, INFO }
data class LogEntry(val time: Long, val kind: LogKind, val text: String)

data class AppState(
    val settings: Settings = Settings(),
    val devices: List<Device> = emptyList(),
    val guard: GuardState = GuardState(),
    val log: List<LogEntry> = emptyList(),
    val status: Status = Status.NEVER,
    val scanning: Boolean = false,
    val ringing: AlarmReason? = null,
) {
    val byMac: Map<String, Device> by lazy { devices.associateBy { it.mac } }
    /** قبل تسجيل أي جهاز يكون الجميع "غرباء"، فلا معنى للرنين بعد. */
    val rules get() = settings.rules.let { if (devices.isEmpty()) it.copy(strangerAlarm = false) else it }

    /** هل العدد المعروض حيّ، أم آخر ما عرفناه قبل انقطاع الشبكة؟ */
    val live get() = status.ok || status == Status.NEVER
    val count get() = Guard.countOf(guard.present.values, byMac)
    fun nameOf(s: Seen) = byMac[s.mac]?.name ?: if (s.self) "هذا الهاتف" else "جهاز غريب"
}

/** الحالة الوحيدة للتطبيق، تُحفظ على الهاتف كي لا يتكرر المنبه بعد إعادة التشغيل. */
object Repo {
    private lateinit var prefs: SharedPreferences
    private val flow = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = flow
    val now: AppState get() = flow.value

    fun init(ctx: Context) {
        prefs = ctx.getSharedPreferences("guard", Context.MODE_PRIVATE)
        val devices = prefs.getString("devices", null)?.let { DeviceList.parse(it) }
            ?: asset(ctx, "devices.txt")?.let { DeviceList.parse(it) } ?: emptyList()
        flow.value = AppState(
            settings = runCatching { readSettings() }.getOrNull() ?: Settings(routerIp = asset(ctx, "router.txt")?.trim() ?: ""),
            devices = devices,
            guard = runCatching { readGuard() }.getOrDefault(GuardState()),
            log = runCatching { readLog() }.getOrDefault(emptyList()),
        )
    }

    private fun asset(ctx: Context, name: String) = runCatching { ctx.assets.open(name).bufferedReader().use { it.readText() } }.getOrNull()

    fun update(change: (AppState) -> AppState) {
        flow.update(change)
        save()
    }

    fun settings(change: (Settings) -> Settings) = update { it.copy(settings = change(it.settings)) }

    fun putDevice(d: Device, replacing: String? = null) = update { st ->
        val key = replacing ?: d.mac
        val i = st.devices.indexOfFirst { it.mac == key }
        val rest = st.devices.filter { it.mac != key && it.mac != d.mac }
        st.copy(devices = if (i < 0) rest + d else rest.toMutableList().apply { add(i.coerceAtMost(size), d) })
    }

    /** أول استخدام: يسجّل كل المتصلين الآن معروفين، ثم يعيد المستخدم تسميتهم. */
    fun registerAllPresent() = update { st ->
        val new = st.guard.present.values.filter { it.mac !in st.byMac && Mac.normalize(it.mac) != null }
        st.copy(devices = st.devices + new.mapIndexed { i, s ->
            Device(s.mac, if (s.self) "هاتفي" else "جهاز ${st.devices.size + i + 1}")
        })
    }

    fun removeDevice(mac: String) = update { st -> st.copy(devices = st.devices.filter { it.mac != mac }) }

    fun log(kind: LogKind, text: String) = update {
        it.copy(log = (listOf(LogEntry(System.currentTimeMillis(), kind, text)) + it.log).take(300))
    }

    @Synchronized
    private fun save() {
        val st = flow.value
        val s = st.settings
        prefs.edit()
            .putString("devices", DeviceList.format(st.devices))
            .putString("settings", JSONObject().apply {
                put("monitoring", s.monitoring); put("routerIp", s.routerIp); put("homeRouterMac", s.homeRouterMac)
                put("source", s.source.name); put("limit", s.limit); put("limitAlarm", s.limitAlarm)
                put("strangerAlarm", s.strangerAlarm); put("repeatMin", s.repeatMin); put("intervalSec", s.intervalSec)
                put("leaveSec", s.leaveSec)
                put("maxVolume", s.maxVolume); put("ringtone", s.ringtone); put("selfMac", s.selfMac)
            }.toString())
            .putString("guard", JSONObject().apply {
                put("lastStep", st.guard.lastStep); put("overAlertedAt", st.guard.overAlertedAt)
                put("overSince", st.guard.overSince); put("underSince", st.guard.underSince)
                put("strangers", JSONObject(st.guard.alertedStrangers as Map<*, *>))
                put("lastKnown", JSONObject().apply {
                    st.guard.lastKnown.forEach { (mac, l) -> put(mac, JSONArray().put(l.ip).put(l.time)) }
                })
                put("present", JSONArray().apply {
                    st.guard.present.values.forEach {
                        put(JSONObject().put("mac", it.mac).put("ip", it.ip).put("first", it.firstSeen)
                            .put("last", it.lastSeen).put("misses", it.misses).put("self", it.self))
                    }
                })
            }.toString())
            .putString("log", JSONArray().apply {
                st.log.forEach { put(JSONArray().put(it.time).put(it.kind.name).put(it.text)) }
            }.toString())
            .apply()
    }

    private fun readSettings(): Settings? {
        val j = JSONObject(prefs.getString("settings", null) ?: return null)
        val d = Settings()
        return Settings(
            j.optBoolean("monitoring"), j.optString("routerIp", d.routerIp), j.optString("homeRouterMac").ifEmpty { null },
            Source.valueOf(j.optString("source", d.source.name)), j.optInt("limit", d.limit), j.optBoolean("limitAlarm", true),
            j.optBoolean("strangerAlarm", true), j.optInt("repeatMin"), j.optInt("intervalSec", d.intervalSec), j.optInt("leaveSec", d.leaveSec),
            j.optBoolean("maxVolume", true), j.optString("ringtone").ifEmpty { null }, j.optString("selfMac").ifEmpty { null },
        )
    }

    private fun readGuard(): GuardState {
        val j = JSONObject(prefs.getString("guard", null) ?: return GuardState())
        val p = j.getJSONArray("present")
        val st = j.getJSONObject("strangers")
        val lk = j.optJSONObject("lastKnown") ?: JSONObject()
        return GuardState(
            (0 until p.length()).map { p.getJSONObject(it) }.associate {
                it.getString("mac") to Seen(it.getString("mac"), it.getString("ip"), it.getLong("first"), it.getLong("last"), it.getInt("misses"), it.getBoolean("self"))
            },
            lk.keys().asSequence().associateWith { m -> lk.getJSONArray(m).let { LastSeen(it.getString(0), it.getLong(1)) } },
            j.getLong("lastStep"), st.keys().asSequence().associateWith { st.getLong(it) },
            j.getLong("overAlertedAt"), j.optLong("overSince"), j.getLong("underSince"),
        )
    }

    private fun readLog(): List<LogEntry> {
        val a = JSONArray(prefs.getString("log", null) ?: return emptyList())
        return (0 until a.length()).map { a.getJSONArray(it) }
            .map { LogEntry(it.getLong(0), LogKind.valueOf(it.getString(1)), it.getString(2)) }
    }
}
