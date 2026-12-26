package com.ynk.software.fonkywatch.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.Log
import com.ynk.software.fonkywatch.alarms.SoundPlayback
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * The app's own copies of the sounds that the user added, so that an alarm still has its sound when
 * the original file is moved or deleted.
 *
 * Each one is in a folder named after its content, so the same sound is never stored twice, and
 * the file has the name to show. Every function reads or writes files, so call them off the main thread.
 *
 * @property isPlayable whether an alarm can play the file.
 */
internal class AddedSoundFiles(
    private val directory: File,
    private val isPlayable: (File) -> Boolean,
    private val maxBytes: Long = MAX_BYTES,
) {

    fun getAll(): List<AlarmSound.Custom> = directory.listFiles().orEmpty()
        .mapNotNull { it.storedFile()?.toSound() }
        // Two different sounds can have the same name, and their order must not change either.
        .sortedWith(
            compareBy<AlarmSound.Custom, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
                .thenBy { it.uri },
        )

    /**
     * Stores what [open] returns, called [name] without its extension. A sound that is already
     * stored keeps its first name and URI, because alarms may use it.
     *
     * Throws an [IOException] if it cannot be read or written, is too large or cannot be played,
     * and whatever [open] throws. Then, and if it is cancelled, it leaves nothing behind.
     */
    suspend fun add(name: String?, open: () -> InputStream): AlarmSound.Custom {
        directory.mkdirs()
        val copy = File.createTempFile("adding", ".tmp", directory)
        try {
            val hash = copyTo(copy, open)
            val folder = File(directory, hash)
            if (folder.storedFile() == null && !isPlayable(copy)) {
                throw IOException("The file is not a sound that can be played")
            }
            currentCoroutineContext().ensureActive()
            return synchronized(lock) {
                val file = folder.storedFile()
                    ?: copy.moveInto(folder, name?.let(::soundFileName) ?: hash.take(8))
                // Now it counts as new for deleteUnused, even if it was added long ago.
                file.setLastModified(System.currentTimeMillis())
                file.toSound()
            }
        } finally {
            // It is no longer there if it was moved.
            copy.delete()
        }
    }

    /**
     * Deletes the sounds that are not in [usedUris], and the copies that were never finished. What
     * changed at [startedAt] or later, in epoch milliseconds, stays.
     */
    fun deleteUnused(usedUris: Set<String>, startedAt: Long) {
        directory.listFiles().orEmpty().forEach { entry ->
            synchronized(lock) {
                // A copy that was never finished is not in a folder.
                val files = if (entry.isDirectory) entry.listFiles().orEmpty() else arrayOf(entry)
                val isUnused = files.all { it.lastModified() < startedAt && it.uri !in usedUris }
                if (isUnused) entry.deleteRecursively()
            }
        }
    }

    /** Copies what [open] returns to [file], and returns the SHA-256 of the content. */
    private suspend fun copyTo(file: File, open: () -> InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        open().use { input ->
            file.outputStream().use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                var total = 0L
                while (true) {
                    // Reading can take long, for example if the file is in the cloud.
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > maxBytes) throw IOException("The file is over $maxBytes bytes")
                    digest.update(buffer, 0, count)
                    output.write(buffer, 0, count)
                }
                // If the battery dies later, the moved file must not be an empty one.
                output.fd.sync()
            }
        }
        return digest.digest().toHexString()
    }

    private fun File.moveInto(folder: File, name: String): File {
        folder.mkdirs()
        val target = File(folder, name)
        if (!renameTo(target)) {
            folder.delete()
            throw IOException("Could not move the file into its folder")
        }
        return target
    }

    /** The sound in this folder, or null if this is not the folder of one. */
    private fun File.storedFile(): File? = listFiles()?.firstOrNull { it.isFile }

    private fun File.toSound() = AlarmSound.Custom(uri = uri, name = name)

    private val File.uri: String get() = Uri.fromFile(this).toString()

    companion object {
        private const val TAG = "AddedSoundFiles"
        private const val MAX_BYTES = 50L * 1024 * 1024

        /** Shared, because each screen has its own instance for the same files. */
        private val lock = Any()

        /** The one for the sounds of the app. */
        fun create(context: Context): AddedSoundFiles {
            val appContext = context.applicationContext
            return AddedSoundFiles(
                // The backup rules in res/xml name this folder.
                directory = File(appContext.filesDir, "alarm_sounds"),
                isPlayable = { isPlayableSound(appContext, it) },
            )
        }

        private fun isPlayableSound(context: Context, file: File): Boolean =
            try {
                // The same player as when the alarm rings.
                SoundPlayback(context, Uri.fromFile(file)).release()
                hasAudio(file)
            } catch (e: Exception) {
                // Phones fail in different ways when a file is not a sound.
                Log.w(TAG, "The file cannot be played", e)
                false
            }

        /** A video without sound can be played too, but the alarm would be silent. */
        private fun hasAudio(file: File): Boolean {
            val retriever = MediaMetadataRetriever()
            try {
                retriever.setDataSource(file.path)
                val hasAudio = MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO
                return retriever.extractMetadata(hasAudio) == "yes"
            } finally {
                // Not use, because it can only be closed since API 29.
                retriever.release()
            }
        }
    }
}

/**
 * The [name] of a file without its extension, made valid as the name of another file. Null if
 * nothing is left of it.
 */
internal fun soundFileName(name: String): String? = name
    .replace(EXTENSION, "")
    // MediaPlayer takes what is before a colon for the scheme of a URI.
    .map { if (it == ':' || it == '/' || it.isISOControl()) '_' else it }
    .joinToString("")
    .trim()
    .takeUtf8Bytes(MAX_NAME_BYTES)
    .trimEnd()
    .takeUnless { it.isEmpty() || it == "." || it == ".." }

/** Short and without spaces, so that "Mr. Brightside" stays whole. */
private val EXTENSION = Regex("""\.[A-Za-z0-9]{1,5}$""")

/** Android allows 255. */
private const val MAX_NAME_BYTES = 200

/** The longest start of this text that fits in [limit] bytes, without half characters. */
private fun String.takeUtf8Bytes(limit: Int): String {
    var bytes = 0
    var end = 0
    while (end < length) {
        val next = end + Character.charCount(codePointAt(end))
        bytes += substring(end, next).toByteArray().size
        if (bytes > limit) break
        end = next
    }
    return substring(0, end)
}
