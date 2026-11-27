package com.example.appic.views

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import com.example.appic.utils.statistics.StatisticsResult
import com.example.appic.utils.statistics.StatisticsRow
import com.example.appic.utils.statistics.ViewType
import java.util.Locale
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

class SimpleChartView : View {

    private var result: StatisticsResult? = null
    private var viewType = ViewType.BAR
    private var primaryColor = Color.parseColor("#2196F3")
    private var textColor = Color.DKGRAY
    private var dividerColor = Color.LTGRAY
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    constructor(context: Context?) : super(context)
    constructor(context: Context?, attrs: AttributeSet?) : super(context, attrs)
    constructor(context: Context?, attrs: AttributeSet?, defStyleAttr: Int) : super(
        context,
        attrs,
        defStyleAttr
    )

    fun setPrimaryColor(c: Int) {
        this.primaryColor = c
        invalidate()
    }

    fun setTextColor(c: Int) {
        this.textColor = c
        invalidate()
    }

    fun setDividerColor(c: Int) {
        this.dividerColor = c
        invalidate()
    }

    fun setViewType(type: ViewType) {
        this.viewType = type
        invalidate()
    }

    fun setResult(r: StatisticsResult?) {
        this.result = r
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val r = result
        val rows = r?.rows
        if (r == null || rows == null || rows.isEmpty()) {
            drawEmpty(canvas)
            return
        }
        when (viewType) {
            ViewType.BAR -> drawBars(canvas, rows)
            ViewType.PIE -> drawPie(canvas, rows)
            ViewType.LINE -> drawLine(canvas, rows)
            else -> drawEmpty(canvas)
        }
    }

    private fun drawEmpty(c: Canvas) {
        paint.color = textColor
        paint.textSize = px(14f)
        paint.textAlign = Paint.Align.CENTER
        c.drawText("Нет данных", width / 2f, height / 2f, paint)
    }

    private fun drawBars(c: Canvas, rows: MutableList<StatisticsRow?>) {
        val n = min(rows.size, 15)
        if (n == 0) return

        val w = width.toFloat()
        val h = height.toFloat()
        val labelH = px(50f)
        val barAreaH = h - labelH - px(20f)

        var maxValue = 0.0
        for (i in 0 until n) {
            val row = rows[i] ?: continue
            val metrics = row.metrics ?: continue
            if (metrics.isEmpty()) continue
            val v = metrics[0] ?: 0.0
            maxValue = max(maxValue, v)
        }
        if (maxValue <= 0) maxValue = 1.0

        val barW = (w - px(16f)) / n
        paint.textSize = px(10f)
        paint.textAlign = Paint.Align.CENTER

        for (i in 0 until n) {
            val row = rows[i] ?: continue
            val metrics = row.metrics ?: continue
            val v = if (metrics.isEmpty()) 0.0 else (metrics[0] ?: 0.0)

            val barH = (barAreaH * (v / maxValue)).toFloat()
            val left = px(8f) + i * barW + px(4f)
            val right = left + barW - px(8f)
            val top = px(20f) + (barAreaH - barH)
            val bottom = px(20f) + barAreaH

            paint.color = primaryColor
            c.drawRect(left, top, right, bottom, paint)

            paint.color = textColor
            c.drawText(formatNumber(v), (left + right) / 2, top - px(4f), paint)

            var label = row.label
            if (label != null && label.length > 10) label = label.substring(0, 9) + "…"
            c.drawText(
                if (label != null) label else "",
                (left + right) / 2, bottom + px(14f), paint
            )
        }
    }

    private fun drawPie(c: Canvas, rows: MutableList<StatisticsRow?>) {
        val n = min(rows.size, 8)

        // Считаем total по ВСЕМ строкам, иначе проценты врут при >8 группах
        var total = 0.0
        for (i in rows.indices) {
            val row = rows[i] ?: continue
            val metrics = row.metrics ?: continue
            if (metrics.isNotEmpty()) {
                total += metrics[0] ?: 0.0
            }
        }

        if (total <= 0) {
            drawEmpty(c)
            return
        }

        val cx = width / 2f - px(40f)
        val cy = height / 2f
        val radius = min(width, height) * 0.4f

        val colors = intArrayOf(
            primaryColor,
            Color.parseColor("#FF9800"),
            Color.parseColor("#4CAF50"),
            Color.parseColor("#E91E63"),
            Color.parseColor("#9C27B0"),
            Color.parseColor("#00BCD4"),
            Color.parseColor("#795548"),
            Color.parseColor("#607D8B")
        )

        var startAngle = -90f
        val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        for (i in 0 until n) {
            val row = rows[i] ?: continue
            val metrics = row.metrics ?: continue
            val v = if (metrics.isEmpty()) 0.0 else (metrics[0] ?: 0.0)
            val sweep = (v / total * 360f).toFloat()

            paint.color = colors[i % colors.size]
            c.drawArc(oval, startAngle, sweep, true, paint)
            startAngle += sweep
        }

        paint.textSize = px(10f)
        paint.textAlign = Paint.Align.LEFT

        var ly = cy - (n * px(16f)) / 2f
        for (i in 0 until n) {
            val row = rows[i] ?: continue
            val metrics = row.metrics ?: continue
            val v = if (metrics.isEmpty()) 0.0 else (metrics[0] ?: 0.0)
            val pct = if (total > 0) v / total * 100 else 0.0

            paint.color = colors[i % colors.size]
            c.drawRect(width * 0.7f, ly, width * 0.7f + px(10f), ly + px(10f), paint)

            paint.color = textColor
            var label = row.label
            if (label != null && label.length > 12) label = label.substring(0, 11) + "…"

            c.drawText(
                (if (label != null) label else "") + " · " + String.format(
                    Locale.getDefault(),
                    "%.0f",
                    pct
                ) + "%",
                width * 0.7f + px(14f), ly + px(9f), paint
            )
            ly += px(16f)
        }
    }

    private fun drawLine(c: Canvas, rows: MutableList<StatisticsRow?>) {
        val n = rows.size
        if (n == 0) return

        val w = width.toFloat()
        val h = height.toFloat()
        val pad = px(20f)
        val bottom = h - px(50f)

        var maxValue = 0.0
        for (i in 0 until n) {
            val row = rows[i] ?: continue
            val metrics = row.metrics ?: continue
            if (metrics.isNotEmpty()) {
                val v = metrics[0] ?: 0.0
                maxValue = max(maxValue, v)
            }
        }
        if (maxValue <= 0) maxValue = 1.0

        val dx = if (n > 1) (w - pad * 2) / (n - 1) else 0f
        val path = Path()

        for (i in 0 until n) {
            val row = rows[i] ?: continue
            val metrics = row.metrics ?: continue
            val v = if (metrics.isEmpty()) 0.0 else (metrics[0] ?: 0.0)

            val x = pad + i * dx
            val y = bottom - ((bottom - pad) * (v / maxValue)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = px(2f)
        paint.color = primaryColor
        c.drawPath(path, paint)

        paint.style = Paint.Style.FILL
        paint.textSize = px(9f)
        paint.textAlign = Paint.Align.CENTER

        for (i in 0 until n) {
            val row = rows[i] ?: continue
            val metrics = row.metrics ?: continue
            val v = if (metrics.isEmpty()) 0.0 else (metrics[0] ?: 0.0)

            val x = pad + i * dx
            val y = bottom - ((bottom - pad) * (v / maxValue)).toFloat()

            paint.color = primaryColor
            c.drawCircle(x, y, px(2f), paint)

            if (i % 2 == 0) {
                paint.color = textColor
                var label = row.label
                if (label != null && label.length > 7) label = label.substring(0, 6) + "…"
                c.drawText(if (label != null) label else "", x, bottom + px(14f), paint)
            }
        }
    }

    // ✅ Принимает kotlin.Double (примитив), а не java.lang.Double
    private fun formatNumber(v: Double): String {
        if (v == floor(v) && !v.isInfinite()) {
            return v.toLong().toString()
        }
        return String.format(Locale.getDefault(), "%.1f", v)
    }

    private fun px(dp: Float): Float {
        return dp * resources.displayMetrics.density
    }
}