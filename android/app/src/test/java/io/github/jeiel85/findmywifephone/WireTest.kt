package io.github.jeiel85.findmywifephone

import io.github.jeiel85.findmywifephone.core.Fix
import io.github.jeiel85.findmywifephone.core.LocateState
import io.github.jeiel85.findmywifephone.core.LocationPolicy
import io.github.jeiel85.findmywifephone.core.Msg
import io.github.jeiel85.findmywifephone.core.PeerStatus
import io.github.jeiel85.findmywifephone.core.RingState
import io.github.jeiel85.findmywifephone.core.ShareNote
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 가족의 두 폰은 같은 날 업데이트되지 않는다. 0.6.1이 주고받는 글자 그대로를 적어 두고, 지금 판이 같은 것을 내보내고
 * 같은 것을 알아듣는지 본다. 여기 적힌 글자를 고쳐야 통과한다면 옛 폰과 말이 끊긴다는 뜻이다.
 */
class WireTest {
    private val st = PeerStatus(snoozeUntil = 0, locationPolicy = LocationPolicy.AUTO, battery = 64, charging = false, beacon = true, appVersion = 601)
    private val S = """{"snoozeUntil":0,"loc":"auto","battery":64,"charging":false,"beacon":true,"ver":601}"""

    private val wire = listOf(
        Msg.Ring("r1", st, "i", 7) to """{"v":1,"id":"i","ts":7,"st":$S,"type":"ring","reqId":"r1"}""",
        Msg.RingCancel("r1", null, "i", 7) to """{"v":1,"id":"i","ts":7,"type":"ring-cancel","reqId":"r1"}""",
        Msg.RingUpdate("r1", RingState.COUNTDOWN, st, "i", 7) to """{"v":1,"id":"i","ts":7,"st":$S,"type":"ring-state","reqId":"r1","state":"countdown"}""",
        Msg.RingUpdate("r1", RingState.RINGING, st, "i", 7) to """{"v":1,"id":"i","ts":7,"st":$S,"type":"ring-state","reqId":"r1","state":"ringing"}""",
        Msg.RingUpdate("r1", RingState.FOUND, st, "i", 7) to """{"v":1,"id":"i","ts":7,"st":$S,"type":"ring-state","reqId":"r1","state":"found"}""",
        Msg.RingUpdate("r1", RingState.DECLINED, st, "i", 7) to """{"v":1,"id":"i","ts":7,"st":$S,"type":"ring-state","reqId":"r1","state":"declined"}""",
        Msg.Locate("l1", null, "i", 7) to """{"v":1,"id":"i","ts":7,"type":"locate","reqId":"l1"}""",
        Msg.LocateUpdate("l1", LocateState.LOCATING, st, "i", 7) to """{"v":1,"id":"i","ts":7,"st":$S,"type":"locate-state","reqId":"l1","state":"locating"}""",
        Msg.LocateResult("l1", 37.5, 127.25, 30f, 5, st, "i", 7) to """{"v":1,"id":"i","ts":7,"st":$S,"type":"locate-result","reqId":"l1","lat":37.5,"lng":127.25,"acc":30.0,"fixAt":5}""",
        Msg.LocationShare(37.5, 127.25, 30f, 5, ShareNote.ARRIVED, st, "i", 7) to """{"v":1,"id":"i","ts":7,"st":$S,"type":"location-share","lat":37.5,"lng":127.25,"acc":30.0,"fixAt":5,"note":"arrived"}""",
        Msg.BatteryLow(st, Fix(37.5, 127.25, 30f, 5), "i", 7) to """{"v":1,"id":"i","ts":7,"st":$S,"type":"battery-low","lat":37.5,"lng":127.25,"acc":30.0,"fixAt":5}""",
        Msg.Nudge(st, "i", 7) to """{"v":1,"id":"i","ts":7,"st":$S,"type":"nudge"}""",
        Msg.Unpair(null, "i", 7) to """{"v":1,"id":"i","ts":7,"type":"unpair"}""",
        Msg.Hello("엄마", "폰", false, st, "i", 7) to """{"v":1,"id":"i","ts":7,"st":$S,"type":"hello","name":"엄마","model":"폰"}""",
    )

    @Test fun weSayExactlyWhatTheOldAppSays() {
        for ((msg, text) in wire) assertTrue("${msg.toJson()}\n$text", JSONObject(text).similar(msg.toJson()))
    }

    @Test fun weUnderstandWhatTheOldAppSays() {
        for ((msg, text) in wire) assertEquals(msg, Msg.parse(text))
    }
}
