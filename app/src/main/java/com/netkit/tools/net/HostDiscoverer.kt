package com.netkit.tools.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicInteger

data class AliveHost(
    val ip: String,
    var mac: String? = null,
    var hostname: String? = null
)

object HostDiscoverer {

    /**
     * 并发 ping 探测主机存活，随后合并 /proc/net/arp 中的 MAC 地址。
     */
    suspend fun discover(
        hosts: List<String>,
        threads: Int,
        onLine: (String) -> Unit,
        onProgress: (Int, Int) -> Unit,
        onAlive: (AliveHost) -> Unit
    ): List<AliveHost> = withContext(Dispatchers.IO) {
        coroutineScope {
            val sem = Semaphore(threads.coerceIn(1, 256))
            val alive = mutableListOf<AliveHost>()
            val lock = Any()
            val done = AtomicInteger()
            hosts.map { ip ->
                async {
                    sem.withPermit {
                        if (pingUp(ip)) {
                            val h = AliveHost(ip)
                            synchronized(lock) { alive.add(h) }
                            onAlive(h)
                        }
                        val d = done.incrementAndGet()
                        if (d % 32 == 0 || d == hosts.size) onProgress(d, hosts.size)
                    }
                }
            }.awaitAll()

            val arp = readArpTable()
            alive.forEach { h -> h.mac = arp[h.ip] }
            alive.sortedBy { NetUtils.ipToLong(it.ip) }
        }
    }

    private fun pingUp(ip: String): Boolean {
        return try {
            val proc = ProcessBuilder("ping", "-n", "-c", "1", "-W", "1", ip)
                .redirectErrorStream(true)
                .start()
            val out = proc.inputStream.bufferedReader().readText()
            proc.waitFor()
            out.contains("time=") || out.contains("1 received")
        } catch (_: Exception) {
            try {
                InetAddress.getByName(ip).isReachable(400)
            } catch (_: Exception) {
                false
            }
        }
    }

    fun readArpTable(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        try {
            File("/proc/net/arp").readLines().drop(1).forEach { line ->
                val cols = line.trim().split(Regex("\\s+"))
                if (cols.size >= 6 &&
                    cols[2] == "0x2" &&
                    cols[3] != "00:00:00:00:00:00"
                ) {
                    map[cols[0]] = cols[3]
                }
            }
        } catch (_: Exception) {
        }
        return map
    }
}
