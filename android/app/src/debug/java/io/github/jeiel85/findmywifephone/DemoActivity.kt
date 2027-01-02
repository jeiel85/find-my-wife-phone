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
import io.github.jeiel85.findmywifephone.data.ThemeMode
import io.github.jeiel85.findmywifephone.locate.LocateService
import io.github.jeiel85.findmywifephone.locate.LocateUi
import io.github.jeiel85.findmywifephone.ring.RingService
import io.github.jeiel85.findmywifephone.ring.LeadStep
import io.github.jeiel85.findmywifephone.ring.RingUi
import io.github.jeiel85.findmywifephone.scene.RoomDebug
import io.github.jeiel85.findmywifephone.ui.AlertActivity
import io.github.jeiel85.findmywifephone.ui.MainActivity

/**
 * DEBUG BUILD ONLY. Puts the UI into a named state for design review and screenshots:
 *   adb shell am start -n com.jeiel85.ponerdi.debug/io.github.jeiel85.findmywifephone.DemoActivity --es state ringing
 * States: hello, empty, idle, family, sending, sent, countdown, ringing, nearby, stopping, stop-failed, found,
 *         declined, timeout, no-answer, unsent, snoozed, locating, located,
 *         alert-countdown, alert-ringing, alert-vibrate, alert-test, alert-test-lead, alert-locate, alert-ask, alert-locating,
 *         history, pair, settings, battery-notes, shared-old,
 *         nudge-sent, nudge-failed, nudge-old, nudge-in, nudge-burst
 * `--ez noscene true` draws everything without the baked room, as on a phone that cannot run the shader.
 * `--es theme light|dark` picks the wall. It never talks to the relay; the demo peers have random keys and fake ids.
 */
class DemoActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Hub.init(this)
        val state = intent.getStringExtra("state") ?: "idle"
        val now = System.currentTimeMillis()
        RoomDebug.fail = intent.getBooleanExtra("noscene", false)
        val theme = when (intent.getStringExtra("theme")) { "light" -> ThemeMode.LIGHT; "dark" -> ThemeMode.DARK; else -> null }
        Hub.store.updateSettings {
            it.copy(myName = if (state == "hello") "" else it.myName.ifBlank { "지우" }, onboarded = state != "hello", theme = theme ?: it.theme)
        }
        RingService.debugPreview(null)
        LocateService.debugPreview(null)
        Hub.debugShowOutgoing(PEER, null)
        Hub.debugShowNudgeOut(PEER, null)
        Hub.debugHideRegistrationBanner()
        NearbyDebug.reading = if (state == "nearby") NearbyReading(Closeness.CLOSE, 0.72f, Trend.WARMER, heard = true) else null

        if (state == "empty") {
            Hub.store.removePeer(PEER)
        } else {
            Hub.store.upsertPeer(Peer(PEER, "엄마", "Galaxy S23", Crypto.randomBytes(32), now - 86_400_000L * 3,
                // Same app version as ours, or the home card shows the "old version" warning in every capture.
                PeerStatus(snoozeUntil = if (state == "snoozed") now + 3 * 3_600_000L else 0, battery = 64,
                    appVersion = BuildConfig.VERSION_CODE), now - 3 * 60_000))
        }
        if (state == "family") {
            listOf("아빠" to 88, "하늘이" to 41).forEachIndexed { i, (name, battery) ->
                Hub.store.upsertPeer(Peer("${PEER}_$i", name, "Galaxy A35", Crypto.randomBytes(32), now - 86_400_000L,
                    PeerStatus(battery = battery, appVersion = BuildConfig.VERSION_CODE), now - 12 * 60_000))
            }
        } else repeat(2) { Hub.store.removePeer("${PEER}_$it") }
        fun ring(s: RingState?) = Hub.debugShowOutgoing(PEER, Outgoing(RequestKind.RING, "demo", now, sent = true, ring = s))
        fun locate(s: LocateState?) = Hub.debugShowOutgoing(PEER, Outgoing(RequestKind.LOCATE, "demo-l", now, sent = true, locate = s))
        when (state) {
            "sending" -> Hub.debugShowOutgoing(PEER, Outgoing(RequestKind.RING, "demo", now))
            "sent" -> ring(null)
            "unsent" -> Hub.debugShowOutgoing(PEER, Outgoing(RequestKind.RING, "demo", now, sendError = "network"))
            "no-answer" -> Hub.debugShowOutgoing(PEER, Outgoing(RequestKind.RING, "demo", now, sent = true, noResponse = true))
            "stopping" -> Hub.debugShowOutgoing(PEER, Outgoing(RequestKind.RING, "demo", now, sent = true, ring = RingState.RINGING, stopping = true))
            "stop-failed" -> Hub.debugShowOutgoing(PEER, Outgoing(RequestKind.RING, "demo", now, sent = true, ring = RingState.RINGING, stopError = "network"))
            "timeout" -> ring(RingState.TIMEOUT)
            "locating" -> locate(LocateState.LOCATING)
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
            "alert-countdown" -> { RingService.debugPreview(RingUi("demo", "아빠", ringing = false, secondsLeft = 7, step = LeadStep.FLASH)); true }
            "alert-ringing" -> { RingService.debugPreview(RingUi("demo", "아빠", ringing = true, secondsLeft = 94)); true }
            "alert-vibrate" -> { RingService.debugPreview(RingUi("demo", "아빠", ringing = false, secondsLeft = 3, step = LeadStep.VIBRATE)); true }
            "alert-test-lead" -> { RingService.debugPreview(RingUi("demo", "", ringing = false, secondsLeft = 2, test = true, step = LeadStep.VIBRATE, leadSec = 6)); true }
            "alert-test" -> { RingService.debugPreview(RingUi("demo", "", ringing = true, secondsLeft = 9, test = true)); true }
            "alert-locating" -> { LocateService.debugPreview(LocateUi("demo", "아빠", ask = false, locating = true, secondsLeft = 0)); true }
            "alert-locate" -> { LocateService.debugPreview(LocateUi("demo", "아빠", ask = false, locating = false, secondsLeft = 6)); true }
            "alert-ask" -> { LocateService.debugPreview(LocateUi("demo", "아빠", ask = true, locating = false, secondsLeft = 48)); true }
            else -> false
        }
        val target = if (alert) AlertActivity::class.java else MainActivity::class.java
        startActivity(Intent(this, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply {
                // Show the demo peer even when real pairings (e.g. an E2E run's fake phone) come first.
                if (state != "empty") putExtra(MainActivity.EXTRA_PEER, PEER)
                if (state == "history") putExtra(MainActivity.EXTRA_SCREEN, MainActivity.SCREEN_HISTORY)
                if (state == "pair") putExtra(MainActivity.EXTRA_SCREEN, MainActivity.SCREEN_PAIR)
                if (state !in setOf("history", "pair", "settings", "battery-notes")) putExtra(MainActivity.EXTRA_SCREEN, MainActivity.SCREEN_HOME)
                if (state == "battery-notes" || state == "settings") putExtra(MainActivity.EXTRA_SCREEN, MainActivity.SCREEN_SETTINGS)
            })
        finish()
    }

    private fun seedHistory(now: Long) {
        val h = Hub.history
        h.add(HistoryEntry("d1", now - 5 * 60_000, PEER, "엄마", Direction.OUT, Kind.RING, "found"))
        h.add(HistoryEntry("d2", now - 2 * 3_600_000, PEER, "엄마", Direction.IN, Kind.LOCATE, "shared", 37.5512, 126.9882))
        h.add(HistoryEntry("d3", now - 5 * 3_600_000, PEER, "엄마", Direction.IN, Kind.RING, "declined"))
        h.add(HistoryEntry("d4", now - 26 * 3_600_000, PEER, "엄마", Direction.OUT, Kind.LOCATE, "snoozed"))
        h.add(HistoryEntry("d5", now - 3 * 86_400_000L, PEER, "엄마", Direction.IN, Kind.PAIR, "paired"))
    }

    private companion object { const val PEER = "demo_peer_aaaaaaaaaaaa" }
}
