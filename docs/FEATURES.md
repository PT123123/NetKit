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
在本机真实拉回来的响应；只有出口 IP 那一格换成了 `203.0.113.61` —— 这是 RFC 5737 的文档保留地址，
真实的那次读数三家一致，没必要把本机出口地址写进仓库）。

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

- `./gradlew :app:testDebugUnitTest` → 29 个用例全绿（`LocalNetInfoTest` 14、`PublicIpClientTest` 9、`RssiScaleTest` 6）。
- `./gradlew :app:assembleDebug` → 通过；新页面文案用 `aapt2 dump strings` 从 APK 里读回确认打进包了。
- **真机已验证**：联想平板 TB320FC（ZUI，连着 5G 频段的家用路由）。
  `app/src/androidTest/java/com/netkit/tools/ui/DeviceReadoutTest.kt` 用 `ActivityScenario` 把两张页面
  打开，再从 `findViewById` 读回界面上真正显示的每一格（不模拟点击），3 个用例全绿：

  | 界面读数 | 平板上的实际值 |
  | --- | --- |
  | 连接类型 / 网卡名 | WiFi / `wlan0` |
  | 内网 IPv4 · 掩码 · 广播 | `192.168.0.155/24` · `255.255.255.0` · `192.168.0.255` |
  | 默认网关 / DNS | `192.168.0.1` / `fd9b:a77:896b::1` `192.168.0.1` |
  | 公网出口（ipinfo.io） | `120.85.••.••`（本机出口 IP，这里抹掉后两段）· AS17622 · China Unicom Guangzhou network · CN·Guangdong·Guangzhou · `23.1167, 113.2500` |
  | 当前 WiFi | WPA2-PSK · CH 149 · 5G · 5745 MHz · -54 dBm · 720 Mbps |
  | 网关端口探测 | 80 与 443 开着，41999 没探到（这颗是对照臂，探到就说明判定把超时当成了成功） |

  debug 包带 `.debug` 后缀，和已装的正式包并存，跑完卸载 `com.netkit.tools.debug` /
  `com.netkit.tools.debug.test` 即可，不动用户的安装。跑法：
  `./gradlew :app:assembleDebug :app:assembleDebugAndroidTest` 后 `adb install -r -t` 两个包，
  `adb shell am instrument -w -e class com.netkit.tools.ui.DeviceReadoutTest com.netkit.tools.debug.test/androidx.test.runner.AndroidJUnitRunner`。

## 两处读数被 ROM 卡住，界面上说的是原因

- **MTU**：这台 ZUI 的 `LinkProperties` 就是 `MTU: 0`（`adb shell dumpsys connectivity` 里那颗
  wifi network 的 lp 段可以直接看到），`/sys/class/net/wlan0/mtu` 连 shell uid 都是
  `Permission denied`（SELinux 拦的，不是仅 root 不可读）。所以上面这格显示 **系统未给出**，
  而不是留一个看不出原因的 `--`。8.0–8.1 走不到 `getMtu()`（API 29 起才有），同样是这句话。
- **路由器 MAC**：Android 10 起非特权应用读到的 `connectionInfo.bssid` 恒为 `02:00:00:00:00:00`。
  这一格显示 **系统给出的是伪装地址**，不能说成「需定位权限」——那是 SSID 被打码的原因，两者不同。
  平板上 `dumpsys wifi` 里能看到真实 BSSID，但那是系统进程读的，App 拿不到。
