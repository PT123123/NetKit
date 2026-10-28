package com.netkit.tools.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 子网计算的纯函数门。这些数字直接决定 IP 信息页与路由器页显示的掩码/广播/网关，
 * 在真机上没法逐个网段试，所以在 JVM 里全部钉死。
 */
class LocalNetInfoTest {

    // ---------- 前缀 → 掩码 ----------

    @Test
    fun prefixToMaskCoversTheCommonCases() {
        assertEquals("0.0.0.0", LocalNetInfo.prefixToMask(0))
        assertEquals("128.0.0.0", LocalNetInfo.prefixToMask(1))
        assertEquals("255.255.255.0", LocalNetInfo.prefixToMask(24))
        assertEquals("255.255.255.128", LocalNetInfo.prefixToMask(25))
        assertEquals("255.255.255.255", LocalNetInfo.prefixToMask(32))
    }

    @Test
    fun everyPrefixRoundTripsThroughMask() {
        for (p in 0..32) {
            assertEquals("前缀 $p 转掩码后应能转回自身", p, LocalNetInfo.maskToPrefix(LocalNetInfo.prefixToMask(p)))
        }
    }

    /** control：越界的前缀不许抛，只能回 MISSING。 */
    @Test
    fun outOfRangePrefixReturnsMissingInsteadOfThrowing() {
        assertEquals("--", LocalNetInfo.prefixToMask(33))
        assertEquals("--", LocalNetInfo.prefixToMask(-1))
    }

    // ---------- 掩码 → 前缀 ----------

    @Test
    fun maskToPrefixReadsLegalMasks() {
        assertEquals(16, LocalNetInfo.maskToPrefix("255.255.0.0"))
        assertEquals(24, LocalNetInfo.maskToPrefix("255.255.255.0"))
        assertEquals(30, LocalNetInfo.maskToPrefix("255.255.255.252"))
        assertEquals(0, LocalNetInfo.maskToPrefix("0.0.0.0"))
    }

    /** control：255.0.255.0 是「 holes 掩码」，不是合法子网掩码，必须判 null 而不是硬凑一个前缀。 */
    @Test
    fun nonContiguousMaskIsRejected() {
        assertNull(LocalNetInfo.maskToPrefix("255.0.255.0"))
        assertNull(LocalNetInfo.maskToPrefix("255.255.0.255"))
    }

    /** control：脏输入（含 MISSING 自身）不能抛异常。 */
    @Test
    fun malformedMaskIsRejected() {
        assertNull(LocalNetInfo.maskToPrefix("--"))
        assertNull(LocalNetInfo.maskToPrefix("255.255.255"))
        assertNull(LocalNetInfo.maskToPrefix("255.255.255.256"))
        assertNull(LocalNetInfo.maskToPrefix("abc.def.ghi.jkl"))
    }

    // ---------- 广播地址 ----------

    @Test
    fun broadcastFillsTheHostBits() {
        assertEquals("192.168.1.255", LocalNetInfo.broadcastOf("192.168.1.23", 24))
        assertEquals("192.168.255.255", LocalNetInfo.broadcastOf("192.168.1.23", 16))
        assertEquals("10.0.0.3", LocalNetInfo.broadcastOf("10.0.0.1", 30))
        assertEquals("192.168.1.23", LocalNetInfo.broadcastOf("192.168.1.23", 32))
        assertEquals("192.168.1.255", LocalNetInfo.broadcastOf("192.168.1.255", 24))
    }

    /** control：网络位以下的地址要归到同一网络，192.168.1.0/24 与 192.168.1.23/24 广播一致。 */
    @Test
    fun broadcastIgnoresAlreadyNetworkAddress() {
        assertEquals(
            LocalNetInfo.broadcastOf("192.168.1.23", 24),
            LocalNetInfo.broadcastOf("192.168.1.0", 24)
        )
    }

    @Test
    fun broadcastRejectsDirtyInput() {
        assertEquals("--", LocalNetInfo.broadcastOf("--", 24))
        assertEquals("--", LocalNetInfo.broadcastOf("192.168.1.1", 33))
    }

    // ---------- dhcpInfo 的小端整型 ----------

    /**
     * control：同一串整型按「大端」读会得到 10.1.168.192 这种错值，
     * 证明小端解析这一步确实改变结果，而不是蒙对的。
     */
    @Test
    fun dhcpIntIsLittleEndian() {
        val raw = 0x0A01A8C0 // 192.168.1.10
        assertEquals("192.168.1.10", LocalNetInfo.dhcpIntToDotted(raw))
        assertEquals("10.1.168.192", bigEndianReading(raw))
    }

    @Test
    fun dhcpIntHandlesGatewayAndZero() {
        assertEquals("192.168.1.1", LocalNetInfo.dhcpIntToDotted(0x0101A8C0))
        assertEquals("255.255.255.0", LocalNetInfo.dhcpIntToDotted(0x00FFFFFF))
        assertEquals("--", LocalNetInfo.dhcpIntToDotted(0))
    }

    private fun bigEndianReading(raw: Int): String =
        "${(raw shr 24) and 0xFF}.${(raw shr 16) and 0xFF}.${(raw shr 8) and 0xFF}.${raw and 0xFF}"

    // ---------- 网关/掩码联动的真实例子 ----------

    @Test
    fun typicalHomeRouterLink() {
        val mask = LocalNetInfo.prefixToMask(24)
        assertEquals("255.255.255.0", mask)
        assertEquals(24, LocalNetInfo.maskToPrefix(mask))
        assertEquals("192.168.1.255", LocalNetInfo.broadcastOf("192.168.1.66", 24))
        assertEquals("192.168.1.1", LocalNetInfo.dhcpIntToDotted(0x0101A8C0))
    }

    // ---------- ROM 不给的读数 ----------

    /** control：Android 10+ 的伪装 MAC 不能当真地址显示，也不能说成「需定位权限」。 */
    @Test
    fun fakeMacIsLabeledInsteadOfShownAsData() {
        assertEquals("系统给出的是伪装地址", LocalNetInfo.bssidLabel("02:00:00:00:00:00"))
        assertEquals("AA:BB:CC:DD:EE:FF", LocalNetInfo.bssidLabel("AA:BB:CC:DD:EE:FF"))
        assertEquals("--", LocalNetInfo.bssidLabel("00:00:00:00:00:00"))
        assertEquals("--", LocalNetInfo.bssidLabel(null))
        assertEquals("--", LocalNetInfo.bssidLabel(""))
    }

    /** MTU 缺数时要有原因，不能只剩一个 --。 */
    @Test
    fun mtuTextExplainsWhyItIsAbsent() {
        assertEquals("1500 字节", snapshot(mtu = 1500).mtuText)
        assertEquals("系统未给出", snapshot(mtu = 0).mtuText)
    }

    private fun snapshot(mtu: Int) = LinkSnapshot(
        transport = "WiFi", iface = "wlan0", ipv4 = "192.168.1.23", prefix = 24,
        mask = "255.255.255.0", broadcast = "192.168.1.255", gateway = "192.168.1.1",
        dns = listOf("192.168.1.1"), mtu = mtu,
        wifi = WifiLink(true, "home", "AA:BB:CC:DD:EE:FF", "WPA2-PSK", 5745, -54, 720)
    )
}
