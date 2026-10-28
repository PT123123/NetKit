# WiFi 扫描权限

## 每颗权限在做什么

| 权限 | 保护级别 | 用在哪 | 不给的后果 |
| --- | --- | --- | --- |
| `INTERNET` | normal（装机即给） | Ping / Trace / 端口扫描 / DNS / Whois / 发包 全部走 socket | 无：normal 权限没有拒绝态 |
| `ACCESS_NETWORK_STATE` | normal | `ConnectivityManager` 读当前网络、网关地址 | 无 |
| `ACCESS_WIFI_STATE` | normal | `WifiManager` 句柄本身、`scanResults`、`connectionInfo.rssi` | 无 |
| `NEARBY_WIFI_DEVICES`<br>`usesPermissionFlags="neverForLocation"` | runtime（Android 13+） | 13+ 扫描周边 AP 的唯一必要授权 | `getScanResults()` 返回空列表；`startScan()` 无效 |
| `ACCESS_FINE_LOCATION` | runtime | Android 12 及以下扫描的必要授权；13+ 作为「附近设备」被拒后的退路 | 12- 上列表恒空 |
| `ACCESS_COARSE_LOCATION` | runtime | 8.1 及以下扫描够用；9 起单独给不够 | 低版本上列表恒空 |

清单里已删掉 `CHANGE_WIFI_STATE`：本 App 从不调 `setWifiEnabled()`，多声明只会让授权列表更难解释。

## 按系统版本的必要条件

| 系统 | 需要的 runtime 授权 | 还要系统定位服务打开？ |
| --- | --- | --- |
| 8.0–8.1（API 26–27） | 精确或粗略定位任一 | 是 |
| 9–12（API 28–32） | `ACCESS_FINE_LOCATION` | 是 |
| 13+（API 33+） | `NEARBY_WIFI_DEVICES` **或** `ACCESS_FINE_LOCATION` | 走「附近设备」时**不要**；走定位时要 |

关键点是最后一条。旧代码把「系统定位服务已开」当成无条件前置，同时又给 `NEARBY_WIFI_DEVICES` 声明了
`neverForLocation`，等于一边说「我不拿这个定位」，一边要求用户开 GPS——13+ 上只授「附近设备」时页面仍然挂着
「未开启定位服务」的红字。现在只有「靠定位授权」这条路才检查定位服务。

另外两处连带修正：

- `connectionInfo.ssid` 在只授「附近设备」时会被系统打成 `<unknown ssid>`。旧代码拿 SSID 当采样前提，
  于是时序图永远不采点（看着像功能坏了）。改成只校验 `rssi` 落在 `-120..-1`。
- `scanResults` 在无授权时不抛异常，而是返回空列表；`SecurityException` 的 catch 保留只是兜 ROM 差异。

## 授权在界面上怎么看

WiFi 信号检测页在权限不齐时显示一张状态卡，逐条列出：
`WiFi 状态` / `附近设备` / `精确定位` / `系统定位服务`，每条标「已授权 / 未授权 / 不需要」，
旁边是「授权」「应用设置」「定位服务」三个动作。权限齐了这张卡自动收起。

底栏一行给出 `周边 N 个 AP · 最近扫描 HH:MM:SS · 当前信号 -XX dBm`，用来区分
「扫到了但列表是空的」和「根本没授权所以下不到东西」。

## 装机后用 adb 核

```
adb shell dumpsys package com.netkit.tools | grep -A6 "runtime permissions"
```

`granted=true` 的行即已给。`ACCESS_WIFI_STATE` 这类 normal 权限不会出现在这里（装机即给）。

## IP 信息查询 / 路由器管理要不要额外权限

不要。这两页用的都是清单里已有的 normal 权限，弹窗列表不会变长：

| 页面 | 做的事 | 用到的权限 |
| --- | --- | --- |
| IP 信息查询 · 公网段 | `HttpURLConnection` 走 HTTPS 拉三家公开元数据接口 | `INTERNET` |
| IP 信息查询 · 本机链路 | `ConnectivityManager.getLinkProperties()` 读地址/前缀/默认路由/DNS/MTU，失败时退回 `NetworkInterface` 与 `WifiManager.dhcpInfo` | `ACCESS_NETWORK_STATE`、`ACCESS_WIFI_STATE` |
| 路由器管理 | 读默认网关 → TCP connect 探 80/443/8080/8443/8081 → 用 `ACTION_VIEW` 交给浏览器 | `INTERNET`、`ACCESS_NETWORK_STATE` |

两处读数上的注意点：

- 公网段只发得出「我方出口 IP」这一个信息，三家接口都拿不到也不存储任何标识；没有任何 key、也没有自建上报。
- 「当前 WiFi 连接」那一卡里的 SSID/BSSID，在 Android 13+ 只授「附近设备」时会被系统打成 `<unknown ssid>`，
  页面上直接写成「已打码（需定位权限）」而不是留空——这条与上面 WiFi 页的采样修正是同一个原因。
- 探端口用 TCP connect 而非 SYN，无需 root；路由器防火墙普遍只放 ICMP 时会探不到，这时页面会写清楚
  「80/443/8080/8443 都没开」，并给出常见后台地址按钮，而不是显示一片空白。

