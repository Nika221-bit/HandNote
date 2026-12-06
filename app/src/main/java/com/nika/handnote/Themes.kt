package com.nika.handnote

import android.graphics.Color

enum class PaperStyle { LINED, GRID, DOTTED, PLAIN }

data class PaperTheme(
    val name: String,
    val paper: Int,          // page background
    val line: Int,           // ruled lines / grid / dots
    val margin: Int?,        // red margin line (null = none)
    val ink: Int,            // pen colour
    val pad: Int,            // writing pad background
    val padGuide: Int,       // guide lines on the pad
    val bar: Int,            // toolbar / button row background
    val barText: Int,        // text on toolbar
    val button: Int,         // button background
    val style: PaperStyle,
    val dark: Boolean = false,
    val holes: Boolean = false,
)

object Themes {

    private fun c(hex: String) = Color.parseColor(hex)

    val all = listOf(
        PaperTheme(
            "Classic Notebook", paper = c("#FDFBF5"), line = c("#A9C6E8"), margin = c("#E57373"),
            ink = c("#1A3D8F"), pad = c("#F3F0E6"), padGuide = c("#9DB7D6"),
            bar = c("#FFFFFF"), barText = c("#263238"), button = c("#ECEFF1"),
            style = PaperStyle.LINED, holes = true,
        ),
        PaperTheme(
            "Yellow Legal Pad", paper = c("#FFF6B3"), line = c("#8FB8DE"), margin = c("#D9534F"),
            ink = c("#222222"), pad = c("#FBEE9A"), padGuide = c("#7FA6CC"),
            bar = c("#FFF9CF"), barText = c("#3E3A1E"), button = c("#F5E88A"),
            style = PaperStyle.LINED,
        ),
        PaperTheme(
            "Graph Paper", paper = c("#FFFFFF"), line = c("#B7DCC8"), margin = null,
            ink = c("#2B2B2B"), pad = c("#F2FAF5"), padGuide = c("#8CC4A6"),
            bar = c("#FFFFFF"), barText = c("#1E3A2C"), button = c("#E3F2E9"),
            style = PaperStyle.GRID,
        ),
        PaperTheme(
            "Chalkboard", paper = c("#2F4A3A"), line = c("#46634F"), margin = null,
            ink = c("#F2F2E8"), pad = c("#263D30"), padGuide = c("#5D7E68"),
            bar = c("#5B3A1E"), barText = c("#F5E9D6"), button = c("#7A5130"),
            style = PaperStyle.LINED, dark = true,
        ),
        PaperTheme(
            "Midnight", paper = c("#121826"), line = c("#26314A"), margin = c("#7A3B5C"),
            ink = c("#9FD3FF"), pad = c("#0D1220"), padGuide = c("#33416A"),
            bar = c("#0B0F1A"), barText = c("#D7E3FF"), button = c("#1E2840"),
            style = PaperStyle.LINED, dark = true,
        ),
        PaperTheme(
            "Kraft Paper", paper = c("#D9B98C"), line = c("#A9845B"), margin = null,
            ink = c("#3B2A1A"), pad = c("#CFAE80"), padGuide = c("#9C774E"),
            bar = c("#C9A574"), barText = c("#2E1F12"), button = c("#B89263"),
            style = PaperStyle.DOTTED,
        ),
        PaperTheme(
            "Rose", paper = c("#FFF0F3"), line = c("#F5B8C8"), margin = c("#E0708F"),
            ink = c("#6A1B4D"), pad = c("#FFE4EA"), padGuide = c("#E89AB0"),
            bar = c("#FFFFFF"), barText = c("#5A1740"), button = c("#FFD9E2"),
            style = PaperStyle.LINED,
        ),
        PaperTheme(
            "Old Sepia (blank)", paper = c("#F4ECD8"), line = c("#D8C9A6"), margin = null,
            ink = c("#4B3621"), pad = c("#EADFC4"), padGuide = c("#C4B086"),
            bar = c("#EFE4CB"), barText = c("#3D2C1A"), button = c("#E0D2B0"),
            style = PaperStyle.PLAIN,
        ),
    )
}
