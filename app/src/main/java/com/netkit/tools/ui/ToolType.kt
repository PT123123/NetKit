package com.netkit.tools.ui

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.fragment.app.Fragment
import com.netkit.tools.R
import com.netkit.tools.ui.wifi.WifiFragment

enum class ToolType(
    @StringRes val titleRes: Int,
    @StringRes val subRes: Int,
    @DrawableRes val iconRes: Int,
    val fragmentClass: Class<out Fragment>
) {
    WIFI(R.string.tool_wifi_title, R.string.tool_wifi_sub, R.drawable.ic_tool_wifi, WifiFragment::class.java),
    IPINFO(R.string.tool_ipinfo_title, R.string.tool_ipinfo_sub, R.drawable.ic_tool_ipinfo, IpInfoFragment::class.java),
    ROUTER(R.string.tool_router_title, R.string.tool_router_sub, R.drawable.ic_tool_router, RouterFragment::class.java),
    PING(R.string.tool_ping_title, R.string.tool_ping_sub, R.drawable.ic_tool_ping, PingFragment::class.java),
    TRACE(R.string.tool_trace_title, R.string.tool_trace_sub, R.drawable.ic_tool_trace, TraceFragment::class.java),
    SCAN(R.string.tool_scan_title, R.string.tool_scan_sub, R.drawable.ic_tool_scan, ScanFragment::class.java),
    PACKET(R.string.tool_packet_title, R.string.tool_packet_sub, R.drawable.ic_tool_packet, PacketFragment::class.java),
    DNS(R.string.tool_dns_title, R.string.tool_dns_sub, R.drawable.ic_tool_dns, DnsFragment::class.java),
    WHOIS(R.string.tool_whois_title, R.string.tool_whois_sub, R.drawable.ic_tool_whois, WhoisFragment::class.java)
}
