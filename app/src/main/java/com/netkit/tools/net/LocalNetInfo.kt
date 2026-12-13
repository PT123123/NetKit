package com.netkit.tools.net

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import java.io.File
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.NetworkInterface

/**
 * 本机链路读数：内网 IP、掩码、广播、网关、DNS、网卡，以及当前 WiFi 连接的 SSID/BSSID。
 * 只用 ACCESS_NETWORK_STATE + ACCESS_WIFI_STATE 两颗装机即给的权限。
 */
data class LinkSnapshot(
    val transport: String,
    val iface: String,
    val ipv4: String,
    val prefix: Int,
    val mask: String,
    val broadcast: String,
    val gateway: String,
    val dns: List<String>,
    val mtu: Int,
    val wifi: WifiLink,
    val ipv6: List<Ipv6Link> = emptyList()
) {
    val hasGateway: Boolean get() = gateway != LocalNetInfo.MISSING

    /** MTU 一格不许留空符号：读到就报数，读不到就说是谁没给。 */
    val mtuText: String get() = if (mtu > 0) "$mtu 字节" else "系统未给出"
}

data class Ipv6Link(val address: String, val prefix: Int, val scope: String)

data class WifiLink(
    val connected: Boolean,
    val ssid: String,
    val bssid: String,
    val security: String,
    val frequency: Int,
    val rssi: Int,
    val linkSpeed: Int
)

object LocalNetInfo {

    const val MISSING = "--"
    private const val UNKNOWN_SSID = "<unknown ssid>"
    private const val MASKED = "已打码（需定位权限）"
    private const val FAKE_LABELED = "系统给出的是伪装地址"

    /** Android 10 起，非特权应用读到的 BSSID 一律被打成这颗随机 MAC。 */
    const val FAKE_MAC = "02:00:00:00:00:00"

    /** 路由器 MAC 一格的读数：真 MAC 原样显示，伪装/全零交代原因。 */
    fun bssidLabel(bssid: String?): String = when {
        bssid.isNullOrBlank() || bssid == "00:00:00:00:00:00" -> MISSING
        bssid == FAKE_MAC -> FAKE_LABELED
        else -> bssid
    }

    /** IPv4 点分十进制 → 32 位无符号值；非法输入返回 null。 */
    private fun parseIp(ip: String): Long? {
        val parts = ip.split(".")
        if (parts.size != 4) return null
        var v = 0L
        for (p in parts) {
            val n = p.toIntOrNull() ?: return null
            if (n !in 0..255) return null
            v = (v shl 8) or n.toLong()
        }
        return v
    }

    /** 前缀长度转点分掩码；越界返回 MISSING。 */
    fun prefixToMask(prefix: Int): String =
        if (prefix !in 0..32) MISSING else longToIp(maskOf(prefix))

    /** 点分掩码转前缀长度；非连续掩码（如 255.0.255.0）不是合法子网掩码，返回 null。 */
    fun maskToPrefix(mask: String): Int? {
        val v = parseIp(mask) ?: return null
        val hostBits = v.inv() and 0xFFFFFFFFL
        if (hostBits and (hostBits + 1L) != 0L) return null
        return java.lang.Long.bitCount(v)
    }

    /** 网络地址 + 主机位全 1 = 广播地址。 */
    fun broadcastOf(ip: String, prefix: Int): String {
        val v = parseIp(ip) ?: return MISSING
        if (prefix !in 0..32) return MISSING
        val mask = maskOf(prefix)
        return longToIp((v and mask) or (mask.inv() and 0xFFFFFFFFL))
    }

    /** dhcpInfo 里的整型地址是小端字节序：最低字节是第一个八位组。 */
    fun dhcpIntToDotted(raw: Int): String {
        if (raw == 0) return MISSING
        val b0 = raw and 0xFF
        val b1 = (raw ushr 8) and 0xFF
        val b2 = (raw ushr 16) and 0xFF
        val b3 = (raw ushr 24) and 0xFF
        return "$b0.$b1.$b2.$b3"
    }

    fun longToIp(v: Long): String =
        "${(v shr 24) and 0xFF}.${(v shr 16) and 0xFF}.${(v shr 8) and 0xFF}.${v and 0xFF}"

    private fun maskOf(prefix: Int): Long =
        if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL

    // ---------- 采集 ----------

    fun read(ctx: Context): LinkSnapshot {
        val app = ctx.applicationContext
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val wm = app.getSystemService(Context.WIFI_SERVICE) as? WifiManager

        val active = cm?.activeNetwork
        val lp = active?.let { cm.getLinkProperties(it) }
        val caps = active?.let { cm.getNetworkCapabilities(it) }

        val link4 = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }
        val ipv6Links = lp?.linkAddresses.orEmpty()
            .mapNotNull { link ->
                val address = link.address as? Inet6Address ?: return@mapNotNull null
                Ipv6Link(address.hostAddress.orEmpty().substringBefore('%'), link.prefixLength, ipv6Scope(address))
            }
            .ifEmpty { fromNetworkInterfaceIpv6() }
        var ipv4 = (link4?.address as? Inet4Address)?.hostAddress
        var prefix = link4?.prefixLength ?: -1
        var gateway: String? = lp?.routes?.firstOrNull { it.isDefaultRoute }?.gateway?.hostAddress
        var dns = lp?.dnsServers?.mapNotNull { it.hostAddress } ?: emptyList()
        // getMtu() 要 API 29；8.0–8.1 上这一格就留空
        val mtu = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) (lp?.mtu ?: 0) else 0
        var iface = lp?.interfaceName

        if (ipv4 == null) {
            val fallback = fromNetworkInterface()
            ipv4 = fallback?.first
            if (prefix < 0) prefix = fallback?.second ?: -1
            iface = iface ?: fallback?.third
        }

        // 再兜一层：dhcpInfo 在 WiFi 场景能给出网关/掩码/DNS
        @Suppress("DEPRECATION")
        val dhcp = try {
            wm?.dhcpInfo
        } catch (_: Exception) {
            null
        }
        if (gateway.isNullOrEmpty()) gateway = dhcp?.gateway?.let { dhcpIntToDotted(it) }
        if (prefix < 0) prefix = dhcp?.netmask?.let { maskToPrefix(dhcpIntToDotted(it)) } ?: -1
        if (dns.isEmpty()) {
            dns = listOf(dhcp?.dns1, dhcp?.dns2)
                .filterNotNull()
                .map { dhcpIntToDotted(it) }
                .filter { it != MISSING }
        }

        val maskLine = if (prefix in 0..32) prefixToMask(prefix) else MISSING
        val broadcast = if (ipv4 != null && prefix in 0..32) broadcastOf(ipv4, prefix) else MISSING
        val finalIface = iface ?: MISSING
        // 有些 ROM（这台联想平板就是）LinkProperties 里 mtu 恒 0，sysfs 还能读到真数
        val finalMtu = if (mtu > 0) mtu else sysfsMtu(finalIface)

        return LinkSnapshot(
            transport = transportName(caps),
            iface = finalIface,
            ipv4 = ipv4 ?: MISSING,
            prefix = prefix,
            mask = maskLine,
            broadcast = broadcast,
            gateway = gateway?.takeIf { it.isNotBlank() && it != MISSING } ?: MISSING,
            dns = dns,
            mtu = finalMtu,
            wifi = readWifi(wm),
            ipv6 = ipv6Links
        )
    }

    private fun ipv6Scope(address: Inet6Address): String {
        val bytes = address.address
        return when {
            address.isLoopbackAddress -> "回环"
            address.isLinkLocalAddress -> "链路本地"
            (bytes[0].toInt() and 0xfe) == 0xfc -> "唯一本地（ULA）"
            address.isSiteLocalAddress -> "站点本地"
            else -> "全局"
        }
    }

    private fun fromNetworkInterfaceIpv6(): List<Ipv6Link> = try {
        NetworkInterface.getNetworkInterfaces().asSequence()
            .filter { it.isUp && !it.isLoopback }
            .flatMap { nif -> nif.interfaceAddresses.asSequence() }
            .mapNotNull { ia ->
                val address = ia.address as? Inet6Address ?: return@mapNotNull null
                Ipv6Link(address.hostAddress.orEmpty().substringBefore('%'), ia.networkPrefixLength.toInt(), ipv6Scope(address))
            }
            .distinctBy { it.address }
            .toList()
    } catch (_: Exception) {
        emptyList()
    }

    /** /sys/class/net/<网卡>/mtu；SELinux 挡住或网卡名未知时返回 0。 */
    private fun sysfsMtu(iface: String): Int {
        if (iface == MISSING) return 0
        return try {
            File("/sys/class/net/$iface/mtu").readText().trim().toIntOrNull() ?: 0
        } catch (_: Exception) {
            0
        }
    }

    /** @return Triple(内网 IPv4, 前缀长度, 网卡名) */
    private fun fromNetworkInterface(): Triple<String, Int, String>? {
        return try {
            for (nif in NetworkInterface.getNetworkInterfaces()) {
                if (!nif.isUp || nif.isLoopback) continue
                for (ia in nif.interfaceAddresses) {
                    val addr = ia.address as? Inet4Address ?: continue
                    if (!addr.isSiteLocalAddress) continue
                    return Triple(addr.hostAddress, ia.networkPrefixLength.toInt(), nif.name)
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }

    private fun transportName(caps: NetworkCapabilities?): String = when {
        caps == null -> "无活动网络"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WiFi"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "以太网"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "蜂窝"
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        else -> "其他"
    }

    private fun readWifi(wm: WifiManager?): WifiLink {
        @Suppress("DEPRECATION")
        val info: WifiInfo? = try {
            wm?.connectionInfo
        } catch (_: Exception) {
            null
        }
        val raw = info?.ssid?.trim('"') ?: ""
        val ssid = when {
            info == null || raw.isEmpty() -> MISSING
            raw == UNKNOWN_SSID -> MASKED
            else -> raw
        }
        return WifiLink(
            connected = info != null && info.networkId != -1,
            ssid = ssid,
            bssid = bssidLabel(info?.bssid),
            security = securityName(info),
            frequency = info?.frequency ?: 0,
            rssi = info?.rssi ?: 0,
            linkSpeed = info?.linkSpeed ?: 0
        )
    }

    /** 加密方式只有 Android 12 起才读得到；更早的系统如实标注读不到。 */
    private fun securityName(info: WifiInfo?): String {
        if (info == null) return MISSING
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return "需 Android 12+"
        return when (info.currentSecurityType) {
            WifiInfo.SECURITY_TYPE_OPEN -> "开放"
            WifiInfo.SECURITY_TYPE_WEP -> "WEP"
            WifiInfo.SECURITY_TYPE_PSK -> "WPA2-PSK"
            WifiInfo.SECURITY_TYPE_EAP -> "WPA-企业"
            WifiInfo.SECURITY_TYPE_SAE -> "WPA3-SAE"
            WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE -> "WPA3-企业"
            WifiInfo.SECURITY_TYPE_EAP_WPA3_ENTERPRISE_192_BIT -> "WPA3-企业 192 位"
            WifiInfo.SECURITY_TYPE_OWE -> "增强开放（OWE）"
            WifiInfo.SECURITY_TYPE_WAPI_PSK -> "WAPI-PSK"
            WifiInfo.SECURITY_TYPE_WAPI_CERT -> "WAPI-证书"
            else -> "未知"
        }
    }
}
