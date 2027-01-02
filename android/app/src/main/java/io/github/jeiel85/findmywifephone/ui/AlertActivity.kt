package io.github.jeiel85.findmywifephone.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.locate.LocateService
import io.github.jeiel85.findmywifephone.ring.LeadStep
import io.github.jeiel85.findmywifephone.ring.RingService

/**
 * Shown over the lock screen while a ring or location request is in progress.
 *
 * 누가 무엇을 하는지, 얼마나 남았는지, 누를 것 하나. 그림은 모두 코드로 그려서 첫 프레임부터 다 있고,
 * 단추는 [RingService]와 [LocateService]만 부른다.
 */
class AlertActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        Hub.init(this)
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        setContent {
            AppTheme(night = true) {
                val ring by RingService.ui.collectAsStateWithLifecycle()
                val locate by LocateService.ui.collectAsStateWithLifecycle()
                LaunchedEffect(ring == null && locate == null) { if (ring == null && locate == null) finish() }
                val r = ring
                val l = locate
                when {
                    r != null && r.ringing -> Ringing(
                        title = if (r.test) "이렇게 울려요" else "여기 있어요!", under = if (r.test) "내 폰 울려 보기" else "${r.peerName}님이 찾고 있어요",
                        after = "${r.secondsLeft}초 뒤 저절로 멈춰요", main = if (r.test) "멈추기" else "찾았어요") { RingService.found() }
                    r != null && r.test -> Asking(r.secondsLeft, r.leadSec, r.step,
                        title = if (r.step == LeadStep.VIBRATE) "먼저 진동해요" else "먼저 번쩍여요", under = "내 폰 울려 보기", rest = "초 뒤에 크게 울려요", after = null,
                        main = Act("멈추기") { RingService.decline() })
                    r != null -> Asking(r.secondsLeft, r.leadSec, r.step,
                        title = "${r.peerName}님이", under = "폰을 찾고 있어요", rest = "초 뒤에 크게 울려요",
                        after = when (r.step) {
                            LeadStep.FLASH -> "소리 없이 번쩍이고 있어요"
                            LeadStep.VIBRATE -> "소리 없이 진동하고 있어요"
                            LeadStep.QUIET -> null
                        },
                        main = Act("거절하기") { RingService.decline() })
                    l != null && l.locating -> Asking(0, 0, null,
                        title = "위치를 보내는 중", under = "${l.peerName}님에게 한 번 보내요", rest = null, after = "보낸 일은 기록에 남아요", main = null)
                    l != null && l.ask -> Asking(l.secondsLeft, LocateService.ASK_SEC, null,
                        title = "${l.peerName}님이", under = "내 위치를 물어봐요", rest = "초 안에 허용하면 한 번 보내요", after = null,
                        main = Act("허용") { LocateService.allow() }, other = Act("거절") { LocateService.decline() })
                    l != null -> Asking(l.secondsLeft, LocateService.COUNTDOWN_SEC, null,
                        title = "${l.peerName}님이", under = "내 위치를 물어봐요", rest = "초 뒤에 위치를 한 번 보내요", after = null,
                        main = Act("거절하기") { LocateService.decline() })
                }
            }
        }
    }
}

private class Act(val text: String, val run: () -> Unit)

private val Ink = Color(0xFF1F2235)
private val CoralInk = Color(0xFFB92F1F)
private val CalmSky = Brush.verticalGradient(listOf(Color(0xFF2C3372), Color(0xFF171A38)))
/** 흰 글자가 읽히도록 위쪽도 충분히 짙은 산호. */
private val LoudSky = Brush.verticalGradient(listOf(Color(0xFFE5513F), Color(0xFFC93826)))

/** 아직 소리가 나기 전이거나 위치를 묻는 동안: 남은 시간의 고리와 단추 하나. */
@Composable
private fun Asking(seconds: Int, total: Int, step: LeadStep?, title: String, under: String, rest: String?, after: String?, main: Act?, other: Act? = null) =
    Frame(CalmSky, picture = { room ->
        val d = minOf(room, 290.dp)
        if (d >= 110.dp) Box(Modifier.size(d), contentAlignment = Alignment.Center) {
            Countdown(seconds, total, step == LeadStep.FLASH, Modifier.fillMaxSize())
            Buddy(if (main == null) Mood.WAIT else Mood.CALL, d * 0.40f, shaking = step == LeadStep.VIBRATE)
        }
    }, headline = { Headline(title, under, 32.sp, 32.sp) }, info = {
        if (rest != null) {
            Fixed(1.3f) {
                Text(buildAnnotatedString {
                    withStyle(SpanStyle(fontSize = 54.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-2).sp, color = Color(0xFFFFB3A9))) { append("$seconds") }
                    append(rest)
                }, style = MaterialTheme.typography.titleLarge.copy(lineHeight = 62.sp), color = Color.White, textAlign = TextAlign.Center,
                    // 초마다 읽어 주지 않는다. 화면 읽기에는 무슨 일이 일어날지만 전한다.
                    modifier = Modifier.clearAndSetSemantics { contentDescription = "$seconds$rest" })
            }
        }
        if (after != null) Text(after, style = MaterialTheme.typography.titleSmall, color = Color(0xFFD5DAFF), textAlign = TextAlign.Center)
    }) { full ->
        if (main != null) PillButton(main.text, Modifier.fillMaxWidth(), container = Color.White, content = Ink, height = (full * 0.2f).coerceIn(64.dp, 84.dp), big = true, onClick = main.run)
        if (other != null) {
            Spacer(Modifier.height(10.dp))
            PillButton(other.text, Modifier.fillMaxWidth(), container = Color(0x2EFFFFFF), content = Color.White, height = (full * 0.16f).coerceIn(54.dp, 64.dp), big = true, onClick = other.run)
        }
    }

/** 큰 소리로 울리는 동안. 폰을 든 사람이 바로 찾을 수 있게 가장 큰 것은 '찾았어요'다. */
@Composable
private fun Ringing(title: String, under: String, after: String, main: String, found: () -> Unit) =
    Frame(LoudSky, picture = { room ->
        // 양옆으로 소리가 퍼지므로 폭도 넉넉해야 한다.
        val w = minOf(room * 0.56f, 190.dp)
        if (w >= 50.dp) Buddy(Mood.RING, w, tilt = 6f, waves = Color(0xFFFFE08A))
    }, halo = true, headline = { Headline(title, under, 44.sp, 19.sp) }, info = null) { full ->
        PillButton(main, Modifier.fillMaxWidth(), container = Color.White, content = CoralInk, height = (full * 0.145f).coerceIn(84.dp, 136.dp), big = true, onClick = found)
        Text(after, style = MaterialTheme.typography.titleSmall, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
    }

/**
 * 위에 말, 아래에 단추. 그 사이에 남은 만큼만 그림이 들어간다: 화면이 작거나 글자가 크면 그림이 먼저 줄고, 말과 단추는 줄지 않는다.
 * 눕힌 화면에서는 그림이 왼쪽으로 가고, 그래도 모자라면 말이 밀려 올라간다. 단추는 언제나 제자리에 있다.
 */
@Composable
private fun Frame(sky: Brush, picture: @Composable (room: Dp) -> Unit, headline: @Composable () -> Unit, info: (@Composable () -> Unit)?, halo: Boolean = false, buttons: @Composable ColumnScope.(full: Dp) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxSize().background(sky)) {
        val full = maxHeight
        val stage: @Composable (Modifier) -> Unit = { m ->
            BoxWithConstraints(m, contentAlignment = Alignment.Center) {
                if (halo) Canvas(Modifier.fillMaxSize()) {
                    for (r in intArrayOf(150, 210, 280)) drawCircle(Color.White.copy(alpha = 0.08f), r.dp.toPx())
                }
                picture(minOf(maxHeight, maxWidth))
            }
        }
        if (maxWidth > maxHeight) Row(Modifier.fillMaxSize().navigationBarsPadding()) {
            stage(Modifier.weight(0.42f).fillMaxHeight().padding(20.dp))
            Column(Modifier.weight(0.58f).fillMaxHeight().statusBarsPadding().padding(horizontal = 24.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                    headline()
                    Spacer(Modifier.height(6.dp))
                    info?.invoke()
                }
                Spacer(Modifier.height(12.dp))
                buttons(full)
            }
        } else Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            val air = (full * 0.045f).coerceAtMost(44.dp)
            Spacer(Modifier.height(air * 0.6f))
            headline()
            stage(Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp))
            Column(Modifier.widthIn(max = 560.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (info != null) { info(); Spacer(Modifier.height(16.dp)) }
                buttons(full)
            }
            Spacer(Modifier.height(air))
        }
    }
}

/** 남은 시간만큼 남는 고리. [flash]면 폰이 번쩍이는 때라는 것을 고리 안의 빛으로 보인다. */
@Composable
private fun Countdown(seconds: Int, total: Int, flash: Boolean, modifier: Modifier) {
    val left by animateFloatAsState(if (total > 0) (seconds.toFloat() / total).coerceIn(0f, 1f) else 0f, tween(900, easing = LinearEasing), label = "left")
    Canvas(modifier) {
        val w = 12.dp.toPx()
        val r = size.minDimension / 2 - w
        if (flash) drawCircle(Brush.radialGradient(listOf(Color(0x80FFD66B), Color(0x00FFD66B)), radius = r), r)
        else drawCircle(Color(0x14FFFFFF), r)
        drawCircle(Color(0x26FFFFFF), r, style = Stroke(w))
        if (total > 0) drawArc(Color(0xFFFF7A6B), -90f, 360f * left, false, center - Offset(r, r), Size(2 * r, 2 * r), style = Stroke(w, cap = StrokeCap.Round))
    }
}

/** 큰 글자는 글자 크기 설정을 [cap]배까지만 따른다. 이미 크고, 넘치면 단추가 밀려난다. */
@Composable
private fun Fixed(cap: Float, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(cap)), content = content)
}

@Composable
private fun Headline(title: String, under: String, big: TextUnit, small: TextUnit) = Fixed(1.25f) {
    val style = MaterialTheme.typography.headlineLarge
    Column(Modifier.semantics(mergeDescendants = true) { heading() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Shrink(title, style.copy(fontSize = big, lineHeight = big * 1.25f), Color.White)
        Shrink(under, style.copy(fontSize = small, lineHeight = small * 1.3f, fontWeight = if (small < 24.sp) FontWeight.SemiBold else FontWeight.ExtraBold), Color.White)
    }
}

/** 한 줄에 들어갈 때까지 글자를 줄인다(이름이 길 때). */
@Composable
private fun Shrink(text: String, style: TextStyle, color: Color) {
    var k by remember(text) { mutableFloatStateOf(1f) }
    Text(text, style = style.copy(fontSize = style.fontSize * k), color = color, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
        onTextLayout = { if (it.hasVisualOverflow && k > 0.5f) k *= 0.92f })
}
