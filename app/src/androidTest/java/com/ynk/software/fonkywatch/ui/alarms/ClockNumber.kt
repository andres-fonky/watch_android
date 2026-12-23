package com.ynk.software.fonkywatch.ui.alarms

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.isSelectable

/** A number around the clock. Only its description, such as "18 hours", identifies it. */
internal fun SemanticsNodeInteractionsProvider.onClockNumber(
    number: Int,
): SemanticsNodeInteraction {
    val hasNumber = SemanticsMatcher("describes the number $number") { node ->
        node.config.getOrElse(SemanticsProperties.ContentDescription) { emptyList() }
            .any { it.filter(Char::isDigit).toIntOrNull() == number }
    }
    // The hour and the minute above the clock do have a role.
    val hasNoRole = SemanticsMatcher.keyNotDefined(SemanticsProperties.Role)
    return onNode(hasNumber and isSelectable() and hasNoRole)
}
