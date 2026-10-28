package com.netkit.tools.net

import kotlinx.coroutines.delay

data class Hop(val ttl: Int, val ip: String?, val ms: Double?, val reached: Boolean)

object TracerouteRunner {

    /**
     * 基于系统 ping 的 TTL 逐跳探测（免 root）：
     * 每跳发一个 ttl=N 的包，"From x.x.x.x" 即中间路由超时回应；
     * 出现 "time=" 说明已到达目标。
     */
    suspend fun trace(
        host: String,
        maxHops: Int,
        timeoutSec: Int,
        onHop: (Hop) -> Unit,
        onLine: (String) -> Unit
    ) {
        for (ttl in 1..maxHops) {
            var reached = false
            var ms: Double? = null
            var hopIp: String? = null
            PingRunner.exec(
                listOf("-n", "-c", "1", "-t", ttl.toString(), "-W", timeoutSec.toString(), host)
            ) { line ->
                onLine(line)
                Regex("time[=<]([0-9.]+)").find(line)?.let { ms = it.groupValues[1].toDouble() }
                if (line.contains("time=")) reached = true
                if (hopIp == null) {
                    Regex("From\\s+([0-9a-fA-F.:]+)").find(line)?.let {
                        hopIp = it.groupValues[1]
                    }
                }
            }
            val hop = if (reached) Hop(ttl, host, ms, true) else Hop(ttl, hopIp, ms, false)
            onHop(hop)
            if (reached) break
            delay(120)
        }
    }
}
