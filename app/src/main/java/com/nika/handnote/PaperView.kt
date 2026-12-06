package com.nika.handnote

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.view.View
import kotlin.math.max

/**
 * The upper panel: a sheet of paper. Words are laid out like text – left to right,
 * wrapping to the next ruled line when a line is full – and each word sits exactly on its line.
 */
class PaperView(context: Context) : View(context) {

    var theme: PaperTheme = Themes.all[0]
        set(value) { field = value; relayout() }

    var entries: MutableList<Entry> = mutableListOf()
        set(value) { field = value; relayout() }

    /** Pen thickness in line units. */
    var penWidth = 0.055f
        set(value) { field = value; invalidate() }

    private val dp = resources.displayMetrics.density

    /** Distance between ruled lines in pixels. */
    var lineHeight = 46 * dp
        set(value) { field = value; relayout() }

    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val holePaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val cursorPaint = Paint(Paint.ANTI_ALIAS_FLAG)

    private class Placed(val word: Word, val x: Float, val line: Int)

    private val placed = ArrayList<Placed>()
    private var cursorX = 0f
    private var cursorLine = 0
    private var lineCount = 1

    var showCursor = true

    // ---- Geometry -------------------------------------------------------------------------

    private val topOffset get() = lineHeight * 1.3f
    private val marginX get() = if (theme.holes) 64 * dp else 52 * dp
    private val textLeft get() = marginX + lineHeight * 0.25f
    private val textRight get() = width - lineHeight * 0.35f
    private fun baselineY(line: Int) = topOffset + (line + 1) * lineHeight

    /** Bottom pixel of the line the cursor is on (used to auto‑scroll). */
    fun cursorBottom(): Int = (baselineY(cursorLine) + lineHeight * 0.5f).toInt()

    // ---- Layout ---------------------------------------------------------------------------

    fun relayout() {
        computeLayout(width)
        requestLayout()
        invalidate()
    }

    private fun computeLayout(w: Int) {
        placed.clear()
        val L = lineHeight
        val left = (if (theme.holes) 64 * dp else 52 * dp) + L * 0.25f
        val right = if (w > 0) w - L * 0.35f else Float.MAX_VALUE
        var x = left
        var line = 0
        var needGap = false

        for (e in entries) {
            when (e) {
                is Entry.Ink -> {
                    if (needGap) x += WORD_GAP * L
                    val ww = e.word.width * L
                    if (x > left && x + ww > right) {
                        line++
                        x = left
                    }
                    placed.add(Placed(e.word, x, line))
                    x += ww
                    needGap = true
                }
                Entry.Space -> {
                    x += SPACE * L
                    if (x > right) { line++; x = left; needGap = false }
                }
                Entry.NewLine -> {
                    line++
                    x = left
                    needGap = false
                }
            }
        }
        cursorX = if (needGap) x + WORD_GAP * L * 0.5f else x
        if (cursorX > right) { line++; cursorX = left }
        cursorLine = line
        lineCount = line + 1
    }

    /** Height needed to show all written lines plus a few empty ones. */
    fun contentHeight(): Int = (topOffset + (lineCount + 3) * lineHeight).toInt()

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        computeLayout(w)
        val wanted = contentHeight()
        val h = when (MeasureSpec.getMode(heightMeasureSpec)) {
            MeasureSpec.EXACTLY -> max(MeasureSpec.getSize(heightMeasureSpec), wanted)
            else -> max(wanted, suggestedMinimumHeight)
        }
        setMeasuredDimension(w, h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        computeLayout(w)
    }

    // ---- Drawing --------------------------------------------------------------------------

    override fun onDraw(canvas: Canvas) {
        drawPage(canvas, width, height, showCursor)
        if (showCursor) postInvalidateDelayed(530)
    }

    /** Draws the whole page. Also used to export the page as an image. */
    fun drawPage(canvas: Canvas, w: Int, h: Int, cursor: Boolean) {
        val t = theme
        val L = lineHeight
        canvas.drawColor(t.paper)

        // Ruling
        linePaint.color = t.line
        linePaint.strokeWidth = max(1f, 1.1f * dp)
        when (t.style) {
            PaperStyle.LINED -> {
                var y = topOffset + L
                while (y < h) {
                    canvas.drawLine(0f, y, w.toFloat(), y, linePaint)
                    y += L
                }
            }
            PaperStyle.GRID -> {
                val step = L / 2f
                linePaint.alpha = 130
                var y = topOffset + L
                while (y - step > 0) y -= step
                while (y < h) { canvas.drawLine(0f, y, w.toFloat(), y, linePaint); y += step }
                var x = textLeft % step
                while (x < w) { canvas.drawLine(x, 0f, x, h.toFloat(), linePaint); x += step }
                // Stronger lines where the writing sits
                linePaint.alpha = 255
                y = topOffset + L
                while (y < h) { canvas.drawLine(0f, y, w.toFloat(), y, linePaint); y += L }
            }
            PaperStyle.DOTTED -> {
                linePaint.style = Paint.Style.FILL
                val step = L / 2f
                val r = 1.4f * dp
                var y = topOffset + L
                while (y - step > 0) y -= step
                while (y < h) {
                    var x = textLeft % step
                    while (x < w) { canvas.drawCircle(x, y, r, linePaint); x += step }
                    y += step
                }
                linePaint.style = Paint.Style.STROKE
            }
            PaperStyle.PLAIN -> Unit
        }

        // Red margin
        t.margin?.let {
            linePaint.color = it
            linePaint.strokeWidth = 1.6f * dp
            canvas.drawLine(marginX, 0f, marginX, h.toFloat(), linePaint)
            if (t.name.contains("Legal")) {
                canvas.drawLine(marginX + 4 * dp, 0f, marginX + 4 * dp, h.toFloat(), linePaint)
            }
        }

        // Punched holes
        if (t.holes) {
            holePaint.color = darken(t.paper, 0.86f)
            var y = topOffset + L * 1.5f
            while (y < h) {
                canvas.drawCircle(24 * dp, y, 8 * dp, holePaint)
                y += L * 4
            }
        }

        // Ink
        inkPaint.color = t.ink
        inkPaint.strokeWidth = penWidth
        for (p in placed) {
            canvas.save()
            canvas.translate(p.x, baselineY(p.line))
            canvas.scale(L, L)
            canvas.drawPath(p.word.path(), inkPaint)
            canvas.restore()
        }

        // Blinking cursor
        if (cursor && (SystemClock.uptimeMillis() / 530) % 2 == 0L) {
            cursorPaint.color = t.ink
            cursorPaint.alpha = 150
            cursorPaint.strokeWidth = 2f * dp
            val by = baselineY(cursorLine)
            canvas.drawLine(cursorX, by - L * 0.72f, cursorX, by + L * 0.08f, cursorPaint)
        }
    }

    private fun darken(color: Int, f: Float): Int {
        val r = ((color shr 16 and 0xFF) * f).toInt()
        val g = ((color shr 8 and 0xFF) * f).toInt()
        val b = ((color and 0xFF) * f).toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    companion object {
        /** Automatic gap between two words (line units). */
        const val WORD_GAP = 0.32f
        /** Extra gap added by the Space button (line units). */
        const val SPACE = 0.55f
    }
}
