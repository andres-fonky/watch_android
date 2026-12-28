package com.ynk.software.fonkywatch.ui.alarms

import com.ynk.software.fonkywatch.data.LabelChanges
import com.ynk.software.fonkywatch.data.LabelGroup
import com.ynk.software.fonkywatch.data.cleanLabel
import com.ynk.software.fonkywatch.data.labelKey
import java.text.Collator
import java.util.Locale

/** A group with its [labels], of which there is at least one. */
internal data class GroupOfLabels(val name: String, val labels: List<String>)

/** Each label once: in its group, or in [ungrouped] if it has none. */
internal data class GroupedLabels(val groups: List<GroupOfLabels>, val ungrouped: List<String>)

/**
 * Some alarms of a group.
 *
 * @property isEnabled what they share, or null if they differ or there are none.
 */
internal data class GroupAlarms(val count: Int, val isEnabled: Boolean?)

/** The [labels] by their group in [labelGroups], all in the alphabetical order of [locale]. */
internal fun groupLabels(
    labels: List<String>,
    labelGroups: Map<String, String>,
    locale: Locale,
): GroupedLabels {
    val order = alphabeticalOrder(locale)
    val (grouped, ungrouped) = labels.sortedWith(order).partition { it in labelGroups }
    return GroupedLabels(
        groups = grouped.groupBy(labelGroups::getValue)
            .toSortedMap(order)
            .map { (name, labels) -> GroupOfLabels(name, labels) },
        ungrouped = ungrouped,
    )
}

/** The names that the language does not tell apart still have a fixed order. */
private fun alphabeticalOrder(locale: Locale): Comparator<String> {
    val collator = Collator.getInstance(locale)
    return Comparator<String> { a, b -> collator.compare(a, b) }.then(naturalOrder())
}

/**
 * All the groups in the alphabetical order of [locale], each with the alarms that its labels other
 * than [label] have.
 */
internal fun AlarmsUiState.groupAlarmsWithout(
    label: String,
    locale: Locale,
): Map<String, GroupAlarms> =
    groupLabels(labels, labelGroups, locale).groups.associate { group ->
        val others = group.labels - label
        group.name to GroupAlarms(
            count = others.sumOf { alarmCounts[it] ?: 0 },
            isEnabled = others.mapNotNull(labelAlarms::get).map { it.isEnabled }.shared(),
        )
    }

/**
 * The alarms of the group that is written for a label, as they will be after [changes].
 *
 * @param others the alarms of the other labels in that group, or null if the group is new.
 * @param ownCount how many alarms the label has.
 * @param own what those share, or null if there are none.
 */
internal fun groupAlarmsAfter(
    changes: LabelChanges,
    others: GroupAlarms?,
    ownCount: Int,
    own: LabelAlarms?,
): GroupAlarms {
    val otherCount = others?.count ?: 0
    val states = buildList {
        if (otherCount > 0) add(changes.isGroupEnabled ?: others?.isEnabled)
        if (ownCount > 0) add(changes.isEnabled ?: own?.isEnabled)
    }
    return GroupAlarms(count = otherCount + ownCount, isEnabled = states.shared())
}

/** Turns all the alarms of the group on or off, also those of the label. Mixed ones count as on. */
internal fun LabelChanges.toggleGroupEnabled(
    others: GroupAlarms?,
    ownCount: Int,
    own: LabelAlarms?,
): LabelChanges {
    val isEnabled = !(groupAlarmsAfter(this, others, ownCount, own).isEnabled ?: true)
    return copy(isEnabled = isEnabled, isGroupEnabled = isEnabled)
}

/**
 * These changes after the written group goes from [oldText] to [newText]. The switch of a group
 * must never turn off the alarms of another one, so with a different group it is forgotten.
 */
internal fun LabelChanges.withGroupText(oldText: String, newText: String): LabelChanges =
    if (isSameGroup(oldText, newText)) this else copy(isGroupEnabled = null)

/** The group to store for the written [text], or null if it is the [stored] one already. */
internal fun groupChange(stored: String?, text: String): LabelGroup? =
    if (isSameGroup(stored.orEmpty(), text)) null else LabelGroup(cleanLabel(text))

/** Ignores case and spare spaces. Two blank texts are the same: no group. */
private fun isSameGroup(a: String, b: String): Boolean =
    cleanLabel(a)?.let(::labelKey) == cleanLabel(b)?.let(::labelKey)

/** The value that all of these have. Null if they differ, one of them is mixed or there are none. */
private fun List<Boolean?>.shared(): Boolean? = distinct().singleOrNull()
