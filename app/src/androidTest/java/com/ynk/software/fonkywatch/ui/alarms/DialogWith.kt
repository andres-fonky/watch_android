package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog

/** Tells apart two open dialogs with the same buttons: matches what is in the one with [title]. */
internal fun isInDialogWith(title: String): SemanticsMatcher =
    hasAnyAncestor(isDialog() and hasAnyDescendant(hasText(title)))
