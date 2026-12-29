package com.home.routerguard

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** منطق خالص بلا أي اعتماد على أندرويد، حتى يمكن اختباره بالكامل. */
object Mac {
    private val ANY = Regex("(?<![0-9A-Fa-f:-])[0-9A-Fa-f]{2}(?:([:-])[0-9A-Fa-f]{2})(?:\\1[0-9A-Fa-f]{2}){4}(?![0-9A-Fa-f]|[:-][0-9A-Fa-f])")

    fun normalize(raw: String): String? =
        ANY.find(raw.trim())?.takeIf { it.value.length == raw.trim().length }
            ?.value?.uppercase()?.replace('-', ':')?.takeIf(::isRealDevice)

    fun findAll(text: String): List<String> =
        ANY.findAll(text).map { it.value.uppercase().replace('-', ':') }
            .filter(::isRealDevice).distinct().toList()

    /** نستبعد العنوان الصفري وعناوين البث، فهي ليست أجهزة. */
    private fun isRealDevice(mac: String) =
        mac != "00:00:00:00:00:00" && mac != "02:00:00:00:00:00" && (mac.substring(0, 2).toInt(16) and 1) == 0

    /** الجوالات الحديثة تستخدم عنواناً عشوائياً لكل شبكة، ويُعرف من البت الثاني. */
    fun isRandom(mac: String) = (mac.substring(0, 2).toIntOrNull(16) ?: 0) and 2 != 0
}

enum class NeighState { REACHABLE, WAITING, DEAD }
/** ageMs: منذ متى ردّ الجهاز فعلاً، كما تسجّله النواة. */
data class Neighbor(val ip: String, val mac: String?, val state: NeighState, val ageMs: Long = 0)

object NeighborParser {
    /** مخرجات `ip neigh show`: ‏192.168.0.5 dev wlan0 lladdr aa:bb:cc:dd:ee:ff REACHABLE */
    fun parseIpNeigh(out: String): List<Neighbor> = out.lineSequence().mapNotNull { line ->
        val t = line.trim().split(Regex("\\s+"))
        if (t.size < 4 || !t[0].matches(Regex("\\d+(\\.\\d+){3}"))) return@mapNotNull null
        val mac = t.indexOf("lladdr").takeIf { it >= 0 }?.let { t.getOrNull(it + 1) }?.let(Mac::normalize)
        val state = when (t.last()) {
            "REACHABLE" -> NeighState.REACHABLE
            "STALE", "DELAY", "PROBE" -> NeighState.WAITING
            else -> NeighState.DEAD
        }
        Neighbor(t[0], mac, if (mac == null) NeighState.DEAD else state)
    }.toList()
}

/** رسائل rtnetlink: سؤال النواة عن جدول الجيران وقراءة جوابها. */
object NeighborNetlink {
    private const val NEW_NEIGH = 28
    private const val DONE = 3
    private const val ERROR = 2

    class Reply(val neighbors: List<Neighbor>, val finished: Boolean)

    /** ‏RTM_GETNEIGH مع REQUEST|DUMP لعناوين IPv4. */
    fun request(): ByteArray = ByteBuffer.allocate(28).order(ByteOrder.nativeOrder()).apply {
        putInt(28); putShort(30); putShort(0x301); putInt(1); putInt(0); put(2.toByte())
    }.array()

    fun parse(data: ByteArray, length: Int, ifIndex: Int): Reply {
        val b = ByteBuffer.wrap(data, 0, length).order(ByteOrder.nativeOrder())
        val out = ArrayList<Neighbor>()
        var at = 0
        while (at + 16 <= length) {
            val len = b.getInt(at)
            if (len < 16 || at + len > length) break
            when (b.getShort(at + 4).toInt()) {
                DONE, ERROR -> return Reply(out, true)
                NEW_NEIGH -> if (len >= 28 && b.get(at + 16).toInt() == 2 && b.getInt(at + 20) == ifIndex) {
                    var ip: String? = null
                    var mac: String? = null
                    var age = 0L
                    var a = at + 28
                    while (a + 4 <= at + len) {
                        val alen = b.getShort(a).toInt() and 0xFFFF
                        if (alen < 4 || a + alen > at + len) break
                        val type = b.getShort(a + 2).toInt()
                        if (type == 1 && alen == 8) ip = (0..3).joinToString(".") { (data[a + 4 + it].toInt() and 255).toString() }
                        if (type == 2 && alen == 10) mac = Mac.normalize((0..5).joinToString(":") { "%02X".format(data[a + 4 + it]) })
                        if (type == 3 && alen >= 8) age = (b.getInt(a + 4).toLong() and 0xFFFFFFFFL) * 10 // وحدتها 1/100 ثانية
                        a += (alen + 3) and 3.inv()
                    }
                    val state = b.getShort(at + 24).toInt()
                    if (ip != null) out += Neighbor(ip, mac, when {
                        mac == null -> NeighState.DEAD
                        state and 0x02 != 0 -> NeighState.REACHABLE
                        state and 0x1C != 0 -> NeighState.WAITING // STALE, DELAY, PROBE
                        else -> NeighState.DEAD
                    }, age.coerceAtMost(60_000))
                }
            }
            at += (len + 3) and 3.inv()
        }
        return Reply(out, false)
    }
}

object Subnet {
    fun toInt(ip: String): Int? {
        val p = ip.trim().split(".").map { it.toIntOrNull()?.takeIf { n -> n in 0..255 } ?: return null }
        return if (p.size == 4) (p[0] shl 24) or (p[1] shl 16) or (p[2] shl 8) or p[3] else null
    }

    fun toText(ip: Int) = listOf(24, 16, 8, 0).joinToString(".") { ((ip ushr it) and 255).toString() }

    fun contains(own: String, prefix: Int, other: String): Boolean {
        val a = toInt(own) ?: return false
        val b = toInt(other) ?: return false
        val mask = if (prefix == 0) 0 else -1 shl (32 - prefix)
        return (a and mask) == (b and mask)
    }

    /** كل عناوين الشبكة ما عدا هاتفنا. الشبكات الأوسع من ‎/23 نفحص منها ‎/24 المحيط بنا فقط. */
    fun hosts(own: String, prefix: Int): List<String> {
        val a = toInt(own) ?: return emptyList()
        val p = if (prefix < 23) 24 else prefix.coerceAtMost(30)
        val mask = -1 shl (32 - p)
        val net = a and mask
        return (net + 1 until (net or mask.inv())).filter { it != a }.map(::toText)
    }
}

/** counted=false: جهاز موثوق لا يدخل في العدد (تلفاز، طابعة، مقوّي شبكة...). */
data class Device(val mac: String, val name: String, val counted: Boolean = true, /** لا يُعرض له زر الفصل. */ val guarded: Boolean = false)

object DeviceList {
    /** يقبل "ماك ثم اسم" في سطر واحد أو في سطرين متتاليين، ونهاية السطر "لا يُحسب" اختيارية. */
    fun parse(text: String): List<Device> {
        val out = LinkedHashMap<String, Device>()
        var pending: String? = null
        fun add(mac: String, rawName: String) {
            val name = rawName.replace(NOT_COUNTED, "").replace(GUARDED, "")
            out[mac] = Device(mac, name.trim(' ', '-', '=', ',', '|', '\t').ifEmpty { mac }, NOT_COUNTED !in rawName, GUARDED in rawName)
        }
        for (line in text.lines().map { it.trim() }.filter { it.isNotEmpty() }) {
            val mac = Mac.findAll(line).firstOrNull()
            if (mac == null) {
                pending?.let { add(it, line) }
                pending = null
            } else {
                pending?.let { add(it, it) }
                val rest = line.replace(Regex("(?i)" + mac.replace(":", "[:-]")), "").trim()
                if (rest.isEmpty()) pending = mac else { add(mac, rest); pending = null }
            }
        }
        pending?.let { add(it, it) }
        return out.values.toList()
    }

    fun format(list: List<Device>) =
        list.joinToString("\n") { "${it.mac} ${it.name}" + (if (it.counted) "" else " $NOT_COUNTED") + if (it.guarded) " $GUARDED" else "" }

    private const val NOT_COUNTED = "[لا يُحسب]"
    private const val GUARDED = "[محمي]"
}

data class Seen(
    val mac: String, val ip: String, val firstSeen: Long, val lastSeen: Long,
    val misses: Int = 0, val self: Boolean = false,
)

data class LastSeen(val ip: String, val time: Long)

data class GuardState(
    val present: Map<String, Seen> = emptyMap(),
    /** آخر عنوان ووقت لكل جهاز مسجّل، لنسأل عنه مباشرة فنكتشف عودته خلال ثوانٍ. */
    val lastKnown: Map<String, LastSeen> = emptyMap(),
    val lastStep: Long = 0,
    /** غريب رنّ له المنبه ← آخر مرة شوهد فيها. */
    val alertedStrangers: Map<String, Long> = emptyMap(),
    val overAlertedAt: Long = 0,
    val overSince: Long = 0,
    val underSince: Long = 0,
)

data class AlarmReason(val strangers: List<Seen> = emptyList(), val overCount: Int = 0) {
    val isEmpty get() = strangers.isEmpty() && overCount == 0
}

data class StepResult(val state: GuardState, val joined: List<Seen>, val left: List<Seen>, val alarm: AlarmReason)

data class Rules(
    val limit: Int = 7,
    val limitAlarm: Boolean = true,
    val strangerAlarm: Boolean = true,
    val repeatMin: Int = 0,
    val intervalMs: Long = 60_000,
    /** يصبح الجهاز غير نشط إذا لم يردّ طوال هذه المدة. */
    val leaveMs: Long = 60_000,
)

object Guard {
    /** الجوال النائم قد يفوّت سؤالاً، فلا نعتبره غادر من مرة واحدة. */
    const val MAX_MISSES = 2
    const val STRANGER_FORGET_MS = 30 * 60_000L
    const val REARM_MS = 5 * 60_000L

    fun countOf(present: Collection<Seen>, devices: Map<String, Device>) =
        present.count { devices[it.mac]?.counted ?: true }

    fun isStranger(s: Seen, devices: Map<String, Device>) = !s.self && s.mac !in devices

    /** مفتاح هاتفنا حين لا يكشف أندرويد ماكه. */
    const val SELF_UNKNOWN = "SELF"

    fun step(
        old: GuardState, seen: Map<String, String>, reportedSelf: String?, now: Long,
        devices: Map<String, Device>, rules: Rules, alarms: Boolean,
        /** منذ متى ردّ كل جهاز. */
        ages: Map<String, Long> = emptyMap(),
        /** أجهزة لم يُحسم أمرها بعد في هذا الفحص: لا حاضرة ولا غائبة. */
        undecided: (String) -> Boolean = { false },
    ): StepResult {
        // بعد انقطاع طويل (خرجنا من البيت أو توقفت المراقبة) نبدأ حضوراً جديداً بدل بيانات قديمة.
        val gap = now - old.lastStep > maxOf(10 * 60_000L, rules.intervalMs * 3) || now < old.lastStep
        // أندرويد قد يكشف ماك هاتفنا في فحص ويخفيه في التالي؛ هو جهاز واحد فلا نعدّه مرتين.
        val oldSelf = if (gap) null else old.present.values.firstOrNull { it.self }
        val hidden = reportedSelf == SELF_UNKNOWN && oldSelf != null
        val selfMac = if (hidden) oldSelf!!.mac else reportedSelf
        val found = if (hidden) seen.entries.associate { (if (it.key == SELF_UNKNOWN) selfMac!! else it.key) to it.value } else seen
        val before = when {
            gap -> emptyMap()
            selfMac == null -> old.present
            else -> old.present.values.sortedBy { !it.self }
                .map { if (it.self) it.copy(mac = selfMac) else it }.distinctBy { it.mac }.associateBy { it.mac }
        }

        val present = LinkedHashMap<String, Seen>()
        val joined = ArrayList<Seen>()
        val left = ArrayList<Seen>()
        for ((mac, s) in before) {
            val ip = found[mac]
            if (ip != null) present[mac] = s.copy(
                ip = ip.ifEmpty { s.ip }, lastSeen = maxOf(s.lastSeen, now - (ages[mac] ?: 0)), misses = 0, self = mac == selfMac,
            )
            else if (undecided(mac)) present[mac] = s
            else {
                val missed = s.copy(misses = s.misses + 1)
                if (missed.misses >= MAX_MISSES && now - s.lastSeen >= rules.leaveMs) left += s else present[mac] = missed
            }
        }
        for ((mac, ip) in found) if (mac !in before) {
            val s = Seen(mac, ip, now, now - (ages[mac] ?: 0), 0, mac == selfMac)
            present[mac] = s
            joined += s
        }

        // العدد: من شوهد الآن فعلاً يكفي للتنبيه فوراً. أما من نُبقيه بالمهلة فننتظر حتى يتأكد،
        // كي لا يرن المنبه لأن جوالاً خرج وآخر دخل في الدقيقة نفسها.
        val count = countOf(present.values, devices)
        val strict = countOf(present.values.filter { it.misses == 0 }, devices)
        val over = count > rules.limit
        val overSince = if (!over) 0 else if (gap || old.overSince == 0L) now else old.overSince
        // أو ردّ كلٌّ منهم مرة على الأقل منذ بدأ التجاوز، ولو لم يردّوا جميعاً في اللحظة نفسها.
        val confirmed = strict > rules.limit || countOf(present.values.filter { it.lastSeen >= overSince }, devices) > rules.limit
        val underSince = if (over) 0 else if (old.underSince == 0L) now else old.underSince
        var overAt = old.overAlertedAt
        if (!over && now - underSince >= REARM_MS) overAt = 0
        val strangers = old.alertedStrangers.filterValues { now - it in 0 until STRANGER_FORGET_MS }.toMutableMap()

        var overCount = 0
        if (alarms && rules.limitAlarm && over && confirmed) {
            val repeat = rules.repeatMin > 0 && now - overAt >= rules.repeatMin * 60_000L
            if (overAt == 0L || repeat) { overCount = count; overAt = now }
        }
        val ring = ArrayList<Seen>()
        for (s in present.values) if (s.misses == 0 && isStranger(s, devices)) {
            if (s.mac in strangers) strangers[s.mac] = now
            else if (alarms && rules.strangerAlarm) { ring += s; strangers[s.mac] = now }
        }
        val lastKnown = old.lastKnown.filterKeys { it in devices } +
            present.values.filter { it.mac in devices && it.ip.isNotEmpty() }.associate { it.mac to LastSeen(it.ip, it.lastSeen) } +
            left.filter { it.mac in devices }.associate { it.mac to LastSeen(it.ip, it.lastSeen) }
        return StepResult(
            GuardState(present, lastKnown, now, strangers, overAt, overSince, underSince),
            joined, left, AlarmReason(ring, overCount),
        )
    }
}
