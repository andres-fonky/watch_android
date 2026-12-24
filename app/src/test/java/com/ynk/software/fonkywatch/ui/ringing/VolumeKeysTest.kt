package com.ynk.software.fonkywatch.ui.ringing

import com.ynk.software.fonkywatch.data.AppSettings
import com.ynk.software.fonkywatch.data.VolumeButtonAction
import com.ynk.software.fonkywatch.data.VolumeButtonAction.CHANGE_VOLUME
import com.ynk.software.fonkywatch.data.VolumeButtonAction.SNOOZE
import com.ynk.software.fonkywatch.data.VolumeButtonAction.STOP
import org.junit.Assert.assertEquals
import org.junit.Test

class VolumeKeysTest {

    private val keys = VolumeKeys()

    @Test
    fun aPress_actsOnce_andTheRestOfItIsIgnored() {
        listOf(SNOOZE to VolumeKeyResult.SNOOZE, STOP to VolumeKeyResult.STOP)
            .forEach { (action, result) ->
                assertEquals(result, down(action))
                assertEquals(VolumeKeyResult.IGNORE, repeat(action))
                assertEquals(VolumeKeyResult.IGNORE, up(action))
            }
    }

    @Test
    fun changingTheVolume_isLeftToThePhone() {
        assertEquals(VolumeKeyResult.PHONE, down(CHANGE_VOLUME))
        assertEquals(VolumeKeyResult.PHONE, repeat(CHANGE_VOLUME))
        assertEquals(VolumeKeyResult.PHONE, up(CHANGE_VOLUME))
    }

    @Test
    fun aKeyHeldSinceBefore_doesNothing_untilItIsPressedAgain() {
        assertEquals(VolumeKeyResult.IGNORE, repeat(STOP))
        assertEquals(VolumeKeyResult.IGNORE, up(STOP))
        assertEquals(VolumeKeyResult.STOP, down(STOP))
    }

    @Test
    fun aPress_keepsItsOwner_whenTheActionChanges() {
        down(SNOOZE)
        assertEquals(VolumeKeyResult.IGNORE, repeat(CHANGE_VOLUME))
        assertEquals(VolumeKeyResult.IGNORE, up(CHANGE_VOLUME))

        down(CHANGE_VOLUME)
        assertEquals(VolumeKeyResult.PHONE, repeat(STOP))
        assertEquals(VolumeKeyResult.PHONE, up(STOP))
    }

    @Test
    fun eachButton_isFollowedByItself() {
        down(STOP, key = 1)
        assertEquals(VolumeKeyResult.PHONE, down(CHANGE_VOLUME, key = 2))
        assertEquals(VolumeKeyResult.IGNORE, up(CHANGE_VOLUME, key = 1))
        assertEquals(VolumeKeyResult.PHONE, up(STOP, key = 2))
    }

    @Test
    fun action_isTheChosenOne_onlyWhenItIsPossible() {
        fun state(action: VolumeButtonAction) =
            RingingUiState(settings = AppSettings(volumeButtons = action), isLoading = false)

        VolumeButtonAction.entries.forEach { assertEquals(it, state(it).volumeKeyAction) }
        assertEquals(CHANGE_VOLUME, state(STOP).copy(isLoading = true).volumeKeyAction)
        assertEquals(CHANGE_VOLUME, state(SNOOZE).copy(canSnooze = false).volumeKeyAction)
        assertEquals(STOP, state(STOP).copy(canSnooze = false).volumeKeyAction)
    }

    private fun down(action: VolumeButtonAction, key: Int = 1) =
        keys.onKey(key, isDown = true, repeatCount = 0, action = action)

    private fun repeat(action: VolumeButtonAction, key: Int = 1) =
        keys.onKey(key, isDown = true, repeatCount = 1, action = action)

    private fun up(action: VolumeButtonAction, key: Int = 1) =
        keys.onKey(key, isDown = false, repeatCount = 0, action = action)
}
