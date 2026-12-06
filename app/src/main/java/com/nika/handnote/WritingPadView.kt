package com.nika.handnote

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import kotlin.math.max
import kotlin.math.min

/**
 * The bottom panel: write a word with your finger between the guide lines.
 * When you stop writing for a moment (or press ✓) the word is converted into line units
 * and handed to [onWordReady], which places it on the paper.
 */
class WritingPadView(context: Context) : View(context) {

    var theme: PaperTheme = Themes.all[0]
        set(value) { field = value; invalidate() }

    /** Called with the finished word. */
    var onWordReady: ((Word) -> Unit)? = null

    /** Milliseconds of no writing before the word is sent automatically. 0 = only with the ✓ button. */
    var autoCommitDelay = 900L

    /** Pen thickness in line units (same value the paper uses). */
    var penWidth = 0.055f
        set(value) { field = value; invalidate() }

    private val dp = resources.displayMetrics.density

    private val strokes = mutableListOf<ArrayList<Float>>()
    private var current: ArrayList<Float>? = null

    private val commitRunnable = Runnable { commit() }

    private val inkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val guidePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val hintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val tmpPath = Path()

    // Guide lines (fractions of the pad height). Write small letters between MID and BASE,
    // tall letters up to TOP, tails (g, y, p) below BASE.
    private val topGuide get() = height * 0.20f
    private val baseLine get() = height * 0.68f
    private val midGuide get() = (topGuide + baseLine) / 2f

    /** Height of the TOP→BASE band in pixels. */
    private val band get() = baseLine - topGuide

    fun hasInk() = strokes.isNotEmpty()

    fun clearPad() {
        removeCallbacks(commitRunnable)
        strokes.clear()
        current = null
        invalidate()
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                removeCallbacks(commitRunnable)
                parent?.requestDisallowInterceptTouchEvent(true)
                val s = ArrayList<Float>()
                s.add(x); s.add(y)
                strokes.add(s)
                current = s
                invalidate()
            }
            MotionEvent.ACTION_MOVE -> {
                val s = current ?: return true
                for (h in 0 until event.historySize) {
                    addPoint(s, event.getHistoricalX(h), event.getHistoricalY(h))
                }
                addPoint(s, x, y)
                invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                current?.let { addPoint(it, x, y) }
                current = null
                if (autoCommitDelay > 0) postDelayed(commitRunnable, autoCommitDelay)
                invalidate()
            }
        }
        return true
    }

    private fun addPoint(s: ArrayList<Float>, x: Float, y: Float) {
        val lx = s[s.size - 2]
        val ly = s[s.size - 1]
        val dx = x - lx
        val dy = y - ly
        // Skip points that are too close – keeps data small and curves smooth.
        if (dx * dx + dy * dy < (1.2f * dp) * (1.2f * dp)) return
        s.add(x); s.add(y)
    }

    /**
     * Turns the pixels on the pad into a [Word] in line units and sends it to the paper.
     *
     * The TOP→BASE band of the pad becomes [CAP_HEIGHT] of a paper line, so a letter that
     * touches the top guide on the pad reaches the same height on every paper line.
     */
    fun commit() {
        removeCallbacks(commitRunnable)
        if (strokes.isEmpty() || band <= 0f) return

        var minX = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        for (s in strokes) {
            var i = 0
            while (i < s.size) {
                minX = min(minX, s[i]); maxX = max(maxX, s[i]); i += 2
            }
        }

        var scale = CAP_HEIGHT / band
        val base = baseLine

        // First pass: find how high / low the word goes in line units.
        var minY = 0f
        var maxY = 0f
        for (s in strokes) {
            var i = 1
            while (i < s.size) {
                val ny = (s[i] - base) * scale
                minY = min(minY, ny); maxY = max(maxY, ny); i += 2
            }
        }
        // If someone wrote huge letters, shrink so the word still fits inside the line.
        var fit = 1f
        if (minY < -MAX_UP) fit = min(fit, MAX_UP / -minY)
        if (maxY > MAX_DOWN) fit = min(fit, MAX_DOWN / maxY)
        scale *= fit

        val out = ArrayList<FloatArray>(strokes.size)
        for (s in strokes) {
            val arr = FloatArray(s.size)
            var i = 0
            while (i < s.size) {
                arr[i] = (s[i] - minX) * scale
                arr[i + 1] = (s[i + 1] - base) * scale
                i += 2
            }
            out.add(arr)
        }
        val width = max((maxX - minX) * scale, 0.08f)

        strokes.clear()
        current = null
        invalidate()
        onWordReady?.invoke(Word(out, width))
    }

    override fun onDetachedFromWindow() {
        removeCallbacks(commitRunnable)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        val t = theme
        canvas.drawColor(t.pad)

        val w = width.toFloat()
        val side = 16 * dp

        // Guide lines
        guidePaint.color = t.padGuide
        guidePaint.strokeWidth = 1f * dp
        guidePaint.alpha = 160
        guidePaint.pathEffect = DashPathEffect(floatArrayOf(6 * dp, 6 * dp), 0f)
        canvas.drawLine(side, topGuide, w - side, topGuide, guidePaint)

        guidePaint.alpha = 90
        guidePaint.pathEffect = DashPathEffect(floatArrayOf(3 * dp, 6 * dp), 0f)
        canvas.drawLine(side, midGuide, w - side, midGuide, guidePaint)

        guidePaint.alpha = 255
        guidePaint.pathEffect = null
        guidePaint.strokeWidth = 1.5f * dp
        canvas.drawLine(side, baseLine, w - side, baseLine, guidePaint)

        if (strokes.isEmpty()) {
            hintPaint.color = t.padGuide
            hintPaint.alpha = 170
            hintPaint.textSize = 13 * dp
            hintPaint.letterSpacing = 0.04f
            canvas.drawText("Write a word on the line", w / 2f, height * 0.88f, hintPaint)
        }

        // Ink – same thickness relationship as on the paper, so it looks the same.
        inkPaint.color = t.ink
        inkPaint.strokeWidth = max(penWidth * band / CAP_HEIGHT, 2f * dp)
        for (s in strokes) {
            tmpPath.reset()
            Word.appendSmooth(tmpPath, s.toFloatArray())
            canvas.drawPath(tmpPath, inkPaint)
        }
    }

    companion object {
        /** How tall (in line units) a letter that touches the top guide becomes on the paper. */
        const val CAP_HEIGHT = 0.62f
        /** Max a word may rise above the paper line (line units). */
        const val MAX_UP = 0.95f
        /** Max a word may hang below the paper line (line units). */
        const val MAX_DOWN = 0.42f
    }
}
