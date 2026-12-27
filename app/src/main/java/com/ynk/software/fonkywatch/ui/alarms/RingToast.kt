package com.ynk.software.fonkywatch.ui.alarms

import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

/** Tells the user for a moment when an alarm will ring. */
interface RingToast {

    /** Shows [text] instead of the current one. */
    fun show(text: String)

    /** Removes the current one, if it is still on screen. */
    fun cancel()
}

@Composable
internal fun rememberRingToast(): RingToast {
    val context = LocalContext.current.applicationContext
    return remember(context) { PhoneRingToast(context) }
}

private class PhoneRingToast(private val context: Context) : RingToast {

    private var toast: Toast? = null

    override fun show(text: String) {
        cancel()
        toast = Toast.makeText(context, text, Toast.LENGTH_SHORT).also(Toast::show)
    }

    override fun cancel() {
        toast?.cancel()
        toast = null
    }
}
