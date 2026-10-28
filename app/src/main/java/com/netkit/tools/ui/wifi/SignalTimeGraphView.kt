package com.netkit.tools.ui.wifi

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.netkit.tools.R
import java.util.Locale

/**
 * 当前连接网络的信号强度时序图（最近 60 秒）。
 */
class SignalTimeGraphView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private data class Sample(val at: Long, val rssi: Int)

    private val samples = ArrayDeque<Sample>()
    private val windowMs = 60_000L

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.graph_line)
        style = Paint.Style.STROKE
        strokeWidth = resources.displayMetrics.density * 2
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }
    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.graph_grid)
        strokeWidth = resources.displayMetrics.density
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.graph_label)
        textSize = resources.displayMetrics.density * 10
    }
    private val curPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = ContextCompat.getColor(context, R.color.graph_line)
        textSize = resources.displayMetrics.density * 12
        isFakeBoldText = true
    }

    /** 当前信号读数，由 WifiFragment 写入，页面底栏同时展示。 */
    val currentRssi: Int? get() = samples.lastOrNull()?.rssi

    fun addSample(rssi: Int) {
        val now = System.currentTimeMillis()
        samples.addLast(Sample(now, rssi))
        while (samples.isNotEmpty() && now - samples.first().at > windowMs) samples.removeFirst()
        invalidate()
    }

    fun clear() {
        samples.clear()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        val padL = 8f
        val padR = 52f
        val padT = 10f
        val padB = 12f
        val drawableW = (w - padL - padR).coerceAtLeast(1f)
        val drawableH = (h - padT - padB).coerceAtLeast(1f)

        fun yOf(rssi: Int): Float = RssiScale.y(rssi, padT, drawableH)

        // 参考线 -40/-60/-80
        for (r in RssiScale.GRID) {
            val y = yOf(r)
            canvas.drawLine(padL, y, w - padR, y, gridPaint)
            canvas.drawText(r.toString(), w - padR + 6f, y + labelPaint.textSize / 3, labelPaint)
        }

        if (samples.size < 2) return
        val start = samples.last().at - windowMs
        var prevX = 0f
        var prevY = 0f
        var hasPrev = false
        for (s in samples) {
            val x = padL + ((s.at - start).toFloat() / windowMs) * drawableW
            val y = yOf(s.rssi)
            if (hasPrev) canvas.drawLine(prevX, prevY, x, y, linePaint)
            prevX = x
            prevY = y
            hasPrev = true
        }
        val lastRssi = samples.last().rssi
        canvas.drawText(
            String.format(Locale.US, "%d dBm", lastRssi),
            w - padR + 2f,
            yOf(lastRssi) - 6f,
            curPaint
        )
    }
}
