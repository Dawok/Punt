package app.kickpocket

import app.kickpocket.player.PlaybackRecovery
import org.junit.Assert.*
import org.junit.Test

class PlaybackRecoveryTest {
    @Test fun liveRetriesContinueAtCappedRateUntilPausedOrReset() {
        val recovery = PlaybackRecovery()
        for (delay in listOf(1_000L, 2_000L, 4_000L, 8_000L, 15_000L)) {
            assertEquals(delay, recovery.nextDelayMs(true, live = true))
        }
        repeat(20) { assertEquals(30_000L, recovery.nextDelayMs(true, live = true)) }
        assertNull(recovery.nextDelayMs(false, live = true))
        recovery.reset()
        assertEquals(1_000L, recovery.nextDelayMs(true, live = true))
    }

    @Test fun pauseDoesNotConsumeRetriesAndFailuresEventuallyStop() {
        val recovery = PlaybackRecovery()
        assertNull(recovery.nextDelayMs(false))
        assertEquals(0, recovery.attempts)
        assertEquals(1_000L, recovery.nextDelayMs(true))
        assertNull(recovery.nextDelayMs(false))
        assertEquals(1, recovery.attempts)
        repeat(4) { assertNotNull(recovery.nextDelayMs(true)) }
        repeat(10) { assertNull(recovery.nextDelayMs(true)) }
        assertEquals(5, recovery.attempts)
        recovery.reset()
        assertEquals(1_000L, recovery.nextDelayMs(true))
    }
}
