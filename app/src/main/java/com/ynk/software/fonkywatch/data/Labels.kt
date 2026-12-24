package com.ynk.software.fonkywatch.data

import java.text.Normalizer
import java.util.Locale

/** The longest label, measured as [String.length], where most emoji count as two. */
const val MAX_LABEL_LENGTH = 20

private val whitespace = Regex("\\s+")
private val lineBreak = Regex("\\r\\n|[\\r\\n]")

/** The label as it is stored: tidy spaces and within the limit, or null if [text] is blank. */
fun cleanLabel(text: String): String? =
    limitLabelLength(text.trim().replace(whitespace, " ")).trim().ifEmpty { null }

/** What the user may type: one line within the limit. Other spaces stay until [cleanLabel]. */
fun limitTypedLabel(text: String): String = limitLabelLength(text.replace(lineBreak, " "))

/** Cuts [text] to the limit without leaving half an emoji. */
private fun limitLabelLength(text: String): String {
    if (text.length <= MAX_LABEL_LENGTH) return text
    val splitsCodePoint =
        text[MAX_LABEL_LENGTH - 1].isHighSurrogate() && text[MAX_LABEL_LENGTH].isLowSurrogate()
    return text.take(if (splitsCodePoint) MAX_LABEL_LENGTH - 1 else MAX_LABEL_LENGTH)
}

/** The label in this list with the same name ignoring case, as it is written there. */
fun List<String>.findLabel(name: String): String? {
    val key = labelKey(name)
    return firstOrNull { labelKey(it) == key }
}

/**
 * What two labels with the same name ignoring case have in common. It is stored with each label.
 *
 * Upper case first, because some letters, such as "ς" and "σ", only match that way.
 */
internal fun labelKey(name: String): String {
    val folded = name.trim().nfc().uppercase(Locale.ROOT).lowercase(Locale.ROOT)
    return folded.nfc()
}

private fun String.nfc(): String = Normalizer.normalize(this, Normalizer.Form.NFC)
