package io.github.jeiel85.findmywifephone.scene

import io.github.jeiel85.findmywifephone.core.LocateState
import io.github.jeiel85.findmywifephone.core.Outgoing
import io.github.jeiel85.findmywifephone.core.RequestKind
import io.github.jeiel85.findmywifephone.core.RingState
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/*
 * 방이 무엇을 보여 줄지 정하는 곳. 안드로이드를 모르는 순수한 셈이라 그대로 시험하고,
 * 같은 값으로 스토어 그림과 미리보기도 그린다(StageStillsTest → tools/room/preview.py).
 *
 * 규칙은 하나다: 방에서 일어나는 일은 실제로 일어난 일이다. 물결은 요청이 나간 뒤에만 벨을 떠나고,
 * 폰의 빛은 상대 폰이 답했을 때만 켜지며, 등은 상대가 "찾았어요"를 눌렀을 때만 켜진다.
 */

/** 찾는 쪽 방의 장면. */
enum class Beat { IDLE, SENDING, SENT, CONFIRM, RINGING, FOUND, QUIET, SNOOZED, UNSENT, LOCATING, LOCATED }

/** 찾아지는 쪽(쿠션 밑) 방의 장면. */
enum class DenBeat { CALL, RINGING, ASKED, LOCATING }

/** 화면의 글([io.github.jeiel85.findmywifephone.ui.describe])과 같은 상태에서 장면을 고른다. */
fun beatOf(o: Outgoing?): Beat = when {
    o == null -> Beat.IDLE
    o.sendError != null -> Beat.UNSENT
    o.kind == RequestKind.RING -> when (o.ring) {
        RingState.COUNTDOWN -> Beat.CONFIRM
        RingState.RINGING -> Beat.RINGING
        RingState.FOUND -> Beat.FOUND
        RingState.SNOOZED -> Beat.SNOOZED
        RingState.DECLINED, RingState.STOPPED, RingState.TIMEOUT, RingState.BUSY, RingState.ERROR -> Beat.QUIET
        null -> if (o.noResponse) Beat.QUIET else if (o.sent) Beat.SENT else Beat.SENDING
    }
    o.result != null -> Beat.LOCATED
    else -> when (o.locate) {
        LocateState.COUNTDOWN, LocateState.ASKING -> Beat.CONFIRM
        LocateState.LOCATING -> Beat.LOCATING
        LocateState.SNOOZED -> Beat.SNOOZED
        LocateState.DECLINED, LocateState.OFF, LocateState.UNAVAILABLE, LocateState.ERROR -> Beat.QUIET
        null -> if (o.noResponse) Beat.QUIET else if (o.sent) Beat.SENT else Beat.SENDING
    }
}

/** 이번 요청의 폰이 숨는 자리. 꾸밈일 뿐 실제 위치가 아니므로 요청마다 달라진다. */
fun hideFor(reqId: String?): Int = reqId?.let { abs(it.hashCode() % HIDES.size) } ?: 0

val HIDES = listOf("hide_cushion", "hide_tote", "hide_blanket", "hide_sofa")
/** 자리마다 새어 나오는 빛의 양이 달라서, 눈에 비슷하게 보이도록 맞춘 배율. */
private val HIDE_POWER = floatArrayOf(9f, 1.0f, 6f, 1.1f)

/** 셰이더에 넘길 한 장면. 그리는 동안 새로 만들지 않고 고쳐 쓴다. */
class Frame {
    /** 구운 빛 네 장에 입힐 색 × 세기(선형). */
    val light = Array(4) { FloatArray(3) }
    val tone = FloatArray(6)
    /** 물결 여덟 개: 반지름, 세기, 누구 소리인지(0 벨, 1 폰), 꼬리. */
    val wave = FloatArray(32)
    var zoom = 1f
    var focusX = 0.5f
    var focusY = 0.5f
    var veilTop = 0f
    var veilEnd = 0.36f
    var veilLow = 0f
    var expose = 1f
    /** false면 다음 장면이 이번과 같다. 다시 그리지 않아도 된다. */
    var moving = true
}

/** sRGB 색을 빛의 세기(선형)로. */
private fun lin(rgb: Int): FloatArray = FloatArray(3) { i ->
    val c = (rgb shr (16 - 8 * i) and 255) / 255f
    if (c <= 0.04045f) c / 12.92f else ((c + 0.055f) / 1.055f).pow(2.4f)
}

private val BRASS = lin(0xFFC890)
private val MOON = floatArrayOf(1f, 1f, 1f)
private val COOL = lin(0xA8C4FF)
private val EMBER = lin(0xFFB078)
private val AMBER = lin(0xFFC46A)
private val WAVE_BELL = lin(0xFFC78A)
private val WAVE_PHONE = lin(0xFFA070)
private val WAVE_COOL = lin(0xA9C2FF)

/** 시간이 흐르는 만큼 목표로 다가가는 값들과, 퍼지는 물결들. 두 방이 함께 쓴다. */
abstract class Stage {
    val frame = Frame()
    protected var time = 0f
    protected var since = 99f
    private var busy = false
    private var fresh = true
    private var jump = false
    /** 물결과 깜빡임 없이 빛만 바꾼다(시스템에서 애니메이션을 끈 경우). */
    @Volatile var calm = false

    private class Ripple(val who: Int, val power: Float, val speed: Float, val reach: Float, var r: Float = 0.02f)
    private val ripples = ArrayDeque<Ripple>()
    protected val rippling get() = ripples.isNotEmpty()

    protected fun ripple(who: Int, power: Float, speed: Float = 2.2f, reach: Float = 4.6f) {
        if (calm) return
        if (ripples.size >= 8) ripples.removeFirst()
        ripples.addLast(Ripple(who, power, speed, reach))
    }

    protected fun ease(from: Float, to: Float, rate: Float, dt: Float): Float {
        if (jump) return to
        val next = from + (to - from) * (1 - exp(-dt * rate))
        if (abs(next - to) < 0.0008f) return to
        busy = true
        return next
    }

    protected fun ease(a: FloatArray, to: FloatArray, k: Float, rate: Float, dt: Float) {
        for (i in 0..2) a[i] = ease(a[i], to[i] * k, rate, dt)
    }

    /** 첫 장면은 어둠에서 밝아 오지 않고 곧바로 지금 상태다: 먼저 떠 있던 정지 그림에서 끊김 없이 이어진다. */
    protected fun begin(dt: Float) { time = (time + dt) % 3600f; since += dt; busy = false; jump = fresh; fresh = false }

    protected fun finish(dt: Float, alive: Boolean) {
        frame.wave.fill(0f)
        val it = ripples.iterator()
        var i = 0
        while (it.hasNext()) {
            val w = it.next()
            w.r += w.speed * dt
            if (w.r >= w.reach) { it.remove(); continue }
            frame.wave[i] = w.r
            frame.wave[i + 1] = w.power * (1 - w.r / w.reach).pow(1.25f) * (w.r / 0.25f).coerceAtMost(1f)
            frame.wave[i + 2] = w.who.toFloat()
            frame.wave[i + 3] = 0.34f
            i += 4
        }
        frame.moving = busy || alive || i > 0
    }

    protected fun tone(who: Int, c: FloatArray, k: Float = 1f) { for (i in 0..2) frame.tone[who * 3 + i] = c[i] * k }
}

/** 찾는 쪽: 밤 거실, 탁자 위의 벨. 빛은 night, lamp, hand, hide 순서. */
class HomeStage : Stage() {
    @Volatile var beat = Beat.IDLE
    /** 벨을 누르고 있는 정도. 아직 아무것도 보내지 않았으므로 빛만 모인다. */
    @Volatile var press = 0f
    /** 가까이 찾기의 따뜻함(0..1). 신호가 없으면 음수. */
    @Volatile var warmth = -1f
    @Volatile var hide = 0
    /** 숨은 자리마다 그림에서 어디인지(0..1). 가까워질수록 그쪽으로 다가간다. */
    @Volatile var spots: List<FloatArray> = emptyList()
    /** 위쪽 글자 뒤를 누르는 정도. */
    @Volatile var veil = 0.42f
    @Volatile var veilEnd = 0.36f

    init { frame.veilTop = veil }

    private var shown: Beat? = null
    private var shownHide = 0
    private var next = 0f
    private var night = 0f
    private var hand = 0f
    private var lamp = 0f
    private var zoom = 1f
    private val phone = FloatArray(3)
    private var rest = 0f

    /** 처음부터 그 장면인 것처럼 놓는다(앱을 다시 열었을 때, 그림을 뽑을 때). */
    fun settle(b: Beat, seconds: Float = 0f) {
        beat = b
        shown = b
        shownHide = hide
        since = 9f
        repeat(400) { step(1 / 60f) }
        repeat((seconds * 60).toInt()) { step(1 / 60f) }
    }

    fun step(dt: Float): Frame {
        begin(dt)
        val b = beat
        if (shown != b) {
            val before = shown
            shown = b
            since = 0f
            rest = 0f
            next = 0f
            when (b) {
                // 중계가 요청을 받았을 때 물결이 한 번 떠난다. 이미 답이 온 뒤라면 늦게 그리지 않는다.
                Beat.SENT -> ripple(0, 1.15f)
                Beat.CONFIRM -> if (before == Beat.SENDING || before == null || before == Beat.IDLE) ripple(0, 1.15f)
                Beat.RINGING -> if (before == Beat.SENDING || before == Beat.IDLE) ripple(0, 0.9f)
                // 처음부터 찾은 뒤였다면 등은 이미 켜져 있다.
                Beat.FOUND -> if (before == null) since = 9f else ripple(1, 0.7f, speed = 1.5f, reach = 3.4f)
                else -> Unit
            }
        }
        // 새 요청은 폰의 빛이 꺼진 뒤에 자리를 옮긴다.
        if (shownHide != hide && phone.sum() < 0.01f) shownHide = hide

        val ringing = b == Beat.RINGING
        if (ringing || b == Beat.LOCATING) {
            next -= dt
            if (next <= 0f) {
                if (ringing) ripple(1, 1.25f, speed = 2.0f, reach = 4.4f) else ripple(1, 0.55f, speed = 1.3f, reach = 3.2f)
                next += if (ringing) RING_BEAT else 2.4f
            }
        }

        val n = when (b) { Beat.IDLE -> .34f; Beat.FOUND -> .20f; Beat.RINGING -> .25f; else -> .29f }
        // 벨의 빛은 지금 누를 수 있는 것이 무엇인지를 말한다.
        val h = when (b) {
            Beat.IDLE -> .88f + .30f * press
            Beat.SENDING -> 1.15f
            Beat.SENT, Beat.CONFIRM, Beat.LOCATING -> .48f
            Beat.RINGING -> .34f
            Beat.FOUND -> .40f
            else -> .74f + .30f * press
        }
        val breath = if (b == Beat.IDLE && rest < REST_SEC) { rest += dt; 1 + .07f * sin(rest * 2 * PI.toFloat() / 5f) * (1 - rest / REST_SEC) } else 1f
        val wait = if (b == Beat.SENT || b == Beat.SENDING) 1 + .16f * sin(since * 2 * PI.toFloat() / 1.6f) else 1f
        // 보내지 못하면 벨의 빛이 한 번 꺼질 듯하다 돌아온다.
        val fail = if (b == Beat.UNSENT && since < 1.1f) 1 - .75f * sin(since / 1.1f * PI.toFloat()) else 1f
        night = ease(night, n, 3.2f, dt)
        hand = ease(hand, h, if (b == Beat.SENDING) 12f else 4f, dt)
        // 등은 딸깍 켜지고, 천천히 꺼진다.
        lamp = if (b == Beat.FOUND) ease(lamp, if (since < .5f) 0f else 2.3f, 11f, dt) else ease(lamp, 0f, 3f, dt)
        if (b == Beat.FOUND && since < 2.2f) next = 1f

        val beatAt = if (calm) 0.3f else if (ringing) (RING_BEAT - next).coerceIn(0f, RING_BEAT) else 0f
        val near = warmth.coerceIn(0f, 1f)
        val (c, k) = when (b) {
            Beat.CONFIRM -> COOL to .34f
            Beat.LOCATING -> COOL to .30f * (1 + .35f * sin(since * 2 * PI.toFloat() / 2.4f))
            Beat.LOCATED -> COOL to .36f
            Beat.RINGING -> EMBER to (.55f + .65f * exp(-beatAt * 3.4f)) * (1 + .5f * near)
            Beat.SNOOZED -> AMBER to .12f
            else -> EMBER to 0f
        }
        ease(phone, c, if (shownHide == hide || b == Beat.IDLE) k else 0f, if (ringing) 16f else 3.5f, dt)
        zoom = ease(zoom, if (ringing) 1.05f + .30f * near else if (b == Beat.CONFIRM || b == Beat.LOCATING) 1.03f else 1f, 1.6f, dt)

        with(frame) {
            for (i in 0..2) {
                light[0][i] = night * MOON[i]
                light[1][i] = lamp
                light[2][i] = hand * breath * wait * fail * BRASS[i]
                light[3][i] = phone[i] * HIDE_POWER[shownHide]
            }
            tone(0, if (b == Beat.LOCATING || b == Beat.LOCATED) WAVE_COOL else WAVE_BELL)
            tone(1, if (b == Beat.LOCATING || b == Beat.LOCATED) WAVE_COOL else WAVE_PHONE)
            this.zoom = this@HomeStage.zoom
            spots.getOrNull(shownHide)?.let { focusX = it[0]; focusY = it[1] }
            veilTop = ease(veilTop, this@HomeStage.veil, 4f, dt)
            veilEnd = ease(veilEnd, this@HomeStage.veilEnd, 4f, dt)
            veilLow = 0.42f
        }
        finish(dt, alive = b == Beat.SENDING || b == Beat.SENT || ringing || b == Beat.LOCATING || since < 2.5f || (b == Beat.IDLE && rest < REST_SEC))
        return frame
    }

    /** 지금 그리는 숨은 자리(빛이 꺼진 뒤에야 바뀐다). */
    val hideShown get() = shownHide

    companion object {
        /** 울리는 물결의 간격(초). */
        const val RING_BEAT = 1.15f
        /** 가만히 두면 벨의 숨이 잦아들고 방이 멈춘다. 배터리를 쓰지 않는다. */
        const val REST_SEC = 15f
    }
}

/** 찾아지는 쪽: 쿠션 밑에서 내다본 같은 방. 빛은 night, door, hand, self 순서. */
class DenStage : Stage() {
    @Volatile var beat = DenBeat.CALL
    /** 남은 초. 바뀔 때마다 벨에서 물결이 하나 온다. */
    @Volatile var seconds = 0
    /** 기다림이 지나간 정도(0..1). 울릴 때가 가까울수록 폰이 밝아진다. */
    @Volatile var progress = 0f

    private var shown: DenBeat? = null
    private var heard = Int.MIN_VALUE
    private var next = 0f
    private var night = 0f
    private var hand = 0f
    private var door = 0f
    private val self = FloatArray(3)
    private var expose = 1f

    fun settle(b: DenBeat, seconds: Float) {
        beat = b
        repeat(240) { step(1 / 60f) }
        repeat((seconds * 60).toInt()) { step(1 / 60f) }
    }

    fun step(dt: Float): Frame {
        begin(dt)
        val b = beat
        if (shown != b) { shown = b; since = 0f; next = 0f }
        val ringing = b == DenBeat.RINGING
        if (b == DenBeat.CALL || b == DenBeat.ASKED) {
            if (heard != seconds) { heard = seconds; ripple(0, 1.5f, speed = 2.6f, reach = 4.2f) }
        } else {
            next -= dt
            if (next <= 0f) {
                if (ringing) ripple(1, 1.5f, speed = 2.4f, reach = 5f) else ripple(1, 0.7f, speed = 1.3f, reach = 4f)
                next += if (ringing) HomeStage.RING_BEAT else 2.0f
            }
        }
        val beatAt = if (calm) 0.3f else if (ringing) (HomeStage.RING_BEAT - next).coerceIn(0f, HomeStage.RING_BEAT) else 0f
        night = ease(night, if (ringing) .6f else .85f, 4f, dt)
        door = ease(door, if (ringing) .7f else .45f, 4f, dt)
        hand = ease(hand, if (ringing) 2.2f else 3.0f, 4f, dt)
        when (b) {
            DenBeat.CALL -> ease(self, COOL, .10f + .22f * progress, 3f, dt)
            DenBeat.ASKED -> ease(self, COOL, .16f + .14f * progress, 3f, dt)
            DenBeat.LOCATING -> ease(self, COOL, .55f * (1 + .25f * sin(since * 2 * PI.toFloat() / 2f)), 5f, dt)
            DenBeat.RINGING -> ease(self, EMBER, 2.1f + 2.3f * exp(-beatAt * 3f), 18f, dt)
        }
        expose = ease(expose, if (ringing) 1.1f else 1f, 5f, dt)
        with(frame) {
            for (i in 0..2) {
                light[0][i] = night
                light[1][i] = door
                light[2][i] = hand * BRASS[i]
                light[3][i] = self[i]
            }
            tone(0, if (b == DenBeat.CALL) WAVE_BELL else WAVE_COOL)
            tone(1, if (ringing) WAVE_PHONE else WAVE_COOL)
            this.expose = this@DenStage.expose
        }
        finish(dt, alive = true)
        return frame
    }
}
