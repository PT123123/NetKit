package com.netkit.tools.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.LinearLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.netkit.tools.R
import com.netkit.tools.databinding.FragmentRouterBinding
import com.netkit.tools.databinding.ItemKvBinding
import com.netkit.tools.net.LocalNetInfo
import com.netkit.tools.net.NetUtils
import com.netkit.tools.net.PortScanner
import kotlinx.coroutines.launch

/**
 * 路由器管理：读出默认网关，探出网关上开着的后台端口，并把入口做成能点的按钮。
 * 打开后台走系统浏览器，本应用不代填任何账号密码。
 */
class RouterFragment : Fragment(R.layout.fragment_router) {

    private var _b: FragmentRouterBinding? = null
    private val b get() = _b!!
    private var gateway = DASH
    private var probing = false
    private var secure = false

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentRouterBinding.bind(view)
        b.tvCommon.text = COMMON.joinToString("   ·   ") { it.first } +
            "\n（路由器底面标签上也印着后台地址；上面这些是各家默认值，读不到网关时逐个试）"
        b.btnOpenAdmin.setOnClickListener { open(bestUrl()) }
        b.btnProbe.setOnClickListener { probe() }
    }

    override fun onStart() {
        super.onStart()
        load()
    }

    override fun onDestroyView() {
        _b = null
        super.onDestroyView()
    }

    private fun load() {
        val snap = LocalNetInfo.read(requireContext())
        gateway = snap.gateway
        b.tvGateway.text = gateway
        b.btnOpenAdmin.isEnabled = snap.hasGateway
        b.btnOpenAdmin.text = if (snap.hasGateway) "进入路由器后台" else "没读到网关"
        val ll = b.llInfo
        ll.removeAllViews()
        row(ll, "内网 IPv4", snap.ipv4)
        row(ll, "子网掩码", snap.mask)
        row(ll, "网卡名", snap.iface)
        row(ll, "连接类型", snap.transport)
        row(ll, "WiFi 网络名", snap.wifi.ssid)
        status("网关 ${gateway} · 读取于 ${NetUtils.nowHms()}")
    }

    /** 探到 443 就走 https，否则退回 http。 */
    private fun bestUrl(): String = if (secure) urlOf(443) else urlOf(80)

    private fun probe() {
        if (gateway == DASH) {
            status("没读到网关，先连上 WiFi 或移动网络再探测")
            showCandidates(COMMON.map { it.first to "http://${it.first}" })
            return
        }
        if (probing) return
        probing = true
        b.btnProbe.isEnabled = false
        b.llCandidates.removeAllViews()
        b.cardCandidates.visibility = View.VISIBLE
        val ports = listOf(80, 443, 8080, 8443, 8081)
        status("正在探测 ${gateway} 的 ${ports.size} 个后台端口 …")
        lifecycleScope.launch {
            val found = mutableListOf<Pair<String, String>>()
            val open = try {
                PortScanner.scan(
                    host = gateway,
                    ports = ports,
                    timeoutMs = 1200,
                    threads = 8,
                    onOpen = { port ->
                        view?.post {
                            found += label(port) to urlOf(port)
                            addCandidate(label(port) to urlOf(port))
                        }
                    },
                    onProgress = { done, total ->
                        view?.post { status("探测中 $done/$total · 已发现 ${found.size} 个开着的端口") }
                    }
                )
            } catch (e: Exception) {
                status("探测失败：${e.message ?: e.javaClass.simpleName}")
                emptyList()
            }
            probing = false
            if (_b == null) return@launch
            b.btnProbe.isEnabled = true
            secure = 443 in open
            if (open.isEmpty()) {
                status("${NetUtils.nowHms()}：${ports.joinToString("/")} 都没开，网关 $gateway 可能只放行 ICMP，或被路由器防火墙拦了")
                showCandidates(COMMON.map { it.first to "http://${it.first}" })
            } else {
                status("${NetUtils.nowHms()}：网关 $gateway 上开了 ${open.joinToString("/")} —— 点下面任意一个进后台")
            }
        }
    }

    private fun urlOf(port: Int): String = when (port) {
        443 -> "https://$gateway"
        80 -> "http://$gateway"
        else -> "http://$gateway:$port"
    }

    private fun label(port: Int): String {
        val service = NetUtils.serviceName(port)
        val suffix = if (service.isEmpty()) "" else "（$service）"
        return "端口 $port$suffix · ${urlOf(port)}"
    }

    /** 清空后填入一组候选按钮；同一份数据既能来自端口探测，也能来自常见地址兜底。 */
    private fun showCandidates(items: List<Pair<String, String>>) {
        b.llCandidates.removeAllViews()
        b.cardCandidates.visibility = if (items.isEmpty()) View.GONE else View.VISIBLE
        items.forEach { addCandidate(it) }
    }

    private fun addCandidate(item: Pair<String, String>) {
        val binding = _b ?: return
        val btn = MaterialButton(
            requireContext(), null,
            com.google.android.material.R.style.Widget_Material3_Button_TextButton
        ).apply {
            text = item.first
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            )
            gravity = android.view.Gravity.START
            setOnClickListener { open(item.second) }
        }
        binding.llCandidates.addView(btn)
    }

    private fun open(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            status("这台机器上没有能打开 $url 的应用，可以在浏览器里手动输入")
        }
    }

    private fun status(line: String) {
        _b?.tvStatus?.text = line
    }

    private fun row(container: LinearLayout, key: String, value: String) {
        val item = ItemKvBinding.inflate(LayoutInflater.from(container.context), container, false)
        item.tvKey.text = key
        item.tvValue.text = value.ifBlank { DASH }
        container.addView(item.root)
    }

    private companion object {
        const val DASH = LocalNetInfo.MISSING
        val COMMON = listOf(
            "192.168.1.1" to "多数家用路由器",
            "192.168.0.1" to "腾达 / TP-LINK 老款",
            "192.168.31.1" to "小米 / Redmi",
            "192.168.101.1" to "华为荣耀",
            "192.168.100.1" to "运营商光猫",
            "10.0.0.1" to "华为 / 部分中兴",
            "tplinkwifi.net" to "普联域名入口",
            "miwifi.com" to "小米域名入口",
            "router.asus.com" to "华硕域名入口"
        )
    }
}
