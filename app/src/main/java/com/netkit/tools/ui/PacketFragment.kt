package com.netkit.tools.ui

import android.app.AlertDialog
import android.view.View
import android.widget.EditText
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
        b.btnPayloadTemplates.visibility = View.VISIBLE
        b.btnPayloadTemplates.setOnClickListener { showPayloadTemplates() }
    }

    private fun showPayloadTemplates() {
        val prefs = requireContext().getSharedPreferences(TEMPLATE_PREFS, 0)
        val templates = prefs.all.entries
            .filter { it.key.startsWith(TEMPLATE_PREFIX) && it.value is String }
            .sortedBy { it.key.removePrefix(TEMPLATE_PREFIX).lowercase() }
        val names = templates.map { it.key.removePrefix(TEMPLATE_PREFIX) }
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("载荷模板")
            .setItems(names.toTypedArray()) { _, index ->
                val raw = templates[index].value as String
                val parts = raw.split('\n', limit = 2)
                if (parts.size == 2) {
                    b.actv2.setText(parts[0], false)
                    b.etPayload.setText(parts[1])
                    emit("已载入模板：${names[index]}")
                }
            }
            .setPositiveButton("保存当前载荷", null)
            .setNegativeButton("关闭", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                promptSaveTemplate()
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun promptSaveTemplate() {
        val input = EditText(requireContext()).apply {
            hint = "模板名称"
            setSingleLine(true)
        }
        AlertDialog.Builder(requireContext())
            .setTitle("保存载荷模板")
            .setView(input)
            .setPositiveButton("保存") { _, _ ->
                val name = input.text.toString().trim()
                val payload = b.etPayload.text?.toString().orEmpty()
                if (name.isEmpty() || payload.isEmpty()) {
                    emit("模板名称和载荷不能为空")
                    return@setPositiveButton
                }
                val value = "${b.actv2.text}\n$payload"
                requireContext().getSharedPreferences(TEMPLATE_PREFS, 0)
                    .edit()
                    .putString(TEMPLATE_PREFIX + name, value)
                    .apply()
                emit("已保存载荷模板：$name")
            }
            .setNegativeButton("取消", null)
            .show()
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

    private companion object {
        const val TEMPLATE_PREFS = "packet_payload_templates"
        const val TEMPLATE_PREFIX = "template:"
    }
}
