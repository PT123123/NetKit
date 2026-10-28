package com.netkit.tools.net

/**
 * 802.11 中心频率 ↔ 信道/频段换算。
 */
object WifiBand {

    /** 信道号；算不出（异常频点）时返回 0。 */
    fun channel(freqMHz: Int): Int = when {
        freqMHz in 2412..2484 -> (freqMHz - 2412) / 5 + 1
        freqMHz in 5170..5895 -> (freqMHz - 5000) / 5
        freqMHz >= 5955 -> (freqMHz - 5950) / 5
        else -> 0
    }

    fun name(freqMHz: Int): String = when {
        freqMHz in 2412..2484 -> "2.4G"
        freqMHz in 5170..5895 -> "5G"
        freqMHz >= 5955 -> "6G"
        freqMHz <= 0 -> "未知"
        else -> "未知"
    }

    /** "CH 6 · 5G" 这样的一行读数；频点未知时只写"未知"。 */
    fun label(freqMHz: Int): String {
        val ch = channel(freqMHz)
        return if (ch == 0) name(freqMHz) else "CH $ch · ${name(freqMHz)}"
    }
}
