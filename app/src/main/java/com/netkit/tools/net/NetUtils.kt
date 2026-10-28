package com.netkit.tools.net

import java.net.Inet4Address
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NetUtils {

    val COMMON_PORTS = linkedMapOf(
        21 to "ftp", 22 to "ssh", 23 to "telnet", 25 to "smtp", 53 to "dns",
        67 to "dhcp", 80 to "http", 110 to "pop3", 123 to "ntp", 139 to "netbios",
        143 to "imap", 161 to "snmp", 389 to "ldap", 443 to "https", 445 to "smb",
        465 to "smtps", 5555 to "adb", 587 to "smtp", 631 to "ipp", 993 to "imaps",
        995 to "pop3s", 1080 to "socks", 1433 to "mssql", 1900 to "upnp", 3306 to "mysql",
        3389 to "rdp", 5432 to "postgres", 6379 to "redis", 8080 to "http-alt",
        8443 to "https-alt", 9200 to "es", 27017 to "mongodb"
    )

    fun serviceName(port: Int): String = COMMON_PORTS[port] ?: ""

    fun isIpv4(s: String): Boolean =
        Regex("^\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}\\.\\d{1,3}$").matches(s)

    /** 取本机第一个站点内网 IPv4 地址 */
    fun localIpv4(): Inet4Address? {
        for (nif in NetworkInterface.getNetworkInterfaces()) {
            if (!nif.isUp || nif.isLoopback) continue
            for (addr in nif.inetAddresses) {
                if (addr is Inet4Address && addr.isSiteLocalAddress) return addr
            }
        }
        return null
    }

    /**
     * 输入 "192.168.1.0/24" 返回 1..254 的地址列表；
     * 输入单个 IP（如 "192.168.1.5"）返回其所在 /24 网段。
     */
    fun subnetHosts(input: String): List<String> {
        val base = input.substringBefore("/")
        if (!isIpv4(base)) throw IllegalArgumentException("无效地址: $input")
        val octets = base.split(".")
        val prefix = octets.take(3).joinToString(".")
        return (1..254).map { "$prefix.$it" }
    }

    /** 单个 IP 时返回其 /24 网段，否则原样解析 CIDR */
    fun discoverTargets(input: String): List<String> = subnetHosts(input)

    /**
     * 端口解析："common" 返回常用端口；支持 "1-1024" 与 "80,443,8080" 混合。
     */
    fun parsePorts(spec: String): List<Int> {
        val s = spec.trim().lowercase()
        if (s.isEmpty() || s == "common") return COMMON_PORTS.keys.sorted()
        val out = linkedSetOf<Int>()
        for (token in s.split(",", "，").map { it.trim() }.filter { it.isNotEmpty() }) {
            if (token.contains('-')) {
                val (a, b) = token.split("-", limit = 2).map { it.trim().toIntOrNull() }
                    .takeIf { it.size == 2 && it[0] != null && it[1] != null }
                    ?.let { it[0]!! to it[1]!! }
                    ?: throw IllegalArgumentException("无效端口区间: $token")
                val lo = minOf(a, b).coerceIn(1, 65535)
                val hi = maxOf(a, b).coerceIn(1, 65535)
                if (hi - lo > 8192) throw IllegalArgumentException("端口区间过大: $token（单次最多 8192）")
                (lo..hi).forEach { out.add(it) }
            } else {
                val p = token.toIntOrNull() ?: throw IllegalArgumentException("无效端口: $token")
                out.add(p.coerceIn(1, 65535))
            }
        }
        if (out.size > 8192) throw IllegalArgumentException("端口总数超过 8192")
        return out.sorted()
    }

    fun toHex(bytes: ByteArray, limit: Int = 256): String {
        val n = minOf(bytes.size, limit)
        val sb = StringBuilder()
        for (i in 0 until n) {
            if (i > 0) sb.append(' ')
            sb.append(String.format(Locale.US, "%02X", bytes[i]))
        }
        if (bytes.size > limit) sb.append(" …")
        return sb.toString()
    }

    fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(Regex("[^0-9a-fA-F]"), "")
        require(clean.length % 2 == 0) { "HEX 长度必须为偶数" }
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    fun ipToLong(ip: String): Long {
        val o = ip.split(".")
        if (o.size != 4) return Long.MAX_VALUE
        return ((o[0].toLong() and 0xFF) shl 24) or ((o[1].toLong() and 0xFF) shl 16) or
            ((o[2].toLong() and 0xFF) shl 8) or (o[3].toLong() and 0xFF)
    }

    fun nowHms(): String = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
}
