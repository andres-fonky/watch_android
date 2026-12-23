package com.ynk.software.fonkywatch.ui

import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import org.junit.Assert.assertEquals

/** Checks the colour that covers most of the node, which in a button is the one behind its text. */
@RequiresApi(Build.VERSION_CODES.O)
internal fun SemanticsNodeInteraction.assertFillColor(expected: Color) {
    val bitmap = captureToImage().asAndroidBitmap()
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    val fill = pixels.toList().groupingBy { it }.eachCount().maxBy { it.value }.key
    assertEquals(Integer.toHexString(expected.toArgb()), Integer.toHexString(fill))
}
