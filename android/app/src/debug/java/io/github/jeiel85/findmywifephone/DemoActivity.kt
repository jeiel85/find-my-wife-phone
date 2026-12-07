package io.github.jeiel85.findmywifephone

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import io.github.jeiel85.findmywifephone.nearby.Closeness
import io.github.jeiel85.findmywifephone.nearby.NearbyReading
import io.github.jeiel85.findmywifephone.nearby.Trend
import io.github.jeiel85.findmywifephone.ui.NearbyDebug
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.core.LocateState
import io.github.jeiel85.findmywifephone.core.Msg
import io.github.jeiel85.findmywifephone.core.NudgeOut
import io.github.jeiel85.findmywifephone.core.Outgoing
import io.github.jeiel85.findmywifephone.core.PeerStatus
import io.github.jeiel85.findmywifephone.core.RequestKind
import io.github.jeiel85.findmywifephone.core.RingState
import io.github.jeiel85.findmywifephone.core.ShareNote
import io.github.jeiel85.findmywifephone.core.ShareOut
import io.github.jeiel85.findmywifephone.crypto.Crypto
import io.github.jeiel85.findmywifephone.data.Direction
import io.github.jeiel85.findmywifephone.data.HistoryEntry
import io.github.jeiel85.findmywifephone.data.Kind
import io.github.jeiel85.findmywifephone.data.Peer
import io.github.jeiel85.findmywifephone.data.SharedLocation
import io.github.jeiel85.findmywifephone.locate.LocateService
import io.github.jeiel85.findmywifephone.locate.LocateUi
import io.github.jeiel85.findmywifephone.ring.RingService
import io.github.jeiel85.findmywifephone.ring.RingUi
import io.github.jeiel85.findmywifephone.ui.AlertActivity
import io.github.jeiel85.findmywifephone.ui.MainActivity

/**
 * DEBUG BUILD ONLY. Puts the UI into a named state for design review and screenshots:
 *   adb shell am start -n io.github.jeiel85.findmywifephone/.DemoActivity --es state ringing
 * States: empty, idle, countdown, ringing, found, declined, snoozed, located,
 *         alert-countdown, alert-ringing, alert-locate, alert-ask, history,
 *         nudge-sent, nudge-failed, nudge-old, nudge-in, nudge-burst
 * It never talks to the relay; the demo peer has a random key and a fake id.
 */
class DemoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Hub.init(this)
        val state = intent.getStringExtra("state") ?: "idle"
        val now = System.currentTimeMillis()
        Hub.store.updateSettings { it.copy(myName = it.myName.ifBlank { "남편" }, onboarded = true) }
        RingService.debugPreview(null)
        LocateService.debugPreview(null)
        Hub.debugShowOutgoing(PEER, null)
        Hub.debugShowNudgeOut(PEER, null)
        Hub.debugHideRegistrationBanner()
        NearbyDebug.reading = if (state == "nearby") NearbyReading(Closeness.CLOSE, 0.72f, Trend.WARMER, heard = true) else null

        if (state == "empty") {
            Hub.store.removePeer(PEER)
        } else {
            Hub.store.upsertPeer(Peer(PEER, "아내", "Galaxy S23", Crypto.randomBytes(32), now - 86_400_000L * 3,
                // Same app version as ours, or the home card shows the "old version" warning in every capture.
                PeerStatus(snoozeUntil = if (state == "snoozed") now + 3 * 3_600_000L else 0, battery = 64,
                    appVersion = BuildConfig.VERSION_CODE), now - 3 * 60_000))
        }
        fun ring(s: RingState?) = Hub.debugShowOutgoing(PEER, Outgoing(RequestKind.RING, "demo", now, sent = true, ring = s))
        when (state) {
            "countdown" -> ring(RingState.COUNTDOWN)
            "ringing", "nearby" -> ring(RingState.RINGING)
            "found" -> ring(RingState.FOUND)
            "declined" -> ring(RingState.DECLINED)
            "located" -> Hub.debugShowOutgoing(PEER, Outgoing(RequestKind.LOCATE, "demo-l", now, sent = true, locate = LocateState.LOCATING,
                result = Msg.LocateResult("demo-l", 37.5512, 126.9882, 35f, now - 40_000, null)))
            "history" -> seedHistory(now)
            // v0.5.1: an old low-battery last location (amber age) and a failed "내 위치 보내기" with its retry.
            "shared-old" -> {
                Hub.store.putShared(PEER, SharedLocation(37.5512, 126.9882, 30f, now - 40 * 60_000, ShareNote.BATTERY, now - 5 * 60_000))
                Hub.debugShowShareOut(PEER, ShareOut.Failed("network", ShareNote.ARRIVED))
            }
            // v0.6.0 콕 찌르기: what the sender sees, and the receiver's notification (one, or a burst of three).
            "nudge-sent" -> Hub.debugShowNudgeOut(PEER, NudgeOut.Sent(now))
            "nudge-failed" -> Hub.debugShowNudgeOut(PEER, NudgeOut.Failed("network"))
            "nudge-old" -> Hub.store.updatePeer(PEER) { it.copy(status = it.status?.copy(appVersion = 502)) }
            "nudge-in" -> Hub.debugReceive(PEER, Msg.Nudge(Hub.store.peer(PEER)?.status))
            "nudge-burst" -> repeat(3) { Hub.debugReceive(PEER, Msg.Nudge(Hub.store.peer(PEER)?.status)) }
            // v0.5.1: settings notes — Doze-late checks and a missed 5% notice.
            "battery-notes" -> {
                Hub.store.updateSettings { it.copy(batteryWarn = true, batteryLocation = true) }
                Hub.store.batteryLongestGap = 3 * 3_600_000L to now - 3_600_000L
                Hub.store.batteryMissedCriticalAt = now - 86_400_000L
            }
        }
        if (state != "shared-old") {
            Hub.store.dismissShared(PEER)
            Hub.debugShowShareOut(PEER, null)
        }
        val alert = when (state) {
            "alert-countdown" -> { RingService.debugPreview(RingUi("demo", "남편", ringing = false, secondsLeft = 7)); true }
            "alert-ringing" -> { RingService.debugPreview(RingUi("demo", "남편", ringing = true, secondsLeft = 94)); true }
            "alert-locate" -> { LocateService.debugPreview(LocateUi("demo", "남편", ask = false, locating = false, secondsLeft = 6)); true }
            "alert-ask" -> { LocateService.debugPreview(LocateUi("demo", "남편", ask = true, locating = false, secondsLeft = 48)); true }
            else -> false
        }
        val target = if (alert) AlertActivity::class.java else MainActivity::class.java
        startActivity(Intent(this, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply {
                // Show the demo peer even when real pairings (e.g. an E2E run's fake phone) come first.
                if (state != "empty") putExtra(MainActivity.EXTRA_PEER, PEER)
                if (state == "history") putExtra(MainActivity.EXTRA_SCREEN, MainActivity.SCREEN_HISTORY)
                if (state == "battery-notes") putExtra(MainActivity.EXTRA_SCREEN, MainActivity.SCREEN_SETTINGS)
            })
        finish()
    }

    private fun seedHistory(now: Long) {
        val h = Hub.history
        h.add(HistoryEntry("d1", now - 5 * 60_000, PEER, "아내", Direction.OUT, Kind.RING, "found"))
        h.add(HistoryEntry("d2", now - 2 * 3_600_000, PEER, "아내", Direction.IN, Kind.LOCATE, "shared", 37.5512, 126.9882))
        h.add(HistoryEntry("d3", now - 5 * 3_600_000, PEER, "아내", Direction.IN, Kind.RING, "declined"))
        h.add(HistoryEntry("d4", now - 26 * 3_600_000, PEER, "아내", Direction.OUT, Kind.LOCATE, "snoozed"))
        h.add(HistoryEntry("d5", now - 3 * 86_400_000L, PEER, "아내", Direction.IN, Kind.PAIR, "paired"))
    }

    private companion object { const val PEER = "demo_peer_aaaaaaaaaaaa" }
}
