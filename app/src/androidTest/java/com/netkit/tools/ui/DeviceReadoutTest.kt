package com.netkit.tools.ui

import android.content.Intent
import android.util.Log
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.netkit.tools.R
import com.netkit.tools.net.LocalNetInfo
import com.netkit.tools.net.NetUtils
import com.netkit.tools.net.PortScanner
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 真机读数门：在连着 WiFi 的平板上把两张新页面打开，验它们显示的确实是本机链路的真实数字，
 * 而不是编译通过但运行时一片 `--`。
 *
 * 只读取界面，不模拟点击；公网那一栏要等三次 HTTPS，所以按 500ms 轮询到有值为止。
 * 跑法：`./gradlew :app:connectedDebugAndroidTest`（debug 包带 .debug 后缀，和已装的正式包并存）。
 */
@RunWith(AndroidJUnit4::class)
class DeviceReadoutTest {

    private val tag = "NetKitDevice"

    @Test
    fun ipInfoPageShowsRealLinkAndPublicReadouts() {
        val page = openTool(ToolType.IPINFO) { activity ->
            val publicIp = activity.findViewById<TextView>(R.id.tvPublicIp).text.toString().trim()
            val link = activity.rows(R.id.llLink)
            val wifi = activity.rows(R.id.llWifi)
            val public = activity.rows(R.id.llPublic)
            if (public.isEmpty() || link.isEmpty() || !NetUtils.isIpv4(publicIp)) null
            else IpPage(publicIp, public, link, wifi, activity.text(R.id.tvStatus))
        }

        page.link.forEach { (k, v) -> Log.i(tag, "本机链路 $k = $v") }
        page.wifi.forEach { (k, v) -> Log.i(tag, "当前 WiFi $k = $v") }
        page.public.forEach { (k, v) -> Log.i(tag, "公网 ${page.publicIp} $k = $v") }

        // 公网：出口 IP 必须是合法 IPv4，且至少给出运营商或位置其中之一
        assertTrue("出口 IP 不是合法 IPv4：${page.publicIp}", NetUtils.isIpv4(page.publicIp))
        assertTrue(
            "公网信息里运营商和位置都是空的：${page.public}",
            page.public["运营商"]?.isNotBlank() == true || page.public["位置"]?.isNotBlank() == true
        )

        // 本机链路：连着 WiFi 的平板必须读得到网关/掩码/DNS，读不到就是采集代码没跑通
        val gateway = page.link["默认网关"]
        assertTrue("网关读不到（页面显示 $gateway）", NetUtils.isIpv4(gateway.orEmpty()))
        assertTrue("掩码读不到", NetUtils.isIpv4(page.link["子网掩码"].orEmpty()))
        assertTrue("广播地址读不到", NetUtils.isIpv4(page.link["广播地址"].orEmpty()))
        assertTrue(
            "DNS 一格是空的：${page.link["DNS 服务器"]}",
            page.link["DNS 服务器"]?.contains('.') == true
        )
        assertTrue("内网 IP 要带前缀长度", page.link["内网 IPv4"]?.contains('/') == true)
        // 这台 ROM 的 LinkProperties 不给 mtu，要么 sysfs 兜到真数，要么老实写「系统未给出」——不许留个 --
        val mtu = page.link["MTU"]
        assertTrue("MTU 一格没交代：$mtu", mtu == "系统未给出" || mtu?.endsWith(" 字节") == true)

        // 掩码/前缀/广播三者必须自洽，这是真机上最容易被 ROM 带歪的一组数
        val prefix = page.link["内网 IPv4"]!!.substringAfter('/').toInt()
        val ipOnly = page.link["内网 IPv4"]!!.substringBefore('/')
        assertEquals("掩码与前缀长度不一致", LocalNetInfo.prefixToMask(prefix), page.link["子网掩码"])
        assertEquals("广播与掩码不一致", LocalNetInfo.broadcastOf(ipOnly, prefix), page.link["广播地址"])

        // Android 10+ 的 connectionInfo.bssid 恒为 02:00:00:00:00:00，这一格要说清是谁不给，
        // 不能写成「需定位权限」（那是 SSID 的原因），也不能把伪装 MAC 当真数显示
        val bssid = page.wifi["路由器 MAC"]
        assertTrue(
            "路由器 MAC 一格既不是真 MAC 也没交代原因：$bssid",
            bssid == "系统给出的是伪装地址" || bssid == "--" ||
                Regex("^([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}$").matches(bssid.orEmpty())
        )
        assertNotEquals("伪装 MAC 被当成真地址显示了", LocalNetInfo.FAKE_MAC, bssid)

        // 底栏要交代数据是什么时候取的、用的哪家接口
        assertTrue("底栏没写取数时间：${page.status}", page.status.contains("公网"))
        assertNotNull(page.public["数据来源"])
    }

    @Test
    fun routerPageReadsTheSameGatewayAndOffersAnEntry() {
        val page = openTool(ToolType.ROUTER) { activity ->
            val gw = activity.text(R.id.tvGateway)
            val info = activity.rows(R.id.llInfo)
            if (!NetUtils.isIpv4(gw) || info.isEmpty()) null
            else RouterPage(gw, info, activity.text(R.id.btnOpenAdmin), activity.text(R.id.tvStatus))
        }
        page.info.forEach { (k, v) -> Log.i(tag, "路由器页 $k = $v") }
        Log.i(tag, "路由器页 网关 = ${page.gateway}，入口按钮 = ${page.adminLabel}，底栏 = ${page.status}")

        assertEquals("入口按钮文案不对", "进入路由器后台", page.adminLabel)
        assertEquals(
            "网关必须是站点内网地址：${page.gateway}", true,
            page.gateway.startsWith("192.168.") || page.gateway.startsWith("10.") ||
                page.gateway.startsWith("172.")
        )
        assertEquals(
            "路由器页的网关应与内网 IP 同网段",
            page.info["内网 IPv4"].orEmpty().substringBeforeLast('.'),
            page.gateway.substringBeforeLast('.')
        )
        assertTrue("底栏没写读取时间：${page.status}", page.status.contains("读取于"))
    }

    /**
     * 真网络里的端口探测：拿路由器页读到的同一个网关，探一遍它真正开着的端口。
     *
     * control 是一颗几乎不可能开的高位端口（41999）。如果扫描把它也说成「开着」，
     * 说明超时/拒绝被当成了成功，界面上那排候选按钮就是假的。
     */
    @Test
    fun portProbeFindsTheRealOpenPortsOnTheGateway() {
        val gateway = openTool(ToolType.ROUTER) { activity ->
            val gw = activity.text(R.id.tvGateway)
            if (NetUtils.isIpv4(gw)) gw else null
        }
        val ports = listOf(80, 443, 8080, 8443, 8081, 41999)
        val progress = mutableListOf<String>()
        val found = runBlocking {
            PortScanner.scan(gateway, ports, 1500, 8, onOpen = { }, onProgress = { d, t -> progress += "$d/$t" })
        }
        Log.i(tag, "端口探测 网关=$gateway 探了${ports.size}个 开着=$found 进度回调=${progress.size}次")

        assertTrue("一次进度回调都没有：$progress", progress.isNotEmpty())
        assertTrue(
            "41999 这种位不可能开在路由器上，探到就是判定写错了",
            41999 !in found
        )
        // 家用路由器的后台至少要在 80 或 443 上应答一个；两个都探不到说明扫描本身没走通
        assertTrue("网关 $gateway 上 80/443 都探不到，扫描或网络不通：$found", 80 in found || 443 in found)
    }

    // ---------- 工具方法 ----------

    private data class IpPage(
        val publicIp: String,
        val public: Map<String, String>,
        val link: Map<String, String>,
        val wifi: Map<String, String>,
        val status: String
    )

    private data class RouterPage(
        val gateway: String,
        val info: Map<String, String>,
        val adminLabel: String,
        val status: String
    )

    /**
     * 打开工具页并等读数落到界面上。
     *
     * 不做 `scenario.close()`：androidx.test 的收尾要多启一次 EmptyActivity 转发，
     * 联想 ZUI 上那颗 activity 偶发解析不到，抛出来的 ActivityNotFoundException
     * 会把已经通过的断言盖成失败（在 finally 里抛异常会替换返回值）。
     * 收尾交给 instrumentation 自己销毁，不让 ROM 抖动污染结果。
     */
    private fun <T> openTool(tool: ToolType, probe: (android.app.Activity) -> T?): T {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(ctx, ToolActivity::class.java).putExtra(ToolActivity.EXTRA_TOOL, tool.ordinal)
        val scenario = ActivityScenario.launch<ToolActivity>(intent)
        val deadline = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < deadline) {
            var value: T? = null
            scenario.onActivity { activity -> value = probe(activity) }
            value?.let { return it }
            Thread.sleep(500)
        }
        throw AssertionError("$tool 在 30 秒内没把读数显示出来")
    }

    private fun android.app.Activity.rows(containerId: Int): Map<String, String> {
        val container = findViewById<LinearLayout>(containerId)
        return (0 until container.childCount).map { i ->
            val row = container.getChildAt(i) as ViewGroup
            row.findViewById<TextView>(R.id.tvKey).text.toString() to
                row.findViewById<TextView>(R.id.tvValue).text.toString()
        }.toMap()
    }

    private fun android.app.Activity.text(id: Int): String =
        findViewById<TextView>(id).text.toString().trim()
}
