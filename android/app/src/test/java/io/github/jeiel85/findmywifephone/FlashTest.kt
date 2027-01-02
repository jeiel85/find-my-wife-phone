package io.github.jeiel85.findmywifephone

import android.app.Application
import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.os.Looper
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import io.github.jeiel85.findmywifephone.ring.Flash
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowCameraCharacteristics
import java.time.Duration

/** 플래시의 두 단계: 소리 앞에서는 번쩍이고(쉬어 가며), 울리는 동안은 깜빡이지 않고 켜 둔다. */
@RunWith(RobolectricTestRunner::class)
class FlashTest {
    private val cameras = ApplicationProvider.getApplicationContext<Application>().getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val changes = mutableListOf<Pair<Long, Boolean>>()
    private var start = 0L

    @Before fun setUp() {
        shadowOf(cameras).addCamera(CAM, ShadowCameraCharacteristics.newCameraCharacteristics().also { shadowOf(it).set(CameraCharacteristics.FLASH_INFO_AVAILABLE, true) })
        cameras.registerTorchCallback(object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) { changes += (SystemClock.uptimeMillis() - start) to enabled }
        }, null)
        start = SystemClock.uptimeMillis()
    }

    /** 시험에서는 플래시도 화면과 같은 줄에 세워 시각을 정확히 본다. */
    private fun flash() = Flash(ApplicationProvider.getApplicationContext(), thread = null)
    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
    private fun torch() = shadowOf(cameras).getTorchMode(CAM)

    @Test fun blinksTwiceThenRestsUntilTheSound() {
        val f = flash()
        f.blink()
        pass(10_000)
        assertEquals(listOf(true, false, true, false, true), changes.take(5).map { it.second })
        val at = changes.map { it.first }
        assertEquals("번쩍, 번쩍, 쉬고 다시", listOf(0L, 150L, 300L, 450L, 2_000L), at.take(5).map { it - at[0] })
        val on = changes.filter { it.second }.map { it.first }
        assertEquals("10초 동안 다섯 번씩 두 차례", 10, on.size)
        assertTrue("어느 1초에도 세 번을 넘지 않는다", on.all { t -> on.count { it in t until t + 1_000 } <= 3 })

        f.hold()
        pass(0)
        assertTrue(torch())
        val n = changes.size
        pass(120_000)
        assertEquals("울리는 동안은 깜빡이지 않는다", n, changes.size)
        f.stop()
        pass(5_000)
        assertFalse(torch())
        assertEquals("끈 뒤에는 다시 켜지 않는다", n + 1, changes.size)
    }

    @Test fun stoppingWhileBlinkingLeavesItDark() {
        val f = flash()
        f.blink()
        pass(400)
        assertTrue("켜진 순간에 거절", torch())
        f.stop()
        pass(5_000)
        assertFalse(torch())
        assertEquals(2, changes.size)
    }

    @Test fun stoppingBeforeTheFirstBlinkNeverLightsUp() {
        flash().apply { blink(); stop() }
        pass(5_000)
        assertTrue(changes.isEmpty())
    }

    @Test fun aTorchTheOwnerSwitchedOnIsLeftAlone() {
        val f = flash()
        pass(0)
        cameras.setTorchMode(CAM, true) // 시스템이 "이미 켜져 있다"고 알려 오는 것과 같다
        changes.clear()
        f.blink(); pass(10_000); f.hold(); pass(5_000); f.stop(); pass(1_000)
        assertTrue("건드리지 않는다: $changes", changes.isEmpty())
        assertTrue("끝난 뒤에도 켜져 있다", torch())
    }

    private companion object { const val CAM = "0" }
}
