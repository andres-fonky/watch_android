package com.ynk.software.fonkywatch.alarms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FaceDownDetectorTest {

    private val detector = FaceDownDetector()
    private var millis = 1_000L

    @Test
    fun turningItFaceDown_countsOnceAfterHalfASecond() {
        assertFalse(hold(FACE_UP, 1_000))
        assertFalse(hold(FACE_DOWN, 400))
        assertTrue(hold(FACE_DOWN, 200))
        assertFalse("only once", hold(FACE_DOWN, 5_000))
    }

    @Test
    fun phoneThatWasAlreadyFaceDown_doesNotCount_untilItIsTurnedAgain() {
        assertFalse(hold(FACE_DOWN, 5_000))
        assertFalse(hold(FACE_UP, 200))
        assertTrue(hold(FACE_DOWN, 700))

        assertFalse(hold(FACE_UP, 200))
        assertTrue("again", hold(FACE_DOWN, 700))
    }

    @Test
    fun positionInBetween_isNeitherOneNorTheOther() {
        assertFalse(hold(FACE_DOWN, 1_000))
        assertFalse(hold(IN_BETWEEN, 1_000))
        assertFalse("never clearly turned", hold(FACE_DOWN, 1_000))

        assertFalse(hold(FACE_UP, 200))
        assertFalse("not clearly face down", hold(IN_BETWEEN, 5_000))
        assertTrue(hold(FACE_DOWN, 700))
    }

    @Test
    fun phoneThatOnlyMovesPastFaceDown_doesNotCount() {
        repeat(5) {
            assertFalse(hold(FACE_UP, 200))
            assertFalse(hold(FACE_DOWN, 300))
            assertFalse(hold(IN_BETWEEN, 100))
            assertFalse(hold(FACE_DOWN, 300))
        }
    }

    @Test
    fun phoneOnItsSideOrStanding_isNotFaceDown() {
        assertFalse(hold(0f, 5_000))
        assertTrue(hold(FACE_DOWN, 700))
    }

    @Test
    fun limits_areExact() {
        detector.onReading(FaceDownDetector.NOT_FACE_DOWN_ABOVE + 0.1f, 0)
        assertFalse(detector.onReading(FaceDownDetector.FACE_DOWN_BELOW, 1))
        assertFalse(detector.onReading(FACE_DOWN, FaceDownDetector.HOLD_NANOS))
        assertEquals(true, detector.onReading(FACE_DOWN, FaceDownDetector.HOLD_NANOS + 1))
    }

    /** A reading every 50 ms. Returns whether one of them counted. */
    private fun hold(z: Float, forMillis: Long): Boolean {
        val results = (0 until forMillis step 50).map {
            millis += 50
            detector.onReading(z, millis * 1_000_000)
        }
        return results.any { it }
    }

    private companion object {
        const val FACE_UP = 9.8f
        const val FACE_DOWN = -9.8f
        const val IN_BETWEEN = -6.5f
    }
}
