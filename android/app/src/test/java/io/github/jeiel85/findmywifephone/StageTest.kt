package io.github.jeiel85.findmywifephone

import io.github.jeiel85.findmywifephone.core.LocateState
import io.github.jeiel85.findmywifephone.core.Msg
import io.github.jeiel85.findmywifephone.core.Outgoing
import io.github.jeiel85.findmywifephone.core.RequestKind
import io.github.jeiel85.findmywifephone.core.RingState
import io.github.jeiel85.findmywifephone.scene.Beat
import io.github.jeiel85.findmywifephone.scene.DenBeat
import io.github.jeiel85.findmywifephone.scene.DenStage
import io.github.jeiel85.findmywifephone.scene.Frame
import io.github.jeiel85.findmywifephone.scene.HIDES
import io.github.jeiel85.findmywifephone.scene.HomeStage
import io.github.jeiel85.findmywifephone.scene.beatOf
import io.github.jeiel85.findmywifephone.scene.hideFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 방에서 일어나는 일은 실제로 일어난 일이어야 한다. */
class StageTest {
    private fun ring(s: RingState?, sent: Boolean = true) = Outgoing(RequestKind.RING, "r", 0, sent = sent, ring = s)
    private val Frame.lamp get() = light[1][0]
    private val Frame.phone get() = light[3].sum()
    private val Frame.waves get() = (0 until 8).count { wave[it * 4 + 1] > 0f }
    private fun HomeStage.run(sec: Float): Frame { repeat((sec * 60).toInt()) { step(1 / 60f) }; return frame }

    @Test fun everyRequestStateHasItsScene() {
        assertEquals(Beat.IDLE, beatOf(null))
        assertEquals(Beat.SENDING, beatOf(ring(null, sent = false)))
        assertEquals(Beat.SENT, beatOf(ring(null)))
        assertEquals(Beat.CONFIRM, beatOf(ring(RingState.COUNTDOWN)))
        assertEquals(Beat.RINGING, beatOf(ring(RingState.RINGING)))
        assertEquals(Beat.FOUND, beatOf(ring(RingState.FOUND)))
        assertEquals(Beat.SNOOZED, beatOf(ring(RingState.SNOOZED)))
        for (s in listOf(RingState.DECLINED, RingState.STOPPED, RingState.TIMEOUT, RingState.BUSY, RingState.ERROR)) assertEquals(Beat.QUIET, beatOf(ring(s)))
        assertEquals(Beat.UNSENT, beatOf(ring(null, sent = false).copy(sendError = "network")))
        assertEquals(Beat.QUIET, beatOf(ring(null).copy(noResponse = true)))
        // 멈추는 중이거나 멈추지 못했으면 상대 폰은 아직 울리고 있다.
        assertEquals(Beat.RINGING, beatOf(ring(RingState.RINGING).copy(stopping = true)))
        assertEquals(Beat.RINGING, beatOf(ring(RingState.RINGING).copy(stopError = "network")))
        val ask = Outgoing(RequestKind.LOCATE, "l", 0, sent = true)
        assertEquals(Beat.SENT, beatOf(ask))
        assertEquals(Beat.CONFIRM, beatOf(ask.copy(locate = LocateState.ASKING)))
        assertEquals(Beat.LOCATING, beatOf(ask.copy(locate = LocateState.LOCATING)))
        assertEquals(Beat.QUIET, beatOf(ask.copy(locate = LocateState.OFF)))
        assertEquals(Beat.LOCATED, beatOf(ask.copy(locate = LocateState.LOCATING, result = Msg.LocateResult("l", 0.0, 0.0, 1f, 0, null))))
    }

    @Test fun noWaveLeavesTheBellBeforeTheRequestDoes() {
        val s = HomeStage().apply { settle(Beat.IDLE) }
        s.press = 1f
        assertEquals("누르기만 해서는 물결이 없다", 0, s.run(1f).waves)
        s.beat = Beat.SENDING
        assertEquals("보내는 중에도 아직 없다", 0, s.run(1f).waves)
        s.beat = Beat.SENT
        assertEquals("보낸 뒤에 한 번", 1, s.run(.3f).waves)
        assertEquals("그리고 멀어져 사라진다", 0, s.run(6f).waves)
    }

    @Test fun thePhoneGlowsOnlyAfterItAnswered() {
        val s = HomeStage().apply { settle(Beat.IDLE) }
        for (b in listOf(Beat.SENDING, Beat.SENT, Beat.UNSENT, Beat.QUIET)) { s.beat = b; assertEquals("$b", 0f, s.run(4f).phone, 0.02f) }
        for (b in listOf(Beat.CONFIRM, Beat.RINGING, Beat.LOCATED)) { s.beat = b; assertTrue("$b", s.run(3f).phone > 0.3f) }
    }

    @Test fun theLampComesOnOnlyWhenFound() {
        val s = HomeStage().apply { settle(Beat.IDLE) }
        for (b in Beat.entries - Beat.FOUND) { s.beat = b; assertEquals("$b", 0f, s.run(3f).lamp, 0.01f) }
        s.beat = Beat.FOUND
        assertTrue(s.run(3f).lamp > 2f)
        s.beat = Beat.IDLE
        assertEquals("닫으면 다시 꺼진다", 0f, s.run(5f).lamp, 0.01f)
    }

    @Test fun ringingKeepsSendingWavesFromThePhone() {
        val s = HomeStage().apply { settle(Beat.CONFIRM) }
        s.beat = Beat.RINGING
        val f = s.run(5f)
        assertTrue(f.waves >= 2)
        assertTrue("모두 폰에서 나온 소리", (0 until 8).filter { f.wave[it * 4 + 1] > 0f }.all { f.wave[it * 4 + 2] == 1f })
        // 가까워질수록 다가가고 밝아진다.
        val far = s.apply { warmth = 0f }.run(4f).zoom
        assertTrue(s.apply { warmth = 1f }.run(4f).zoom > far + .2f)
    }

    @Test fun aQuietRoomStopsDrawing() {
        val s = HomeStage()
        for (b in listOf(Beat.IDLE, Beat.FOUND, Beat.QUIET, Beat.LOCATED, Beat.CONFIRM, Beat.SNOOZED, Beat.UNSENT)) {
            s.beat = b
            s.run(20f)
            assertFalse("$b 은 가만히 있으면 다시 그리지 않는다", s.frame.moving)
        }
        s.beat = Beat.RINGING
        assertTrue(s.run(20f).moving)
    }

    @Test fun calmModeHasNoWavesButKeepsTheLights() {
        val s = HomeStage().apply { calm = true; settle(Beat.IDLE) }
        s.beat = Beat.RINGING
        val f = s.run(4f)
        assertEquals(0, f.waves)
        assertTrue(f.phone > .3f)
    }

    @Test fun theHidingPlaceMovesOnlyInTheDark() {
        val s = HomeStage().apply { hide = 0; settle(Beat.RINGING) }
        s.hide = 1
        assertEquals("빛나는 채로는 옮기지 않는다", 0, s.apply { step(1 / 60f) }.hideShown)
        s.run(4f)
        assertEquals(1, s.hideShown)
        assertTrue((0..50).map { hideFor("req-$it") }.toSet() == HIDES.indices.toSet())
    }

    @Test fun everySecondOfTheCountdownReachesTheDen() {
        val s = DenStage().apply { beat = DenBeat.CALL; seconds = 10 }
        repeat(30) { s.step(1 / 60f) }
        val first = s.frame.waves
        s.seconds = 9
        repeat(10) { s.step(1 / 60f) }
        assertEquals(first + 1, s.frame.waves)
        val glow = { p: Float -> s.progress = p; repeat(240) { s.step(1 / 60f) }; s.frame.light[3].sum() }
        assertTrue("울릴 때가 가까울수록 밝다", glow(.9f) > glow(.1f))
    }

    @Test fun valuesStayFinite() {
        val s = HomeStage(); val d = DenStage()
        val r = java.util.Random(3)
        repeat(4000) {
            if (it % 37 == 0) { s.beat = Beat.entries[r.nextInt(Beat.entries.size)]; s.warmth = r.nextFloat() * 1.2f - .2f; s.hide = r.nextInt(4); d.beat = DenBeat.entries[r.nextInt(4)]; d.seconds = r.nextInt(10) }
            val dt = if (r.nextInt(50) == 0) .25f else .016f
            for (f in listOf(s.step(dt), d.step(dt))) assertTrue((f.light.flatMap { l -> l.toList() } + f.wave.toList() + f.tone.toList() + f.zoom + f.expose).all { v -> v.isFinite() && v >= 0f })
        }
    }

    /** 방이 준비되면 정지 그림에서 이어진다. 어둠에서 시작하면 켤 때마다 화면이 한 번 꺼졌다 켜진다. */
    @Test fun theFirstFrameIsAlreadyLit() {
        for (b in Beat.entries) {
            val first = HomeStage().apply { beat = b }.step(1 / 60f)
            val settled = HomeStage().apply { settle(b) }.step(1 / 60f)
            for (i in 0..1) assertEquals("$b 빛 $i", settled.light[i][0], first.light[i][0], 0.02f)
            assertTrue("$b 벨이 보인다", first.light[2][0] > 0.2f)
        }
        val den = DenStage().apply { beat = DenBeat.RINGING }.step(1 / 60f)
        assertTrue(den.light[2][0] > 2f && den.light[3][0] > 2f)
    }
}
