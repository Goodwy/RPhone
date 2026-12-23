package dev.goodwy.rphone.controller.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BusyModeTest {
    private val start = 1_700_000_000_000L

    @Test
    fun timedSessionsExpireAtTheExactDeadline() {
        for ((duration, millis) in mapOf(
            BusyDuration.HALF_HOUR to 1_800_000L,
            BusyDuration.ONE_HOUR to 3_600_000L,
            BusyDuration.TWO_HOURS to 7_200_000L
        )) {
            val end = duration.endTime(start)
            assertEquals(start + millis, end)
            assertTrue(isBusyAt(end, end - 1))
            assertFalse(isBusyAt(end, end))
            assertFalse(isBusyAt(end, end + 1))
        }
    }

    @Test
    fun indefiniteAndLegacySessionsStayActiveUntilDisabled() {
        assertEquals(0L, BusyDuration.INDEFINITE.endTime(start))
        assertTrue(isBusyAt(0L, Long.MAX_VALUE))
        assertFalse(isBusyAt(null, start))
    }
}
