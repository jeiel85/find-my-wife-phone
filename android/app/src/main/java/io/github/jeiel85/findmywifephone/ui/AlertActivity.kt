package io.github.jeiel85.findmywifephone.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.locate.LocateService
import io.github.jeiel85.findmywifephone.ring.LeadStep
import io.github.jeiel85.findmywifephone.ring.RingService
import io.github.jeiel85.findmywifephone.scene.DenBeat
import io.github.jeiel85.findmywifephone.scene.DenRoom

/**
 * Shown over the lock screen while a ring or location request is in progress.
 *
 * 글자와 단추는 첫 프레임에 뜬다. 쿠션 밑에서 내다본 방(scene/)은 그 뒤에서 따로 준비되고, 끝내 못 그려도
 * 거절과 '찾았어요'는 그대로 눌린다: 단추는 [RingService]와 [LocateService]만 부른다.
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
                    r != null && r.ringing -> Den(DenBeat.RINGING, r.secondsLeft, 0,
                        title = if (r.test) "이렇게 울려요" else "여기 있어요", under = if (r.test) "내 폰 울려 보기" else "${r.peerName}님이 찾고 있어요",
                        line = null, after = "${r.secondsLeft}초 뒤 저절로 멈춰요",
                        main = Act(if (r.test) "멈추기" else "찾았어요", tall = true) { RingService.found() })
                    r != null && r.test -> Den(DenBeat.CALL, r.secondsLeft, r.leadSec,
                        title = if (r.step == LeadStep.VIBRATE) "먼저 진동해요" else "먼저 번쩍여요", under = "내 폰 울려 보기", line = r.secondsLeft to "초 뒤에 크게 울려요", after = null,
                        main = Act("멈추기") { RingService.decline() })
                    r != null -> Den(DenBeat.CALL, r.secondsLeft, r.leadSec,
                        title = "${r.peerName}님이", under = "폰을 찾고 있어요", line = r.secondsLeft to "초 뒤에 크게 울려요",
                        after = when (r.step) {
                            LeadStep.FLASH -> "소리 없이 번쩍이고 있어요"
                            LeadStep.VIBRATE -> "소리 없이 진동하고 있어요"
                            LeadStep.QUIET -> null
                        },
                        main = Act("거절하기") { RingService.decline() })
                    l != null && l.locating -> Den(DenBeat.LOCATING, 0, 0,
                        title = "위치를 보내는 중", under = "${l.peerName}님에게 한 번 보내요", line = null, after = "보낸 일은 기록에 남아요", main = null)
                    l != null && l.ask -> Den(DenBeat.ASKED, l.secondsLeft, LocateService.ASK_SEC,
                        title = "${l.peerName}님이", under = "내 위치를 물어봐요", line = l.secondsLeft to "초 안에 허용하면 한 번 보내요", after = null,
                        main = Act("허용") { LocateService.allow() }, other = Act("거절") { LocateService.decline() })
                    l != null -> Den(DenBeat.ASKED, l.secondsLeft, LocateService.COUNTDOWN_SEC,
                        title = "${l.peerName}님이", under = "내 위치를 물어봐요", line = l.secondsLeft to "초 뒤에 위치를 한 번 보내요", after = null,
                        main = Act("거절하기") { LocateService.decline() })
                }
            }
        }
    }
}

private class Act(val text: String, val tall: Boolean = false, val run: () -> Unit)

private val Cream = Color(0xFFFFF1DC)
private val Walnut = Color(0xFF3A1206)
/** 그림에서 쿠션이 끝나고 방석이 시작되는 자리(cam_den). */
private const val CUSHION = 0.155f
/** 자리가 모자랄 때 글자가 내려갈 수 있는 쿠션의 마지막 끝. */
private const val CUSHION_END = 0.17f
private const val SEAT = 0.655f

/**
 * 쿠션 밑. 위는 쿠션의 배에 적은 말, 가운데 틈으로 벨이 놓인 탁자가 보이고, 아래 방석 위에 누를 것이 하나 있다.
 * [title]과 [under]는 쿠션 자리에 들어갈 만큼 줄어들 뿐 빠지지 않고, 아래쪽은 글자 크기를 그대로 따른다.
 */
@Composable
private fun Den(beat: DenBeat, seconds: Int, total: Int, title: String, under: String, line: Pair<Int, String>?, after: String?, main: Act?, other: Act? = null) {
    val ringing = beat == DenBeat.RINGING
    val cushion by animateColorAsState(if (ringing) Color(0xFFFFB877) else Color(0xFF5A2A2E), tween(300), label = "cushion")
    val seat by animateColorAsState(if (ringing) Color(0xFFB0808A) else Color(0xFF151C4A), tween(300), label = "seat")
    val gap = Color(0xFF0C0D14)
    // 방이 준비되기 전에도 같은 얼개로 보이는 바탕.
    val plain = Brush.verticalGradient(0f to cushion, 0.15f to cushion, 0.18f to gap, 0.60f to gap, 0.63f to seat, 1f to seat)
    val onCushion = if (ringing) Walnut else Cream
    val onSeat = if (ringing) Walnut else Cream
    val big = MaterialTheme.typography.headlineLarge
    val lines = if (ringing) big.copy(fontSize = 34.sp, lineHeight = 42.sp) to MaterialTheme.typography.titleMedium
        else big.copy(fontSize = 27.sp, lineHeight = 34.sp).let { it to it }
    BoxWithConstraints(Modifier.fillMaxSize().background(plain)) {
        val full = maxHeight
        if (maxWidth > maxHeight) {
            // 눕힌 화면: 방은 왼쪽에, 말과 단추는 오른쪽에.
            Row(Modifier.fillMaxSize().background(seat)) {
                DenRoom(beat, seconds, total, Modifier.width(full * 0.62f).fillMaxHeight())
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(20.dp),
                    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Headline(title, under, lines, onSeat)
                    Spacer(Modifier.height(16.dp))
                    Controls(line, after, main, other, onSeat, 88.dp)
                }
            }
            return@BoxWithConstraints
        }
        DenRoom(beat, seconds, total, Modifier.fillMaxSize())
        // 쿠션 자리는 좁다. 큰 글자 설정은 1.15배까지만 따르고, 상태 표시줄이 두껍거나 화면이 작으면 들어갈 만큼 더 줄인다.
        // 두 줄은 무슨 일이 있어도 다 보여야 한다: 그래도 모자라면 자리를 넘겨서라도 그린다.
        val d = LocalDensity.current
        val capped = Density(d.density, d.fontScale.coerceAtMost(1.15f))
        val bar = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        val need = with(capped) { lines.first.lineHeight.toDp() + lines.second.lineHeight.toDp() }
        val room = (full * (if (full * CUSHION - bar >= need) CUSHION else CUSHION_END) - bar).coerceAtLeast(0.dp)
        Box(Modifier.fillMaxWidth().padding(top = bar).height(room).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
            CompositionLocalProvider(LocalDensity provides capped) {
                Headline(title, under, lines, onCushion, (room / need).coerceIn(0.6f, 1f), Modifier.wrapContentHeight(unbounded = true))
            }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().heightIn(max = full * (1 - CUSHION)).verticalScroll(rememberScrollState())
                .navigationBarsPadding().padding(horizontal = 22.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) { Controls(line, after, main, other, onSeat, (full * (1 - SEAT) - 150.dp).coerceIn(96.dp, 168.dp)) }
    }
}

@Composable
private fun Headline(title: String, under: String, lines: Pair<TextStyle, TextStyle>, color: Color, k: Float = 1f, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) { heading() }, horizontalAlignment = Alignment.CenterHorizontally) {
        Shrink(title, lines.first.times(k), color)
        Shrink(under, lines.second.times(k), color)
    }
}

/** 줄이되 13sp 아래로는 가지 않는다. */
private fun TextStyle.times(k: Float) = k.coerceAtLeast(13f / fontSize.value).let { copy(fontSize = fontSize * it, lineHeight = lineHeight * it) }

/** 한 줄에 들어갈 때까지 글자를 줄인다(이름이 길 때). */
@Composable
private fun Shrink(text: String, style: TextStyle, color: Color) {
    var k by remember(text) { mutableFloatStateOf(1f) }
    Text(text, style = style.copy(fontSize = style.fontSize * k), color = color, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
        onTextLayout = { if (it.hasVisualOverflow && k > 0.5f) k *= 0.92f })
}

@Composable
private fun Controls(line: Pair<Int, String>?, after: String?, main: Act?, other: Act?, color: Color, tall: Dp) {
    if (line != null) {
        val (n, rest) = line
        Text(buildAnnotatedString {
            withStyle(SpanStyle(fontSize = 52.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = (-2).sp)) { append("$n") }
            append(" $rest")
        }, style = MaterialTheme.typography.titleLarge, color = color, textAlign = TextAlign.Center,
            // 초마다 읽어 주지 않는다. 화면 읽기에는 무슨 일이 일어날지만 전한다.
            modifier = Modifier.clearAndSetSemantics { contentDescription = "$n$rest" })
        Spacer(Modifier.height(12.dp))
    }
    if (main != null) PillButton(main.text, Modifier.fillMaxWidth(), container = Cream, content = Walnut, height = if (main.tall) tall else 76.dp, big = true, onClick = main.run)
    if (other != null) {
        Spacer(Modifier.height(10.dp))
        PillButton(other.text, Modifier.fillMaxWidth(), container = Color(0x66060A22), content = Cream, height = 60.dp, big = true, onClick = other.run)
    }
    if (after != null) Text(after, style = MaterialTheme.typography.titleSmall, color = color, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 14.dp))
}
