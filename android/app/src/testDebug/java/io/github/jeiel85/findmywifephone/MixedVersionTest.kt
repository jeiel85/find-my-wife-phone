package io.github.jeiel85.findmywifephone

import android.content.Intent
import android.location.Location
import android.media.AudioManager
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import io.github.jeiel85.findmywifephone.core.Clock
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.crypto.Crypto
import io.github.jeiel85.findmywifephone.data.Peer
import io.github.jeiel85.findmywifephone.locate.LocateService
import io.github.jeiel85.findmywifephone.net.Relay
import io.github.jeiel85.findmywifephone.ring.RingService
import io.github.jeiel85.findmywifephone.ui.AlertActivity
import io.github.jeiel85.findmywifephone.ui.MainActivity
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.shadows.ShadowMediaPlayer
import java.net.InetAddress
import java.net.ServerSocket
import java.time.Duration
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * 이 판(1.0.0)과 아직 업데이트하지 않은 0.6.1 폰이 서로 부른다. 상대는 0.6.1이 쓰는 글자로만 말하는 가짜 폰이고,
 * 그 사이는 진짜와 같은 암호문과 HTTP로 오간다(중계 대신 이 PC의 작은 서버가 받아 적는다. 밖으로 나가지 않는다).
 * 푸시(FCM)와 실제 GPS만 빠져 있다.
 */
@RunWith(RobolectricTestRunner::class)
class MixedVersionTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val old = OldPhone()
    private var service: ServiceController<*>? = null
    private val audio get() = Bench.app.getSystemService(AudioManager::class.java)

    @Before fun setUp() {
        ShadowMediaPlayer.setMediaInfoProvider { ShadowMediaPlayer.MediaInfo(3_000, 0) }
        Bench.fresh()
        Hub.store.upsertPeer(Peer(Bench.PEER, "엄마", "Galaxy S23", old.key, 1_000L, null, 0))
        Hub.store.saveRegistration(ME, "token", "fcm")
        Hub::class.java.getDeclaredField("relay").apply { isAccessible = true }.set(Hub, Relay(old.relayUrl))
        audio.setStreamVolume(AudioManager.STREAM_ALARM, 2, 0)
    }

    @After fun tearDown() {
        service?.destroy()
        old.close()
    }

    private fun pass(sec: Int) { repeat(sec) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1)) }; compose.waitForIdle() }
    private fun started(): Intent = shadowOf(Bench.app).nextStartedService

    private fun ringFromOld(req: String) {
        old.say("ring", """"reqId":"$req"""")
        service = Robolectric.buildService(RingService::class.java, started()).create().startCommand(0, 1)
        old.hears("ring-state", req, "countdown")
    }

    // ---- 0.6.1이 1.0.0을 부른다 ----

    @Test fun oldRingsNewAndIsDeclined() {
        ringFromOld("r1")
        ActivityScenario.launch(AlertActivity::class.java).use {
            compose.onNodeWithText("폰을 찾고 있어요").assertIsDisplayed()
            compose.onNodeWithText("거절하기").performClick()
            old.hears("ring-state", "r1", "declined")
        }
        assertEquals(2, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test fun oldRingsNewUntilFound() {
        ringFromOld("r2")
        ActivityScenario.launch(AlertActivity::class.java).use {
            pass(10)
            old.hears("ring-state", "r2", "ringing")
            assertTrue(audio.getStreamVolume(AudioManager.STREAM_ALARM) > 2)
            compose.onNodeWithText("찾았어요").performClick()
            old.hears("ring-state", "r2", "found")
        }
        assertNull(RingService.ui.value)
        assertEquals("소리 크기를 돌려놓는다", 2, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test fun oldStopsTheRingItStarted() {
        ringFromOld("r3")
        ActivityScenario.launch(AlertActivity::class.java).use { screen ->
            pass(10)
            old.hears("ring-state", "r3", "ringing")
            old.say("ring-cancel", """"reqId":"r3"""")
            pass(1)
            assertNull("멀리서 멈추면 멈춘다", RingService.ui.value)
            screen.onActivity { assertTrue("화면도 닫힌다", it.isFinishing) }
        }
        assertEquals(2, audio.getStreamVolume(AudioManager.STREAM_ALARM))
    }

    @Test fun oldAsksWhereNewIs() {
        fun ask(req: String) {
            old.say("locate", """"reqId":"$req"""")
            service = Robolectric.buildService(LocateService::class.java, started()).create().startCommand(0, 1)
            old.hears("locate-state", req, "countdown")
        }
        ask("l1")
        ActivityScenario.launch(AlertActivity::class.java).use {
            compose.onNodeWithText("내 위치를 물어봐요").assertIsDisplayed()
            compose.onNodeWithText("거절하기").performClick()
            pass(1)
            old.hears("locate-state", "l1", "declined")
        }
        ask("l2")
        // PC에는 GPS가 없다. 위치를 잡은 다음부터를 본다.
        LocateService::class.java.getDeclaredMethod("deliver", Location::class.java).apply { isAccessible = true }
            .invoke(service!!.get(), Location("test").apply { latitude = 37.5; longitude = 127.25; accuracy = 30f; time = 5 })
        val m = old.hears("locate-result", "l2")
        assertEquals(listOf(37.5, 127.25, 30.0, 5L), listOf(m.getDouble("lat"), m.getDouble("lng"), m.getDouble("acc"), m.getLong("fixAt")))
    }

    // ---- 1.0.0이 0.6.1을 부른다 ----

    private fun ringOld(): String {
        compose.onNode(hasContentDescription("엄마 폰 울리기")).assertIsDisplayed().performClick()
        val req = old.hears("ring").getString("reqId")
        old.say("ring-state", """"reqId":"$req","state":"countdown"""")
        shows("엄마님 폰에 요청이 떴어요")
        return req
    }

    private fun shows(text: String) {
        compose.waitUntil(5_000) { compose.onAllNodes(androidx.compose.ui.test.hasText(text)).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText(text).assertIsDisplayed()
    }

    @Test fun newRingsOldAndStopsIt() {
        ActivityScenario.launch(MainActivity::class.java).use {
            val req = ringOld()
            old.say("ring-state", """"reqId":"$req","state":"ringing"""")
            shows("엄마님 폰이 울리고 있어요")
            pass(1)
            compose.onNodeWithText("그만 울리기").performClick()
            old.hears("ring-cancel", req)
            shows("울림을 멈췄어요")
        }
    }

    @Test fun newRingsOldUntilFoundOrDeclined() {
        ActivityScenario.launch(MainActivity::class.java).use {
            val first = ringOld()
            old.say("ring-state", """"reqId":"$first","state":"ringing"""")
            old.say("ring-state", """"reqId":"$first","state":"found"""")
            shows("찾았대요")
            val second = ringOld()
            old.say("ring-state", """"reqId":"$second","state":"declined"""")
            shows("거절했어요")
        }
    }

    @Test fun newAsksWhereOldIs() {
        ActivityScenario.launch(MainActivity::class.java).use {
            compose.onNodeWithText("위치 보기").performClick()
            val req = old.hears("locate").getString("reqId")
            old.say("locate-state", """"reqId":"$req","state":"locating"""")
            old.say("locate-result", """"reqId":"$req","lat":37.5,"lng":127.25,"acc":30.0,"fixAt":${Clock.now() - 2_000}""")
            shows("위치가 도착했어요")
            assertNotNull(Hub.outgoing.value[Bench.PEER]!!.result)
        }
    }

    /** 0.6.1이 깔린 가족의 폰. 보내는 글자는 모두 WireTest에 적힌 0.6.1의 것이다. */
    private class OldPhone : AutoCloseable {
        val key = Crypto.randomBytes(32)
        private val heard = LinkedBlockingQueue<JSONObject>()
        private val door = ServerSocket(0, 50, InetAddress.getLoopbackAddress())
        val relayUrl = "http://127.0.0.1:${door.localPort}"
        private var n = 0

        init {
            thread(isDaemon = true, name = "old-phone") {
                while (!door.isClosed) runCatching {
                    door.accept().use { s ->
                        val input = s.getInputStream().buffered()
                        fun line(): String = buildString { while (true) { val c = input.read(); if (c < 0 || c == '\n'.code) break; if (c != '\r'.code) append(c.toChar()) } }
                        val path = line()
                        var size = 0
                        while (true) { val h = line(); if (h.isEmpty()) break; if (h.startsWith("content-length:", true)) size = h.substringAfter(':').trim().toInt() }
                        val body = JSONObject(String(input.readNBytes(size)))
                        check(path.startsWith("POST /v1/messages ")) { path }
                        check(body.getString("to") == Bench.PEER)
                        val plain = checkNotNull(Crypto.open(key, body.getString("env"), Crypto.aad(ME, Bench.PEER))) { "0.6.1이 풀 수 없는 봉투" }
                        heard.put(JSONObject(String(plain)))
                        s.getOutputStream().write("HTTP/1.1 202 Accepted\r\ncontent-type: application/json\r\ncontent-length: 29\r\nconnection: close\r\n\r\n{\"schema\":1,\"accepted\":true }".toByteArray())
                    }
                }
            }
        }

        fun say(type: String, rest: String) {
            val text = """{"v":1,"id":"old-${++n}","ts":${Clock.now()},"st":{"snoozeUntil":0,"loc":"auto","battery":64,"charging":false,"beacon":false,"ver":601},"type":"$type",$rest}"""
            Hub.onPush(mapOf("k" to "msg", "src" to Bench.PEER, "env" to Crypto.seal(key, text.toByteArray(), Crypto.aad(Bench.PEER, ME))))
        }

        /** 이 폰에 그 말이 닿을 때까지 기다린다. 사이에 온 다른 소식은 지나친다. */
        fun hears(type: String, req: String? = null, state: String? = null): JSONObject {
            val got = ArrayList<String>()
            val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(8)
            while (System.nanoTime() < until) {
                shadowOf(Looper.getMainLooper()).idle()
                val m = heard.poll(100, TimeUnit.MILLISECONDS) ?: continue
                got += m.toString()
                if (m.getString("type") == type && (req == null || m.optString("reqId") == req) && (state == null || m.optString("state") == state)) return m
            }
            throw AssertionError("0.6.1 폰에 $type $state 이(가) 닿지 않음. 들은 것: $got")
        }

        override fun close() = door.close()
    }

    private companion object { const val ME = "dev_me_for_test_aaaa" }
}
