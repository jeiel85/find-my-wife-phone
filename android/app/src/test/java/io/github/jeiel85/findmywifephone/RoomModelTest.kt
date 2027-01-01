package io.github.jeiel85.findmywifephone

import io.github.jeiel85.findmywifephone.scene.BELL_BOTTOM
import io.github.jeiel85.findmywifephone.scene.BELL_TOP
import io.github.jeiel85.findmywifephone.scene.HIDES
import io.github.jeiel85.findmywifephone.scene.RoomModel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 구운 방의 숫자(assets/room)가 앱이 쓰는 것과 맞는지. */
class RoomModelTest {
    private val dir = File("src/main/assets/room")
    private fun model(room: String) = RoomModel.parse(File(dir, "room.json").readText(), room)

    @Test fun theBellButtonSitsOnTheBell() {
        val m = model("home")
        val b = m.project(m.bell)
        // 세로 화면에서는 그림 높이가 화면 높이와 같아 그림의 세로 자리가 곧 화면의 세로 자리다.
        assertTrue("벨 ${b[1]}", b[1] in BELL_TOP..BELL_BOTTOM)
        assertEquals(.5f, b[0], .05f)
    }

    @Test fun hidingPlacesAreInsideThePicture() {
        val m = model("home")
        for (h in HIDES) m.project(m.spot(h)).let { assertTrue("$h ${it.toList()}", it[0] in .05f.. .95f && it[1] in .2f.. .6f) }
    }

    @Test fun cropStaysInsideAndKeepsTheShape() {
        val m = model("home"); val o = FloatArray(4)
        for (view in listOf(.45f, .4615f, .5625f, .625f, .8f, 1.6f)) for (zoom in listOf(1f, 1.05f, 1.35f)) for (fx in listOf(.1f, .5f, .9f)) {
            m.crop(view, zoom, fx, .4f, o)
            assertTrue("$view $zoom", o.all { it >= -1e-4f } && o[0] + o[2] <= 1.0001f && o[1] + o[3] <= 1.0001f)
            assertEquals(view, o[0] / o[1] * m.aspect, .01f)
        }
    }

    @Test fun depthUnpacksToMetres() {
        for (room in listOf("home", "den")) {
            val m = model(room)
            val d = RoomModel.unpackDepth(File(dir, "${room}_depth.bin").readBytes(), m.depthW, m.depthH)
            assertEquals(m.depthW * m.depthH, d.size)
        }
    }
}
