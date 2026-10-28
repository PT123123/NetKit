package com.netkit.tools.ui

import android.view.View
import com.netkit.tools.net.DnsClient

class DnsFragment : ConsoleFragment() {

    override fun configureFields() {
        b.tilHost.hint = "域名（PTR 模式填 IP）"
        setupDropdown(b.actv1, DnsClient.TYPES)
        b.tilDd1.hint = "记录类型"
        setupDropdown(b.actv2, DnsClient.SERVERS)
        b.tilDd2.hint = "DNS 服务器"
        b.tilP1.visibility = View.GONE
        b.tilP2.visibility = View.GONE
        b.tilPayload.visibility = View.GONE
    }

    override suspend fun runTool() {
        val name = host()
        if (name.isEmpty()) {
            emit("请输入域名")
            return
        }
        DnsClient.lookup(name, b.actv1.text.toString(), b.actv2.text.toString()) { emit(it) }
    }
}
