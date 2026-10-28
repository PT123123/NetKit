package com.netkit.tools.ui

import android.view.View
import com.netkit.tools.net.PingRunner

class PingFragment : ConsoleFragment() {

    override fun configureFields() {
        b.tilHost.hint = "目标（IP 或域名）"
        b.tilP1.hint = "次数（默认 4）"
        b.tilP2.hint = "包大小（字节，默认 32）"
        b.etP1.setText("4")
        b.etP2.setText("32")
        setupDropdown(b.actv1, listOf("1s 间隔", "0.5s 间隔", "2s 间隔"))
        b.tilDd1.hint = "发送间隔"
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
        val count = p1().toIntOrNull()?.coerceIn(1, 100) ?: 4
        val size = p2().toIntOrNull()?.coerceIn(1, 65500) ?: 32
        val interval = when (b.actv1.text.toString()) {
            "0.5s 间隔" -> 0.5
            "2s 间隔" -> 2.0
            else -> 1.0
        }
        emit("PING $target（$count 个包 / $size 字节）")
        val stats = PingRunner.ping(target, count, size, interval) { emit(it) }
        emit(PingRunner.formatSummary(stats))
    }
}
