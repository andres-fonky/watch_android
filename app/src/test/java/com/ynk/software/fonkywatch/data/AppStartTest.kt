package com.ynk.software.fonkywatch.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppStartTest {

    private val appStart = AppStart()

    @Test
    fun onlyTheFirstActivityIsFresh() {
        assertTrue(appStart.isFresh(hasSavedState = false))
        assertFalse(appStart.isFresh(hasSavedState = false))
    }

    @Test
    fun anActivityThatComesBackWithItsState_isNotFresh_andNeitherIsTheNextOne() {
        assertFalse(appStart.isFresh(hasSavedState = true))
        assertFalse(appStart.isFresh(hasSavedState = false))
    }
}
