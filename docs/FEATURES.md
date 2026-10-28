# 功能清单（对照 iptools.su）

[iptools.su](https://iptools.su) 是 IP Tools (WiFi Tools) 的官网，它的招牌能力是
**WiFi 分析 + IP 信息查询 + 路由器入口 + Ping + 局域网扫描**。本项目把这几项都补齐了，
并保留了原有更强的一层（路由追踪、TCP/UDP 发包、DNS、Whois）。

| iptools.su 的功能 | 本项目入口 | 实现位置 |
| --- | --- | --- |
| WiFi 分析（周边 AP、信号、信道） | WiFi 信号检测 | `ui/wifi/WifiFragment.kt`、`ChannelGraphView.kt`、`SignalTimeGraphView.kt`、`net/WifiBand.kt` |
| IP 信息查询 · 公网 IP / ISP / 位置 | IP 信息查询（上半屏） | `net/PublicIpClient.kt` → `ui/IpInfoFragment.kt` |
| IP 信息查询 · 内网 IP / 掩码 / 网关 / DNS | IP 信息查询（本机链路卡） | `net/LocalNetInfo.kt` → `ui/IpInfoFragment.kt` |
| 路由器管理入口 | 路由器管理 | `ui/RouterFragment.kt`（网关读数复用 `LocalNetInfo`） |
| Ping | Ping | `net/PingRunner.kt` → `ui/PingFragment.kt` |
| 局域网扫描 / 主机发现 | 主机 / 端口扫描 | `net/HostDiscoverer.kt`、`net/PortScanner.kt` → `ui/ScanFragment.kt` |
| —（它没有，本项目多出来的） | 路由追踪 / 发包工具 / DNS 查询 / Whois | `TracerouteRunner.kt`、`PacketSender.kt`、`DnsClient.kt`、`WhoisClient.kt` |

## 公网查询为什么是这三家

三家都是免密钥、免注册的公开接口，字段名互不相同，所以解析器一人一份、单测各钉各的 fixture
（`app/src/test/java/com/netkit/tools/net/PublicIpClientTest.kt`，fixture 是 2026-10-28 用 curl
在本机真实拉回来的响应）。

| 接口 | 给的字段 | 备注 |
| --- | --- | --- |
| `https://ipinfo.io/json` | ip、org（含 AS 号）、city/region/country、loc、timezone | 首选，字段最全 |
| `https://api-ipv4.ip.sb/geoip` | ip、isp、asn、city/region/country_code、latitude/longitude | 备份，键名与上面完全不同 |
| `https://myip.ipip.net` | 一行中文：`当前 IP：… 来自于：中国 广东 广州 联通` | 兜底，至少能给出出口 IP 与运营商 |

被排除的两家也有实测记录，不是猜的：`https://speed.cloudflare.com/meta` 在本机网络返回 `{}`
（空对象，读不出 IP），`https://api.ipify.org` 直接 `Connection was reset`。
把它们留在链路里只会让每次都白等一轮超时。

三家依次尝试，每失败一家就在底栏写一条人话说明；界面上「用的是哪一家」也看得见。

## 本机链路怎么读

`LocalNetInfo.read()` 走三层，前一层给不全就用后一层补：

1. `ConnectivityManager.getLinkProperties(activeNetwork)` — 地址+前缀长度、默认路由当网关、DNS 列表、MTU、网卡名。
2. `NetworkInterface` 遍历 — 只在内网 IPv4 都没读到时兜底（部分 ROM 不给 LinkProperties）。
3. `WifiManager.dhcpInfo` — 网关/掩码/DNS 的最后一层兜底；它的整型地址是小端字节序，
   必须「最低字节当第一个八位组」，写反了显示的就是 `1.1.168.192` 这种数（这条被
   `LocalNetInfoTest.dhcpIntIsLittleEndian` 用对照臂钉住了）。

`255.0.255.0` 这类非连续掩码不是合法子网掩码，`maskToPrefix()` 判 `null` 而不是硬凑一个前缀长度，
页面上掩码一格就显示 `--`。

## 验证到哪一步

- `./gradlew :app:testDebugUnitTest` → 27 个用例全绿（`LocalNetInfoTest` 12、`PublicIpClientTest` 9、`RssiScaleTest` 6）。
- `./gradlew :app:assembleDebug` → 通过；新页面文案用 `aapt2 dump strings` 从 APK 里读回确认打进包了。
- **真机尚未验证**：本机 `adb devices` 为空，没有连着的测试机。网关读数、端口探测和「进入路由器后台」
  这三件事必须在有设备、且连着 WiFi 的真实网络里点一遍才算数。
