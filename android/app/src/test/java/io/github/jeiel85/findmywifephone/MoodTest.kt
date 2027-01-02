package io.github.jeiel85.findmywifephone

import io.github.jeiel85.findmywifephone.core.LocateState
import io.github.jeiel85.findmywifephone.core.Msg
import io.github.jeiel85.findmywifephone.core.Outgoing
import io.github.jeiel85.findmywifephone.core.RequestKind
import io.github.jeiel85.findmywifephone.core.RingState
import io.github.jeiel85.findmywifephone.ui.Mood
import io.github.jeiel85.findmywifephone.ui.moodOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 캐릭터의 표정은 실제로 일어난 일만 말한다. */
class MoodTest {
    private fun ring(s: RingState?, sent: Boolean = true) = Outgoing(RequestKind.RING, "r", 0, sent = sent, ring = s)
    private val ask = Outgoing(RequestKind.LOCATE, "l", 0, sent = true)

    @Test fun everyRequestStateHasItsFace() {
        assertEquals(Mood.PEEK, moodOf(null))
        assertEquals(Mood.WAIT, moodOf(ring(null, sent = false)))
        assertEquals(Mood.WAIT, moodOf(ring(null)))
        assertEquals(Mood.CALL, moodOf(ring(RingState.COUNTDOWN)))
        assertEquals(Mood.RING, moodOf(ring(RingState.RINGING)))
        assertEquals(Mood.FOUND, moodOf(ring(RingState.FOUND)))
        assertEquals(Mood.SLEEP, moodOf(ring(RingState.SNOOZED)))
        for (s in listOf(RingState.DECLINED, RingState.BUSY, RingState.ERROR)) assertEquals(Mood.SORRY, moodOf(ring(s)))
        for (s in listOf(RingState.STOPPED, RingState.TIMEOUT)) assertEquals(Mood.PEEK, moodOf(ring(s)))
        assertEquals(Mood.SORRY, moodOf(ring(null, sent = false).copy(sendError = "network")))
        assertEquals(Mood.SORRY, moodOf(ring(null).copy(noResponse = true)))
        assertEquals(Mood.WAIT, moodOf(ask))
        assertEquals(Mood.WAIT, moodOf(ask.copy(locate = LocateState.ASKING)))
        assertEquals(Mood.WAIT, moodOf(ask.copy(locate = LocateState.LOCATING)))
        assertEquals(Mood.SORRY, moodOf(ask.copy(locate = LocateState.OFF)))
        assertEquals(Mood.FOUND, moodOf(ask.copy(locate = LocateState.LOCATING, result = Msg.LocateResult("l", 0.0, 0.0, 1f, 0, null))))
    }

    /** 소리 내는 얼굴은 상대 폰이 정말 울리는 동안에만. */
    @Test fun onlyAPhoneThatRingsLooksLikeRinging() {
        val all = RingState.entries.map { ring(it) } + ring(null) + ring(null, sent = false) + ring(null).copy(noResponse = true) +
            LocateState.entries.map { ask.copy(locate = it) } + ask
        assertEquals(listOf(ring(RingState.RINGING)), all.filter { moodOf(it) == Mood.RING })
        assertEquals(listOf(ring(RingState.FOUND)), all.filter { moodOf(it) == Mood.FOUND })
        // 멈추는 중이거나 멈추지 못했으면 상대 폰은 아직 울리고 있다.
        assertEquals(Mood.RING, moodOf(ring(RingState.RINGING).copy(stopping = true)))
        assertEquals(Mood.RING, moodOf(ring(RingState.RINGING).copy(stopError = "network")))
    }

    /** 보내지 못했거나 답이 없으면, 전에 어디까지 갔든 웃지 않는다. */
    @Test fun badNewsNeverSmiles() {
        for (s in listOf(null, RingState.COUNTDOWN)) for (o in listOf(ring(s).copy(sendError = "network"), ring(s).copy(noResponse = true)))
            assertTrue(moodOf(o) == Mood.SORRY)
    }
}
