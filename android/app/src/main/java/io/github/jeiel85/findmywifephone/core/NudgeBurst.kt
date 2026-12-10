package io.github.jeiel85.findmywifephone.core

import org.json.JSONArray
import org.json.JSONObject

/**
 * Receiver side of "콕 찌르기": a nudge is meant to catch the eye once, not to nag. Each peer may
 * buzz this phone at most once per [alertGapMs]; nudges in between only update the notification
 * silently with a count ("3번 찔렀어요"). The count starts over after [resetMs] without a nudge.
 * Times are monotonic (elapsedRealtime) so a clock change cannot unlock or block the buzz.
 *
 * A push may start a fresh process, so the state survives process death: [saved] is what [onChange]
 * last handed out, and the caller must pass it only within the same boot (elapsedRealtime restarts
 * at boot). Entries too old to matter are dropped when saving.
 */
class NudgeBurst(
    private val alertGapMs: Long = 10_000,
    private val resetMs: Long = 60_000,
    saved: String? = null,
    private val onChange: (String) -> Unit = {},
) {
    data class Decision(val alert: Boolean, val count: Int)

    private data class Seen(val lastAlert: Long, val last: Long, val count: Int)

    private val seen = HashMap<String, Seen>().apply { putAll(decode(saved)) }

    @Synchronized
    fun admit(peerId: String, now: Long): Decision {
        // A time earlier than the record means it is not from this boot after all: start clean.
        val s = seen[peerId]?.takeIf { now >= it.last }
        val count = if (s == null || now - s.last >= resetMs) 1 else s.count + 1
        val alert = s == null || now - s.lastAlert >= alertGapMs
        seen[peerId] = Seen(if (alert || s == null) now else s.lastAlert, now, count)
        save(now)
        return Decision(alert, count)
    }

    @Synchronized
    fun forget(peerId: String) {
        if (seen.remove(peerId) != null) onChange(encode(seen))
    }

    private fun save(now: Long) {
        // Past both windows an entry decides nothing: the next nudge alerts and counts from 1.
        val keep = maxOf(alertGapMs, resetMs)
        seen.entries.removeAll { now - it.value.last >= keep && now - it.value.lastAlert >= keep }
        onChange(encode(seen))
    }

    private companion object {
        fun encode(seen: Map<String, Seen>): String = JSONObject().apply {
            seen.forEach { (id, s) -> put(id, JSONArray().put(s.lastAlert).put(s.last).put(s.count)) }
        }.toString()

        /** Unreadable state only costs one extra buzz, so it is dropped rather than trusted. */
        fun decode(saved: String?): Map<String, Seen> = runCatching {
            val o = JSONObject(saved ?: return emptyMap())
            o.keys().asSequence().associateWith { id ->
                val a = o.getJSONArray(id)
                Seen(a.getLong(0), a.getLong(1), a.getInt(2))
            }
        }.getOrDefault(emptyMap())
    }
}
