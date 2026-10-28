package com.netkit.tools.ui

import android.view.View
import com.netkit.tools.net.HostDiscoverer
import com.netkit.tools.net.NetUtils
import com.netkit.tools.net.PortScanner
import java.util.Locale

class ScanFragment : ConsoleFragment() {

    private val modes = listOf("主机发现（/24）", "端口扫描（单主机）", "发现 + 端口")

    override fun configureFields() {
        b.tilHost.hint = "目标：单个 IP / 域名 / CIDR（如 192.168.1.0/24）"
        setupDropdown(b.actv1, modes, defaultIdx = 0)
        b.tilDd1.hint = "模式"
        b.tilP1.hint = "端口（common / 1-1024 / 80,443）"
        b.tilP2.hint = "连接超时 ms（默认 500）"
        b.etP1.setText("common")
        b.etP2.setText("500")
        b.tilDd2.visibility = View.GONE
        b.tilPayload.visibility = View.GONE
    }

    override suspend fun runTool() {
        val target = host().ifEmpty {
            NetUtils.localIpv4()?.hostAddress?.also { emit("未填目标，自动使用本机地址 $it") }
        } ?: run {
            emit("请输入目标或连接网络后重试")
            return
        }
        val timeout = p2().toIntOrNull()?.coerceIn(50, 10000) ?: 500
        val mode = b.actv1.text.toString()

        val doDiscovery = mode != modes[1]
        val doPorts = mode != modes[0]

        var alive = listOf<com.netkit.tools.net.AliveHost>()
        if (doDiscovery) {
            val hosts = try {
                NetUtils.discoverTargets(target)
            } catch (e: Exception) {
                emit("■ ${e.message}")
                return
            }
            emit("主机发现：探测 ${hosts.size} 个地址（约 30-60 秒）…")
            alive = HostDiscoverer.discover(
                hosts, threads = 96,
                onLine = { emit(it) },
                onProgress = { d, total ->
                    emit("  进度 $d/$total")
                },
                onAlive = { h -> emit("  存活 ${h.ip}") }
            )
            emit("发现 ${alive.size} 台设备：")
            alive.forEach { h ->
                val mac = h.mac?.let { "  MAC $it" } ?: ""
                emit("  ${h.ip}$mac")
            }
        }

        if (doPorts) {
            val ports = try {
                NetUtils.parsePorts(p1())
            } catch (e: Exception) {
                emit("■ ${e.message}")
                return
            }
            val portTargets = when {
                mode == modes[1] -> listOf(target)
                alive.isNotEmpty() -> alive.map { it.ip }
                doDiscovery -> emptyList()
                else -> listOf(target)
            }
            if (portTargets.isEmpty()) {
                emit("未发现存活主机，跳过端口扫描")
                return
            }
            if (portTargets.size * ports.size > 65536) {
                emit("扫描规模过大（${portTargets.size} 主机 × ${ports.size} 端口），请缩小范围")
                return
            }
            emit("端口扫描：${portTargets.size} 台主机 × ${ports.size} 端口")
            for (h in portTargets) {
                emit("── $h ──")
                val open = PortScanner.scan(
                    h, ports, timeout, threads = 192,
                    onOpen = { p -> emit("  $p 开放 ${NetUtils.serviceName(p)}") },
                    onProgress = { d, total ->
                        emit(String.format(Locale.US, "  进度 %d/%d", d, total))
                    }
                )
                if (open.isEmpty()) emit("  （无开放端口）")
            }
        }
        emit("扫描完成")
    }
}
