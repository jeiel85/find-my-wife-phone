package io.github.jeiel85.findmywifephone.ui

import io.github.jeiel85.findmywifephone.core.LocateState
import io.github.jeiel85.findmywifephone.core.Outgoing
import io.github.jeiel85.findmywifephone.core.RequestKind
import io.github.jeiel85.findmywifephone.core.RingState

/**
 * 폰 캐릭터([Buddy])의 표정. 안드로이드를 모르는 순수한 셈이라 그대로 시험한다(MoodTest).
 *
 * 규칙은 하나다: 표정은 실제로 일어난 일만 말한다. 소리를 내는 얼굴은 상대 폰이 정말 울리는 동안에만,
 * 웃는 얼굴은 상대가 "찾았어요"를 눌렀을 때만 나온다.
 */
enum class Mood {
    /** 단추 뒤에서 내다본다. */
    PEEK,
    /** 답을 기다리며 두리번거린다. */
    WAIT,
    /** 곧 울린다. 놀라서 위를 본다. */
    CALL,
    RING,
    FOUND,
    /** 요청을 받지 않는 중. */
    SLEEP,
    /** 전해지지 않았거나, 답이 없거나, 거절. */
    SORRY,
}

/** 화면의 글([say])과 같은 상태에서 표정을 고른다. */
fun moodOf(o: Outgoing?): Mood = when {
    o == null -> Mood.PEEK
    o.sendError != null || o.noResponse -> Mood.SORRY
    o.kind == RequestKind.RING -> when (o.ring) {
        null -> Mood.WAIT
        RingState.COUNTDOWN -> Mood.CALL
        RingState.RINGING -> Mood.RING
        RingState.FOUND -> Mood.FOUND
        RingState.SNOOZED -> Mood.SLEEP
        // 시간이 다 됐거나 내가 멈춘 것은 나쁜 소식이 아니다. 다시 울릴 수 있게 제자리로 돌아온다.
        RingState.STOPPED, RingState.TIMEOUT -> Mood.PEEK
        RingState.DECLINED, RingState.BUSY, RingState.ERROR -> Mood.SORRY
    }
    o.result != null -> Mood.FOUND
    else -> when (o.locate) {
        null, LocateState.COUNTDOWN, LocateState.ASKING, LocateState.LOCATING -> Mood.WAIT
        LocateState.SNOOZED -> Mood.SLEEP
        LocateState.DECLINED, LocateState.OFF, LocateState.UNAVAILABLE, LocateState.ERROR -> Mood.SORRY
    }
}
