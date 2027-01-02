package io.github.jeiel85.findmywifephone

import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import io.github.jeiel85.findmywifephone.core.Hub
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File
import java.time.Duration

/**
 * 화면을 PC에서 떠 본다. 평소 시험에서는 돌지 않고, 볼 때만 부른다:
 *   :app:testGithubDebugUnitTest --tests '*ScreensTest*' -Pshots=idle,ringing,history@light
 * 이름은 DemoActivity의 상태이고 @light, @dark, @big(글자 1.5배), @huge(글자 2배), @small(작은 폰), @wide(눕힘), @tab(태블릿), @long(끝까지 펼친 긴 화면), @hi(1080x2340), @store(스토어 그림에 통째로 들어가는 1080x1992), @bar(카메라 구멍으로 두꺼운 상태 표시줄)를 붙일 수 있다.
 * 그림은 build/shots에 남는다.
 */
@RunWith(RobolectricTestRunner::class)
class ScreensTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val wanted = System.getProperty("ponerdi.shots").orEmpty().split(',').filter { it.isNotBlank() }

    @Before fun setUp() {
        assumeTrue(wanted.isNotEmpty()); Bench.fresh(); Hub.store.removePeer(Bench.PEER)
        shadowOf(Bench.app.packageManager).setSystemFeature(PackageManager.FEATURE_CAMERA_FLASH, true) // 폰에는 있다
    }

    @Test fun shoot() {
        val out = File("build/shots").apply { mkdirs() }
        compose.mainClock.autoAdvance = false
        for (w in wanted) {
            val (state, looks) = w.split('@').let { it[0] to it.drop(1) }
            RuntimeEnvironment.setQualifiers(when {
                "small" in looks -> "w360dp-h640dp-port-xhdpi"
                "wide" in looks -> "w780dp-h360dp-land-xhdpi"
                "long" in looks -> "w360dp-h2300dp-port-xhdpi"
                "tab" in looks -> "w800dp-h1280dp-port-xhdpi"
                "store" in looks -> "w360dp-h664dp-port-xxhdpi"
                "hi" in looks -> "w360dp-h780dp-port-xxhdpi"
                else -> "w360dp-h780dp-port-xhdpi"
            })
            RuntimeEnvironment.setFontScale(if ("huge" in looks) 2f else if ("big" in looks) 1.5f else 1f)
            val theme = if ("dark" in looks) "dark" else "light"
            ActivityScenario.launch<Activity>(Bench.demo(state, "theme" to theme)).use { s ->
                if ("bar" in looks) s.onActivity { Bench.statusBar(it, 97) }
                repeat(6) {
                    shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(120))
                    compose.mainClock.advanceTimeBy(400)
                    Thread.sleep(40)
                }
                s.onActivity { a ->
                    val v = a.window.decorView
                    val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
                    v.draw(Canvas(b))
                    File(out, "$w.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                }
            }
        }
    }
}
