package com.ynk.software.fonkywatch.alarms

import android.app.Application
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.os.VibrationAttributes
import android.os.Vibrator
import android.os.VibratorManager
import com.ynk.software.fonkywatch.data.AlarmSound
import com.ynk.software.fonkywatch.data.Vibration
import java.time.Duration
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class AlarmSoundPlayerTest {

    private val context: Application = RuntimeEnvironment.getApplication()
    private val vibrator by lazy {
        shadowOf(context.getSystemService(VibratorManager::class.java).defaultVibrator)
    }
    private val audio = shadowOf(context.getSystemService(AudioManager::class.java))
    private val dispatcher = StandardTestDispatcher()
    private val scheduler = dispatcher.scheduler

    private val opened = mutableListOf<FakePlayback>()
    private val gone = mutableSetOf<String>()
    private var refusedGains: ClosedFloatingPointRange<Float> = 2f..2f
    private val player = AlarmSoundPlayer(
        context, dispatcher,
        openSound = { _, uri -> open(uri.toString()) },
        openTone = { open(TONE) },
        elapsedRealtime = { scheduler.currentTime },
    )

    private fun open(name: String): Playback {
        if (name in gone) error("$name is gone")
        return FakePlayback(name, canSetVolume = { it !in refusedGains }).also { opened += it }
    }

    private val sounding get() = opened.filter { it.isSounding }.map { it.name }

    @Test
    fun chosenSound_playsUntilItIsStopped() {
        player.play(CUSTOM, Vibration.NONE)
        assertEquals("opened off the calling thread", emptyList<String>(), sounding)
        scheduler.runCurrent()
        assertEquals(listOf(CUSTOM.uri), sounding)

        player.stop()
        assertEquals(emptyList<String>(), sounding)
        scheduler.advanceTimeBy(60_000)
        assertEquals(1, opened.size)
    }

    @Test
    fun goneSounds_areReplacedByTheDefaultAndThenByTheTone() {
        gone += CUSTOM.uri
        player.play(CUSTOM, Vibration.NONE)
        scheduler.runCurrent()
        assertEquals(listOf(DEFAULT), sounding)
        player.stop()

        gone += DEFAULT
        player.play(CUSTOM, Vibration.NONE)
        scheduler.runCurrent()
        assertEquals(listOf(TONE), sounding)
        player.stop()

        player.play(AlarmSound.PhoneDefault, Vibration.NONE)
        scheduler.runCurrent()
        assertEquals(listOf(TONE), sounding)
    }

    @Test
    fun soundThatFailsLater_isReplaced() {
        player.play(CUSTOM, Vibration.NONE)
        scheduler.runCurrent()
        opened.last().fail()
        scheduler.runCurrent()
        assertEquals(listOf(DEFAULT), sounding)
        opened.last().fail()
        scheduler.runCurrent()
        assertEquals(listOf(TONE), sounding)
    }

    @Test
    fun whenEverythingFails_itTriesAgain() {
        gone += listOf(CUSTOM.uri, DEFAULT, TONE)
        player.play(CUSTOM, Vibration.NONE)
        scheduler.runCurrent()
        assertEquals(emptyList<String>(), sounding)

        gone.clear()
        scheduler.advanceTimeBy(3_000)
        assertEquals(listOf(CUSTOM.uri), sounding)
    }

    @Test
    fun silent_playsNothingButStillVibrates() {
        player.play(AlarmSound.Silent, Vibration.BASIC)
        scheduler.advanceTimeBy(10_000)
        assertEquals(0, opened.size)
        assertTrue(vibrator.isVibrating)
    }

    @Test
    fun onlyWhatChanges_startsAgain() {
        player.play(CUSTOM, Vibration.NONE)
        scheduler.runCurrent()
        player.play(CUSTOM, Vibration.FAST)
        scheduler.runCurrent()
        assertEquals(1, opened.size)
        assertTrue(vibrator.isVibrating)

        player.play(AlarmSound.PhoneDefault, Vibration.FAST)
        scheduler.runCurrent()
        assertEquals(listOf(DEFAULT), sounding)
        assertTrue(vibrator.isVibrating)
    }

    @Test
    fun stoppingWhileTheSoundIsOpening_neverSounds() {
        val isOpening = CountDownLatch(1)
        val mayOpen = CountDownLatch(1)
        val released = CountDownLatch(1)
        val playback = FakePlayback("slow", onRelease = released::countDown)
        val slowPlayer = AlarmSoundPlayer(
            context, Dispatchers.IO,
            openSound = { _, _ ->
                isOpening.countDown()
                mayOpen.await()
                playback
            },
            openTone = { error("not needed") },
        )
        slowPlayer.play(CUSTOM, Vibration.NONE)
        assertTrue(isOpening.await(10, TimeUnit.SECONDS))

        slowPlayer.stop()
        mayOpen.countDown()

        assertTrue(released.await(10, TimeUnit.SECONDS))
        assertFalse(playback.wasStarted)
    }

    @Test
    fun soundThatHangsWhileOpening_isReplaced() {
        val mayOpen = CountDownLatch(1)
        val toneStarted = CountDownLatch(1)
        val slowPlayer = AlarmSoundPlayer(
            context, Dispatchers.IO,
            openSound = { _, _ ->
                mayOpen.await()
                FakePlayback("slow")
            },
            openTone = { FakePlayback(TONE, onStart = toneStarted::countDown) },
        )
        slowPlayer.play(AlarmSound.PhoneDefault, Vibration.NONE)
        try {
            assertTrue(toneStarted.await(20, TimeUnit.SECONDS))
        } finally {
            slowPlayer.stop()
            mayOpen.countDown()
        }
    }

    @Test
    fun refusedAudioFocus_doesNotStopTheSound() {
        audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        player.play(CUSTOM, Vibration.NONE)
        scheduler.runCurrent()
        assertEquals(listOf(CUSTOM.uri), sounding)
        assertEquals(
            AudioAttributes.USAGE_ALARM,
            audio.lastAudioFocusRequest.audioFocusRequest.audioAttributes.usage,
        )
    }

    @Test
    fun vibrations_repeatTheirPatternAsAnAlarm() {
        mapOf(
            Vibration.BASIC to longArrayOf(0, 500, 500),
            Vibration.HEARTBEAT to longArrayOf(0, 100, 150, 200, 800),
            Vibration.FAST to longArrayOf(0, 150, 150),
        ).forEach { (vibration, pattern) ->
            player.play(AlarmSound.Silent, vibration)
            assertTrue(vibration.name, vibrator.isVibrating)
            assertArrayEquals(vibration.name, pattern, vibrator.pattern)
            assertEquals(vibration.name, 0, vibrator.repeat)
            val attributes = vibrator.vibrationAttributesFromLastVibration as VibrationAttributes
            assertEquals(vibration.name, VibrationAttributes.USAGE_ALARM, attributes.usage)
            player.stop()
            assertFalse(vibration.name, vibrator.isVibrating)
        }
        player.play(AlarmSound.Silent, Vibration.NONE)
        assertFalse(vibrator.isVibrating)
    }

    @Test
    @Config(sdk = [24, 32])
    fun olderPhones_alsoSoundAndVibrate() {
        val phoneVibrator = shadowOf(context.getSystemService(Vibrator::class.java))
        player.play(CUSTOM, Vibration.FAST)
        scheduler.runCurrent()
        assertEquals(listOf(CUSTOM.uri), sounding)
        assertTrue(phoneVibrator.isVibrating)
        assertEquals(0, phoneVibrator.repeat)

        player.stop()
        assertEquals(emptyList<String>(), sounding)
        assertFalse(phoneVibrator.isVibrating)
    }

    @Test
    fun volume_risesToExactlyFull_withoutTouchingThePhonesVolume() {
        val manager = context.getSystemService(AudioManager::class.java)
        val phoneVolume = manager.getStreamVolume(AudioManager.STREAM_ALARM)
        player.play(CUSTOM, Vibration.BASIC, RISE)
        scheduler.runCurrent()
        val sound = opened.single()
        assertTrue("${sound.gainAtStart}", sound.gainAtStart in 0.001f..0.05f)
        assertTrue("the vibration does not wait", vibrator.isVibrating)

        scheduler.advanceTimeBy(15_000)
        assertTrue("${sound.gain}", sound.gain in 0.1f..0.6f)
        scheduler.advanceTimeBy(14_000)
        assertTrue("${sound.gain}", sound.gain < 1f)
        scheduler.advanceTimeBy(1_200)
        assertEquals(1f, sound.gain, 0f)

        val gains = sound.gains.toList()
        assertEquals(gains.sorted(), gains)
        assertEquals(1f, gains.max(), 0f)
        scheduler.advanceTimeBy(60_000)
        assertEquals("nothing else to do", gains, sound.gains)
        assertEquals(phoneVolume, manager.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test
    fun withoutARise_itStartsWithTheFullVolume() {
        player.play(CUSTOM, Vibration.NONE)
        scheduler.advanceTimeBy(1_000)
        assertEquals(1f, opened.single().gainAtStart, 0f)
        assertEquals(1f, opened.single().gain, 0f)
    }

    @Test
    fun anotherSound_goesOnWithTheRise() {
        player.play(CUSTOM, Vibration.NONE, RISE)
        scheduler.advanceTimeBy(15_000)
        val reached = opened.last().gain
        opened.last().fail()
        scheduler.runCurrent()
        assertEquals(listOf(DEFAULT), sounding)
        assertTrue(opened.last().gainAtStart >= reached)

        // The time that it had when it started is the one that counts.
        player.play(CUSTOM, Vibration.NONE, Duration.ofSeconds(60))
        scheduler.advanceTimeBy(100)
        assertTrue(opened.last().gainAtStart >= reached)
        assertTrue(opened.last().gainAtStart < 1f)
        scheduler.advanceTimeBy(15_200)
        assertEquals(1f, opened.last().gain, 0f)

        player.play(AlarmSound.PhoneDefault, Vibration.NONE, RISE)
        scheduler.runCurrent()
        assertEquals("already full", 1f, opened.last().gainAtStart, 0f)
    }

    @Test
    fun afterStop_itRisesAgain() {
        player.play(CUSTOM, Vibration.NONE, RISE)
        scheduler.advanceTimeBy(40_000)
        player.stop()
        val stopped = opened.last()
        val gains = stopped.gains.toList()

        player.play(CUSTOM, Vibration.NONE, RISE)
        scheduler.advanceTimeBy(1_000)
        assertTrue(opened.last().gain < 0.1f)
        assertEquals("the old one is left alone", gains, stopped.gains)
    }

    @Test
    fun volumeThatCannotRise_becomesFull() {
        refusedGains = 0.3f..0.99f
        player.play(CUSTOM, Vibration.NONE, RISE)
        scheduler.advanceTimeBy(29_000)
        assertEquals(1, opened.size)
        assertEquals(1f, opened.single().gain, 0f)
    }

    @Test
    fun volumeThatCannotChangeAnyMore_isReplacedByAFullSound() {
        refusedGains = 0.3f..1f
        player.play(CUSTOM, Vibration.NONE, RISE)
        scheduler.advanceTimeBy(29_000)
        assertEquals(listOf(DEFAULT), sounding)
        assertEquals(1f, opened.last().gain, 0f)
    }

    @Test
    fun volumeThatCannotBeSetAtTheStart_soundsAnyway() {
        refusedGains = 0f..1f
        player.play(CUSTOM, Vibration.NONE, RISE)
        scheduler.advanceTimeBy(5_000)
        assertEquals(1, sounding.size)
        assertEquals(1f, opened.last().gain, 0f)
    }

    @Test
    fun generatedTone_canBePlayedAndReleasedTwice() {
        val tone = TonePlayback()
        tone.setVolume(0.5f)
        tone.start(onFailure = {})
        tone.release()
        tone.release()
    }

    private companion object {
        val CUSTOM = AlarmSound.Custom("content://sounds/1", "Bells")
        val DEFAULT: String =
            RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM).toString()
        const val TONE = "tone"
        val RISE: Duration = Duration.ofSeconds(30)
    }
}

/** Remembers whether it sounds, and how loud. */
internal class FakePlayback(
    val name: String,
    private val onStart: () -> Unit = {},
    private val onRelease: () -> Unit = {},
    private val canSetVolume: (Float) -> Boolean = { true },
) : Playback {

    @Volatile
    var wasStarted = false
        private set

    @Volatile
    var isSounding = false
        private set
    private var onFailure: () -> Unit = {}

    /** Every volume that was set. */
    val gains: MutableList<Float> = CopyOnWriteArrayList()
    val gain: Float get() = gains.lastOrNull() ?: 1f

    @Volatile
    var gainAtStart = 0f
        private set

    fun fail() = onFailure()

    override fun start(onFailure: () -> Unit) {
        this.onFailure = onFailure
        gainAtStart = gain
        wasStarted = true
        isSounding = true
        onStart()
    }

    override fun setVolume(gain: Float) {
        check(canSetVolume(gain)) { "refused" }
        gains += gain
    }

    override fun release() {
        isSounding = false
        onRelease()
    }
}
