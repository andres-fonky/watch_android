package com.ynk.software.fonkywatch.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LabelsTest {

    private val emoji = "\uD83D\uDE00"

    @Test
    fun cleanLabel_ofABlankText_isNull() {
        assertNull(cleanLabel(""))
        assertNull(cleanLabel(" \t\n "))
    }

    @Test
    fun cleanLabel_trimsTheEndsAndKeepsInnerSpaces() {
        assertEquals("My work", cleanLabel("  My work "))
    }

    @Test
    fun cleanLabel_cutsAfterTheLimit() {
        assertEquals("a".repeat(20), cleanLabel("a".repeat(20)))
        assertEquals("a".repeat(20), cleanLabel("a".repeat(21)))
    }

    @Test
    fun cleanLabel_trimsBeforeAndAfterTheCut() {
        assertEquals("a".repeat(20), cleanLabel("   " + "a".repeat(20)))
        assertEquals("a".repeat(19), cleanLabel("a".repeat(19) + " b"))
    }

    @Test
    fun emojiAtTheCut_isKeptWholeOrRemoved() {
        val fits = "a".repeat(18) + emoji
        assertEquals(fits, cleanLabel(fits + "b"))
        assertEquals("a".repeat(19), cleanLabel("a".repeat(19) + emoji))
        assertEquals("a".repeat(19), limitTypedLabel("a".repeat(19) + emoji))
    }

    @Test
    fun limitTypedLabel_keepsSpacesAndCuts() {
        assertEquals("  a ", limitTypedLabel("  a "))
        assertEquals("a".repeat(19) + " ", limitTypedLabel("a".repeat(19) + " b"))
    }

    @Test
    fun pastedLineBreaks_becomeSpaces() {
        assertEquals("Gym Mon", limitTypedLabel("Gym\r\nMon"))
        assertEquals("Gym Mon", cleanLabel("Gym\n \tMon\n"))
    }

    @Test
    fun findLabel_ignoresCaseBeyondAscii_andReturnsTheExistingSpelling() {
        val labels = listOf("Work", "Música")

        assertEquals("Work", labels.findLabel("wORK"))
        assertEquals("Música", labels.findLabel("MÚSICA"))
        assertEquals("ΟΔΟΣ", listOf("ΟΔΟΣ").findLabel("οδοσ"))
    }

    @Test
    fun findLabel_treatsAccentsAsDifferentLetters() {
        assertNull(listOf("Música").findLabel("Musica"))
    }

    @Test
    fun findLabel_matchesAnAccentWrittenAsASeparateCharacter() {
        assertEquals("Música", listOf("Música").findLabel("MU\u0301SICA"))
    }

    @Test
    fun findLabel_withoutAMatch_isNull() {
        assertNull(listOf("Work").findLabel("Gym"))
        assertNull(emptyList<String>().findLabel("Work"))
    }
}
