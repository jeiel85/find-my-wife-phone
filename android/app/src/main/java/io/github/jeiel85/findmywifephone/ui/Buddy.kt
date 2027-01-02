package io.github.jeiel85.findmywifephone.ui

import android.animation.ValueAnimator
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin

/*
 * 포너디의 폰 캐릭터. 그림 파일 없이 코드로 그려서 어떤 크기에서도 또렷하고, 눈과 입이 상태를 따라 움직인다.
 * 좌표는 204×312 판 위의 것이고, 앱 아이콘과 위젯의 얼굴(design/icon)도 같은 모양이다.
 */
private const val W = 204f
private const val H = 312f
private val Night = Color(0xFF23264A)
private val Milk = Color(0xFFFFF3E4)
private val Blush = Color(0xFFFF8C7E)
private val Body = Brush.linearGradient(listOf(Color(0xFFFFF1E0), Color(0xFFF6CFB6)), Offset.Zero, Offset(W * 0.3f, H))

/** 시스템에서 애니메이션을 껐으면 표정만 바뀌고 움직이지 않는다. */
@Composable
internal fun rememberCalm(): Boolean = remember { !ValueAnimator.areAnimatorsEnabled() }

/**
 * [mood]의 얼굴을 한 폰. [tilt]는 평소의 기울기. [waves]는 울릴 때 양옆으로 퍼지는 소리의 색.
 * 꾸밈이라 화면 읽기에는 나오지 않는다. 무슨 일인지는 언제나 글이 함께 말한다.
 */
@Composable
fun Buddy(mood: Mood, width: Dp, modifier: Modifier = Modifier, tilt: Float = 0f, waves: Color = Color(0xFFFFB52E), shaking: Boolean = mood == Mood.RING) {
    val calm = rememberCalm()
    val shut = rememberBlink(mood, calm)
    val look = rememberGlance(mood, calm)
    val sway = if (shaking && !calm) rememberInfiniteTransition(label = "ring").animateFloat(0f, 1f,
        infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart), label = "sway") else null
    // 표정이 바뀌면 한 번 폴짝 뛴다.
    val hop = remember { Animatable(0f) }
    var last by remember { mutableFloatStateOf(mood.ordinal.toFloat()) }
    LaunchedEffect(mood) {
        if (last != mood.ordinal.toFloat() && !calm) { hop.snapTo(if (mood == Mood.SORRY || mood == Mood.SLEEP) 0.4f else 1f); hop.animateTo(0f, spring(0.38f, Spring.StiffnessMediumLow)) }
        last = mood.ordinal.toFloat()
    }
    Canvas(modifier.width(width).aspectRatio(W / H).graphicsLayer {
        val t = sway?.value ?: 0f
        rotationZ = tilt + if (sway != null) 5f * sin(t * 2 * PI.toFloat() * 4) * (if (t < 0.62f) 1f else 0f) else 0f
        translationY = -size.height * 0.09f * hop.value
    }) {
        scale(size.width / W, Offset.Zero) {
            if (mood == Mood.RING) waves(waves, sway)
            drawRoundRect(Body, size = Size(W, H), cornerRadius = CornerRadius(52f))
            arc(Color.White, 9f) { moveTo(26f, 44f); quadraticTo(34f, 26f, 56f, 22f) }
            drawRoundRect(Night, Offset(78f, 20f), Size(40f, 10f), CornerRadius(5f))
            drawCircle(Night, 5.5f, Offset(130f, 25f))
            drawRoundRect(Night, Offset(18f, 46f), Size(168f, 234f), CornerRadius(30f))
            face(mood, shut.value, look.value)
        }
    }
}

/** 얼굴만 담은 작은 딱지(기록의 줄). */
@Composable
internal fun BuddyBadge(mood: Mood, back: Color, size: Dp = 52.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.32f)).background(back), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size * 0.72f)) {
            withTransform({ scale(this@Canvas.size.width / 168f, this@Canvas.size.width / 168f, Offset.Zero); translate(-18f, -46f) }) {
                drawRoundRect(Night, Offset(18f, 50f), Size(168f, 160f), CornerRadius(46f))
                face(mood, 0f, Offset.Zero)
            }
        }
    }
}

// ---- 얼굴 -----------------------------------------------------------------------------------

private fun DrawScope.face(mood: Mood, shut: Float, look: Offset) = when (mood) {
    Mood.PEEK -> {
        eyes(34f, Offset(11f, 13f) + look, shut)
        arc(Milk, 7f) { moveTo(90f, 166f); quadraticTo(102f, 176f, 114f, 166f) }
    }
    Mood.WAIT -> {
        eyes(34f, Offset(0f, -6f) + look, shut)
        arc(Milk, 7f) { moveTo(92f, 170f); lineTo(112f, 170f) }
    }
    Mood.CALL -> {
        eyes(36f, Offset(0f, -14f) + look * 0.4f, shut)
        drawOval(Milk, Offset(91f, 163f), Size(22f, 26f))
    }
    Mood.RING -> {
        eyes(36f, Offset.Zero, 0f)
        drawPath(Path().apply {
            moveTo(74f, 164f); lineTo(130f, 164f); quadraticTo(137f, 164f, 136f, 171f)
            cubicTo(133f, 191f, 120f, 203f, 102f, 203f); cubicTo(84f, 203f, 71f, 191f, 68f, 171f); quadraticTo(67f, 164f, 74f, 164f); close()
        }, Milk)
        drawPath(Path().apply { moveTo(82f, 192f); cubicTo(92f, 178f, 112f, 178f, 122f, 192f); cubicTo(112f, 206f, 92f, 206f, 82f, 192f); close() }, Color(0xFFFF6B5B))
    }
    Mood.FOUND -> {
        arc(Milk, 10f) { moveTo(42f, 122f); quadraticTo(64f, 90f, 88f, 122f); moveTo(116f, 122f); quadraticTo(138f, 90f, 162f, 122f); moveTo(76f, 158f); quadraticTo(102f, 184f, 128f, 158f) }
        drawCircle(Blush, 13f, Offset(44f, 152f))
        drawCircle(Blush, 13f, Offset(160f, 152f))
    }
    Mood.SLEEP -> {
        arc(Milk, 9f) { moveTo(44f, 116f); quadraticTo(66f, 136f, 88f, 116f); moveTo(116f, 116f); quadraticTo(138f, 136f, 160f, 116f) }
        drawOval(Milk, Offset(95f, 158f), Size(14f, 12f))
    }
    Mood.SORRY -> {
        eyes(33f, Offset(0f, 10f) + look * 0.3f, shut, droop = 15f)
        arc(Milk, 7f) { moveTo(88f, 176f); quadraticTo(102f, 164f, 116f, 176f) }
    }
}

/** [shut] 0은 뜬 눈, 1은 감은 눈. 눈꺼풀이 위에서 내려온다. [droop]만큼 바깥쪽 눈꼬리가 처진다. */
private fun DrawScope.eyes(r: Float, at: Offset, shut: Float, droop: Float = 0f) {
    for (cx in floatArrayOf(66f, 138f)) {
        val c = Offset(cx, 112f)
        drawCircle(Milk, r, c)
        drawCircle(Night, r * 0.55f, c + at)
        drawCircle(Color.White, r * 0.17f, c + at + Offset(6f, -7f))
        if (droop > 0f) {
            val out = if (cx < W / 2) -1 else 1
            drawPath(Path().apply {
                moveTo(cx - out * (r + 2f), 112f - r - 2f); lineTo(cx + out * (r + 2f), 112f - r - 2f)
                lineTo(cx + out * (r + 2f), 112f - r + droop * 2.2f); lineTo(cx - out * (r + 2f), 112f - r + droop * 0.2f); close()
            }, Night)
        }
        if (shut > 0f) drawRect(Night, Offset(cx - r - 2f, 112f - r - 2f), Size(2 * r + 4f, (2 * r + 4f) * shut))
        if (shut > 0.85f) arc(Milk, 7f) { moveTo(cx - r * 0.7f, 118f); quadraticTo(cx, 130f, cx + r * 0.7f, 118f) }
    }
}

private fun DrawScope.waves(color: Color, sway: State<Float>?) {
    val t = sway?.value
    for (i in 0..1) {
        // 안쪽부터 바깥쪽으로 차례로 밝아진다.
        val a = if (t == null) 1f - i * 0.25f else 0.35f + 0.65f * (0.5f + 0.5f * sin((t * 2 - i * 0.28f) * 2 * PI.toFloat()))
        val d = 32f * i; val k = 24f * i
        arc(lerp(color.copy(alpha = 0f), color, a), 13f) {
            moveTo(-26f - d, 92f - k); quadraticTo(-46f - d - k * 0.6f, 134f, -26f - d, 176f + k)
            moveTo(230f + d, 92f - k); quadraticTo(250f + d + k * 0.6f, 134f, 230f + d, 176f + k)
        }
    }
}

private inline fun DrawScope.arc(color: Color, width: Float, draw: Path.() -> Unit) =
    drawPath(Path().apply(draw), color, style = Stroke(width, cap = StrokeCap.Round))

// ---- 움직임 ---------------------------------------------------------------------------------

/** 몇 초에 한 번 눈을 깜빡인다. 그 사이에는 다시 그리지 않는다. */
@Composable
private fun rememberBlink(mood: Mood, calm: Boolean): State<Float> {
    val shut = remember { Animatable(0f) }
    LaunchedEffect(mood, calm) {
        shut.snapTo(0f)
        if (calm || mood == Mood.RING || mood == Mood.FOUND || mood == Mood.SLEEP) return@LaunchedEffect
        var n = 0
        while (true) {
            delay(BLINKS[n++ % BLINKS.size])
            shut.animateTo(1f, tween(70)); shut.animateTo(0f, tween(110))
        }
    }
    return shut.asState()
}

private val BLINKS = longArrayOf(2_600, 3_900, 320, 4_700, 3_100)

/** 평소에는 가끔 옆을 보고, 기다릴 때는 좌우를 번갈아 살핀다. */
@Composable
private fun rememberGlance(mood: Mood, calm: Boolean): State<Offset> {
    val x = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(mood, calm) {
        x.floatValue = if (mood == Mood.WAIT) 13f else 0f
        if (calm) return@LaunchedEffect
        when (mood) {
            Mood.WAIT -> while (true) { delay(850); x.floatValue = -x.floatValue }
            Mood.PEEK -> while (true) { delay(5_200); x.floatValue = -20f; delay(900); x.floatValue = 0f }
            else -> Unit
        }
    }
    val at = animateFloatAsState(x.floatValue, spring(0.8f, Spring.StiffnessMediumLow), label = "glance")
    return remember { object : State<Offset> { override val value get() = Offset(at.value, 0f) } }
}
