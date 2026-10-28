package com.netkit.tools.ui

import com.netkit.tools.net.NetUtils
import com.netkit.tools.net.PacketSender

class PacketFragment : ConsoleFragment() {

    private val protos = listOf("TCP", "UDP")
    private val encodings = listOf("文本", "HEX")

    override fun configureFields() {
        b.tilHost.hint = "目标（IP 或域名）"
        b.tilP1.hint = "端口"
        b.tilP2.hint = "响应超时 ms（默认 3000）"
        b.etP2.setText("3000")
        setupDropdown(b.actv1, protos)
        b.tilDd1.hint = "协议"
        setupDropdown(b.actv2, encodings)
        b.tilDd2.hint = "编码"
        b.tilPayload.hint = "发送内容（HEX 模式如 47 45 54 20…，支持空格/逗号/0x）"
    }

    override suspend fun runTool() {
        val target = host()
        if (target.isEmpty()) {
            emit("请输入目标地址")
            return
        }
        val port = p1().toIntOrNull()?.coerceIn(1, 65535) ?: run {
            emit("请输入有效端口")
            return
        }
        val timeout = p2().toIntOrNull()?.coerceIn(100, 30000) ?: 3000
        val isTcp = b.actv1.text.toString() == "TCP"
        val payloadText = payload()
        if (payloadText.isEmpty()) {
            emit("请输入发送内容")
            return
        }
        val bytes = if (b.actv2.text.toString() == "HEX") {
            try {
                NetUtils.hexToBytes(payloadText)
            } catch (e: Exception) {
                emit("■ HEX 解析失败: ${e.message}")
                return
            }
        } else {
            payloadText.toByteArray(Charsets.UTF_8)
        }

        emit("内容 ${bytes.size} 字节: ${NetUtils.toHex(bytes, limit = 32)}")
        val resp = if (isTcp) {
            PacketSender.sendTcp(target, port, bytes, timeout) { emit(it) }
        } else {
            PacketSender.sendUdp(target, port, bytes, timeout) { emit(it) }
        }
        if (resp == null) {
            emit("（无响应数据）")
        } else {
            emit("── 响应 ${resp.size} 字节 ──")
            emit("HEX: ${NetUtils.toHex(resp, limit = 256)}")
            val text = resp.toString(Charsets.UTF_8)
            val printable = text.length.coerceAtMost(512)
            emit("文本: ${text.take(printable).replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]"), "·")}")
        }
    }
}
