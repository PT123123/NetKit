package com.netkit.tools.ui

import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.updatePadding

/**
 * Android 15（targetSdk 35）起强制 edge-to-edge：内容会画到状态栏下面。
 * 这里显式打开同一行为，让所有版本走同一条路径，再由各个 View 补自己的 inset。
 */
fun AppCompatActivity.drawBehindSystemBars() {
    WindowCompat.setDecorFitsSystemWindows(window, false)
    // 顶栏是深色品牌蓝，状态栏图标保持浅色
    WindowInsetsControllerCompat(window, window.decorView).isAppearanceLightStatusBars = false
}

/** 顶栏：状态栏/挖孔的高度补成 padding，背景仍延伸到系统栏后面。 */
fun View.applyStatusBarPadding() {
    val baseTop = paddingTop
    val baseLeft = paddingLeft
    val baseRight = paddingRight
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.statusBars() or WindowInsetsCompat.Type.displayCutout()
        )
        v.updatePadding(top = baseTop + bars.top, left = baseLeft + bars.left, right = baseRight + bars.right)
        insets
    }
}

/** 可滚动内容：底部导航手势条补成 padding，配合 clipToPadding=false。 */
fun View.applyNavigationBarPadding() {
    val baseBottom = paddingBottom
    val baseLeft = paddingLeft
    val baseRight = paddingRight
    ViewCompat.setOnApplyWindowInsetsListener(this) { v, insets ->
        val bars = insets.getInsets(
            WindowInsetsCompat.Type.navigationBars() or WindowInsetsCompat.Type.displayCutout()
        )
        v.updatePadding(bottom = baseBottom + bars.bottom, left = baseLeft + bars.left, right = baseRight + bars.right)
        insets
    }
}
