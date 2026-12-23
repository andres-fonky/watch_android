package com.ynk.software.fonkywatch.ui.alarms

import android.content.res.Configuration
import android.view.ContextThemeWrapper
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

/**
 * Shows [content] as on a phone 320 dp wide with a font scale of 2.
 *
 * A `DeviceConfigurationOverride` does not reach dialogs: they read the density and the font
 * scale again from the context of the view that opens them. So this changes that context.
 */
@Composable
internal fun SmallPhoneWithLargeText(content: @Composable () -> Unit) {
    val windowWidth = LocalWindowInfo.current.containerSize.width
    AndroidView(
        factory = { context ->
            val smallPhone = ContextThemeWrapper(context, 0).apply {
                applyOverrideConfiguration(
                    Configuration().apply {
                        fontScale = 2f
                        densityDpi = windowWidth * 160 / 320
                    },
                )
            }
            ComposeView(smallPhone).apply { setContent(content) }
        },
        modifier = Modifier.fillMaxSize(),
    )
}

internal fun ComposeContentTestRule.assertIsSmallPhoneWithLargeText() {
    val dialog = onNode(isDialog())
    val density = dialog.fetchSemanticsNode().layoutInfo.density
    assertEquals(2f, density.fontScale, 0.01f)
    val bounds = dialog.getUnclippedBoundsInRoot()
    assertEquals(320f, (bounds.right - bounds.left).value, 4f)
}

/** Unlike [assertIsDisplayed], fails when only a part of the node can be seen. */
internal fun SemanticsNodeInteraction.assertIsWhollyVisible(): SemanticsNodeInteraction {
    assertIsDisplayed()
    val whole = getUnclippedBoundsInRoot()
    val visible = getBoundsInRoot()
    val hidden = maxOf(
        visible.left - whole.left,
        visible.top - whole.top,
        whole.right - visible.right,
        whole.bottom - visible.bottom,
    )
    assertTrue("Only $visible of $whole can be seen", hidden < 1.dp)
    return this
}
