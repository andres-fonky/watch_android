package com.ynk.software.fonkywatch.data

/** What an alarm plays when it rings. */
sealed interface AlarmSound {

    /** Follows the phone's own alarm sound setting, even if the user changes it later. */
    data object PhoneDefault : AlarmSound

    /** The user chose no sound. It does not mean that nothing was chosen. */
    data object Silent : AlarmSound

    /**
     * One of the phone's sounds, or the app's copy of a file that the user added. [name] is the one
     * to show, and [uri] the one to play.
     */
    data class Custom(val uri: String, val name: String) : AlarmSound
}
