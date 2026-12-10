package io.github.jeiel85.findmywifephone.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.core.NUDGE_MIN_VERSION
import io.github.jeiel85.findmywifephone.core.NudgeOut
import io.github.jeiel85.findmywifephone.core.versionName
import io.github.jeiel85.findmywifephone.data.Peer
import kotlinx.coroutines.delay

/**
 * "콕 찌르기" under the tiles: a short buzz and chime on [peer]'s phone, just to make them look.
 * The line under the title says what happened; the button rests briefly after each nudge.
 */
@Composable
internal fun NudgeRow(peer: Peer) {
    val all by Hub.nudgeOut.collectAsStateWithLifecycle()
    val out = all[peer.id]
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(out) {
        now = System.currentTimeMillis()
        if (out is NudgeOut.Sent) {
            val left = out.at + Hub.NUDGE_COOLDOWN_MS - now
            if (left > 0) delay(left)
            now = System.currentTimeMillis()
        }
    }
    val st = peer.status
    // A phone we have heard from without a version (0.3.4 or older) or below 0.6.0 would drop it silently.
    val tooOld = st != null && st.appVersion < NUDGE_MIN_VERSION
    val snoozed = st?.snoozed(System.currentTimeMillis()) == true
    val resting = out is NudgeOut.Sent && now - out.at < Hub.NUDGE_COOLDOWN_MS
    val enabled = !tooOld && !snoozed && out != NudgeOut.Sending && !resting
    val (line, color) = when {
        tooOld -> "${peer.name}님 폰을 포너디 ${versionName(NUDGE_MIN_VERSION)} 이상으로 업데이트하면 쓸 수 있어요" to P.c.amber
        snoozed -> "${peer.name}님은 지금 요청을 받지 않아요" to P.c.inkSoft
        out == NudgeOut.Sending -> "보내는 중…" to P.c.ink
        // Sent only means the relay took it; there is no receipt, and a phone that is off or offline
        // for a minute never gets it (TTL = Hub.NUDGE_MAX_AGE_MS). Say so instead of promising a buzz.
        resting -> "콕! 보냈어요 · ${peer.name}님 폰이 1분 안에 받으면 짧게 울려요" to P.c.sage
        out is NudgeOut.Failed -> "보내지 못했어요 · ${errorText(out.code)}" to P.c.danger
        else -> "짧은 진동과 띵동으로 ${peer.name}님을 불러요" to P.c.inkSoft
    }
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(24.dp)).background(P.c.surface)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = "${peer.name}님 콕 찌르기") { Hub.nudge(peer.id) }
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(P.c.amber.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.TouchApp, null, tint = P.c.amber, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("콕 찌르기", fontWeight = FontWeight.ExtraBold, fontSize = 17.sp, color = if (enabled) P.c.ink else P.c.inkSoft)
            Text(line, fontSize = 13.sp, color = color, lineHeight = 18.sp)
        }
    }
}
