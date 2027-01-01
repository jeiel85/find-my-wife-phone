package io.github.jeiel85.findmywifephone

import io.github.jeiel85.findmywifephone.core.RequestKind
import androidx.compose.ui.test.percentOffset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.click
import android.content.Intent
import android.media.AudioManager
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.core.RingState
import io.github.jeiel85.findmywifephone.data.Direction
import io.github.jeiel85.findmywifephone.data.HistoryEntry
import io.github.jeiel85.findmywifephone.data.Kind
import io.github.jeiel85.findmywifephone.locate.LocateService
import io.github.jeiel85.findmywifephone.ring.RingService
import io.github.jeiel85.findmywifephone.scene.RoomDebug
import io.github.jeiel85.findmywifephone.scene.RoomLatch
import io.github.jeiel85.findmywifephone.scene.RoomView
import io.github.jeiel85.findmywifephone.ui.AlertActivity
import io.github.jeiel85.findmywifephone.ui.MainActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.shadows.ShadowMediaPlayer
import java.time.Duration

/**
 * 그림이 없어도 울리고, 거절하고, 멈출 수 있다. 여기에는 그래픽카드가 없어 방(scene/RoomView)이 언제나 실패하므로
 * 실제 울림 서비스와 실제 화면을 이은 채 단추만 눌러 본다.
 */
@RunWith(RobolectricTestRunner::class)
class AlertScreenTest {
    @get:Rule val compose = createEmptyComposeRule()
    private var service: ServiceController<RingService>? = null
    private val audio get() = Bench.app.getSystemService(AudioManager::class.java)

    @Before fun setUp() {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(3_000, 0) }
        Bench.fresh()
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 2, 0)
    }

    @After fun tearDown() {
        service?.destroy()
        RingService.debugPreview(null)
        LocateService.debugPreview(null)
        RoomDebug.fail = false
    }

    private fun incoming(req: String) {
        Hub.history.add(HistoryEntry(req, System.currentTimeMillis(), Bench.PEER, "엄마", Direction.IN, Kind.RING, "received"))
        val i = Intent(Bench.app, RingService::class.java).setAction(RingService.ACTION_START)
            .putExtra("req", req).putExtra("peer", Bench.PEER).putExtra("name", "엄마")
        service = Robolectric.buildService(RingService::class.java, i).create().startCommand(0, 1)
    }

    private fun pass(sec: Long) { repeat(sec.toInt()) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)) }; compose.waitForIdle() }
    private fun outcome(req: String) = Hub.history.entries.value.first { it.reqId == req }.outcome

    @Test fun declineWorksWithoutThePicture() {
        incoming("r1")
        ActivityScenario.launch(AlertActivity::class.java).use { screen ->
            compose.onNodeWithText("엄마님이").assertIsDisplayed()
            compose.onNodeWithText("폰을 찾고 있어요").assertIsDisplayed()
            pass(3)
            assertEquals(7, RingService.ui.value?.secondsLeft)
            compose.onNode(hasContentDescription("7초 뒤에 크게 울려요")).assertIsDisplayed()
            compose.onNodeWithText("거절하기").assertIsDisplayed().performClick()
            compose.waitForIdle()
            assertNull(RingService.ui.value)
            assertEquals(RingState.DECLINED.wire, outcome("r1"))
            screen.onActivity { assertTrue("화면도 닫힌다", it.isFinishing) }
        }
        assertEquals("울린 적이 없으니 소리 크기도 그대로", 2, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test fun ringsAndStopsWithoutThePicture() {
        incoming("r2")
        ActivityScenario.launch(AlertActivity::class.java).use {
            pass(10)
            assertTrue(RingService.ui.value!!.ringing)
            assertTrue("알람 소리를 올려 울린다", audio.getStreamVolume(AudioManager.STREAM_ALARM) > 2)
            compose.onNodeWithText("여기 있어요").assertIsDisplayed()
            compose.onNodeWithText("엄마님이 찾고 있어요").assertIsDisplayed()
            compose.onNodeWithText("찾았어요").assertIsDisplayed().performClick()
            compose.waitForIdle()
            assertNull(RingService.ui.value)
        }
        assertEquals(RingState.FOUND.wire, outcome("r2"))
        assertEquals("소리 크기를 돌려놓는다", 2, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test fun theButtonIsThereOnTheVeryFirstFrame() {
        compose.mainClock.autoAdvance = false
        incoming("r3")
        ActivityScenario.launch(AlertActivity::class.java).use { compose.onNodeWithText("거절하기").assertIsDisplayed() }
    }

    @Test fun locationRequestCanBeAllowedOrDeclined() {
        ActivityScenario.launch<AlertActivity>(Bench.demo("alert-ask")).use {
            compose.onNodeWithText("내 위치를 물어봐요").assertIsDisplayed()
            compose.onNodeWithText("허용").assertIsDisplayed()
            compose.onNodeWithText("거절").assertIsDisplayed()
        }
    }

    /** 작은 폰, 화면 확대, 큰 글자, 카메라 구멍으로 두꺼워진 상태 표시줄: 누가 무엇을 하는지는 언제나 두 줄 다 읽힌다. */
    @Test fun theHeadlineIsNeverCutOff() {
        val said = mapOf("alert-countdown" to listOf("아빠님이", "폰을 찾고 있어요"), "alert-ringing" to listOf("여기 있어요", "아빠님이 찾고 있어요"),
            "alert-ask" to listOf("아빠님이", "내 위치를 물어봐요"))
        for ((w, h) in listOf(320 to 568, 360 to 640, 411 to 914)) for (font in listOf(1f, 1.5f)) for (bar in listOf(24, 48, 97)) {
            RuntimeEnvironment.setQualifiers("w${w}dp-h${h}dp-port-xhdpi")
            RuntimeEnvironment.setFontScale(font)
            for ((state, texts) in said) ActivityScenario.launch<AlertActivity>(Bench.demo(state)).use { screen ->
                screen.onActivity { Bench.statusBar(it, bar) }
                compose.waitForIdle()
                for (t in texts) {
                    val at = "$t (${w}x$h, 글자 $font, 표시줄 $bar)"
                    val n = compose.onNodeWithText(t, useUnmergedTree = true).fetchSemanticsNode()
                    val out = mutableListOf<TextLayoutResult>()
                    n.config[SemanticsActions.GetTextLayoutResult].action!!(out)
                    assertFalse("$at: 글자가 잘림", out.single().hasVisualOverflow)
                    val size = out.single().layoutInput.style.fontSize.value
                    assertTrue("$at: 글자가 너무 작음 ${size}sp", size >= 12.9f)
                    assertTrue("$at: 화면 밖으로 나감", n.boundsInRoot.height >= n.size.height - 1f)
                }
            }
        }
    }

    /** 찾는 쪽도 마찬가지: 방이 없어도 벨을 누르고, 멈출 수 있다. */
    @Test fun theRequesterCanRingAndStopWithoutThePicture() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNode(hasContentDescription("엄마 폰 울리기")).assertIsDisplayed().performClick()
            compose.waitUntil(5_000) { Hub.outgoing.value[Bench.PEER]?.sendError != null }
            compose.onNodeWithText("보내지 못했어요").assertIsDisplayed()
        }
        ActivityScenario.launch<MainActivity>(Bench.demo("ringing", "noscene" to true)).use {
            val peer = Hub.outgoing.value.keys.first { it.startsWith("demo") }
            compose.onNodeWithText("엄마님 폰이 울리고 있어요").assertIsDisplayed()
            assertFalse(Hub.outgoing.value[peer]!!.stopping)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
            compose.onNodeWithText("그만 울리기").assertIsDisplayed().performClick()
            compose.waitUntil(5_000) { Hub.outgoing.value[peer]?.let { it.stopping || it.stopError != null } == true }
            assertNotNull(Hub.outgoing.value[peer])
        }
    }

    /** 그림 속 벨도 단추다. 위치를 묻는 중에도 울릴 수 있고, 울리는 중에는 다시 울리지 않는다. */
    @Test fun theBellInThePictureRings() {
        fun tapBell() { compose.onRoot().performTouchInput { click(percentOffset(0.5f, 0.72f)) }; compose.waitForIdle() }
        ActivityScenario.launch<MainActivity>(Bench.demo("locating")).use {
            val peer = Hub.outgoing.value.keys.first { it.startsWith("demo") }
            assertEquals(RequestKind.LOCATE, Hub.outgoing.value[peer]!!.kind)
            tapBell()
            compose.waitUntil(5_000) { Hub.outgoing.value[peer]?.kind == RequestKind.RING }
        }
        ActivityScenario.launch<MainActivity>(Bench.demo("ringing")).use {
            val before = Hub.outgoing.value.values.first { it.ring == RingState.RINGING }.reqId
            tapBell()
            assertTrue(Hub.outgoing.value.values.any { it.reqId == before && it.ring == RingState.RINGING })
        }
    }

    /** 울리는 중에는 그리기를 처음 시험하지 않는다: 첫 화면에서 방을 무사히 그린 폰만 울림 화면에도 방을 그린다. */
    @Test fun anUnprovenPhoneRingsOnTheStillPicture() {
        fun rooms(v: View): Int = if (v is RoomView) 1 else (v as? ViewGroup)?.let { g -> (0 until g.childCount).sumOf { rooms(g.getChildAt(it)) } } ?: 0
        compose.mainClock.autoAdvance = false
        fun roomsInAlert(): Int {
            var n = -1
            ActivityScenario.launch<AlertActivity>(Bench.demo("alert-ringing")).use { s ->
                compose.onNodeWithText("찾았어요").assertIsDisplayed()
                s.onActivity { n = rooms(it.window.decorView) }
            }
            return n
        }
        assertFalse(RoomLatch.proven(Bench.app))
        assertEquals("업데이트한 뒤 한 번도 열지 않은 폰", 0, roomsInAlert())
        RoomLatch(Bench.app, "home").prove()
        assertTrue(RoomLatch.proven(Bench.app))
        assertEquals("첫 화면에서 그려 본 폰", 1, roomsInAlert())
    }

    /** 드라이버가 앱째로 죽었다면, 다음에는 그 방을 그리지 않는다. */
    @Test fun aRoomThatKilledTheAppIsSkippedNextTime() {
        val day = 86_400_000L
        val t = 20_000 * day
        assertTrue(RoomLatch(Bench.app, "den").tryOnce(now = t))
        assertFalse("첫 장면이 나오기 전에 앱이 죽었다", RoomLatch(Bench.app, "den").tryOnce(now = t + day))
        val later = RoomLatch(Bench.app, "den")
        assertTrue("일주일이 지나면 다시 해 본다", later.tryOnce(now = t + 9 * day))
        later.done()
        assertTrue("잘 그렸으면 아무것도 남지 않는다", RoomLatch(Bench.app, "den").tryOnce(now = t + 9 * day))
    }

    /** 두 번 두드린 손이 울리자마자 취소하지 않는다. */
    @Test fun aDoubleTapDoesNotCancel() {
        ActivityScenario.launch<MainActivity>(Bench.demo("sent")).use {
            val peer = Hub.outgoing.value.keys.first { it.startsWith("demo") }
            compose.onNode(hasText("취소")).performClick()
            compose.waitForIdle()
            assertFalse(Hub.outgoing.value[peer]!!.stopping)
        }
    }
}
