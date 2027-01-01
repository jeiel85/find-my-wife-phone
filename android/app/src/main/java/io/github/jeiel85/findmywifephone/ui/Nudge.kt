package io.github.jeiel85.findmywifephone.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.core.NUDGE_MIN_VERSION
import io.github.jeiel85.findmywifephone.core.NudgeOut
import io.github.jeiel85.findmywifephone.core.versionName
import io.github.jeiel85.findmywifephone.data.Peer
import kotlinx.coroutines.delay

/** "콕 찌르기"가 지금 되는지, 그리고 벽에 적을 한 줄(글과 나쁜 소식인지). */
internal class NudgeState(val enabled: Boolean, val line: Pair<String, Boolean>?, val explain: () -> Unit)

/** 흐려진 단추를 누르면 왜 안 되는지 잠깐 적어 준다. */
private val asked = mutableStateMapOf<String, Long>()
private const val EXPLAIN_MS = 6_000L

/**
 * "콕 찌르기": a short buzz and chime on [peer]'s phone, just to make them look.
 * The button rests briefly after each nudge.
 */
@Composable
internal fun rememberNudge(peer: Peer): NudgeState {
    val all by Hub.nudgeOut.collectAsStateWithLifecycle()
    val out = all[peer.id]
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var said by remember { mutableStateOf(false) }
    LaunchedEffect(out) {
        now = System.currentTimeMillis()
        said = false
        if (out is NudgeOut.Sent) {
            val left = out.at + Hub.NUDGE_COOLDOWN_MS - now
            if (left > 0) delay(left)
            now = System.currentTimeMillis()
            delay(EXPLAIN_MS)
        }
        said = true
    }
    val why = asked[peer.id]
    LaunchedEffect(why) { if (why != null) { delay(EXPLAIN_MS); asked.remove(peer.id) } }
    val st = peer.status
    // A phone we have heard from without a version (0.3.4 or older) or below 0.6.0 would drop it silently.
    val tooOld = st != null && st.appVersion < NUDGE_MIN_VERSION
    val snoozed = st?.snoozed(System.currentTimeMillis()) == true
    val resting = out is NudgeOut.Sent && now - out.at < Hub.NUDGE_COOLDOWN_MS
    val line = when {
        why != null && tooOld -> "${peer.name}님 폰을 포너디 ${versionName(NUDGE_MIN_VERSION)} 이상으로 업데이트하면 콕 찌를 수 있어요" to true
        why != null && snoozed -> "${peer.name}님은 지금 요청을 받지 않아요" to true
        out == NudgeOut.Sending -> "콕 찌르는 중이에요" to false
        // Sent only means the relay took it; there is no receipt, and a phone that is off or offline
        // for a minute never gets it (TTL = Hub.NUDGE_MAX_AGE_MS). Say so instead of promising a buzz.
        out is NudgeOut.Sent && (!said || resting) -> "콕 보냈어요. ${peer.name}님 폰이 1분 안에 받으면 짧게 울려요" to false
        out is NudgeOut.Failed -> "콕 찌르지 못했어요 · ${errorText(out.code)}" to true
        else -> null
    }
    return NudgeState(!tooOld && !snoozed && out != NudgeOut.Sending && !resting, line) { if (tooOld || snoozed) asked[peer.id] = System.currentTimeMillis() }
}
