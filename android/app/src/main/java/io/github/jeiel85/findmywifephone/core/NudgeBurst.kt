package io.github.jeiel85.findmywifephone.core

/**
 * Receiver side of "콕 찌르기": a nudge is meant to catch the eye once, not to nag. Each peer may
 * buzz this phone at most once per [alertGapMs]; nudges in between only update the notification
 * silently with a count ("3번 찔렀어요"). The count starts over after [resetMs] without a nudge.
 * Times are monotonic (elapsedRealtime) so a clock change cannot unlock or block the buzz.
 */
class NudgeBurst(private val alertGapMs: Long = 10_000, private val resetMs: Long = 60_000) {
    data class Decision(val alert: Boolean, val count: Int)

    private data class Seen(val lastAlert: Long, val last: Long, val count: Int)

    private val seen = HashMap<String, Seen>()

    @Synchronized
    fun admit(peerId: String, now: Long): Decision {
        val s = seen[peerId]
        val count = if (s == null || now - s.last >= resetMs) 1 else s.count + 1
        val alert = s == null || now - s.lastAlert >= alertGapMs
        seen[peerId] = Seen(if (alert || s == null) now else s.lastAlert, now, count)
        return Decision(alert, count)
    }

    @Synchronized
    fun forget(peerId: String) {
        seen.remove(peerId)
    }
}
