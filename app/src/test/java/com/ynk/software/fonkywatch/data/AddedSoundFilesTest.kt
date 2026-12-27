package com.ynk.software.fonkywatch.data

import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.SequenceInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AddedSoundFilesTest {

    @get:Rule
    val folder = TemporaryFolder()

    /** It does not exist yet, as in a new app. */
    private val directory by lazy { File(folder.root, "alarm_sounds") }
    private val files by lazy { AddedSoundFiles(directory, isPlayable = { true }) }

    @Test
    fun withoutAnySound_isEmpty() {
        assertEquals(emptyList<AlarmSound.Custom>(), files.getAll())
    }

    @Test
    fun add_storesACopyWithTheNameToShow() = runTest {
        val sound = files.add("My song.mp3") { "bells".byteInputStream() }

        assertEquals("My song", sound.name)
        assertEquals(listOf(sound), files.getAll())
        val file = storedFiles().single()
        assertEquals(Uri.fromFile(file).toString(), sound.uri)
        assertArrayEquals("bells".toByteArray(), file.readBytes())
    }

    @Test
    fun add_withTheSameContentAndAnotherName_returnsTheFirstOneAsNew() = runTest {
        val first = files.add("Bells.mp3") { "bells".byteInputStream() }
        storedFiles().single().setLastModified(OLD)

        val second = files.add("Copy of bells.ogg") { "bells".byteInputStream() }

        assertEquals(first, second)
        assertTrue(storedFiles().single().lastModified() > OLD)
    }

    @Test
    fun add_withTheSameNameAndAnotherContent_keepsBoth() = runTest {
        val first = files.add("Bells.mp3") { "one".byteInputStream() }
        val second = files.add("Bells.mp3") { "two".byteInputStream() }

        assertEquals(first.name, second.name)
        assertNotEquals(first.uri, second.uri)
        assertEquals(setOf(first, second), files.getAll().toSet())
    }

    @Test
    fun add_withoutAUsableName_stillHasOne() = runTest {
        listOf(null, "", " ", "..", ".mp3").forEachIndexed { index, name ->
            val sound = files.add(name) { "sound $index".byteInputStream() }
            assertTrue(sound.name.isNotBlank())
        }

        assertEquals(5, files.getAll().size)
    }

    @Test
    fun getAll_isSortedByNameIgnoringCase() = runTest {
        listOf("cat", "Dog", "ant", "Bee").forEach { name ->
            files.add(name) { name.byteInputStream() }
        }

        assertEquals(listOf("ant", "Bee", "cat", "Dog"), files.getAll().map { it.name })
    }

    @Test
    fun add_allowsTheLimitButNothingOverIt() = runTest {
        val files = AddedSoundFiles(directory, isPlayable = { true }, maxBytes = 5)

        files.add("Fits") { "12345".byteInputStream() }
        val result = runCatching { files.add("Too large") { "123456".byteInputStream() } }

        assertTrue(result.exceptionOrNull() is IOException)
        assertEquals("Fits", storedFiles().single().name)
    }

    @Test
    fun add_whenItCannotBePlayed_leavesNothing() = runTest {
        val files = AddedSoundFiles(directory, isPlayable = { false })

        val result = runCatching { files.add("Photo.jpg") { "photo".byteInputStream() } }

        assertTrue(result.exceptionOrNull() is IOException)
        assertNothingLeft()
    }

    @Test
    fun add_whenReadingFailsHalfway_leavesNothing() = runTest {
        val failing = object : InputStream() {
            override fun read(): Int = throw IOException("Disconnected")
        }

        val result = runCatching {
            files.add("Song") { SequenceInputStream("half".byteInputStream(), failing) }
        }

        assertTrue(result.exceptionOrNull() is IOException)
        assertNothingLeft()
    }

    @Test
    fun add_whenCancelledWhileReading_leavesNothing() = runTest {
        lateinit var job: Job
        val endless = object : InputStream() {
            override fun read(): Int {
                job.cancel()
                return 1
            }
        }
        var failure: Throwable? = null
        job = launch {
            failure = runCatching { files.add("Song") { endless } }.exceptionOrNull()
        }

        job.join()

        assertTrue(failure is CancellationException)
        assertNothingLeft()
    }

    @Test
    fun soundFileName_removesOnlyTheExtension() {
        assertEquals("Song", soundFileName("Song.mp3"))
        assertEquals("Song.live", soundFileName("Song.live.flac"))
        assertEquals("Mr. Brightside", soundFileName("Mr. Brightside"))
        assertEquals("Canción", soundFileName("Canción"))
    }

    @Test
    fun soundFileName_replacesWhatAFileOrThePlayerCannotHave() {
        assertEquals("AC_DC_ live_now", soundFileName("AC/DC: live\nnow.mp3"))
        assertEquals("_.._secret", soundFileName("/../secret"))
    }

    @Test
    fun soundFileName_isNullIfNothingIsLeft() {
        listOf("", "  ", ".", "..", ".mp3").forEach { assertNull(it, soundFileName(it)) }
    }

    @Test
    fun soundFileName_isCutWithoutSplittingACharacter() {
        assertEquals("a".repeat(200), soundFileName("a".repeat(300)))
        // Each one takes 4 bytes, so the last one does not fit whole.
        assertEquals("a" + "🔔".repeat(49), soundFileName("a" + "🔔".repeat(80)))
    }

    private fun storedFiles(): List<File> = directory.walk().filter { it.isFile }.toList()

    private fun assertNothingLeft() =
        assertEquals(emptyList<File>(), directory.listFiles().orEmpty().toList())

    private companion object {
        const val OLD = 1_000_000_000_000
    }
}
