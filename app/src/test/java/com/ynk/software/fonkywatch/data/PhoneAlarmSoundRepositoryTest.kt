package com.ynk.software.fonkywatch.data

import android.app.Application
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.OpenableColumns
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class PhoneAlarmSoundRepositoryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val context: Application = RuntimeEnvironment.getApplication()
    private val phoneSounds = listOf(
        AlarmSound.Custom(uri = "content://sounds/2", name = "Zen"),
        AlarmSound.Custom(uri = "content://sounds/1", name = "Alarm"),
    )

    @Before
    fun installOtherApp() {
        Robolectric.setupContentProvider(FilesOfOtherApp::class.java, "files")
    }

    @Test
    fun getSounds_hasTheAddedOnesByNameAndThenThePhonesInItsOrder() = runTest {
        val repository = repository()
        val dog = repository.addSound(file("content://files/1?name=dog.mp3", "one"))
        val cat = repository.addSound(file("content://files/2?name=Cat.mp3", "two"))

        assertEquals(listOf(cat, dog) + phoneSounds, repository.getSounds())
        assertEquals(listOf("Cat", "dog"), listOf(cat?.name, dog?.name))
    }

    @Test
    fun getSounds_whenThePhonesCannotBeRead_stillHasTheAddedOnes() = runTest {
        val repository = repository { throw SecurityException() }
        val dog = repository.addSound(file("content://files/1?name=dog.mp3", "one"))

        assertEquals(listOf(dog), repository.getSounds())
    }

    @Test
    fun addSound_withoutAName_usesTheEndOfItsUri() = runTest {
        val sound = repository().addSound(file("content://files/primary%3AMusic%2Fdog.mp3", "one"))

        assertEquals("dog", sound?.name)
    }

    @Test
    fun addSound_whenTheNameCannotBeRead_isStillAdded() = runTest {
        val sound = repository().addSound(file("content://files/dog.mp3?fails=1", "one"))

        assertEquals("dog", sound?.name)
    }

    @Test
    fun addSound_whenItCannotBePlayed_isNull() = runTest {
        val repository = repository(isPlayable = false)

        assertNull(repository.addSound(file("content://files/1?name=photo.jpg", "one")))
        assertEquals(phoneSounds, repository.getSounds())
    }

    @Test
    fun addSound_whenTheOtherAppFails_isNull() = runTest {
        val failing = failingFile(SecurityException())

        assertNull(repository().addSound(failing))
    }

    @Test
    fun addSound_doesNotHideACancellation() = runTest {
        val cancelled = failingFile(CancellationException())

        val result = runCatching { repository().addSound(cancelled) }

        assertTrue(result.exceptionOrNull() is CancellationException)
    }

    private fun repository(
        isPlayable: Boolean = true,
        queryPhoneSounds: (Context) -> List<AlarmSound.Custom> = { phoneSounds },
    ) = PhoneAlarmSoundRepository(
        context = context,
        addedSounds = AddedSoundFiles(folder.root, isPlayable = { isPlayable }),
        ioDispatcher = Dispatchers.IO,
        queryPhoneSounds = queryPhoneSounds,
    )

    /** Makes [uri] a file of another app with this [content], and returns it. */
    private fun file(uri: String, content: String): String =
        register(uri, content.byteInputStream())

    private fun failingFile(cause: RuntimeException): String {
        val stream = object : InputStream() {
            override fun read(): Int = throw cause
        }
        return register("content://files/1?name=dog.mp3", stream)
    }

    private fun register(uri: String, stream: InputStream): String {
        shadowOf(context.contentResolver).registerInputStream(Uri.parse(uri), stream)
        return uri
    }
}

/** The name of each file is in its URI. Without one, it has no row. */
internal class FilesOfOtherApp : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        if (uri.getQueryParameter("fails") != null) throw IllegalStateException()
        return MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply {
            uri.getQueryParameter("name")?.let { addRow(arrayOf(it)) }
        }
    }

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0
}
