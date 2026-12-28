package com.ynk.software.fonkywatch.data

/**
 * A label that alarms can have.
 *
 * @property color an opaque ARGB color, or null for none.
 * @property group the name of the group it belongs to, or null for none.
 */
data class Label(val name: String, val color: Int? = null, val group: String? = null)
