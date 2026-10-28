package com.netkit.tools.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * 公网侧读数。三家接口都是免密钥的公开服务，按「字段最全 → 备份 → 只剩 IP」的顺序依次尝试，
 * 每一家失败都会在 notes 里留一条人话说明，界面上能看到到底是哪一环没通。
 */
data class PublicIpInfo(
    val ip: String,
    val isp: String,
    val asn: String,
    val country: String,
    val region: String,
    val city: String,
    val lat: String,
    val lon: String,
    val timezone: String,
    val source: String
) {
    val location: String get() = listOf(country, region, city).filter { it.isNotBlank() }.joinToString(" · ")
    val latLon: String get() = if (lat.isBlank() || lon.isBlank()) "" else "$lat, $lon"
}

/** info 为 null 表示三家都没通；notes 永远逐条列出失败原因。 */
data class PublicIpQuery(val info: PublicIpInfo?, val notes: List<String>)

object PublicIpClient {

    private const val TIMEOUT_MS = 8000

    private data class Source(val name: String, val url: String)

    /** 本机实测三家都通；ipify / speed.cloudflare.com/meta 在国内网络分别被重置和返回空对象，已排除。 */
    private val SOURCES = listOf(
        Source("ipinfo.io", "https://ipinfo.io/json"),
        Source("ip.sb", "https://api-ipv4.ip.sb/geoip"),
        Source("ipip.net", "https://myip.ipip.net")
    )

    suspend fun query(): PublicIpQuery = withContext(Dispatchers.IO) {
        val notes = mutableListOf<String>()
        for (src in SOURCES) {
            val body = try {
                get(src.url)
            } catch (e: Exception) {
                notes += "${src.name}：请求失败（${e.javaClass.simpleName} ${e.message ?: "无说明"}）"
                continue
            }
            val info = try {
                parse(src.name, body)
            } catch (e: Exception) {
                notes += "${src.name}：返回内容读不懂（${e.message ?: e.javaClass.simpleName}）"
                null
            }
            if (info == null) {
                notes += "${src.name}：没给出 IP，换下一家"
                continue
            }
            if (notes.isNotEmpty()) notes += "前面 ${notes.size} 家没走通，这次用的是 ${info.source}"
            return@withContext PublicIpQuery(info, notes)
        }
        PublicIpQuery(null, notes)
    }

    private fun get(url: String): String {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = TIMEOUT_MS
        conn.readTimeout = TIMEOUT_MS
        conn.setRequestProperty("User-Agent", "NetKit/1.0")
        conn.setRequestProperty("Accept", "application/json, text/plain")
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() } ?: ""
            if (code !in 200..299) error("HTTP $code ${conn.responseMessage.orEmpty()}")
            body
        } finally {
            conn.disconnect()
        }
    }

    /** 先按 JSON 走，只有 ipip.net 返回一行中文文本。 */
    private fun parse(name: String, body: String): PublicIpInfo? = when (name) {
        "ipinfo.io" -> parseIpinfo(body)
        "ip.sb" -> parseIpSb(body)
        else -> parseIpip(body)
    }

    internal fun parseIpinfo(body: String): PublicIpInfo? {
        val o = JSONObject(body)
        val ip = o.optStringOrBlank("ip")
        if (ip.isBlank()) return null
        val org = o.optStringOrBlank("org")            // "AS17622 China Unicom Guangzhou network"
        val loc = o.optStringOrBlank("loc").split(",")  // "23.1167,113.2500"
        return PublicIpInfo(
            ip = ip,
            isp = org.replaceFirst(Regex("^AS\\d+\\s*"), ""),
            asn = Regex("^AS\\d+").find(org)?.value ?: "",
            country = o.optStringOrBlank("country"),
            region = o.optStringOrBlank("region"),
            city = o.optStringOrBlank("city"),
            lat = loc.getOrElse(0) { "" },
            lon = loc.getOrElse(1) { "" },
            timezone = o.optStringOrBlank("timezone"),
            source = "ipinfo.io"
        )
    }

    internal fun parseIpSb(body: String): PublicIpInfo? {
        val o = JSONObject(body)
        val ip = o.optStringOrBlank("ip")
        if (ip.isBlank()) return null
        val asn = o.optLong("asn")
        return PublicIpInfo(
            ip = ip,
            isp = o.optStringOrBlank("isp").ifBlank { o.optStringOrBlank("asn_organization") },
            asn = if (asn > 0) "AS$asn" else "",
            country = o.optStringOrBlank("country_code").ifBlank { o.optStringOrBlank("country") },
            region = o.optStringOrBlank("region"),
            city = o.optStringOrBlank("city"),
            lat = if (o.has("latitude")) o.optDouble("latitude").toString() else "",
            lon = if (o.has("longitude")) o.optDouble("longitude").toString() else "",
            timezone = o.optStringOrBlank("timezone"),
            source = "ip.sb"
        )
    }

    /** 一行中文，形如 `当前 IP：203.0.113.61  来自于：中国 广东 广州  联通`（IP 用的是 RFC 5737 文档地址）。 */
    internal fun parseIpip(body: String): PublicIpInfo? {
        val ip = Regex("IP[：:]\\s*([0-9]{1,3}(?:\\.[0-9]{1,3}){3})").find(body)?.groupValues?.get(1)
            ?: return null
        val place = Regex("来自[于]?[：:]\\s*(.+)").find(body)?.groupValues?.get(1)?.trim().orEmpty()
        val parts = place.split(Regex("\\s+")).filter { it.isNotBlank() }
        return PublicIpInfo(
            ip = ip,
            isp = parts.lastOrNull().orEmpty(),
            asn = "",
            country = parts.getOrElse(0) { "" },
            region = parts.getOrElse(1) { "" },
            city = parts.getOrElse(2) { "" },
            lat = "",
            lon = "",
            timezone = "",
            source = "ipip.net"
        )
    }

    private fun JSONObject.optStringOrBlank(key: String): String = opt(key)?.let {
        if (it is String) it.trim() else it.toString()
    }?.takeIf { it != "null" }.orEmpty()
}
