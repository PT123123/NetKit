package com.netkit.tools.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xbill.DNS.DClass
import org.xbill.DNS.Message
import org.xbill.DNS.Name
import org.xbill.DNS.Rcode
import org.xbill.DNS.Record
import org.xbill.DNS.ResolverConfig
import org.xbill.DNS.Section
import org.xbill.DNS.SimpleResolver
import org.xbill.DNS.Type
import java.io.IOException
import java.net.Inet6Address
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.time.Duration
import java.util.Locale

object DnsClient {

    val TYPES = listOf("A", "AAAA", "CNAME", "MX", "NS", "TXT", "PTR", "SRV")
    val SERVERS = listOf(
        "系统默认",
        "223.5.5.5（阿里）",
        "119.29.29.29（腾讯）",
        "8.8.8.8（Google）",
        "1.1.1.1（Cloudflare）"
    )

    fun systemServer(): String? = try {
        ResolverConfig.getCurrentConfig()?.servers()
            ?.firstOrNull()?.address?.hostAddress
    } catch (_: Throwable) {
        null
    }

    private fun typeOf(name: String): Int = when (name) {
        "A" -> Type.A
        "AAAA" -> Type.AAAA
        "CNAME" -> Type.CNAME
        "MX" -> Type.MX
        "NS" -> Type.NS
        "TXT" -> Type.TXT
        "PTR" -> Type.PTR
        "SRV" -> Type.SRV
        else -> Type.A
    }

    /** IPv6 literal → nibble-reversed ip6.arpa name. Returns null for non-IPv6 input. */
    fun ipv6PtrName(address: String): String? {
        val literal = address.trim()
        if (!literal.contains(':')) return null
        return try {
            val parsed = InetAddress.getByName(literal) as? Inet6Address ?: return null
            parsed.address.reversedArray().joinToString("") { byte ->
                val value = byte.toInt() and 0xff
                "%x.%x".format(Locale.US, value and 0x0f, value ushr 4)
            } + ".ip6.arpa."
        } catch (_: Exception) {
            null
        }
    }

    suspend fun lookup(
        name: String,
        typeName: String,
        serverChoice: String,
        onLine: (String) -> Unit
    ): Unit = withContext(Dispatchers.IO) {
        val type = typeOf(typeName)
        var qname = name.trim()
        if (type == Type.PTR) {
            when {
                NetUtils.isIpv4(qname) -> {
                    val octets = qname.split(".")
                    qname = "${octets[3]}.${octets[2]}.${octets[1]}.${octets[0]}.in-addr.arpa."
                }
                qname.contains(':') -> qname = ipv6PtrName(qname)
                    ?: run {
                        onLine("无效的 IPv6 地址")
                        return@withContext
                    }
            }
        }

        val server = when {
            serverChoice == "系统默认" -> systemServer() ?: "223.5.5.5"
            serverChoice.contains("（") -> serverChoice.substringBefore("（")
            else -> serverChoice
        }
        onLine("查询 $qname（$typeName）@ $server")

        val response = try {
            val resolver = SimpleResolver(server)
            resolver.setTimeout(Duration.ofSeconds(4))
            val queryName = Name.fromString(if (qname.endsWith(".")) qname else "$qname.")
            resolver.send(Message.newQuery(Record.newRecord(queryName, type, DClass.IN)))
        } catch (e: SocketTimeoutException) {
            onLine("查询超时（4 秒），DNS 服务器未响应")
            return@withContext
        } catch (e: IOException) {
            onLine("网络错误：${e.message ?: e.javaClass.simpleName}")
            return@withContext
        } catch (e: Exception) {
            onLine("查询参数错误：${e.message ?: e.javaClass.simpleName}")
            return@withContext
        }

        when (response.header.rcode) {
            Rcode.NOERROR -> {
                val records = response.getSectionArray(Section.ANSWER)
                if (records.isEmpty()) {
                    onLine("查询成功，但没有该类型记录（NOERROR / NODATA）")
                } else {
                    onLine("共 ${records.size} 条记录：")
                    records.forEach { onLine("  $it") }
                }
            }
            Rcode.NXDOMAIN -> onLine("域名不存在（NXDOMAIN）")
            Rcode.REFUSED -> onLine("DNS 服务器拒绝了查询（REFUSED）")
            Rcode.SERVFAIL -> onLine("DNS 服务器处理失败（SERVFAIL）")
            else -> onLine("DNS 查询失败：${Rcode.string(response.header.rcode)}（RCODE ${response.header.rcode}）")
        }
    }
}
