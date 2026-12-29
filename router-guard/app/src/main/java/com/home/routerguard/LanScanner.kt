package com.home.routerguard

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

class Lan(val network: Network, val iface: String, val ownIp: String, val prefix: Int, val gateways: Set<String>, val ownMac: String?) {
    /** العنوان الذي كتبه المستخدم، وإلا فبوابة الشبكة. */
    fun routerIp(chosen: String) = chosen.ifEmpty { gateways.firstOrNull() ?: "" }
}

/**
 * found: ماك ← IP لكل جهاز ردّ. ages: منذ متى ردّ. undecided: لم يُحسم أمره بعد.
 * partial: قطعنا الفحص مبكراً لأن جهازاً عاد، فغياب الباقين لا يعني شيئاً.
 */
class ScanResult(
    val status: Status, val found: Map<String, String> = emptyMap(), val routerMac: String? = null, val selfMac: String? = null,
    val ages: Map<String, Long> = emptyMap(), val undecided: Set<String> = emptySet(), val partial: Boolean = false,
)

/**
 * يوقظ كل عنوان في الشبكة بحزمة صغيرة، فيضطر نظام لينكس في الهاتف لسؤال "من صاحب هذا العنوان؟" (ARP).
 * كل جهاز متصل يرد على هذا السؤال حتى لو حجب ping، ثم نقرأ الماك من جدول الجيران.
 */
object LanScanner {
    private const val AF_NETLINK = 16
    private const val NETLINK_ROUTE = 0

    /**
     * يثبّت التطبيق على الواي فاي الحالي: إن كان الراوتر بلا إنترنت يحوّل أندرويد التطبيقات لبيانات الجوال.
     * يُستدعى قبل كل فحص وفتح صفحة، لأن الربط بشبكة انقطعت يُفشل كل اتصال بعدها.
     */
    fun bindToLan(ctx: Context): Lan? = findLan(ctx).also {
        if (Build.VERSION.SDK_INT >= 23) ctx.service<ConnectivityManager>().bindProcessToNetwork(it?.network)
        else @Suppress("DEPRECATION") ConnectivityManager.setProcessDefaultNetwork(it?.network)
    }

    private fun findLan(ctx: Context): Lan? {
        val cm = ctx.service<ConnectivityManager>()
        @Suppress("DEPRECATION")
        for (n in cm.allNetworks) {
            val caps = cm.getNetworkCapabilities(n) ?: continue
            val local = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
            if (!local || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
            val lp: LinkProperties = cm.getLinkProperties(n) ?: continue
            val iface = lp.interfaceName ?: continue
            val v4 = lp.linkAddresses.firstOrNull { it.address is Inet4Address } ?: continue
            val gateways = lp.routes.filter { it.isDefaultRoute }.mapNotNull { (it.gateway as? Inet4Address)?.hostAddress }.toSet()
            val mac = runCatching {
                NetworkInterface.getByName(iface)?.hardwareAddress?.joinToString(":") { "%02X".format(it) }?.let(Mac::normalize)
            }.getOrNull()
            return Lan(n, iface, v4.address.hostAddress!!, v4.prefixLength, gateways, mac)
        }
        return null
    }

    /**
     * فحص كامل: كل عناوين الشبكة، نحو 13 ثانية، يكتشف الأجهزة الجديدة.
     * فحص سريع (targets): عناوين الأجهزة المعروفة فقط، 4 إلى 10 ثوانٍ، وينتهي فور عودة جهاز ليس في present.
     */
    suspend fun scan(
        lan: Lan, routerIp: String, chosenSelfMac: String?, targets: Set<String>? = null, present: Set<String> = emptySet(),
    ): ScanResult = withContext(Dispatchers.IO) {
        if (!Subnet.contains(lan.ownIp, lan.prefix, routerIp)) return@withContext ScanResult(Status.OTHER_NETWORK)
        val hosts = Subnet.hosts(lan.ownIp, lan.prefix).let { all -> if (targets == null) all else all.filter { it in targets || it == routerIp } }
        val alive = LinkedHashMap<String, Neighbor>()
        var waiting = emptyMap<String, Neighbor>()
        var readable = false
        var partial = false

        DatagramSocket().use { socket ->
            if (Build.VERSION.SDK_INT >= 22) runCatching { lan.network.bindSocket(socket) }
            val start = SystemClock.elapsedRealtime()
            // الجوال النائم يفوّت غالباً السؤال الأول ويرد على ما بعده.
            val kicks = ArrayDeque(if (targets == null) listOf(0L, 4_000L, 8_500L) else listOf(0L, 4_500L))
            while (true) {
                if (kicks.isNotEmpty() && SystemClock.elapsedRealtime() - start >= kicks.first()) {
                    kicks.removeFirst()
                    for (ip in hosts) if (ip !in alive) { kick(socket, ip); delay(2) }
                }
                delay(if (targets == null) 1_200 else 600)
                val table = readTable(lan.iface)
                if (table.isNotEmpty()) readable = true
                for (n in table) if (n.state == NeighState.REACHABLE && n.mac != null) alive[n.ip] = n
                waiting = table.filter { it.state == NeighState.WAITING && it.mac != null && it.ip !in alive }.associateBy { it.ip }
                val t = SystemClock.elapsedRealtime() - start
                if (targets == null) {
                    if (t > 12_500) break
                } else {
                    val returned = alive.values.any { it.ip in targets && it.mac !in present && it.ip != routerIp && it.ip !in lan.gateways }
                    if (returned && (routerIp in alive || routerIp in waiting)) { partial = true; break }
                    // النواة تنتظر 5 ثوانٍ ثم تسأل 3 مرات قبل أن تحكم على جهاز كان يرد
                    if (t > 10_000 || hosts.all { it in alive } || (t > 4_000 && hosts.none { it in waiting })) break
                }
            }
        }

        if (!readable) return@withContext ScanResult(Status.BLOCKED)
        val routerMac = (alive[routerIp] ?: waiting[routerIp])?.mac ?: return@withContext ScanResult(Status.ROUTER_SILENT)
        val routerMacs = (lan.gateways + routerIp).mapNotNull { alive[it]?.mac }.toSet() + routerMac
        val found = LinkedHashMap<String, String>()
        val ages = HashMap<String, Long>()
        // هاتفنا لا يظهر في جدول جيرانه، فنضيفه بأنفسنا كي يدخل في العدد.
        val self = chosenSelfMac ?: lan.ownMac ?: Guard.SELF_UNKNOWN
        found[self] = lan.ownIp
        for (n in alive.values) if (n.mac != null && n.mac !in routerMacs && n.mac !in found) {
            found[n.mac] = n.ip
            ages[n.mac] = n.ageMs
        }
        ScanResult(Status.OK, found, routerMac, self, ages, waiting.values.mapNotNull { it.mac }.toSet(), partial)
    }

    private fun kick(socket: DatagramSocket, ip: String) {
        runCatching { socket.send(DatagramPacket(ByteArray(1), 1, InetAddress.getByName(ip), 9)) }
    }

    /**
     * نسأل النواة مباشرة. أمر `ip` يستدعي bind() وهو ممنوع على التطبيقات في أندرويد الحديث،
     * أما الإرسال بلا bind فمسموح ما دام targetSdk ≤ 30.
     */
    private fun readKernel(iface: String): List<Neighbor> {
        val index = NetworkInterface.getByName(iface)?.index ?: return emptyList()
        val fd = Os.socket(AF_NETLINK, OsConstants.SOCK_DGRAM, NETLINK_ROUTE)
        try {
            val req = NeighborNetlink.request()
            Os.write(fd, req, 0, req.size)
            val out = ArrayList<Neighbor>()
            val buf = ByteArray(64 * 1024)
            val poll = StructPollfd().apply { this.fd = fd; events = OsConstants.POLLIN.toShort() }
            while (Os.poll(arrayOf(poll), 2_000) > 0) {
                val n = Os.read(fd, buf, 0, buf.size)
                if (n <= 0) break
                val reply = NeighborNetlink.parse(buf, n, index)
                out += reply.neighbors
                if (reply.finished) break
            }
            return out
        } finally {
            Os.close(fd)
        }
    }

    private fun readTable(iface: String): List<Neighbor> {
        val direct = runCatching { readKernel(iface) }.onFailure { Log.w("Guard", "netlink: $it") }.getOrDefault(emptyList())
        if (direct.isNotEmpty()) return direct
        val viaIp = runCatching {
            val p = ProcessBuilder("/system/bin/ip", "neigh", "show", "dev", iface).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader().use { it.readText() }
            p.waitFor()
            NeighborParser.parseIpNeigh(out)
        }.getOrDefault(emptyList())
        if (viaIp.isNotEmpty()) return viaIp
        // هواتف قديمة بلا أمر ip
        return runCatching {
            File("/proc/net/arp").readLines().drop(1).map { it.trim().split(Regex("\\s+")) }
                .filter { it.size >= 6 && it[5] == iface }
                .map { Neighbor(it[0], Mac.normalize(it[3]), if (it[2] == "0x2") NeighState.REACHABLE else NeighState.DEAD) }
        }.getOrDefault(emptyList())
    }
}
