package com.nika.handnote

import android.graphics.Path
import org.json.JSONArray
import org.json.JSONObject

/**
 * A handwritten word stored in "line units":
 *  - 1.0 = the distance between two ruled lines on the paper
 *  - x starts at 0 (left edge of the word)
 *  - y = 0 is the baseline, negative values go UP (letters), positive go DOWN (g, y, p tails)
 *
 * Because everything is relative to the line height, a word always fits the paper line exactly,
 * no matter the screen size, zoom or theme.
 */
class Word(val strokes: List<FloatArray>, val width: Float) {

    private var cachedPath: Path? = null

    /** Smoothed path in line units (cached). */
    fun path(): Path {
        cachedPath?.let { return it }
        val p = Path()
        for (s in strokes) appendSmooth(p, s)
        cachedPath = p
        return p
    }

    companion object {
        /** Adds a smooth (quadratic) curve through the points [x0,y0,x1,y1,...] to [path]. */
        fun appendSmooth(path: Path, pts: FloatArray) {
            val n = pts.size / 2
            if (n == 0) return
            path.moveTo(pts[0], pts[1])
            if (n == 1) {
                // A single tap (dot on an "i") – draw a tiny segment so the round cap shows a dot.
                path.lineTo(pts[0] + 0.0001f, pts[1])
                return
            }
            for (i in 1 until n - 1) {
                val x = pts[i * 2]
                val y = pts[i * 2 + 1]
                val nx = pts[(i + 1) * 2]
                val ny = pts[(i + 1) * 2 + 1]
                path.quadTo(x, y, (x + nx) / 2f, (y + ny) / 2f)
            }
            path.lineTo(pts[(n - 1) * 2], pts[(n - 1) * 2 + 1])
        }
    }
}

/** Things that can be on the page. */
sealed class Entry {
    class Ink(val word: Word) : Entry()
    object Space : Entry()
    object NewLine : Entry()
}

/** Saving / loading the page as JSON. */
object PageStore {

    fun toJson(entries: List<Entry>): String {
        val arr = JSONArray()
        for (e in entries) {
            val o = JSONObject()
            when (e) {
                is Entry.Ink -> {
                    o.put("t", "w")
                    o.put("w", round(e.word.width))
                    val strokes = JSONArray()
                    for (s in e.word.strokes) {
                        val pts = JSONArray()
                        for (v in s) pts.put(round(v))
                        strokes.put(pts)
                    }
                    o.put("s", strokes)
                }
                Entry.Space -> o.put("t", "s")
                Entry.NewLine -> o.put("t", "n")
            }
            arr.put(o)
        }
        return arr.toString()
    }

    fun fromJson(json: String): MutableList<Entry> {
        val out = mutableListOf<Entry>()
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                when (o.getString("t")) {
                    "w" -> {
                        val strokesJson = o.getJSONArray("s")
                        val strokes = ArrayList<FloatArray>(strokesJson.length())
                        for (j in 0 until strokesJson.length()) {
                            val pts = strokesJson.getJSONArray(j)
                            strokes.add(FloatArray(pts.length()) { k -> pts.getDouble(k).toFloat() })
                        }
                        out.add(Entry.Ink(Word(strokes, o.getDouble("w").toFloat())))
                    }
                    "s" -> out.add(Entry.Space)
                    "n" -> out.add(Entry.NewLine)
                }
            }
        } catch (e: Exception) {
            // Corrupt file – start with an empty page instead of crashing.
        }
        return out
    }

    private fun round(v: Float): Double = Math.round(v * 1000.0) / 1000.0
}
