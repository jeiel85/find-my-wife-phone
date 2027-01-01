package io.github.jeiel85.findmywifephone

import io.github.jeiel85.findmywifephone.scene.Beat
import io.github.jeiel85.findmywifephone.scene.DenBeat
import io.github.jeiel85.findmywifephone.scene.DenStage
import io.github.jeiel85.findmywifephone.scene.Frame
import io.github.jeiel85.findmywifephone.scene.HIDES
import io.github.jeiel85.findmywifephone.scene.HomeStage
import io.github.jeiel85.findmywifephone.scene.RoomModel
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 앱의 연출이 낸 값을 그대로 파일에 적는다. tools/room/stills.py와 스토어 그림이 이 값을 앱의 셰이더로 그리므로,
 * 정지 그림과 스토어 그림은 앱이 실제로 보여 주는 장면과 어긋나지 않는다.
 */
class StageStillsTest {
    private val room = RoomModel.parse(File("src/main/assets/room/room.json").readText(), "home")

    private fun f(v: Float) = Math.round(v * 1e4) / 1e4
    private fun Frame.json(roomName: String, lights: List<String>, plain: Boolean) = JSONObject().apply {
        put("room", roomName)
        put("light", JSONObject().apply { lights.forEachIndexed { i, n -> put(n, JSONArray(light[i].map(::f))) } })
        put("wave", JSONArray((0 until 8).filter { wave[it * 4 + 1] > 0f }.map { i -> JSONArray((0..3).map { f(wave[i * 4 + it]) }) }))
        put("tone", JSONArray(tone.map(::f)))
        put("zoom", JSONArray(listOf(f(zoom), f(focusX), f(focusY))))
        put("expose", f(expose))
        put("veil", JSONArray(if (plain) listOf(0, .36, 0, .8) else listOf(f(veilTop), f(veilEnd), f(veilLow), .8)))
        if (roomName == "home") put("hide", lights[3])
    }

    private fun home(b: Beat, before: Beat = b, sec: Float = 0f, hide: Int = 0, plain: Boolean = false, warmth: Float = -1f, words: Boolean = false): JSONObject {
        val s = HomeStage()
        s.spots = HIDES.map { room.project(room.spot(it)) }
        s.hide = hide
        s.warmth = warmth
        if (words) { s.veil = .66f; s.veilEnd = .47f }
        s.settle(before)
        s.beat = b
        repeat((sec * 60).toInt()) { s.step(1 / 60f) }
        return s.frame.json("home", listOf("night", "lamp", "hand", HIDES[s.hideShown]), plain)
    }

    private fun den(b: DenBeat, sec: Float, progress: Float = .3f): JSONObject {
        val s = DenStage()
        s.seconds = 8; s.progress = progress
        s.settle(b, 0f)
        s.seconds = 7
        repeat((sec * 60).toInt()) { s.step(1 / 60f) }
        return s.frame.json("den", listOf("night", "door", "hand", "self"), false)
    }

    @Test fun writeStills() {
        val all = linkedMapOf(
            "room_idle" to home(Beat.IDLE, sec = 16f),
            "room_sent" to home(Beat.SENT, Beat.SENDING, .8f),
            "room_confirm" to home(Beat.CONFIRM, sec = 4f),
            "room_ringing" to home(Beat.RINGING, Beat.CONFIRM, 3.75f),
            "room_found" to home(Beat.FOUND, sec = 6f),
            "den_call" to den(DenBeat.CALL, .55f),
            "den_ringing" to den(DenBeat.RINGING, 4.1f),
            "past_found" to home(Beat.FOUND, sec = 6f, plain = true),
            "past_located" to home(Beat.LOCATED, sec = 4f, plain = true),
            "past_rang" to home(Beat.RINGING, Beat.CONFIRM, 3.75f, plain = true).put("zoom", JSONArray(listOf(1, .5, .5))),
            "past_snoozed" to home(Beat.SNOOZED, sec = 4f, plain = true),
            "past_quiet" to home(Beat.QUIET, sec = 4f, plain = true),
            "widget_bell" to home(Beat.IDLE, sec = 16f, plain = true).put("zoom", JSONArray(listOf(1.62, .5, .9))),
            // 아래는 스토어와 소개 페이지의 그림에만 쓴다.
            "store_near" to home(Beat.RINGING, Beat.RINGING, 3.75f, warmth = .78f, words = true),
            "store_tote" to home(Beat.CONFIRM, sec = 4f, hide = 1),
            "store_blanket" to home(Beat.RINGING, Beat.CONFIRM, 3.75f, hide = 2),
            "store_wide" to home(Beat.RINGING, Beat.CONFIRM, 3.75f, plain = true).put("zoom", JSONArray(listOf(1, .5, .5))),
        )
        val out = File("build/room").apply { mkdirs() }
        File(out, "stills.json").writeText(JSONObject(all as Map<*, *>).toString())
        assertTrue(all.getValue("room_sent").getJSONArray("wave").length() == 1)
        assertTrue(all.getValue("den_ringing").getJSONArray("wave").length() >= 2)
    }
}
