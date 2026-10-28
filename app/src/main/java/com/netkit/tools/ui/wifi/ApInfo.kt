package com.netkit.tools.ui.wifi

import android.net.wifi.ScanResult
import com.netkit.tools.net.WifiBand

data class ApInfo(
    val ssid: String,
    val bssid: String,
    val rssi: Int,
    val channel: Int,
    val band: String,
    val security: String
) {
    val infoLine: String
        get() = buildString {
            append(if (channel > 0) "CH $channel" else "CH --")
            append(" · ").append(band)
            append(" · ").append(security)
        }

    companion object {
        fun from(sr: ScanResult): ApInfo {
            val c = sr.capabilities ?: ""
            val sec = when {
                c.contains("WPA3") -> "WPA3"
                c.contains("RSN") -> "WPA2"
                c.contains("WPA") -> "WPA"
                c.contains("WEP") -> "WEP"
                else -> "开放"
            }
            return ApInfo(
                ssid = sr.SSID?.takeIf { it.isNotBlank() } ?: "<隐藏网络>",
                // 部分 ROM 对未授权调用返回 null BSSID，构造参数非空会直接 NPE
                bssid = sr.BSSID?.takeIf { it.isNotBlank() } ?: "--",
                rssi = sr.level,
                channel = WifiBand.channel(sr.frequency),
                band = WifiBand.name(sr.frequency),
                security = sec
            )
        }
    }
}
