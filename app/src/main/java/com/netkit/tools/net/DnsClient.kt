package com.netkit.tools.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xbill.DNS.Lookup
import org.xbill.DNS.ResolverConfig
import org.xbill.DNS.SimpleResolver
import org.xbill.DNS.Type
import java.time.Duration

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

    suspend fun lookup(
        name: String,
        typeName: String,
        serverChoice: String,
        onLine: (String) -> Unit
    ): Unit = withContext(Dispatchers.IO) {
        val type = typeOf(typeName)
        var qname = name
        if (type == Type.PTR && NetUtils.isIpv4(name)) {
            val o = name.split(".")
            qname = "${o[3]}.${o[2]}.${o[1]}.${o[0]}.in-addr.arpa."
        }

        val server = when {
            serverChoice == "系统默认" -> systemServer() ?: "223.5.5.5"
            serverChoice.contains("（") -> serverChoice.substringBefore("（")
            else -> serverChoice
        }

        onLine("查询 $qname（$typeName）@ $server")
        val records = try {
            val resolver = SimpleResolver(server)
            resolver.setTimeout(Duration.ofSeconds(4))
            val lookup = Lookup(qname, type)
            lookup.setResolver(resolver)
            lookup.run()
        } catch (e: Throwable) {
            onLine("查询异常: ${e.message}")
            return@withContext
        }
        if (records == null) {
            onLine("查询失败（无记录或网络不可达）")
            return@withContext
        }
        onLine("共 ${records.size} 条记录：")
        records.forEach { r -> onLine("  $r") }
    }
}
