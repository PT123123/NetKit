package com.netkit.tools.ui

import android.view.View
import com.netkit.tools.net.PingRunner
import com.netkit.tools.net.TracerouteRunner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetAddress
import java.util.Locale

class TraceFragment : ConsoleFragment() {

    override fun configureFields() {
        b.tilHost.hint = "目标（IP 或域名）"
        b.tilP1.hint = "最大跳数（默认 30）"
        b.tilP2.hint = "每跳超时秒（默认 2）"
        b.etP1.setText("30")
        b.etP2.setText("2")
        b.tilDd1.visibility = View.GONE
        b.tilDd2.visibility = View.GONE
        b.tilPayload.visibility = View.GONE
    }

    override suspend fun runTool() {
        val target = host()
        if (target.isEmpty()) {
            emit("请输入目标地址")
            return
        }
        if (!PingRunner.binaryAvailable()) {
            emit("系统缺少 ping 二进制，无法执行")
            return
        }
        val maxHops = p1().toIntOrNull()?.coerceIn(1, 64) ?: 30
        val timeout = p2().toIntOrNull()?.coerceIn(1, 10) ?: 2

        val ip = withContext(Dispatchers.IO) {
            InetAddress.getByName(target).hostAddress
        } ?: run {
            emit("无法解析目标地址")
            return
        }
        emit("traceroute 到 $target（$ip），最多 $maxHops 跳")
        TracerouteRunner.trace(ip, maxHops, timeout,
            onHop = { hop ->
                val addr = hop.ip ?: "*"
                val ms = hop.ms?.let { String.format(Locale.US, "%.1f ms", it) } ?: "超时"
                val mark = if (hop.reached) " ← 目标" else ""
                emit(String.format(Locale.US, "%2d  %-15s  %s%s", hop.ttl, addr, ms, mark))
            },
            onLine = { }
        )
        emit("追踪结束")
    }
}
