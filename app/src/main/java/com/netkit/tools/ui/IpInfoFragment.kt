package com.netkit.tools.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.netkit.tools.R
import com.netkit.tools.databinding.FragmentIpinfoBinding
import com.netkit.tools.databinding.ItemKvBinding
import com.netkit.tools.net.LinkSnapshot
import com.netkit.tools.net.LocalNetInfo
import com.netkit.tools.net.NetUtils
import com.netkit.tools.net.PublicIpClient
import com.netkit.tools.net.PublicIpQuery
import com.netkit.tools.net.WifiBand
import kotlinx.coroutines.launch

/**
 * IP 信息查询：上半屏是公网出口（走三家免密钥接口，逐家留失败说明），
 * 下半屏是本机链路（内网 IP/掩码/广播/网关/DNS）与当前 WiFi 连接读数。
 */
class IpInfoFragment : Fragment(R.layout.fragment_ipinfo) {

    private var _b: FragmentIpinfoBinding? = null
    private val b get() = _b!!
    private var linkAt = ""
    private var publicAt = ""
    private var notes: List<String> = emptyList()
    private var querying = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentIpinfoBinding.bind(view)
        b.btnQuery.setOnClickListener { queryPublic() }
        b.btnRefreshLink.setOnClickListener { refreshLink() }
        b.btnCopy.setOnClickListener { copyAll() }
    }

    override fun onStart() {
        super.onStart()
        refreshLink()
        if (_b?.llPublic?.childCount == 0) queryPublic()
    }

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }

    // ---------- 本机链路 ----------

    private fun refreshLink() {
        val snap = LocalNetInfo.read(requireContext())
        linkAt = now()
        renderLink(snap)
        renderWifi(snap)
        renderStatus()
    }

    private fun renderLink(s: LinkSnapshot) {
        val ll = b.llLink
        ll.removeAllViews()
        row(ll, "连接类型", s.transport)
        row(ll, "网卡名", s.iface)
        row(ll, "内网 IPv4", if (s.ipv4 == DASH) DASH else "${s.ipv4}/${s.prefix}")
        row(
            ll,
            "网卡 IPv6",
            s.ipv6.takeIf { it.isNotEmpty() }
                ?.joinToString("\n") { "${it.address}/${it.prefix} · ${it.scope}" }
                ?: DASH
        )
        row(ll, "子网掩码", s.mask)
        row(ll, "广播地址", s.broadcast)
        row(ll, "默认网关", s.gateway)
        row(ll, "DNS 服务器", if (s.dns.isEmpty()) DASH else s.dns.joinToString("   "))
        row(ll, "MTU", s.mtuText)
    }

    private fun renderWifi(s: LinkSnapshot) {
        val w = s.wifi
        val ll = b.llWifi
        ll.removeAllViews()
        row(ll, "网络名 SSID", w.ssid)
        row(ll, "路由器 MAC", w.bssid)
        row(ll, "加密方式", w.security)
        row(ll, "频段信道", if (w.frequency > 0) "${WifiBand.label(w.frequency)} · ${w.frequency} MHz" else DASH)
        row(ll, "信号强度", if (w.rssi < 0) "${w.rssi} dBm（越接近 0 越强）" else DASH)
        row(ll, "协商速率", if (w.linkSpeed > 0) "${w.linkSpeed} Mbps" else DASH)
    }

    // ---------- 公网出口 ----------

    private fun queryPublic() {
        if (querying) return
        querying = true
        b.btnQuery.isEnabled = false
        b.tvPublicIp.text = "查询中 …"
        lifecycleScope.launch {
            val result = try {
                PublicIpClient.query()
            } catch (e: Exception) {
                PublicIpQuery(null, listOf("查询异常：${e.message ?: e.javaClass.simpleName}"))
            }
            querying = false
            val binding = _b ?: return@launch
            binding.btnQuery.isEnabled = true
            publicAt = now()
            renderPublic(result)
            renderStatus(result.notes)
        }
    }

    private fun renderPublic(q: PublicIpQuery) {
        val info = q.info
        val ll = b.llPublic
        ll.removeAllViews()
        if (info == null) {
            b.tvPublicIp.text = "没取到"
            row(ll, "出口 IP", DASH)
            return
        }
        b.tvPublicIp.text = info.ip
        row(ll, "运营商", info.isp)
        row(ll, "自治系统", info.asn)
        row(ll, "位置", info.location)
        row(ll, "经纬度", info.latLon)
        row(ll, "时区", info.timezone)
        row(ll, "数据来源", info.source)
    }

    // ---------- 底栏与剪贴板 ----------

    private fun renderStatus(newNotes: List<String>? = null) {
        if (newNotes != null) notes = newNotes
        val lines = buildList {
            add("公网 ${publicAt.ifBlank { "未查" }} · 本机 ${linkAt.ifBlank { "未读" }}")
            addAll(notes)
        }
        _b?.tvStatus?.text = lines.joinToString("\n")
    }

    private fun copyAll() {
        val text = buildString {
            appendLine("公网出口")
            appendLine(dump(b.llPublic))
            appendLine("本机链路")
            appendLine(dump(b.llLink))
            appendLine("当前 WiFi")
            appendLine(dump(b.llWifi))
        }
        val cm = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("IP 信息", text.trim()))
        notes = notes + getString(R.string.copied_to_clipboard)
        renderStatus()
    }

    private fun dump(container: LinearLayout): String = buildString {
        for (i in 0 until container.childCount) {
            val kv = ItemKvBinding.bind(container.getChildAt(i) as ViewGroup)
            append(kv.tvKey.text).append(": ").append(kv.tvValue.text).append('\n')
        }
    }

    private fun row(container: LinearLayout, key: String, value: String) {
        val item = ItemKvBinding.inflate(layoutInflater, container, false)
        item.tvKey.text = key
        item.tvValue.text = value.ifBlank { DASH }
        container.addView(item.root)
    }

    private fun now(): String = NetUtils.nowHms()

    private companion object {
        const val DASH = LocalNetInfo.MISSING
    }
}
