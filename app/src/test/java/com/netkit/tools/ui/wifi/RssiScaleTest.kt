package com.netkit.tools.ui.wifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class RssiScaleTest {

    @Test
    fun strongestReadingSitsOnTopEdge() {
        assertEquals(10f, RssiScale.y(-30, 10f, 200f), 0.01f)
    }

    @Test
    fun weakestReadingSitsOnBottomEdge() {
        assertEquals(210f, RssiScale.y(-100, 10f, 200f), 0.01f)
    }

    @Test
    fun scaleIsLinearInTheMiddle() {
        assertEquals(110f, RssiScale.y(-65, 10f, 200f), 0.01f)
    }

    @Test
    fun outOfRangeReadingsClampIntoPlot() {
        for (rssi in intArrayOf(0, -2147483648, 5, -130, -200)) {
            val y = RssiScale.y(rssi, 10f, 200f)
            assertTrue("$rssi 落到 $y 出了绘图区", y in 10f..210f)
        }
    }

    @Test
    fun wholeReadableRangeNeverThrows() {
        for (rssi in -130..10) {
            val y = RssiScale.y(rssi, 10f, 200f)
            assertTrue("$rssi -> $y", y >= 10f && y <= 210f)
        }
        for (r in RssiScale.GRID) {
            assertTrue(RssiScale.y(r, 10f, 200f) in 10f..210f)
        }
    }

    /**
     * control：复现闪退的那行旧代码。它必须抛，否则说明上面几条门根本没拍到缺陷。
     * 旧写法是 `rssi.coerceIn(0, bottom - top)`，即 coerceIn(0, -70)，min 大于 max。
     */
    @Test
    fun oldFormulaStillProvesItThrows() {
        val bottom = -100
        val top = -30
        try {
            (-60).coerceIn(0, bottom - top)
            fail("旧的 coerceIn(0, bottom - top) 没有抛异常，门已失效")
        } catch (expected: IllegalArgumentException) {
            assertTrue(expected.message!!.contains("less than minimum"))
        }
    }
}
