package com.netkit.tools.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 公网信息解析门。三份 fixture 是 2026-10-28 在本机用 curl 真实拉回来的响应，
 * 不是照着文档猜的字段名 —— 三家接口的键名互不相同，改错了界面就是一片空。
 */
class PublicIpClientTest {

    private val ipinfoBody = """
        {
          "ip": "120.85.103.54",
          "city": "Guangzhou",
          "region": "Guangdong",
          "country": "CN",
          "loc": "23.1167,113.2500",
          "org": "AS17622 China Unicom Guangzhou network",
          "postal": "510000",
          "timezone": "Asia/Shanghai",
          "readme": "https://ipinfo.io/missingauth"
        }
    """.trimIndent()

    private val ipSbBody = """
        {"region":"Guangdong","organization":"China Unicom Guangzhou","region_code":"GD",
        "isp":"China Unicom Guangzhou","city":"Guangzhou",
        "asn_organization":"China Unicom Guangzhou network","asn":17622,"latitude":23.1181,
        "ip":"120.85.103.54","continent_code":"AS","offset":28800,"country":"China",
        "timezone":"Asia/Shanghai","country_code":"CN","longitude":113.2539}
    """.trimIndent()

    private val ipipBody = "当前 IP：120.85.103.54  来自于：中国 广东 广州  联通"

    // ---------- ipinfo.io ----------

    @Test
    fun ipinfoSplitsOrgIntoAsnAndIsp() {
        val info = PublicIpClient.parseIpinfo(ipinfoBody)!!
        assertEquals("120.85.103.54", info.ip)
        assertEquals("AS17622", info.asn)
        assertEquals("China Unicom Guangzhou network", info.isp)
        assertEquals("CN · Guangdong · Guangzhou", info.location)
        assertEquals("23.1167, 113.2500", info.latLon)
        assertEquals("Asia/Shanghai", info.timezone)
        assertEquals("ipinfo.io", info.source)
    }

    /** control：ipinfo 限流时返回的正是这份没有多余字段的响应，必须判失败而不是显示一串空。 */
    @Test
    fun ipinfoWithoutIpFallsThrough() {
        assertNull(PublicIpClient.parseIpinfo("{}"))
        assertNull(PublicIpClient.parseIpinfo("""{"ip":""}"""))
        assertNull(PublicIpClient.parseIpinfo("""{"ip":"  "}"""))
    }

    /** control：loc 缺失时坐标留空，不能拼出 ", null" 这类脏值。 */
    @Test
    fun ipinfoWithoutLocLeavesCoordinatesEmpty() {
        val info = PublicIpClient.parseIpinfo("""{"ip":"8.8.8.8","org":"AS15169 Google"}""")!!
        assertEquals("", info.latLon)
        assertEquals("AS15169", info.asn)
        assertEquals("Google", info.isp)
        assertEquals("8.8.8.8", info.ip)
    }

    // ---------- ip.sb ----------

    @Test
    fun ipSbUsesItsOwnKeyNames() {
        val info = PublicIpClient.parseIpSb(ipSbBody)!!
        assertEquals("120.85.103.54", info.ip)
        assertEquals("AS17622", info.asn)
        assertEquals("China Unicom Guangzhou", info.isp)
        assertEquals("CN", info.country)
        assertEquals("CN · Guangdong · Guangzhou", info.location)
        assertEquals("23.1181, 113.2539", info.latLon)
    }

    @Test
    fun ipSbFallsBackToAsnOrganizationAndRejectsEmptyIp() {
        val info = PublicIpClient.parseIpSb(
            """{"ip":"1.1.1.1","asn_organization":"Cloudflare","country":"Australia"}"""
        )!!
        assertEquals("Cloudflare", info.isp)
        assertEquals("", info.asn)
        // 没有 country_code 时用国家名，别让国家一格空着
        assertEquals("Australia", info.country)
        assertNull(PublicIpClient.parseIpSb("""{"ip":""}"""))
    }

    // ---------- ipip.net（纯文本） ----------

    @Test
    fun ipipReadsTheChineseOneLiner() {
        val info = PublicIpClient.parseIpip(ipipBody)!!
        assertEquals("120.85.103.54", info.ip)
        assertEquals("中国", info.country)
        assertEquals("广东", info.region)
        assertEquals("广州", info.city)
        assertEquals("联通", info.isp)
        assertEquals("中国 · 广东 · 广州", info.location)
    }

    /** control：半角冒号与「来自：」的变体也要能读；纯 HTML 错误页必须判失败。 */
    @Test
    fun ipipToleratesColonVariantsButNotJunk() {
        val alt = PublicIpClient.parseIpip("当前 IP: 223.5.5.5 来自于: 中国 浙江 杭州 阿里巴巴")!!
        assertEquals("223.5.5.5", alt.ip)
        assertEquals("阿里巴巴", alt.isp)
        assertNull(PublicIpClient.parseIpip("<html><body>502 Bad Gateway</body></html>"))
        assertNull(PublicIpClient.parseIpip(""))
    }

    /** control：只给两段位置时不能把空位编成 "null"。 */
    @Test
    fun ipipWithShortPlaceStillHasAnIp() {
        val info = PublicIpClient.parseIpip("当前 IP：114.114.114.114 来自于：中国")!!
        assertEquals("114.114.114.114", info.ip)
        assertEquals("中国", info.country)
        assertEquals("", info.region)
        assertEquals("中国", info.location)
    }

    // ---------- 三家交叉核对 ----------

    /** 同一次出口 IP，三家解析出的 IP 必须一致；ISP 名称各家写法不同，不做相等断言。 */
    @Test
    fun allThreeSourcesAgreeOnTheEgressIp() {
        val ips = listOf(
            PublicIpClient.parseIpinfo(ipinfoBody)!!.ip,
            PublicIpClient.parseIpSb(ipSbBody)!!.ip,
            PublicIpClient.parseIpip(ipipBody)!!.ip
        )
        assertEquals(listOf("120.85.103.54", "120.85.103.54", "120.85.103.54"), ips)
    }
}
