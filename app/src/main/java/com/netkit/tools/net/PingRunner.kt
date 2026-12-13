package com.netkit.tools.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.coroutines.coroutineContext

data class PingStats(
    val sent: Int,
    val received: Int,
    val times: List<Double>,
    val exitCode: Int
)

object PingRunner {

    fun binaryAvailable(): Boolean =
        File("/system/bin/ping").exists() || File("/system/xbin/ping").exists()

    /**
     * 执行系统 ping 并逐行回调输出（回调发生在 IO 线程）。
     * 支持协程取消（取消时销毁子进程）。
     */
    suspend fun exec(args: List<String>, onLine: (String) -> Unit): Int =
        withContext(Dispatchers.IO) {
            val proc = ProcessBuilder(listOf("ping") + args)
                .redirectErrorStream(true)
                .start()
            coroutineContext[Job]?.invokeOnCompletion { proc.destroy() }
            try {
                proc.inputStream.bufferedReader().useLines { lines -> lines.forEach(onLine) }
                proc.waitFor()
            } finally {
                proc.destroy()
            }
        }

    suspend fun ping(
        host: String,
        count: Int,
        size: Int,
        intervalSec: Double,
        onLine: (String) -> Unit
    ): PingStats {
        val args = listOf(
            "-n", "-c", count.toString(), "-s", size.toString(),
            "-i", String.format(Locale.US, "%.1f", intervalSec), "-W", "2", host
        )
        val samples = mutableListOf<Pair<Int, Double>>()
        val outputLines = mutableListOf<String>()
        val exitCode = exec(args) { line ->
            outputLines += line
            onLine(line)
            val t = Regex("time[=<]([0-9.]+)\\s*ms").find(line) ?: return@exec
            val seq = Regex("icmp_seq[=:](\\d+)").find(line) ?: return@exec
            samples.add(seq.groupValues[1].toInt() to t.groupValues[1].toDouble())
        }
        // iputils/toybox both print the actual transmit and receive counts in this summary.
        // A non-zero exit code alone does not mean zero packets: ping exits 1 on total loss.
        // Exit code 2 is an execution/error condition; only trust output if it supplied counts.
        val summaryPattern = Regex("(\\d+)\\s+packets transmitted,\\s*(\\d+)\\s+(?:packets )?received")
        val summary = outputLines.firstNotNullOfOrNull { line ->
            summaryPattern.find(line)?.let {
                it.groupValues[1].toInt() to it.groupValues[2].toInt()
            }
        }
        val statsSent = summary?.first ?: if (exitCode == 2) 0 else count
        val statsReceived = summary?.second ?: samples.map { it.first }.distinct().size
        val times = samples.distinctBy { it.first }.sortedBy { it.first }.map { it.second }
        return PingStats(statsSent, statsReceived, times, exitCode)
    }

    fun formatSummary(stats: PingStats): String {
        val loss = if (stats.sent == 0) "无数据"
        else String.format(Locale.US, "%.1f%%", (stats.sent - stats.received) * 100.0 / stats.sent)
        val t = stats.times
        val rtt = if (t.isEmpty()) "无样本"
        else String.format(
            Locale.US, "min %.1f / avg %.1f / max %.1f ms", t.min(), t.average(), t.max()
        )
        return String.format(
            Locale.US, "发送 %d · 接收 %d · 丢包 %s · %s%s",
            stats.sent, stats.received, loss, rtt,
            if (stats.exitCode == 0) "" else " · ping 退出码 ${stats.exitCode}"
        )
    }
}
