package com.example.appic.utils.publish

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import java.io.File
import java.io.FileOutputStream

class PdfBuilder(format: PageFormat) {

    private val story = format == PageFormat.STORY
    private val pageW = if (story) 405 else 595
    private val pageH = if (story) 720 else 842
    private val margin = if (story) 20f else 40f
    private val gap = if (story) 10f else 14f
    private val titleSize = if (story) 17f else 21f
    private val bodySize = if (story) 10.5f else 11.5f
    private val contentW = pageW - 2 * margin
    private val contentH = pageH - 2 * margin

    private var doc: PdfDocument? = null
    private var page: PdfDocument.Page? = null
    private var canvas: Canvas? = null
    private var pageIndex = 0
    private var y = 0f

    private val titlePaint = TextPaint().apply {
        isAntiAlias = true
        color = Color.BLACK
        textSize = titleSize
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }
    private val bodyPaint = TextPaint().apply {
        isAntiAlias = true
        color = Color.BLACK
        textSize = bodySize
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }

    fun build(content: PublishContent, images: MutableList<PreparedImage>, out: File) {
        doc = PdfDocument()
        newPage()

        drawLayout(layout(content.title, titlePaint, Layout.Alignment.ALIGN_CENTER))
        y += gap

        if (content.body.isNotEmpty()) {
            drawLayout(layout(content.body, bodyPaint, Layout.Alignment.ALIGN_NORMAL))
            y += gap * 0.6f
        }

        for (b in content.blocks) {
            val text = if (b.label != null) "${b.label}: ${b.text}" else b.text
            val sp = SpannableStringBuilder(text)
            if (b.label != null) {
                sp.setSpan(
                    StyleSpan(Typeface.BOLD), 0,
                    (b.label.length + 1).coerceAtMost(text.length),
                    SpannableStringBuilder.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
            drawLayout(layout(sp, bodyPaint, Layout.Alignment.ALIGN_NORMAL))
            y += 3f
        }

        if (images.isNotEmpty()) {
            y += gap
            if (story) drawSingleColumn(images) else drawTwoColumns(images)
        }

        page?.let { doc?.finishPage(it) }
        page = null
        FileOutputStream(out).use { doc?.writeTo(it) }
        doc?.close()
        doc = null
    }

    private fun newPage() {
        page?.let { doc?.finishPage(it) }
        pageIndex++
        val info = PdfDocument.PageInfo.Builder(pageW, pageH, pageIndex).create()
        val p = doc!!.startPage(info)
        page = p
        canvas = p.canvas
        y = margin
    }

    private fun ensure(space: Float) {
        if (y + space > pageH - margin) newPage()
    }

    private fun layout(
        text: CharSequence,
        paint: TextPaint,
        align: Layout.Alignment
    ): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, contentW.toInt())
            .setAlignment(align)
            .setLineSpacing(0f, 1.15f)
            .setIncludePad(false)
            .build()

    /** Рисует текст с переносом на следующие страницы по строкам. */
    private fun drawLayout(l: StaticLayout) {
        var line = 0
        while (line < l.lineCount) {
            val available = pageH - margin - y
            val oneLine = (l.getLineBottom(line) - l.getLineTop(line)).toFloat()
            if (oneLine > available) {
                newPage()
                continue
            }
            var end = line
            var height = 0f
            while (end < l.lineCount) {
                val h = (l.getLineBottom(end) - l.getLineTop(line)).toFloat()
                if (h > available) break
                height = h
                end++
            }
            if (end == line) { newPage(); continue }

            val c = canvas ?: return
            c.save()
            c.clipRect(margin, y, pageW - margin, y + height)
            c.translate(margin, y - l.getLineTop(line))
            l.draw(c)
            c.restore()
            y += height
            line = end
        }
    }

    private fun drawTwoColumns(images: MutableList<PreparedImage>) {
        val colW = (contentW - gap) / 2f
        var i = 0
        while (i < images.size) {
            val a = images[i]
            val b = if (i + 1 < images.size) images[i + 1] else null
            val ha = scaledHeight(a, colW)
            val hb = if (b != null) scaledHeight(b, colW) else 0f
            val rowH = maxOf(ha, hb)
            ensure(rowH)
            val c = canvas ?: return
            drawBitmap(c, a, margin, y, colW, ha)
            if (b != null) drawBitmap(c, b, margin + colW + gap, y, colW, hb)
            y += rowH + gap
            i += 2
        }
    }

    private fun drawSingleColumn(images: MutableList<PreparedImage>) {
        for (img in images) {
            var w = contentW
            var h = scaledHeight(img, w)
            if (h > contentH) {
                val k = contentH / h
                w *= k
                h = contentH
            }
            ensure(h)
            val c = canvas ?: return
            val x = margin + (contentW - w) / 2f
            drawBitmap(c, img, x, y, w, h)
            y += h + gap
        }
    }

    private fun scaledHeight(img: PreparedImage, w: Float): Float {
        if (img.width <= 0) return w
        val h = w * img.height.toFloat() / img.width.toFloat()
        return if (h > contentH) contentH else h
    }

    private fun drawBitmap(
        c: Canvas, img: PreparedImage, x: Float, y: Float, w: Float, h: Float
    ) {
        val src = android.graphics.Rect(0, 0, img.width, img.height)
        val dst = android.graphics.RectF(x, y, x + w, y + h)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        paint.isFilterBitmap = true
        c.drawBitmap(img.bitmap, src, dst, paint)
    }
}