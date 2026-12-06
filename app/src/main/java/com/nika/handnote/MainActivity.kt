package com.nika.handnote

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.view.Menu
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.PopupMenu
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

class MainActivity : Activity() {

    private lateinit var root: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var divider: View
    private lateinit var titleView: TextView
    private lateinit var scroll: ScrollView
    private lateinit var paper: PaperView
    private lateinit var bottomArea: FrameLayout
    private lateinit var card: LinearLayout
    private lateinit var pad: WritingPadView
    private lateinit var doneButton: ImageButton
    private val barIcons = mutableListOf<ImageButton>()
    private val padIcons = mutableListOf<ImageButton>()

    private var entries = mutableListOf<Entry>()
    private var themeIndex = 0
    private var penIndex = 1
    private var sizeIndex = 1
    private var autoCommit = true

    private val penSizes = floatArrayOf(0.04f, 0.055f, 0.075f)
    private val penNames = arrayOf("Fine", "Medium", "Bold")
    private val lineSizesDp = floatArrayOf(36f, 46f, 60f)
    private val lineNames = arrayOf("Small", "Medium", "Large")

    private val dp by lazy { resources.displayMetrics.density }
    private val prefs by lazy { getSharedPreferences("handnote", Context.MODE_PRIVATE) }
    private val pageFile by lazy { File(filesDir, "page.json") }
    private val currentTheme get() = Themes.all[themeIndex]

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        themeIndex = prefs.getInt("theme", 0).coerceIn(0, Themes.all.lastIndex)
        penIndex = prefs.getInt("pen", 1).coerceIn(0, penSizes.lastIndex)
        sizeIndex = prefs.getInt("size", 1).coerceIn(0, lineSizesDp.lastIndex)
        autoCommit = prefs.getBoolean("auto", true)
        if (pageFile.exists()) entries = PageStore.fromJson(pageFile.readText())

        buildUi()
        applyTheme()
        applyPen()
        applyLineSize()
        pad.autoCommitDelay = if (autoCommit) 900L else 0L
        paper.entries = entries
        scrollToCursor(false)
    }

    private fun px(v: Float) = (v * dp).toInt()

    // ---------------------------------------------------------------------------------------
    // Layout
    // ---------------------------------------------------------------------------------------

    private fun buildUi() {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // ---- Top app bar ----
        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(20f), 0, px(4f), 0)
        }
        titleView = TextView(this).apply {
            text = "HandNote"
            textSize = 20f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        }
        topBar.addView(titleView, LinearLayout.LayoutParams(0, -2, 1f))
        topBar.addView(barIcon(R.drawable.ic_palette, "Paper theme") { showThemePicker() })
        topBar.addView(barIcon(R.drawable.ic_pen, "Pen thickness") { showPenMenu(it) })
        topBar.addView(barIcon(R.drawable.ic_text_size, "Line size") { showSizeMenu(it) })
        topBar.addView(barIcon(R.drawable.ic_more, "More options") { showOverflow(it) })
        root.addView(topBar, LinearLayout.LayoutParams(-1, px(56f)))

        divider = View(this)
        root.addView(divider, LinearLayout.LayoutParams(-1, maxOf(1, px(0.75f))))

        // ---- Paper ----
        paper = PaperView(this)
        scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            addView(paper, FrameLayout.LayoutParams(-1, -2))
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1.3f))

        // ---- Writing card (raised sheet at the bottom) ----
        bottomArea = FrameLayout(this)
        card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            elevation = 10 * dp
            clipToOutline = true
        }

        val toolRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(px(8f), px(8f), px(12f), 0)
        }
        toolRow.addView(padIcon(R.drawable.ic_space, "Space") { pad.commit(); addEntry(Entry.Space) })
        toolRow.addView(padIcon(R.drawable.ic_return, "New line") { pad.commit(); addEntry(Entry.NewLine) })
        toolRow.addView(padIcon(R.drawable.ic_undo, "Undo") { undo() })
        toolRow.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        doneButton = ImageButton(this).apply {
            setImageResource(R.drawable.ic_check)
            contentDescription = "Place word"
            scaleType = ImageView.ScaleType.CENTER
            elevation = 2 * dp
            setOnClickListener { pad.commit() }
        }
        toolRow.addView(doneButton, LinearLayout.LayoutParams(px(44f), px(44f)))
        card.addView(toolRow, LinearLayout.LayoutParams(-1, -2))

        pad = WritingPadView(this)
        pad.onWordReady = { word -> addEntry(Entry.Ink(word)) }
        card.addView(pad, LinearLayout.LayoutParams(-1, 0, 1f))

        bottomArea.addView(card, FrameLayout.LayoutParams(-1, -1).apply { topMargin = px(6f) })
        root.addView(bottomArea, LinearLayout.LayoutParams(-1, 0, 1f))

        // Keep content clear of the status / navigation bars (Android 15 edge-to-edge).
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(b.left, b.top, b.right, 0)
                card.setPadding(0, 0, 0, b.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(insets.systemWindowInsetLeft, insets.systemWindowInsetTop, insets.systemWindowInsetRight, 0)
                @Suppress("DEPRECATION")
                card.setPadding(0, 0, 0, insets.systemWindowInsetBottom)
            }
            insets
        }

        setContentView(root)
    }

    private fun barIcon(res: Int, desc: String, onClick: (View) -> Unit) =
        makeIcon(res, desc, onClick).also { barIcons.add(it) }

    private fun padIcon(res: Int, desc: String, onClick: (View) -> Unit) =
        makeIcon(res, desc, onClick).also { padIcons.add(it) }

    private fun makeIcon(res: Int, desc: String, onClick: (View) -> Unit): ImageButton =
        ImageButton(this).apply {
            setImageResource(res)
            contentDescription = desc
            tooltipText = desc
            scaleType = ImageView.ScaleType.CENTER
            layoutParams = LinearLayout.LayoutParams(px(48f), px(48f))
            setOnClickListener { v -> onClick(v) }
        }

    // ---------------------------------------------------------------------------------------
    // Theming
    // ---------------------------------------------------------------------------------------

    private fun withAlpha(color: Int, alpha: Int) = (color and 0x00FFFFFF) or (alpha shl 24)

    private fun applyTheme() {
        val t = currentTheme
        paper.theme = t
        pad.theme = t

        root.setBackgroundColor(t.paper)
        topBar.setBackgroundColor(t.paper)
        bottomArea.setBackgroundColor(t.paper)
        divider.setBackgroundColor(withAlpha(t.line, 0x99))
        titleView.setTextColor(t.barText)

        card.background = GradientDrawable().apply {
            setColor(t.pad)
            val r = 22 * dp
            cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
        }

        val iconTint = ColorStateList.valueOf(withAlpha(t.barText, 0xDD))
        val ripple = ColorStateList.valueOf(withAlpha(t.barText, 0x26))
        for (b in barIcons + padIcons) {
            b.imageTintList = iconTint
            b.background = RippleDrawable(ripple, null, null)   // borderless ripple
        }

        doneButton.imageTintList = ColorStateList.valueOf(t.paper)
        doneButton.background = RippleDrawable(
            ColorStateList.valueOf(withAlpha(t.paper, 0x40)),
            GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(t.ink) },
            null
        )

        if (Build.VERSION.SDK_INT >= 30) {
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (t.dark) 0 else light, light)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = if (t.dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
        if (Build.VERSION.SDK_INT < 35) {
            @Suppress("DEPRECATION")
            window.statusBarColor = t.paper
            @Suppress("DEPRECATION")
            window.navigationBarColor = t.pad
        }
    }

    private fun applyPen() {
        paper.penWidth = penSizes[penIndex]
        pad.penWidth = penSizes[penIndex]
    }

    private fun applyLineSize() {
        paper.lineHeight = lineSizesDp[sizeIndex] * dp
    }

    // ---------------------------------------------------------------------------------------
    // Menus
    // ---------------------------------------------------------------------------------------

    private fun showPenMenu(anchor: View) {
        val m = PopupMenu(this, anchor)
        penNames.forEachIndexed { i, n -> m.menu.add(1, i + 1, i, n) }
        m.menu.setGroupCheckable(1, true, true)
        m.menu.findItem(penIndex + 1)?.isChecked = true
        m.setOnMenuItemClickListener { item ->
            penIndex = item.itemId - 1
            prefs.edit().putInt("pen", penIndex).apply()
            applyPen()
            true
        }
        m.show()
    }

    private fun showSizeMenu(anchor: View) {
        val m = PopupMenu(this, anchor)
        lineNames.forEachIndexed { i, n -> m.menu.add(1, i + 1, i, "$n lines") }
        m.menu.setGroupCheckable(1, true, true)
        m.menu.findItem(sizeIndex + 1)?.isChecked = true
        m.setOnMenuItemClickListener { item ->
            sizeIndex = item.itemId - 1
            prefs.edit().putInt("size", sizeIndex).apply()
            applyLineSize()
            scrollToCursor(false)
            true
        }
        m.show()
    }

    private fun showOverflow(anchor: View) {
        val m = PopupMenu(this, anchor)
        m.menu.add(Menu.NONE, 1, 1, "Place words automatically").apply {
            isCheckable = true
            isChecked = autoCommit
        }
        m.menu.add(Menu.NONE, 2, 2, "Save page as image")
        m.menu.add(Menu.NONE, 3, 3, "Clear page")
        m.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                1 -> {
                    autoCommit = !autoCommit
                    prefs.edit().putBoolean("auto", autoCommit).apply()
                    pad.autoCommitDelay = if (autoCommit) 900L else 0L
                }
                2 -> saveImage()
                3 -> confirmClear()
            }
            true
        }
        m.show()
    }

    /** Grid of small paper previews to choose a theme. */
    private fun showThemePicker() {
        val grid = GridLayout(this).apply {
            columnCount = 2
            setPadding(px(16f), px(8f), px(16f), px(4f))
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("Paper")
            .setView(ScrollView(this).apply { addView(grid) })
            .setNegativeButton("Close", null)
            .create()

        Themes.all.forEachIndexed { i, t ->
            val cell = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(px(6f), px(6f), px(6f), px(10f))
                isClickable = true
                background = RippleDrawable(
                    ColorStateList.valueOf(0x22000000), null,
                    GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = 12 * dp }
                )
                setOnClickListener {
                    themeIndex = i
                    prefs.edit().putInt("theme", i).apply()
                    applyTheme()
                    dialog.dismiss()
                }
            }
            cell.addView(
                ThemeSwatch(this, t, i == themeIndex),
                LinearLayout.LayoutParams(px(120f), px(84f))
            )
            cell.addView(TextView(this).apply {
                text = t.name
                textSize = 13f
                setTextColor(0xFF37474F.toInt())
                gravity = Gravity.CENTER
                setPadding(0, px(6f), 0, 0)
            })
            grid.addView(cell, GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
            })
        }
        dialog.show()
    }

    // ---------------------------------------------------------------------------------------
    // Actions
    // ---------------------------------------------------------------------------------------

    private fun addEntry(e: Entry) {
        entries.add(e)
        paper.relayout()
        save()
        scrollToCursor(true)
    }

    private fun undo() {
        if (pad.hasInk()) {        // first undo clears what is still on the pad
            pad.clearPad()
            return
        }
        if (entries.isEmpty()) return
        entries.removeAt(entries.lastIndex)
        paper.relayout()
        save()
        scrollToCursor(true)
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setTitle("Clear this page?")
            .setMessage("Everything you've written will be removed. This can't be undone.")
            .setPositiveButton("Clear") { _, _ ->
                entries.clear()
                pad.clearPad()
                paper.relayout()
                save()
                scroll.scrollTo(0, 0)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun scrollToCursor(smooth: Boolean) {
        scroll.post {
            val target = (paper.cursorBottom() - scroll.height + paper.lineHeight.toInt()).coerceAtLeast(0)
            if (target > scroll.scrollY || paper.cursorBottom() < scroll.scrollY) {
                if (smooth) scroll.smoothScrollTo(0, target) else scroll.scrollTo(0, target)
            }
        }
    }

    private fun save() {
        try {
            pageFile.writeText(PageStore.toJson(entries))
        } catch (e: Exception) { }
    }

    /** Saves the whole page as a PNG in Pictures/HandNote. */
    private fun saveImage() {
        if (paper.width == 0) return
        val w = paper.width
        val h = maxOf(paper.contentHeight(), scroll.height)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        paper.drawPage(Canvas(bmp), w, h, cursor = false)
        val name = "HandNote_${System.currentTimeMillis()}.png"
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, name)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/HandNote")
                }
                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: throw IllegalStateException("No storage")
                contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                toast("Saved to Pictures/HandNote")
            } else {
                val dir = getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: filesDir
                val f = File(dir, name)
                FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                toast("Saved to ${f.absolutePath}")
            }
        } catch (e: Exception) {
            toast("Couldn't save the image")
        } finally {
            bmp.recycle()
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    override fun onPause() {
        super.onPause()
        if (pad.hasInk()) pad.commit()   // don't lose a half-finished word
        save()
    }
}

/** Small paper preview used in the theme picker. */
private class ThemeSwatch(context: Context, val t: PaperTheme, val selected: Boolean) : View(context) {
    private val dp = resources.displayMetrics.density
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val clip = Path()
    private val ink = Path()

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val r = 10 * dp
        val inset = 3 * dp
        rect.set(inset, inset, w - inset, h - inset)

        canvas.save()
        clip.reset()
        clip.addRoundRect(rect, r, r, Path.Direction.CW)
        canvas.clipPath(clip)
        canvas.drawColor(t.paper)

        val step = (h - 2 * inset) / 4.5f
        p.style = Paint.Style.STROKE
        p.color = t.line
        p.strokeWidth = 1 * dp
        when (t.style) {
            PaperStyle.LINED -> {
                var y = inset + step
                while (y < h) { canvas.drawLine(0f, y, w, y, p); y += step }
            }
            PaperStyle.GRID -> {
                val s = step / 2
                var y = inset
                while (y < h) { canvas.drawLine(0f, y, w, y, p); y += s }
                var x = inset
                while (x < w) { canvas.drawLine(x, 0f, x, h, p); x += s }
            }
            PaperStyle.DOTTED -> {
                p.style = Paint.Style.FILL
                val s = step / 2
                var y = inset + s
                while (y < h) {
                    var x = inset + s
                    while (x < w) { canvas.drawCircle(x, y, 1.2f * dp, p); x += s }
                    y += s
                }
            }
            PaperStyle.PLAIN -> Unit
        }
        t.margin?.let { m ->
            p.style = Paint.Style.STROKE
            p.color = m
            canvas.drawLine(inset + 22 * dp, 0f, inset + 22 * dp, h, p)
        }

        // A little handwriting squiggle in the theme's ink
        p.style = Paint.Style.STROKE
        p.color = t.ink
        p.strokeWidth = 2 * dp
        p.strokeCap = Paint.Cap.ROUND
        p.strokeJoin = Paint.Join.ROUND
        val by = inset + step * 2
        val x0 = inset + 30 * dp
        ink.reset()
        ink.moveTo(x0, by)
        ink.cubicTo(x0 + 6 * dp, by - 14 * dp, x0 + 10 * dp, by - 2 * dp, x0 + 14 * dp, by - 6 * dp)
        ink.cubicTo(x0 + 18 * dp, by - 12 * dp, x0 + 22 * dp, by + 1 * dp, x0 + 28 * dp, by - 5 * dp)
        ink.cubicTo(x0 + 34 * dp, by - 11 * dp, x0 + 38 * dp, by, x0 + 46 * dp, by - 4 * dp)
        canvas.drawPath(ink, p)
        canvas.restore()

        // Border / selection ring
        p.style = Paint.Style.STROKE
        if (selected) {
            p.color = 0xFF1A73E8.toInt()
            p.strokeWidth = 2.5f * dp
        } else {
            p.color = 0x22000000
            p.strokeWidth = 1 * dp
        }
        canvas.drawRoundRect(rect, r, r, p)
    }
}
