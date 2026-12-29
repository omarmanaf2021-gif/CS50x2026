package com.home.routerguard

import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    private fun mac(i: Int) = "24:00:00:00:00:%02X".format(i)
    private val known = (1..9).associate { mac(it) to Device(mac(it), "d$it") }
    private val min = 60_000L
    private val t0 = 1_800_000_000_000L

    /** يحاكي سلسلة فحوص بفاصل دقيقة ويعيد نتيجة كل فحص. */
    private fun run(vararg scans: Set<Int>, rules: Rules = Rules(), devices: Map<String, Device> = known, alarms: Boolean = true): List<StepResult> {
        var st = GuardState()
        return scans.mapIndexed { i, s ->
            Guard.step(st, s.associate { mac(it) to "192.168.0.$it" }, null, t0 + i * min, devices, rules, alarms).also { st = it.state }
        }
    }
    private fun set(r: IntRange) = r.toSet()

    @Test fun sevenIsQuietEightRingsOnce() {
        val r = run(set(1..7), set(1..8), set(1..8), set(1..8))
        assertTrue(r[0].alarm.isEmpty)
        assertEquals(8, r[1].alarm.overCount)
        assertTrue(r[2].alarm.isEmpty); assertTrue(r[3].alarm.isEmpty)
    }

    @Test fun swapDoesNotRing() {
        // 7 غادر و8 دخل: العدد الحقيقي ما زال 7
        val swapped = set(1..6) + 8
        assertTrue(run(set(1..7), swapped, swapped, swapped, swapped, swapped).all { it.alarm.isEmpty })
    }

    @Test fun flickeringSleepersStillRing() {
        // ثمانية موجودون فعلاً لكن واحداً مختلفاً نائم في كل فحص
        val r = run(set(1..7), set(2..8), set(1..8) - 3, set(1..8) - 4, set(1..8) - 5, set(1..8) - 6)
        assertEquals(1, r.count { it.alarm.overCount > 0 })
    }

    @Test fun rearmsAfterFiveMinutesBelowLimit() {
        val low = Array(9) { set(1..6) }
        val r = run(set(1..8), *low, set(1..8))
        assertEquals(8, r.last().alarm.overCount)
        val soon = run(set(1..8), set(1..6), set(1..6), set(1..6), set(1..8))
        assertTrue(soon.last().alarm.isEmpty)
    }

    @Test fun repeatReminder() {
        val r = run(*Array(11) { set(1..8) }, rules = Rules(repeatMin = 5))
        assertEquals(listOf(0, 5, 10), r.indices.filter { r[it].alarm.overCount > 0 })
    }

    @Test fun strangerRingsOnceAndAgainAfterLongAbsence() {
        val r = run(setOf(1), setOf(1, 200), setOf(1, 200), setOf(1), setOf(1, 200))
        assertEquals(listOf(mac(200)), r[1].alarm.strangers.map { it.mac })
        assertEquals(1, r.count { !it.alarm.isEmpty })
        val long = run(setOf(1, 200), *Array(31) { setOf(1) }, setOf(1, 200))
        assertEquals(1, long.last().alarm.strangers.size)
    }

    @Test fun uncountedAndSwitches() {
        val d = known + (mac(8) to Device(mac(8), "tv", counted = false))
        assertTrue(run(set(1..8), devices = d).single().alarm.isEmpty)
        assertEquals(8, run(set(1..9), devices = d).single().alarm.overCount)
        assertTrue(run(set(1..8) + 200, rules = Rules(limitAlarm = false, strangerAlarm = false)).single().alarm.isEmpty)
        assertEquals(8, run(set(1..7) + 200).single().alarm.overCount) // الغريب يُحسب
    }

    @Test fun manualScanNeverConsumesAlarm() {
        val r = run(set(1..8) + 200, alarms = false)
        assertTrue(r[0].alarm.isEmpty)
        val n = Guard.step(r[0].state, (set(1..8) + 200).associate { mac(it) to "" }, null, t0 + min, known, Rules(), true)
        assertEquals(9, n.alarm.overCount); assertEquals(1, n.alarm.strangers.size)
    }

    @Test fun selfIsNeverStranger() {
        val s = Guard.step(GuardState(), mapOf(mac(99) to "x"), mac(99), t0, known, Rules(), true)
        assertTrue(s.alarm.isEmpty); assertEquals(1, Guard.countOf(s.state.present.values, known))
    }

    @Test fun selfWithFlickeringMacIsCountedOnce() {
        var st = GuardState()
        // ماك ظاهر، ثم مخفي، ثم ظاهر، ثم المستخدم اختار اسماً آخر لهاتفه
        for ((i, self) in listOf(mac(1), Guard.SELF_UNKNOWN, mac(1), mac(3), Guard.SELF_UNKNOWN).withIndex()) {
            val r = Guard.step(st, mapOf(self to "me", mac(2) to "x"), self, t0 + i * min, known, Rules(), true)
            st = r.state
            assertEquals("scan $i", 2, st.present.size)
            assertEquals(1, st.present.values.count { it.self })
            assertEquals(if (i == 0) 2 else 0, r.joined.size)
        }
        assertTrue(mac(3) in st.present)
        val first = Guard.step(GuardState(), mapOf(Guard.SELF_UNKNOWN to "me"), Guard.SELF_UNKNOWN, t0, known, Rules(), true).state
        assertEquals(setOf(mac(1)), Guard.step(first, mapOf(mac(1) to "me"), mac(1), t0 + min, known, Rules(), true).state.present.keys)
    }

    @Test fun liveTrackingLeavesInAMinuteAndReturnsAtOnce() {
        var st = GuardState()
        fun at(sec: Int, vararg on: Int, age: Map<Int, Long> = emptyMap(), wait: Set<Int> = emptySet()) =
            Guard.step(st, on.associate { mac(it) to "192.168.0.$it" }, null, t0 + sec * 1000L, known, Rules(), true,
                age.mapKeys { mac(it.key) }) { m -> wait.any { mac(it) == m } }.also { st = it.state }
        at(0, 1, 2)
        // غادر عند الثانية 0، لكن النواة ما زالت تحسبه موجوداً حتى 40: العمر الحقيقي يكشف ذلك
        at(40, 1, 2, age = mapOf(2 to 40_000L))
        assertTrue(at(50, 1, wait = setOf(2)).left.isEmpty())   // لم يُحسم
        assertEquals(0, st.present.getValue(mac(2)).misses)
        assertTrue(at(56, 1).left.isEmpty())                     // غياب أول
        assertEquals(listOf(mac(2)), at(62, 1).left.map { it.mac }) // غياب ثانٍ بعد دقيقة من آخر رد
        assertEquals(listOf(mac(2)), at(70, 1, 2).joined.map { it.mac }) // عودة فورية
    }

    @Test fun leaveDelayIsRespected() {
        val r = run(setOf(1, 2), setOf(1), setOf(1), setOf(1), setOf(1), rules = Rules(leaveMs = 180_000))
        assertEquals(listOf(0, 0, 0, 1, 0), r.map { it.left.size })
    }

    @Test fun guardedDevicesCannotBeCut() {
        val list = DeviceList.parse("${mac(1)} سالم [محمي]\n${mac(2)} تلفاز [لا يُحسب] [محمي]\n${mac(3)} هدى")
        assertEquals(listOf(true, true, false), list.map { it.guarded })
        assertEquals(listOf("سالم", "تلفاز", "هدى"), list.map { it.name })
        assertEquals(list, DeviceList.parse(DeviceList.format(list)))
        // بيانات قديمة بلا علامة الحماية، وجوال محمي سُجّل من جديد بماك آخر
        val old = list.map { it.copy(guarded = false) } + Device(mac(4), "سالم")
        val st = AppState(Settings(selfMac = mac(5), homeRouterMac = mac(6)), old, locked = list.filter { it.guarded })
        assertEquals(listOf(false, false, true, false, false, false, true), (1..7).map { st.canCut(mac(it)) })
        assertFalse(st.canCut(Guard.SELF_UNKNOWN))
    }

    @Test fun leavesAfterTwoMissesAndGapResets() {
        val r = run(setOf(1, 2), setOf(1), setOf(1), setOf(1))
        assertEquals(listOf(0, 0, 1, 0), r.map { it.left.size })
        assertEquals(LastSeen("192.168.0.2", t0), r.last().state.lastKnown[mac(2)])
        val g = Guard.step(r[0].state, mapOf(mac(1) to ""), null, t0 + 3_600_000, known, Rules(), true)
        assertEquals(setOf(mac(1)), g.state.present.keys); assertTrue(g.left.isEmpty())
    }

    @Test fun parsesNeighborTable() {
        val n = NeighborParser.parseIpNeigh(
            """
            192.168.0.1 dev wlan0 lladdr 50:c7:bf:00:00:01 router REACHABLE
            192.168.0.7 dev wlan0 lladdr e4:1a:2b:3c:4d:04 STALE
            192.168.0.8 dev wlan0  FAILED
            192.168.0.9 dev wlan0 lladdr 00:1A:2B:00:00:01 used 0/0/0 probes 1 PROBE
            fe80::1 dev wlan0 lladdr 50:c7:bf:00:00:01 REACHABLE
            Cannot bind netlink socket: Permission denied
            """.trimIndent()
        )
        assertEquals(4, n.size)
        assertEquals(Neighbor("192.168.0.1", "50:C7:BF:00:00:01", NeighState.REACHABLE), n[0])
        assertEquals(listOf(NeighState.WAITING, NeighState.DEAD, NeighState.WAITING), n.drop(1).map { it.state })
    }

    @Test fun parsesNetlinkReply() {
        fun msg(ifIndex: Int, state: Int, ip: List<Int>, mac: List<Int>?): ByteArray {
            val b = java.nio.ByteBuffer.allocate(28 + 8 + if (mac == null) 0 else 32).order(java.nio.ByteOrder.nativeOrder())
            b.putInt(b.capacity()).putShort(28).putShort(2).putInt(1).putInt(0)
            b.put(2).put(0).putShort(0).putInt(ifIndex).putShort(state.toShort()).put(0).put(1)
            b.putShort(8).putShort(1); ip.forEach { b.put(it.toByte()) }
            if (mac != null) { b.putShort(10).putShort(2); mac.forEach { b.put(it.toByte()) }; b.putShort(0); b.putShort(20).putShort(3).putInt(1234) }
            return b.array()
        }
        val m = listOf(0xE4, 0x1A, 0x2B, 0x3C, 0x4D, 0x04)
        val done = java.nio.ByteBuffer.allocate(20).order(java.nio.ByteOrder.nativeOrder()).putInt(20).putShort(3).array()
        val data = msg(7, 2, listOf(192, 168, 0, 5), m) + msg(7, 4, listOf(192, 168, 0, 6), m) +
            msg(7, 0x20, listOf(192, 168, 0, 7), null) + msg(3, 2, listOf(10, 0, 0, 1), m) + done
        val r = NeighborNetlink.parse(data, data.size, 7)
        assertTrue(r.finished)
        assertEquals(listOf("192.168.0.5" to NeighState.REACHABLE, "192.168.0.6" to NeighState.WAITING, "192.168.0.7" to NeighState.DEAD), r.neighbors.map { it.ip to it.state })
        assertEquals("E4:1A:2B:3C:4D:04", r.neighbors[0].mac)
        assertEquals(12_340L, r.neighbors[0].ageMs)
        assertFalse(NeighborNetlink.parse(data, 50, 7).finished) // رسالة مبتورة لا تُسقط التطبيق
    }

    @Test fun macExtraction() {
        assertEquals("00:1A:2B:3C:4D:03", Mac.normalize(" 00-1a-2b-3c-4d-03 "))
        assertNull(Mac.normalize("00:1a:2b:3c:4d")); assertNull(Mac.normalize("ff:ff:ff:ff:ff:ff"))
        assertEquals(
            listOf("00:1A:2B:3C:4D:03", "E4:1A:2B:3C:4D:04"),
            Mac.findAll("<td>00:1a:2b:3c:4d:03</td> x E4-1A-2B-3C-4D-04,00-1A-2B-3C-4D-03 00:00:00:00:00:00 1:22:33 2024-10-11"),
        )
        assertTrue(Mac.isRandom("DA:11:22:33:44:55")); assertFalse(Mac.isRandom("E4:1A:2B:3C:4D:04"))
    }

    @Test fun deviceListAcceptsTwoLineAndOneLineFormats() {
        val l = DeviceList.parse("00:1A:2B:00:00:01\nأحمد\n00:1A:2B:00:00:02 \nسالم\n00:1a:2b:3c:4d:03 نورة\n00:1A:2B:00:00:05 لابتوب [لا يُحسب]")
        assertEquals(listOf("أحمد", "سالم", "نورة", "لابتوب"), l.map { it.name })
        assertEquals(listOf(true, true, true, false), l.map { it.counted })
        assertEquals(l, DeviceList.parse(DeviceList.format(l)))
    }

    @Test fun subnet() {
        val h = Subnet.hosts("192.168.0.20", 24)
        assertEquals(253, h.size); assertTrue("192.168.0.1" in h); assertFalse("192.168.0.20" in h); assertFalse("192.168.0.255" in h)
        assertEquals(253, Subnet.hosts("10.0.5.9", 16).size)
        assertTrue(Subnet.contains("192.168.0.20", 24, "192.168.0.1")); assertFalse(Subnet.contains("192.168.1.20", 24, "192.168.0.1"))
    }
}
