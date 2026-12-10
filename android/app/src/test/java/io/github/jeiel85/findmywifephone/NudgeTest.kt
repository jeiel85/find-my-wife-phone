package io.github.jeiel85.findmywifephone

import io.github.jeiel85.findmywifephone.core.Msg
import io.github.jeiel85.findmywifephone.core.NUDGE_MIN_VERSION
import io.github.jeiel85.findmywifephone.core.NudgeBurst
import io.github.jeiel85.findmywifephone.core.PeerStatus
import io.github.jeiel85.findmywifephone.core.versionName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NudgeTest {

    @Test fun nudgeRoundTripsWithAndWithoutStatus() {
        val withStatus = Msg.Nudge(PeerStatus(battery = 80, appVersion = 600))
        assertEquals(withStatus, Msg.parse(withStatus.toJson().toString()))
        val bare = Msg.Nudge()
        assertEquals(bare, Msg.parse(bare.toJson().toString()))
        assertEquals("nudge", bare.toJson().getString("type"))
    }

    /** The button is offered only to phones that will show it; 0.5.x drops the unknown type silently. */
    @Test fun minimumVersionIs060() {
        assertEquals("0.6.0", versionName(NUDGE_MIN_VERSION))
    }

    @Test fun firstNudgeAlertsAndBurstOnlyCounts() {
        val b = NudgeBurst(alertGapMs = 10_000, resetMs = 60_000)
        assertEquals(NudgeBurst.Decision(alert = true, count = 1), b.admit("p", 0))
        assertEquals(NudgeBurst.Decision(alert = false, count = 2), b.admit("p", 3_000))
        assertEquals(NudgeBurst.Decision(alert = false, count = 3), b.admit("p", 9_999))
        // Ten seconds after the last buzz, a still-nudging peer may buzz again; the count goes on.
        assertEquals(NudgeBurst.Decision(alert = true, count = 4), b.admit("p", 10_000))
    }

    @Test fun constantTappingBuzzesAtMostOncePerGap() {
        val b = NudgeBurst(alertGapMs = 10_000, resetMs = 60_000)
        val alerts = (0 until 40).count { i -> b.admit("p", i * 3_000L).alert } // every 3 s for 2 min
        assertEquals(10, alerts) // t = 0, 12, 24 … 108 s (the first tap at or after each 10 s gap)
    }

    @Test fun countStartsOverAfterAQuietMinute() {
        val b = NudgeBurst(alertGapMs = 10_000, resetMs = 60_000)
        b.admit("p", 0); b.admit("p", 5_000)
        assertEquals(NudgeBurst.Decision(alert = true, count = 1), b.admit("p", 65_000))
    }

    @Test fun peersAreCountedSeparately() {
        val b = NudgeBurst()
        assertTrue(b.admit("a", 0).alert)
        assertTrue(b.admit("b", 1_000).alert)
        assertFalse(b.admit("a", 2_000).alert)
        b.forget("a")
        assertEquals(NudgeBurst.Decision(alert = true, count = 1), b.admit("a", 3_000))
    }

    /** A push may wake a fresh process; the gap and the count must carry over within the boot. */
    @Test fun stateSurvivesARestart() {
        var saved: String? = null
        val first = NudgeBurst(alertGapMs = 10_000, resetMs = 60_000, onChange = { saved = it })
        assertTrue(first.admit("p", 100_000).alert)
        val second = NudgeBurst(alertGapMs = 10_000, resetMs = 60_000, saved = saved, onChange = { saved = it })
        assertEquals(NudgeBurst.Decision(alert = false, count = 2), second.admit("p", 104_000))
        val third = NudgeBurst(alertGapMs = 10_000, resetMs = 60_000, saved = saved)
        assertEquals(NudgeBurst.Decision(alert = true, count = 3), third.admit("p", 110_000))
    }

    @Test fun forgottenPeerIsNotRestored() {
        var saved: String? = null
        val b = NudgeBurst(onChange = { saved = it })
        b.admit("p", 0)
        b.forget("p")
        assertTrue(NudgeBurst(saved = saved).admit("p", 1_000).alert)
    }

    @Test fun staleEntriesAreDroppedFromTheSavedState() {
        var saved: String? = null
        val b = NudgeBurst(alertGapMs = 10_000, resetMs = 60_000, onChange = { saved = it })
        b.admit("old", 0)
        b.admit("new", 60_000)
        assertFalse(saved!!.contains("old"))
        assertTrue(saved!!.contains("new"))
    }

    /** Garbage or a time from another boot must not block the buzz. */
    @Test fun unreadableOrFutureStateStartsClean() {
        assertTrue(NudgeBurst(saved = "not json").admit("p", 0).alert)
        var saved: String? = null
        NudgeBurst(onChange = { saved = it }).admit("p", 500_000)
        assertEquals(NudgeBurst.Decision(alert = true, count = 1), NudgeBurst(saved = saved).admit("p", 1_000))
    }
}
