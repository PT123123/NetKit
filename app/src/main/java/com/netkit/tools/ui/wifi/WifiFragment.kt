package com.netkit.tools.ui.wifi

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import com.netkit.tools.R
import com.netkit.tools.databinding.FragmentWifiBinding
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class WifiFragment : Fragment(R.layout.fragment_wifi) {

    private var _b: FragmentWifiBinding? = null
    private val b get() = _b!!
    private val adapter = WifiAdapter()
    private lateinit var wifiManager: WifiManager
    private var lastScanAt: Long = 0
    private var scanState = ScanState.IDLE
    private var scanTimeoutJob: Job? = null

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
            if (result.values.any { it }) doScan() else refreshPermissionPanel()
        }

    private val scanReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val updated = intent.getBooleanExtra(WifiManager.EXTRA_RESULTS_UPDATED, false)
            if (scanState == ScanState.SCANNING) {
                scanTimeoutJob?.cancel()
                scanTimeoutJob = null
                scanState = if (updated) ScanState.COMPLETE else ScanState.FAILED
                if (updated) lastScanAt = System.currentTimeMillis()
            }
            refresh()
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        _b = FragmentWifiBinding.bind(view)
        wifiManager =
            requireContext().applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager

        b.apList.layoutManager = LinearLayoutManager(requireContext())
        b.apList.adapter = adapter

        b.btnScan.setOnClickListener { ensurePermissionThen { doScan() } }
        b.btnGrant.setOnClickListener { requestPermissions() }
        b.btnAppSettings.setOnClickListener { openAppSettings() }
        b.btnLocationSettings.setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }

        b.switchAuto.setOnCheckedChangeListener { _, checked ->
            if (checked) ensurePermissionThen { startLoops() } else stopLoops()
        }

        refresh()
        refreshPermissionPanel()
    }

    override fun onResume() {
        super.onResume()
        // 从系统设置授权回来时状态会变
        refreshPermissionPanel()
    }

    // ---------- 权限 ----------

    /** Android 13+ 且清单带 neverForLocation 时，「附近设备」足以扫描，不再依赖定位服务。 */
    private fun hasNearby(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            granted(Manifest.permission.NEARBY_WIFI_DEVICES)

    private fun hasLocation(): Boolean =
        granted(Manifest.permission.ACCESS_FINE_LOCATION) ||
            (Build.VERSION.SDK_INT <= Build.VERSION_CODES.O_MR1 &&
                granted(Manifest.permission.ACCESS_COARSE_LOCATION))

    private fun canScan(): Boolean = hasNearby() || hasLocation()

    /** 只有走定位这条路才要求系统定位服务打开。 */
    private fun locationServiceRequired(): Boolean = hasLocation() && !hasNearby()

    private fun locationServiceEnabled(): Boolean {
        val lm = requireContext().getSystemService(Context.LOCATION_SERVICE) as LocationManager
        return try {
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        } catch (_: Exception) {
            true
        }
    }

    private fun granted(permission: String): Boolean =
        ContextCompat.checkSelfPermission(requireContext(), permission) ==
            PackageManager.PERMISSION_GRANTED

    private fun requestPermissions() {
        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
        permissionLauncher.launch(perms)
    }

    private fun ensurePermissionThen(action: () -> Unit) {
        if (canScan()) action() else requestPermissions()
    }

    private fun openAppSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", requireContext().packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(intent)
    }

    private fun stateLabel(state: Boolean): String =
        getString(if (state) R.string.perm_granted else R.string.perm_denied)

    private fun refreshPermissionPanel() {
        val wifiStateOk = granted(Manifest.permission.ACCESS_WIFI_STATE)
        val scanOk = canScan()
        val serviceOk = !locationServiceRequired() || locationServiceEnabled()
        val ready = wifiStateOk && scanOk && serviceOk

        b.cardPermission.visibility = if (ready) View.GONE else View.VISIBLE
        if (ready) {
            b.tvStatus.text = statusLine()
            return
        }
        val lines = buildList {
            add("· ${getString(R.string.perm_wifi_state)}：${stateLabel(wifiStateOk)}")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add("· ${getString(R.string.perm_nearby)}：${stateLabel(hasNearby())}")
                add(
                    "· ${getString(R.string.perm_location)}：${
                        if (hasNearby()) getString(R.string.perm_not_required)
                        else stateLabel(hasLocation())
                    }"
                )
            } else {
                add("· ${getString(R.string.perm_location)}：${stateLabel(hasLocation())}")
            }
            add(
                "· ${getString(R.string.perm_location_service)}：${
                    if (!locationServiceRequired()) getString(R.string.perm_not_required)
                    else stateLabel(locationServiceEnabled())
                }"
            )
        }
        b.tvPermission.text =
            getString(if (scanOk) R.string.wifi_perm_partial else R.string.wifi_perm_missing)
        b.tvPermissionDetail.text = lines.joinToString("\n")
        b.btnGrant.visibility = if (scanOk) View.GONE else View.VISIBLE
        b.btnLocationSettings.visibility =
            if (locationServiceRequired() && !locationServiceEnabled()) View.VISIBLE else View.GONE
        b.tvStatus.text = statusLine()
    }

    private fun statusLine(): String {
        val count = adapter.itemCount
        val now = if (lastScanAt == 0L) "-" else TIME_FORMAT.format(Date(lastScanAt))
        val rssi = b.timeGraph.currentRssi?.let { "$it dBm" } ?: "-"
        val scanStatus = when (scanState) {
            ScanState.IDLE -> ""
            ScanState.SCANNING -> getString(R.string.wifi_scan_in_progress)
            ScanState.COMPLETE -> getString(R.string.wifi_scan_complete)
            ScanState.FAILED -> getString(R.string.wifi_scan_failed)
        }
        return getString(R.string.wifi_status, count, now, rssi) + scanStatus
    }

    // ---------- 扫描与展示 ----------

    private fun doScan() {
        refreshPermissionPanel()
        if (!canScan()) {
            refresh()
            return
        }

        val started = try {
            wifiManager.startScan()
        } catch (_: SecurityException) {
            false
        }
        scanTimeoutJob?.cancel()
        if (started) {
            scanState = ScanState.SCANNING
            scanTimeoutJob = viewLifecycleOwner.lifecycleScope.launch {
                delay(SCAN_TIMEOUT_MS)
                if (scanState == ScanState.SCANNING) {
                    scanState = ScanState.FAILED
                    scanTimeoutJob = null
                    refresh()
                }
            }
        } else {
            scanState = ScanState.FAILED
            scanTimeoutJob = null
        }
        refresh()
    }

    private fun refresh() {
        val results = try {
            wifiManager.scanResults
        } catch (_: SecurityException) {
            emptyList()
        }
        val aps = results.map { ApInfo.from(it) }.sortedByDescending { it.rssi }
        adapter.submitList(aps)

        val palette = ChannelGraphView.PALETTE
        b.channelGraph.setData(
            aps.filter { it.channel in 1..14 }
                .take(palette.size)
                .mapIndexed { i, ap ->
                    ChannelGraphView.Curve(ap.channel, ap.rssi, ap.ssid, palette[i])
                }
        )
        b.tvStatus.text = statusLine()
    }

    /**
     * 当前连接的信号读数。connectionInfo 在只授予「附近设备」时 SSID 会被打码，
     * 但 rssi 仍可用，所以不能拿 SSID 当采样前提。
     */
    private fun sampleCurrentRssi() {
        val graph = _b?.timeGraph ?: return
        try {
            @Suppress("DEPRECATION")
            val info = wifiManager.connectionInfo ?: return
            if (info.rssi in MIN_RSSI..-1) {
                graph.addSample(info.rssi)
                b.tvStatus.text = statusLine()
            }
        } catch (_: SecurityException) {
        }
    }

    // ---------- 自动刷新循环 ----------

    private var loopsStarted = false

    private fun startLoops() {
        if (loopsStarted) return
        loopsStarted = true
        doScan()
        lifecycleScope.launch {
            var ticks = 0
            while (isActive && loopsStarted) {
                delay(1000)
                ticks++
                sampleCurrentRssi()
                // 系统对 startScan 有频率限制，30s 一次留有余量
                if (ticks % 30 == 0) doScan()
            }
        }
    }

    private fun stopLoops() {
        loopsStarted = false
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            requireContext(), scanReceiver,
            IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        if (b.switchAuto.isChecked) ensurePermissionThen { startLoops() }
    }

    override fun onStop() {
        // 后台 startScan 被系统限流到 30 分钟几次，空转没有意义，回到前台再续
        stopLoops()
        scanTimeoutJob?.cancel()
        scanTimeoutJob = null
        if (scanState == ScanState.SCANNING) scanState = ScanState.IDLE
        requireContext().unregisterReceiver(scanReceiver)
        super.onStop()
    }

    override fun onDestroyView() {
        stopLoops()
        _b = null
        super.onDestroyView()
    }

    private companion object {
        const val MIN_RSSI = -120
        const val SCAN_TIMEOUT_MS = 20_000L
        val TIME_FORMAT = SimpleDateFormat("HH:mm:ss", Locale.US)
    }

    private enum class ScanState { IDLE, SCANNING, COMPLETE, FAILED }
}
