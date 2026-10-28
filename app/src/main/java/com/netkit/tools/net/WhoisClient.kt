package com.netkit.tools.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

object WhoisClient {

    /**
     * 标准做法：先向 IANA 注册库查询，拿到 refer: 指向的权威 Whois 服务器后再查一次。
     */
    suspend fun query(target: String, onLine: (String) -> Unit): Unit =
        withContext(Dispatchers.IO) {
            var server = "whois.iana.org"
            onLine(">>> whois.iana.org : $target")
            var out = rawQuery(server, target, onLine)
            val refer = Regex("(?im)^refer:\\s*(\\S+)").find(out)?.groupValues[1]
            if (!refer.isNullOrBlank() && refer != server) {
                onLine(">>> IANA 指向权威服务器 $refer，继续查询 …")
                server = refer
                out = rawQuery(server, target, onLine)
            }
            onLine("—— 查询完成（$server）——")
        }

    private fun rawQuery(server: String, query: String, onLine: (String) -> Unit): String {
        Socket().use { s ->
            s.soTimeout = 10000
            s.connect(InetSocketAddress(server, 43), 8000)
            s.getOutputStream().apply {
                write((query + "\r\n").toByteArray(Charsets.ISO_8859_1))
                flush()
            }
            val sb = StringBuilder()
            s.getInputStream().bufferedReader(Charsets.ISO_8859_1).forEachLine { line ->
                sb.appendLine(line)
                onLine(line)
            }
            return sb.toString()
        }
    }
}
