package com.netkit.tools.ui.wifi

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.netkit.tools.R

/**
 * 2.4G 信道分布图：每个 AP 画以其信道为中心、高度对应信号强度的峰形曲线。
 */
class ChannelGraphView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    data class Curve(val channel: Int, val rssi: Int, val label: String, val color: Int)

    private var curves: List<Curve> = emptyList()

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.graph_grid)
        strokeWidth = resources.displayMetrics.density
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.graph_label)
        textSize = resources.displayMetrics.density * 10
    }
    private val apLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = resources.displayMetrics.density * 9
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density * 1.5f
    }
    private val path = Path()

    fun setData(list: List<Curve>) {
        curves = list
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val padL = 22f * resources.displayMetrics.density
        val padR = 6f
        val padB = 20f
        val padT = 10f
        val drawableW = (w - padL - padR).coerceAtLeast(1f)
        val drawableH = (h - padT - padB).coerceAtLeast(1f)
        val channels = 1..14

        fun xOf(ch: Float): Float =
            padL + (ch - CHANNEL_MIN) / (CHANNEL_MAX - CHANNEL_MIN) * drawableW

        fun yOf(rssi: Int): Float = RssiScale.y(rssi, padT, drawableH)

        // dBm 参考线 + 信道竖线 + 编号
        for (r in RssiScale.GRID) {
            val y = yOf(r)
            canvas.drawLine(padL, y, w - padR, y, gridPaint)
            canvas.drawText(r.toString(), 2f, y + labelPaint.textSize / 3, labelPaint)
        }
        for (ch in channels) {
            val x = xOf(ch.toFloat())
            canvas.drawLine(x, padT, x, h - padB, gridPaint)
            canvas.drawText(ch.toString(), x - labelPaint.measureText(ch.toString()) / 2, h - 6f, labelPaint)
        }

        // 每个AP峰形
        val density = resources.displayMetrics.density
        curves.forEach { c ->
            if (c.channel !in channels) return@forEach
            val cx = xOf(c.channel.toFloat())
            val peakY = yOf(c.rssi)
            val baseY = h - padB
            val half = (xOf(c.channel + 2f) - cx).coerceAtLeast(2f)

            path.reset()
            path.moveTo(cx - half, baseY)
            path.lineTo(cx, peakY)
            path.lineTo(cx + half, baseY)
            path.close()
            fillPaint.color = withAlpha(c.color, 45)
            canvas.drawPath(path, fillPaint)
            strokePaint.color = c.color
            canvas.drawPath(path, strokePaint)

            apLabelPaint.color = c.color
            val text = if (c.label.length > 10) c.label.take(9) + "…" else c.label
            val tw = apLabelPaint.measureText(text)
            val maxX = (w - tw - 2f).coerceAtLeast(2f)
            val labelY = (peakY - 4f * density).coerceAtLeast(labelPaint.textSize + 2f)
            canvas.drawText(text, (cx - tw / 2).coerceIn(2f, maxX), labelY, apLabelPaint)
        }
    }

    private fun withAlpha(color: Int, alpha: Int): Int =
        Color.argb(alpha, Color.red(color), Color.green(color), Color.blue(color))

    companion object {
        private const val CHANNEL_MIN = 0.5f
        private const val CHANNEL_MAX = 14.5f

        val PALETTE = intArrayOf(
            0xFF1E88E5.toInt(),
            0xFFE53935.toInt(),
            0xFF43A047.toInt(),
            0xFF8E24AA.toInt(),
            0xFFFB8C00.toInt(),
            0xFF00ACC1.toInt(),
            0xFFD81B60.toInt(),
            0xFF7CB342.toInt(),
            0xFF5E35B1.toInt(),
            0xFFF4511E.toInt(),
            0xFF039BE5.toInt(),
            0xFFC0CA33.toInt()
        )
    }
}
