package com.netkit.tools.ui

import android.view.View
import com.netkit.tools.net.WhoisClient

class WhoisFragment : ConsoleFragment() {

    override fun configureFields() {
        b.tilHost.hint = "域名（如 example.com）或 IP"
        b.tilP1.visibility = View.GONE
        b.tilP2.visibility = View.GONE
        b.tilDd1.visibility = View.GONE
        b.tilDd2.visibility = View.GONE
        b.tilPayload.visibility = View.GONE
    }

    override suspend fun runTool() {
        val q = host()
        if (q.isEmpty()) {
            emit("请输入域名或 IP")
            return
        }
        WhoisClient.query(q) { emit(it) }
    }
}
