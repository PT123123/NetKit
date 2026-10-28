# NetKit · 网络工具箱

一个 Android 网络工具 App：WiFi 信号与信道分析、IP 信息查询、路由器后台入口、Ping、路由追踪、
局域网主机/端口扫描、TCP/UDP 发包、DNS 查询、Whois。功能对标 [iptools.su](https://iptools.su)，
对照表和「为什么公网查询选了这三家接口」写在 [docs/FEATURES.md](docs/FEATURES.md)。

- Kotlin，无 Compose，界面是 View + Material 3
- `minSdk 26` / `targetSdk 35` / `compileSdk 35`
- 唯一第三方库：`dnsjava`（自己实现 DNS 记录查询）；其余都走系统 API

## 构建

需要 JDK 17 和 Android SDK（platform 35、build-tools）。SDK 路径写在 `local.properties` 的 `sdk.dir`。

```bash
./gradlew :app:assembleDebug      # app/build/outputs/apk/debug/app-debug.apk
./gradlew :app:testDebugUnitTest  # 纯函数与解析器的 JVM 单测
./gradlew :app:lintDebug          # 静态检查

# 真机读数门（连着 WiFi 的设备；debug 包带 .debug 后缀，不会顶掉已装的正式包）
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
adb install -r -t app/build/outputs/apk/debug/app-debug.apk
adb install -r -t app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -e class com.netkit.tools.ui.DeviceReadoutTest \
  com.netkit.tools.debug.test/androidx.test.runner.AndroidJUnitRunner
adb logcat -d -s NetKitDevice:I   # 界面上每一格的真实读数打在日志里
```

## 签名

`app/build.gradle.kts` 里没有口令。-release 构建从仓库外的 `keystore.properties` 读：

```properties
storeFile=keystore/netkit.keystore
storePassword=…
keyAlias=…
keyPassword=…
```

`keystore/`、`keystore.properties`、`local.properties` 都在 `.gitignore` 里。
换机器时自己生成一份即可（不沿用别人的密钥）：

```bash
keytool -genkeypair -v -keystore keystore/netkit.keystore -alias netkit \
  -keyalg RSA -keysize 2048 -validity 10000
```

没有这两个文件时，release 构建照样通过，只是产物不签名——CI 上不会因此卡住。

## 权限

装机即给的：`INTERNET`、`ACCESS_NETWORK_STATE`、`ACCESS_WIFI_STATE`。
要弹窗问的只有周边 AP 扫描那一件事：Android 13+ 要「附近设备」，Android 12 及以下要「精确定位」。
IP 信息查询和路由器管理两页不需要任何额外授权。逐条说明、按系统版本的必要条件、
以及界面上怎么核对授权状态，写在 [docs/PERMISSIONS.md](docs/PERMISSIONS.md)。

## 目录

```
app/src/main/java/com/netkit/tools/
  net/   探测与解析：PingRunner / TracerouteRunner / PortScanner / HostDiscoverer /
         PacketSender / DnsClient / WhoisClient / LocalNetInfo / PublicIpClient / WifiBand
  ui/    每个工具一页；ToolType 决定首页卡片顺序，ConsoleFragment 是「输入 + 输出」类页面的基类
         ui/wifi/ 是 WiFi 页与两张自绘图表
docs/    FEATURES.md（功能对照）、PERMISSIONS.md（权限）
```
