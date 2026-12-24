package com.ynk.software.fonkywatch.ui.ringing

import com.ynk.software.fonkywatch.data.VolumeButtonAction

/** What to do with one event of a volume button. */
internal enum class VolumeKeyResult {
    /** The phone handles it, and changes the alarm volume. */
    PHONE,

    /** Nobody handles it. */
    IGNORE,
    SNOOZE,
    STOP,
}

/** What a volume button does now. If the app cannot do it, the phone changes the volume. */
internal val RingingUiState.volumeKeyAction: VolumeButtonAction
    get() = when {
        isLoading -> VolumeButtonAction.CHANGE_VOLUME
        settings.volumeButtons == VolumeButtonAction.SNOOZE && !canSnooze ->
            VolumeButtonAction.CHANGE_VOLUME
        else -> settings.volumeButtons
    }

/** Follows each press of the volume buttons, so that all its events have the same owner. */
internal class VolumeKeys {

    /** For each button that is down since this screen is open, whether the app handles its press. */
    private val presses = mutableMapOf<Int, Boolean>()

    /** @param action what a press that starts now does. */
    fun onKey(
        keyCode: Int,
        isDown: Boolean,
        repeatCount: Int,
        action: VolumeButtonAction,
    ): VolumeKeyResult {
        val isHandledNow = action != VolumeButtonAction.CHANGE_VOLUME
        if (isDown && repeatCount == 0) {
            presses[keyCode] = isHandledNow
            return when (action) {
                VolumeButtonAction.CHANGE_VOLUME -> VolumeKeyResult.PHONE
                VolumeButtonAction.SNOOZE -> VolumeKeyResult.SNOOZE
                VolumeButtonAction.STOP -> VolumeKeyResult.STOP
            }
        }
        // Without its start, the button was already held when the screen opened, so it does nothing.
        val isHandled = (if (isDown) presses[keyCode] else presses.remove(keyCode)) ?: isHandledNow
        return if (isHandled) VolumeKeyResult.IGNORE else VolumeKeyResult.PHONE
    }
}
