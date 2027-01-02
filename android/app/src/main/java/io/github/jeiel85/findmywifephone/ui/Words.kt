package io.github.jeiel85.findmywifephone.ui

import io.github.jeiel85.findmywifephone.core.LocateState
import io.github.jeiel85.findmywifephone.core.Outgoing
import io.github.jeiel85.findmywifephone.core.RequestKind
import io.github.jeiel85.findmywifephone.core.RingState
import io.github.jeiel85.findmywifephone.ring.Lead
import io.github.jeiel85.findmywifephone.ring.LeadStep

/*
 * 요청이 지금 어디까지 왔는지를 글로 옮기는 곳. 장면(scene/Stage.kt의 beatOf)도 같은 Outgoing에서 나온다.
 */

internal data class Progress(val steps: List<String>, val current: Int, val failedAt: Int?, val done: Boolean)

internal fun progress(o: Outgoing): Progress {
    if (o.kind == RequestKind.RING) {
        val steps = listOf("보냄", "확인", "울리는 중", "찾음")
        return when {
            o.sendError != null -> Progress(steps, 0, 0, false)
            o.noResponse -> Progress(steps, 1, 1, false)
            else -> when (o.ring) {
                null -> Progress(steps, 0, null, false)
                RingState.COUNTDOWN -> Progress(steps, 1, null, false)
                RingState.RINGING -> Progress(steps, 2, null, false)
                RingState.FOUND -> Progress(steps, 3, null, true)
                RingState.TIMEOUT, RingState.STOPPED -> Progress(steps, 2, null, true)
                RingState.DECLINED, RingState.SNOOZED, RingState.BUSY, RingState.ERROR -> Progress(steps, 1, 1, false)
            }
        }
    }
    val steps = listOf("보냄", "확인", "찾는 중", "받음")
    return when {
        o.result != null -> Progress(steps, 3, null, true)
        o.sendError != null -> Progress(steps, 0, 0, false)
        o.noResponse -> Progress(steps, 1, 1, false)
        else -> when (o.locate) {
            null -> Progress(steps, 0, null, false)
            LocateState.COUNTDOWN, LocateState.ASKING -> Progress(steps, 1, null, false)
            LocateState.LOCATING -> Progress(steps, 2, null, false)
            LocateState.UNAVAILABLE, LocateState.ERROR -> Progress(steps, 2, 2, false)
            else -> Progress(steps, 1, 1, false)
        }
    }
}

/** 첫 화면에 크게 적는 한 줄과, 그 아래 작은 한 줄. */
internal data class Say(val title: String, val detail: String? = null, val bad: Boolean = false)

internal fun say(o: Outgoing, name: String): Say {
    o.sendError?.let { return Say("보내지 못했어요", errorText(it), bad = true) }
    val ring = o.kind == RequestKind.RING
    if (!o.sent) return Say(if (ring) "벨을 울리는 중이에요" else "위치를 묻는 중이에요", "요청을 보내고 있어요")
    if (o.noResponse) return if (o.uncertain) Say("전해졌는지 몰라요", "인터넷 연결을 확인하고 다시 해 주세요", bad = true)
        else Say("응답이 없어요", "${name}님 폰이 꺼져 있거나 인터넷에 연결되지 않았을 수 있어요", bad = true)
    if (ring && o.active) {
        if (o.stopping) return Say("멈추는 중이에요")
        o.stopError?.let { return Say("멈추지 못했어요", "${errorText(it)}. 다시 눌러 주세요", bad = true) }
    }
    if (ring) return when (o.ring) {
        null -> if (o.uncertain) Say("전해졌는지 몰라요", "연결이 끊겼어요. 그래도 울릴 수 있어요") else Say("요청을 보냈어요", "${name}님 폰의 답을 기다리고 있어요")
        RingState.COUNTDOWN -> Say("${name}님 폰에 요청이 떴어요", "거절하지 않으면 곧 울려요")
        RingState.RINGING -> Say("${name}님 폰이 울리고 있어요", "소리를 따라가 보세요")
        RingState.FOUND -> Say("찾았대요", "${name}님 폰에서 ‘찾았어요’를 눌렀어요")
        RingState.DECLINED -> Say("거절했어요", "${name}님 폰에서 ‘거절하기’를 눌렀어요")
        RingState.SNOOZED -> Say("지금은 받지 않아요", "${name}님이 요청 받지 않기를 켜 두었어요")
        RingState.STOPPED -> Say("울림을 멈췄어요")
        RingState.TIMEOUT -> Say("시간이 다 돼서 멈췄어요", "아직 못 찾았으면 한 번 더 울려 보세요")
        RingState.BUSY -> Say("이미 울리고 있어요", "${name}님 폰이 다른 가족의 요청으로 울리는 중이에요")
        RingState.ERROR -> Say("소리를 내지 못했어요", "${name}님 폰에서 벨소리를 재생하지 못했어요", bad = true)
    }
    if (o.result != null) return Say("위치가 도착했어요", "아래에 지도가 있어요")
    return when (o.locate) {
        null -> if (o.uncertain) Say("전해졌는지 몰라요", "연결이 끊겼어요. 답을 기다리고 있어요") else Say("위치를 물어봤어요", "${name}님 폰의 답을 기다리고 있어요")
        LocateState.COUNTDOWN -> Say("${name}님 폰에 알림이 갔어요", "거절하지 않으면 곧 위치가 도착해요")
        LocateState.ASKING -> Say("${name}님에게 물어보고 있어요", "허용하면 위치가 도착해요")
        LocateState.LOCATING -> Say("위치를 찾고 있어요", "${name}님 폰이 지금 자리를 잡는 중이에요")
        LocateState.DECLINED -> Say("거절했어요", "${name}님 폰에서 위치 보내기를 거절했어요")
        LocateState.SNOOZED -> Say("지금은 받지 않아요", "${name}님이 요청 받지 않기를 켜 두었어요")
        LocateState.OFF -> Say("위치를 보내지 않아요", "${name}님이 위치 공유를 꺼 두었어요")
        LocateState.UNAVAILABLE -> Say("위치를 가져올 수 없어요", "${name}님 폰의 위치 권한이나 위치가 꺼져 있어요", bad = true)
        LocateState.ERROR -> Say("위치를 받지 못했어요", null, bad = true)
    }
}

/** 설정에 적는, 소리가 나기까지의 순서: "번쩍임 5초 → 진동 5초 → 소리". */
internal fun leadWords(lead: Lead): String = lead.steps.joinToString(" → ", postfix = " → 소리") { (step, sec) ->
    when (step) { LeadStep.QUIET -> "조용히 "; LeadStep.FLASH -> "번쩍임 "; LeadStep.VIBRATE -> "진동 " } + "${sec}초"
}

/** A location older than this is shown as old (amber) on its card. */
internal const val STALE_FIX_MS = 15 * 60_000L

/** "방금 잡은 위치" / "12분 전 위치" / "3시간 전 위치" / "11월 20일 위치". */
internal fun fixAge(fixAt: Long, now: Long): String =
    if (now - fixAt < 60_000) "방금 잡은 위치" else "${relativeTime(fixAt, now)} 위치"

/** 한 줄로 이은 설명(알림, 화면 읽기). */
fun describe(o: Outgoing, name: String): String {
    o.sendError?.let { return "보내지 못했어요 · ${errorText(it)}" }
    if (!o.sent) return "요청을 보내는 중…"
    if (o.noResponse) return if (o.uncertain) "전해졌는지 확인하지 못했어요. 인터넷 연결을 확인하고 다시 해 주세요"
        else "응답이 없어요. ${name}님 폰이 꺼져 있거나 인터넷에 연결되지 않았을 수 있어요."
    if (o.kind == RequestKind.RING && o.active) {
        if (o.stopping) return "멈추는 중…"
        o.stopError?.let { return "멈추지 못했어요 · ${errorText(it)}. 다시 눌러 주세요" }
    }
    return when (o.kind) {
        RequestKind.RING -> when (o.ring) {
            // The send's answer was lost, but the relay may have passed it on: it may still ring.
            null -> if (o.uncertain) "연결이 끊겨 전해졌는지 몰라요 · 울릴 수도 있어요" else "요청을 보냈어요 · 응답 기다리는 중…"
            RingState.COUNTDOWN -> "${name}님 폰에 요청이 떴어요. 곧 울려요"
            RingState.RINGING -> "울리고 있어요 · 소리를 따라가 보세요"
            RingState.FOUND -> "찾았대요"
            RingState.DECLINED -> "${name}님이 요청을 거절했어요"
            RingState.SNOOZED -> "${name}님은 지금 요청을 받지 않고 있어요"
            RingState.STOPPED -> "울림을 멈췄어요"
            RingState.TIMEOUT -> "울리는 시간이 다 돼서 멈췄어요"
            RingState.BUSY -> "이미 다른 요청으로 울리는 중이에요"
            RingState.ERROR -> "${name}님 폰에서 소리를 내지 못했어요"
        }
        RequestKind.LOCATE -> when {
            o.result != null -> "위치가 도착했어요"
            else -> when (o.locate) {
                null -> if (o.uncertain) "연결이 끊겨 전해졌는지 몰라요 · 응답 기다리는 중…" else "요청을 보냈어요 · 응답 기다리는 중…"
                LocateState.COUNTDOWN -> "${name}님에게 알림이 갔어요. 곧 위치가 도착해요"
                LocateState.ASKING -> "${name}님이 허용하면 위치가 도착해요"
                LocateState.LOCATING -> "위치를 찾는 중…"
                LocateState.DECLINED -> "${name}님이 위치 공유를 거절했어요"
                LocateState.SNOOZED -> "${name}님은 지금 요청을 받지 않고 있어요"
                LocateState.OFF -> "${name}님이 위치 공유를 꺼 두었어요"
                LocateState.UNAVAILABLE -> "${name}님 폰의 위치를 가져올 수 없어요 (권한 또는 위치 꺼짐)"
                LocateState.ERROR -> "위치를 받지 못했어요"
            }
        }
    }
}

fun errorText(code: String): String = when (code) {
    "network" -> "인터넷 연결을 확인해 주세요"
    "peer_unreachable" -> "상대 폰이 알림을 받을 수 없는 상태예요"
    "not_paired" -> "연결이 끊겼어요. 다시 연결해 주세요"
    "rate_limited" -> "요청이 너무 잦아요. 잠시 뒤에 해 주세요"
    "not_registered", "unauthorized" -> "중계 서버 등록이 안 됐어요"
    "invite_not_found" -> "QR이 이미 쓰였거나 없어요. 새 QR로 다시 해 주세요"
    "invite_expired" -> "QR 유효 시간이 지났어요. 새 QR로 다시 해 주세요"
    "self_pairing" -> "같은 폰끼리는 연결할 수 없어요"
    "push_failed" -> "푸시 전송에 실패했어요. 잠시 뒤 다시 해 주세요"
    "fcm" -> "Google Play 서비스 연결을 확인해 주세요"
    else -> code
}
