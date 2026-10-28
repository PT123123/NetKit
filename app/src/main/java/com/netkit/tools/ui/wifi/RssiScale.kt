package com.netkit.tools.ui.wifi

/**
 * dBm 纵轴换算。TOP 贴绘图区上沿，BOTTOM 贴下沿，超出范围的读数贴边。
 */
internal object RssiScale {
    const val TOP = -30
    const val BOTTOM = -100
    const val SPAN = TOP - BOTTOM
    val GRID = intArrayOf(-40, -60, -80)

    /** 读数对应的 y 坐标；padTop 为上沿，plotH 为绘图区高度。 */
    fun y(rssi: Int, padTop: Float, plotH: Float): Float {
        val clamped = rssi.coerceIn(BOTTOM, TOP)
        return padTop + ((TOP - clamped) / SPAN.toFloat()) * plotH
    }
}
