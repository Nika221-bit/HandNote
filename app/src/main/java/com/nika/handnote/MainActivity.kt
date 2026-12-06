package com.nika.handnote

import android.app.Activity
import android.app.AlertDialog
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.io.FileOutputStream

class MainActivity : Activity() {

    private lateinit var root: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var titleView: TextView
    private lateinit var controls: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var paper: PaperView
    private lateinit var pad: WritingPadView
    private val buttons = mutableListOf<TextView>()
    private lateinit var autoButton: TextView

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
        paper.entries = entries
        scrollToCursor(false)
    }

    // ---------------------------------------------------------------------------------------
    // UI
    // ---------------------------------------------------------------------------------------

    private fun buildUi() {
        root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        // Top bar: title + tools
        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding((12 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt(), (6 * dp).toInt())
        }
        titleView = TextView(this).apply {
            text = "HandNote"
            textSize = 20f
            typeface = Typeface.create("serif", Typeface.BOLD_ITALIC)
        }
        topBar.addView(titleView, LinearLayout.LayoutParams(0, -2, 1f))
        val tools = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tools.addView(button("🎨") { pickTheme() })
        tools.addView(button("✏️") { cyclePen() })
        tools.addView(button("🔍") { cycleLineSize() })
        tools.addView(button("💾") { saveImage() })
        tools.addView(button("🗑") { confirmClear() })
        val toolScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(tools)
        }
        topBar.addView(toolScroll, LinearLayout.LayoutParams(-2, -2))
        root.addView(topBar, LinearLayout.LayoutParams(-1, -2))

        // Paper (scrollable)
        paper = PaperView(this)
        scroll = ScrollView(this).apply {
            isFillViewport = true
            isVerticalScrollBarEnabled = true
            addView(paper, FrameLayout.LayoutParams(-1, -2))
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1.35f))

        // Edit buttons between paper and pad
        controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding((6 * dp).toInt(), (4 * dp).toInt(), (6 * dp).toInt(), (4 * dp).toInt())
        }
        controls.addView(button("␣ Space", wide = true) { pad.commit(); addEntry(Entry.Space) }, weighted())
        controls.addView(button("↵ Line", wide = true) { pad.commit(); addEntry(Entry.NewLine) }, weighted())
        controls.addView(button("⌫ Undo", wide = true) { undo() }, weighted())
        autoButton = button("", wide = true) { toggleAuto() }
        controls.addView(autoButton, weighted())
        controls.addView(button("✓ Done", wide = true) { pad.commit() }, weighted())
        root.addView(controls, LinearLayout.LayoutParams(-1, -2))

        // Writing pad
        pad = WritingPadView(this)
        pad.onWordReady = { word -> addEntry(Entry.Ink(word)) }
        root.addView(pad, LinearLayout.LayoutParams(-1, 0, 1f))

        // Keep content away from the status bar / navigation bar (Android 15 edge‑to‑edge).
        root.setOnApplyWindowInsetsListener { v, insets ->
            if (Build.VERSION.SDK_INT >= 30) {
                val b = insets.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(b.left, b.top, b.right, b.bottom)
            } else {
                @Suppress("DEPRECATION")
                v.setPadding(
                    insets.systemWindowInsetLeft, insets.systemWindowInsetTop,
                    insets.systemWindowInsetRight, insets.systemWindowInsetBottom
                )
            }
            insets
        }

        setContentView(root)
        updateAutoButton()
    }

    private fun weighted() = LinearLayout.LayoutParams(0, (40 * dp).toInt(), 1f).apply {
        setMargins((3 * dp).toInt(), 0, (3 * dp).toInt(), 0)
    }

    private fun button(label: String, wide: Boolean = false, onClick: () -> Unit): TextView {
        val b = TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            textSize = if (wide) 13f else 18f
            maxLines = 1
            setPadding((10 * dp).toInt(), (6 * dp).toInt(), (10 * dp).toInt(), (6 * dp).toInt())
            setOnClickListener { onClick() }
            isClickable = true
        }
        if (!wide) {
            b.layoutParams = LinearLayout.LayoutParams((44 * dp).toInt(), (40 * dp).toInt()).apply {
                setMargins((2 * dp).toInt(), 0, (2 * dp).toInt(), 0)
            }
        }
        buttons.add(b)
        return b
    }

    private fun applyTheme() {
        val t = Themes.all[themeIndex]
        paper.theme = t
        pad.theme = t
        topBar.setBackgroundColor(t.bar)
        controls.setBackgroundColor(t.bar)
        root.setBackgroundColor(t.bar)
        titleView.setTextColor(t.barText)
        for (b in buttons) {
            b.setTextColor(t.barText)
            b.background = GradientDrawable().apply {
                cornerRadius = 10 * dp
                setColor(t.button)
            }
        }
        // Status / navigation bar icon colours
        if (Build.VERSION.SDK_INT >= 30) {
            val light = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            window.insetsController?.setSystemBarsAppearance(if (t.dark) 0 else light, light)
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility =
                if (t.dark) 0 else View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        }
        if (Build.VERSION.SDK_INT < 35) {
            @Suppress("DEPRECATION")
            window.statusBarColor = t.bar
            @Suppress("DEPRECATION")
            window.navigationBarColor = t.bar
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

    private fun toggleAuto() {
        autoCommit = !autoCommit
        prefs.edit().putBoolean("auto", autoCommit).apply()
        updateAutoButton()
        toast(if (autoCommit) "Words are placed automatically when you pause" else "Press ✓ Done to place each word")
    }

    private fun updateAutoButton() {
        autoButton.text = if (autoCommit) "⏱ Auto" else "✋ Manual"
        pad.autoCommitDelay = if (autoCommit) 900L else 0L
    }

    private fun pickTheme() {
        val names = Themes.all.map { it.name }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("Paper theme")
            .setSingleChoiceItems(names, themeIndex) { d, which ->
                themeIndex = which
                prefs.edit().putInt("theme", which).apply()
                applyTheme()
                d.dismiss()
            }
            .show()
    }

    private fun cyclePen() {
        penIndex = (penIndex + 1) % penSizes.size
        prefs.edit().putInt("pen", penIndex).apply()
        applyPen()
        toast("Pen: ${penNames[penIndex]}")
    }

    private fun cycleLineSize() {
        sizeIndex = (sizeIndex + 1) % lineSizesDp.size
        prefs.edit().putInt("size", sizeIndex).apply()
        applyLineSize()
        scrollToCursor(false)
        toast("Line size: ${lineNames[sizeIndex]}")
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setTitle("Clear the page?")
            .setMessage("Everything you wrote will be removed.")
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
            val target = (paper.cursorBottom() - scroll.height + (paper.lineHeight).toInt())
                .coerceAtLeast(0)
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
                toast("Saved: ${f.absolutePath}")
            }
        } catch (e: Exception) {
            toast("Could not save image: ${e.message}")
        } finally {
            bmp.recycle()
        }
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()

    override fun onPause() {
        super.onPause()
        if (pad.hasInk()) pad.commit()   // don't lose a half‑finished word
        save()
    }
}
