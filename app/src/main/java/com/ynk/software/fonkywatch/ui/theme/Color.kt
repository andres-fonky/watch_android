package com.ynk.software.fonkywatch.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

// The number is the approximate tone: 0 is black and 100 is white.

internal val Green90 = Color(0xFFB5F573)
internal val Green80 = Color(0xFF8FDB4F)
internal val Green40 = Color(0xFF3C6A00)
internal val Green30 = Color(0xFF2C5000)
internal val Green20 = Color(0xFF173800)

internal val SoftGreen90 = Color(0xFFD0F0AE)
internal val SoftGreen80 = Color(0xFFA9D67C)
internal val SoftGreen40 = Color(0xFF4A6730)
internal val SoftGreen30 = Color(0xFF35511B)
internal val SoftGreen20 = Color(0xFF1D3700)

internal val Orange90 = Color(0xFFFFDCC5)
internal val Orange70 = Color(0xFFFF9A4D)
internal val Orange30 = Color(0xFF6B3300)
internal val Orange20 = Color(0xFF4A2000)

// Greys with a touch of green.
internal val Grey98 = Color(0xFFF8FAEE) // Also window_background in values/colors.xml.
internal val Grey96 = Color(0xFFF2F5E9)
internal val Grey95 = Color(0xFFF0F2E6)
internal val Grey94 = Color(0xFFECEFE3)
internal val Grey92 = Color(0xFFE6E9DE)
internal val Grey90 = Color(0xFFE1E4D8)
internal val Grey87 = Color(0xFFD8DBCF)
internal val Grey80 = Color(0xFFC4C9B8)
internal val Grey60 = Color(0xFF8E9384)
internal val Grey50 = Color(0xFF74796B)
internal val Grey30 = Color(0xFF44483C)
internal val Grey24 = Color(0xFF373B32)
internal val Grey22 = Color(0xFF32362C)
internal val Grey20 = Color(0xFF2E3228)
internal val Grey17 = Color(0xFF272B22)
internal val Grey12 = Color(0xFF1C2118)
internal val Grey10 = Color(0xFF181D14)
internal val Grey6 = Color(0xFF10140C) // Also window_background in values-night/colors.xml.
internal val Grey4 = Color(0xFF0B0F08)

// The colors that a label can have. They are stored, so they are the same in both styles.
internal val LabelRed = Color(0xFFE53935)
internal val LabelOrange = Color(0xFFFB8C00)
internal val LabelYellow = Color(0xFFFDD835)
internal val LabelLime = Color(0xFFAFD135)
internal val LabelGreen = Color(0xFF388E3C)
internal val LabelTeal = Color(0xFF26A69A)
internal val LabelLightBlue = Color(0xFF81D4FA)
internal val LabelBlue = Color(0xFF1E6FE0)
internal val LabelPurple = Color(0xFF8E24AA)
internal val LabelPink = Color(0xFFF48FB1)
internal val LabelBrown = Color(0xFF6D4C41)
internal val LabelGray = Color(0xFF9E9E9E)

/** Black or white, whichever stands out more on this opaque color. It is always at least 4.5:1. */
internal fun Color.contrastingColor(): Color =
    if (luminance() > MAX_LUMINANCE_FOR_WHITE) Color.Black else Color.White

/** Where black and white have the same contrast. */
private const val MAX_LUMINANCE_FOR_WHITE = 0.179f
