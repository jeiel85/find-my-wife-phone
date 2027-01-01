package io.github.jeiel85.findmywifephone.ui

import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NearMe
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jeiel85.findmywifephone.BuildConfig
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.core.Outgoing
import io.github.jeiel85.findmywifephone.core.Registration
import io.github.jeiel85.findmywifephone.core.RequestKind
import io.github.jeiel85.findmywifephone.core.RingState
import io.github.jeiel85.findmywifephone.core.ShareNote
import io.github.jeiel85.findmywifephone.core.ShareOut
import io.github.jeiel85.findmywifephone.core.versionName
import io.github.jeiel85.findmywifephone.data.Peer
import io.github.jeiel85.findmywifephone.data.SHARED_CARD_MS
import io.github.jeiel85.findmywifephone.locate.NoFix
import io.github.jeiel85.findmywifephone.scene.BELL_BOTTOM
import io.github.jeiel85.findmywifephone.scene.BELL_TOP
import io.github.jeiel85.findmywifephone.scene.HomeRoom
import io.github.jeiel85.findmywifephone.scene.beatOf
import io.github.jeiel85.findmywifephone.scene.hideFor
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val EDGE = 22.dp

/**
 * 첫 화면: 밤 거실의 탁자 앞. 탁자 위의 벨이 울리기 단추이고, 요청이 지금 어디까지 왔는지는
 * 방에서 일어나는 일과 벽에 적힌 글로 함께 보인다. 지도처럼 펼쳐 볼 것은 탁자 아래로 이어진다.
 */
@Composable
fun HomeScreen(onPair: () -> Unit, onHistory: () -> Unit, onSettings: () -> Unit,
               focusPeer: String? = null, onFocusConsumed: () -> Unit = {}) {
    val peers by Hub.store.peers.collectAsStateWithLifecycle()
    val settings by Hub.store.settings.collectAsStateWithLifecycle()
    val outgoing by Hub.outgoing.collectAsStateWithLifecycle()
    val registration by Hub.registration.collectAsStateWithLifecycle()
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var snoozeSheet by remember { mutableStateOf(false) }
    // Opened from a shortcut, the widget or the Quick Settings tile: show the peer it acted on.
    LaunchedEffect(focusPeer) {
        if (focusPeer != null) { selected = focusPeer; onFocusConsumed() }
    }
    val peer = peers.firstOrNull { it.id == selected } ?: peers.firstOrNull()
    val out = peer?.let { outgoing[it.id] }
    val near = rememberNearby(peer, active = out?.kind == RequestKind.RING && out.active && out.ring == RingState.RINGING)
    // 위치를 묻는 동안에도 울릴 수 있다. 벨이 쉬는 것은 이미 울리고 있을 때뿐이다.
    val busy = out?.active == true && out.kind == RequestKind.RING
    val scroll = rememberScrollState()
    val press = remember { MutableInteractionSource() }
    val pressed by press.collectIsPressedAsState()

    val top: @Composable () -> Unit = {
        TopLine(settings.snoozeUntil, onStatus = { snoozeSheet = true }, onHistory = onHistory, onSettings = onSettings)
        if (peers.size > 1 && peer != null) PeerTabs(peers, peer.id) { selected = it }
        if (peer == null) NoPeer() else PeerHeader(peer, out, near)
        RegistrationNote(registration)
        if (peer != null) Whispers(peer)
    }
    val bell: @Composable () -> Unit = {
        if (peer == null) PillButton("가족 폰 연결하기", icon = Icons.Rounded.QrCodeScanner, onClick = onPair)
        else BellAction(peer, out)
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF060911), P.c.wall, TableShade)))) {
        val full = maxHeight
        val wide = maxWidth > maxHeight * 0.9f
        val stageWidth = if (wide) minOf(full * 0.95f, maxWidth * 0.46f) else maxWidth
        val density = LocalDensity.current
        // 벨 단추가 놓인 자리(글이 길어지면 아래로 밀린다). 방은 언제나 이 자리에 벨을 맞춘다.
        var slot by remember { mutableFloatStateOf(Float.NaN) }
        val stagePane: @Composable (ScrollState?) -> Unit = { s ->
            Column(Modifier.width(stageWidth).wrapContentHeight(Alignment.Top, unbounded = true)
                .graphicsLayer { translationY = if (slot.isNaN()) 0f else slot - (s?.value ?: 0) - with(density) { full.toPx() } * BELL_TOP }) {
                Box(Modifier.fillMaxWidth().height(full)) {
                    HomeRoom(beatOf(out), hideFor(out?.reqId), near.warmth, pressed && !busy, Modifier.fillMaxSize(), words = near.shown)
                    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(full * 0.10f).background(tableFade))
                }
                // 지도를 보러 내려가면 탁자의 그늘이 이어진다.
                Box(Modifier.fillMaxWidth().height(full * 2).background(TableShade))
            }
        }
        // 아래 단추들은 그림에서 벨 밑의 자리를 채운다. 글자가 커져 모자라면 그만큼 방이 위로 밀린다.
        val column: @Composable (Modifier) -> Unit = { m ->
            Column(m.heightIn(min = full), horizontalAlignment = Alignment.CenterHorizontally) {
                if (!wide) Column(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = EDGE)) { top() }
                Spacer(Modifier.weight(1f).heightIn(min = if (wide) 0.dp else 120.dp))
                Box(Modifier.size(full * 0.30f, full * (BELL_BOTTOM - BELL_TOP)).onPlaced { slot = it.positionInParent().y }
                    .then(if (peer != null && !busy) Modifier.bell(press, peer) else Modifier)
                    .clearAndSetSemantics { })
                Column(Modifier.fillMaxWidth().heightIn(min = full * (1 - BELL_BOTTOM)).navigationBarsPadding().padding(bottom = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                    bell()
                    if (peer != null) Actions(peer, out)
                }
            }
        }
        if (wide) Row(Modifier.fillMaxSize()) {
            Box(Modifier.width(stageWidth).fillMaxHeight().verticalScroll(scroll)) { stagePane(null); column(Modifier.width(stageWidth)) }
            Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).statusBarsPadding().navigationBarsPadding().padding(horizontal = EDGE)) {
                top()
                if (peer != null) Panels(peer, out, near)
            }
        } else {
            stagePane(scroll)
            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                column(Modifier.fillMaxWidth())
                if (peer != null) Column(Modifier.fillMaxWidth().padding(horizontal = EDGE)) {
                    Panels(peer, out, near)
                    Spacer(Modifier.navigationBarsPadding())
                }
            }
            // 물어본 위치가 막 도착하면 지도까지 내려간다. 다시 열었을 때는 그대로 둔다.
            val arrived = out?.result?.reqId?.takeIf { out.kind == RequestKind.LOCATE }
            var seen by rememberSaveable { mutableStateOf(arrived) }
            LaunchedEffect(arrived) {
                if (arrived != null && arrived != seen) { delay(900); scroll.animateScrollTo(scroll.maxValue, tween(700)) }
                seen = arrived
            }
        }
    }
    if (snoozeSheet) SnoozeSheet(onDismiss = { snoozeSheet = false })
}

@Composable
private fun Modifier.bell(press: MutableInteractionSource, peer: Peer): Modifier {
    val touch = LocalHapticFeedback.current
    return clickable(press, indication = null, role = Role.Button) {
        touch.performHapticFeedback(HapticFeedbackType.LongPress)
        Hub.ring(peer.id)
    }
}

// ---- 벽에 적힌 것 ---------------------------------------------------------------------------

@Composable
private fun TopLine(snoozeUntil: Long, onStatus: () -> Unit, onHistory: () -> Unit, onSettings: () -> Unit) {
    val snoozed = snoozeUntil > System.currentTimeMillis()
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).clickable(role = Role.Button, onClickLabel = "요청 받지 않기 정하기", onClick = onStatus)
                .heightIn(min = 48.dp).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (snoozed) Icon(Icons.Rounded.Bedtime, null, tint = P.c.warn, modifier = Modifier.size(16.dp))
            else Box(Modifier.size(8.dp).clip(CircleShape).background(P.c.accent))
            Spacer(Modifier.width(8.dp))
            Text(if (snoozed) "내 폰은 받지 않는 중 · ${snoozeLabel(snoozeUntil)}" else "내 폰은 요청 받는 중",
                style = MaterialTheme.typography.labelMedium, color = P.c.ink.copy(alpha = 0.9f))
        }
        IconButton(onClick = onHistory) { Icon(Icons.Rounded.History, "기록", tint = P.c.ink) }
        IconButton(onClick = onSettings, Modifier.padding(start = 2.dp)) { Icon(Icons.Rounded.Settings, "설정", tint = P.c.ink) }
    }
}

@Composable
private fun PeerTabs(peers: List<Peer>, selected: String, onPick: (String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        peers.forEach { p ->
            val on = p.id == selected
            Column(Modifier.weight(1f, fill = false).clickable(role = Role.Tab) { onPick(p.id) }.heightIn(min = 44.dp), verticalArrangement = Arrangement.Center) {
                Text(p.name, style = MaterialTheme.typography.titleSmall, color = if (on) P.c.ink else P.c.ink.copy(alpha = 0.66f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.padding(top = 4.dp).size(18.dp, 3.dp).clip(CircleShape).background(if (on) P.c.accent else Color.Transparent))
            }
        }
    }
}

@Composable
private fun NoPeer() {
    Words("가족 폰을 연결해 주세요", style = MaterialTheme.typography.headlineLarge, color = P.c.ink, modifier = Modifier.padding(top = 14.dp).semantics { heading() })
    Words("한쪽 폰에서 QR을 띄우고 다른 폰으로 스캔하면 끝이에요. 그다음부터는 벨을 누르면 가족 폰이 울려요.",
        style = MaterialTheme.typography.bodyMedium, color = P.c.ink.copy(alpha = 0.86f), modifier = Modifier.padding(top = 8.dp))
}

/** 평소에는 누구의 폰인지, 요청이 있으면 지금 무슨 일이 일어나는지. */
@Composable
private fun PeerHeader(peer: Peer, out: Outgoing?, near: NearbyState) {
    val now = System.currentTimeMillis()
    if (out == null) {
        val st = peer.status
        Text(peer.name, style = MaterialTheme.typography.headlineLarge, color = P.c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 12.dp).semantics { heading() })
        val parts = listOfNotNull("응답 ${relativeTime(peer.seenAt)}",
            st?.battery?.takeIf { it >= 0 }?.let { "배터리 $it%" + if (st.charging) " 충전 중" else "" }, peer.model.takeIf { it.isNotBlank() })
        val low = st != null && st.battery in 0..15 && !st.charging
        Words(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = if (low) P.c.bad else P.c.ink.copy(alpha = 0.82f), modifier = Modifier.padding(top = 4.dp))
        if (st?.snoozed(now) == true) Text("지금은 요청을 받지 않아요 · ${snoozeLabel(st.snoozeUntil)}", style = MaterialTheme.typography.titleSmall, color = P.c.warn,
            modifier = Modifier.padding(top = 8.dp))
        if (st != null && st.appVersion < BuildConfig.VERSION_CODE) {
            // Older phones miss newer fixes (e.g. 0.3.1 and below ring on when the stop overtakes the ring).
            Words("${peer.name}님 폰의 포너디가 옛 버전(${if (st.appVersion > 0) versionName(st.appVersion) else "0.3.4 이하"})이에요. 업데이트를 권해요",
                style = MaterialTheme.typography.bodySmall, color = P.c.warn, modifier = Modifier.padding(top = 8.dp))
        }
        return
    }
    val words = say(out, peer.name)
    Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.Top) {
        AnimatedContent(words, Modifier.weight(1f), transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(140)) }, label = "words") { w ->
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }) {
                Words(w.title, style = MaterialTheme.typography.headlineMedium, color = if (w.bad) P.c.bad else P.c.ink)
                if (w.detail != null) Words(w.detail, style = MaterialTheme.typography.bodyMedium, color = P.c.ink.copy(alpha = 0.86f), modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (!out.active) IconButton(onClick = { Hub.dismissOutgoing(peer.id) }, Modifier.padding(start = 6.dp)) { Icon(Icons.Rounded.Close, "닫기", tint = P.c.ink) }
    }
    Steps(progress(out), Modifier.padding(top = 14.dp))
    if (near.shown) NearLine(near, Modifier.padding(top = 12.dp))
}

/** 요청이 지나온 네 걸음. */
@Composable
private fun Steps(p: Progress, modifier: Modifier = Modifier) {
    val now = p.steps[p.current]
    Row(modifier.fillMaxWidth().clearAndSetSemantics {
        contentDescription = "${p.steps.size}단계 중 ${p.current + 1}단계, $now" + if (p.failedAt != null) "에서 멈췄어요" else ""
    }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        p.steps.forEachIndexed { i, label ->
            val color by animateColorAsState(when {
                p.failedAt == i -> P.c.bad
                i == p.current -> P.c.accent
                i < p.current -> P.c.ink.copy(alpha = 0.82f)
                else -> P.c.ink.copy(alpha = 0.26f)
            }, tween(400), label = "step")
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(color))
                Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    color = if (i == p.current) P.c.ink else P.c.ink.copy(alpha = if (i < p.current) 0.8f else 0.58f), modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
private fun RegistrationNote(r: Registration) {
    val text = when (r) {
        Registration.NotConfigured -> "이 빌드에는 푸시 설정이 없어 다른 폰과 연결할 수 없어요"
        is Registration.Failed -> "중계 서버에 연결하지 못했어요 · ${errorText(r.code)}"
        else -> return
    }
    Whisper(text, P.c.bad, action = if (r is Registration.Failed) "다시 시도" to { Hub.onNewFcmToken() } else null)
}

/** 내 위치 보내기와 콕 찌르기가 어떻게 됐는지, 이름 아래 한 줄로. */
@Composable
private fun Whispers(peer: Peer) {
    val shares by Hub.shareOut.collectAsStateWithLifecycle()
    val nudge = rememberNudge(peer)
    shares[peer.id]?.let { s ->
        val (text, color) = when (s) {
            ShareOut.Locating -> "내 위치를 찾고 있어요" to P.c.ink
            ShareOut.Sending -> "내 위치를 보내고 있어요" to P.c.ink
            is ShareOut.Sent -> "‘${s.note.label}’를 위치와 함께 보냈어요" to P.c.good
            is ShareOut.NoLocation -> when (s.reason) {
                NoFix.PERMISSION -> "위치 권한이 없어요. 설정 → 권한 점검에서 허용해 주세요"
                NoFix.LOCATION_OFF -> "폰의 위치(GPS)가 꺼져 있어요. 켜고 다시 해 주세요"
                NoFix.NO_FIX -> "지금 위치를 잡지 못했어요. 창가나 밖에서 다시 해 주세요"
            } to P.c.bad
            is ShareOut.Failed -> "위치를 보내지 못했어요 · ${errorText(s.code)}" to P.c.bad
        }
        // Same words again, without going through the sheet; a missing permission needs settings instead.
        val retry = when (s) {
            is ShareOut.NoLocation -> s.note.takeIf { s.reason != NoFix.PERMISSION }
            is ShareOut.Failed -> s.note
            else -> null
        }
        Whisper(text, color, action = retry?.let { n -> "다시 보내기" to { Hub.shareLocation(peer.id, n) } },
            onClose = if (s.busy) null else { { Hub.dismissShareOut(peer.id) } })
    }
    nudge.line?.let { (text, bad) -> Whisper(text, if (bad) P.c.bad else P.c.good) }
}

@Composable
private fun Whisper(text: String, color: Color, action: Pair<String, () -> Unit>? = null, onClose: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Words(text, style = MaterialTheme.typography.titleSmall, color = color, modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite })
        if (action != null) QuietButton(action.first, onClick = action.second)
        if (onClose != null) IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "닫기", tint = P.c.ink.copy(alpha = 0.8f), modifier = Modifier.size(20.dp)) }
    }
}

// ---- 벨과 그 아래 ---------------------------------------------------------------------------

/** 벨 아래의 글. 평소에는 '울리기', 요청이 가 있는 동안에는 멈추는 단추가 된다. */
@Composable
private fun BellAction(peer: Peer, out: Outgoing?) {
    val touch = LocalHapticFeedback.current
    val active = out?.active == true && out.kind == RequestKind.RING
    if (active) {
        val since = remember(out!!.reqId) { SystemClock.elapsedRealtime() }
        PillButton(
            when { out.stopping -> "멈추는 중"; out.ring == RingState.RINGING -> "그만 울리기"; else -> "취소" },
            Modifier.semantics { contentDescription = "울리기 멈추기" }, enabled = !out.stopping,
        ) {
            // '울리기'를 두 번 두드린 손이 바로 취소로 이어지지 않게 한다.
            if (SystemClock.elapsedRealtime() - since > 600) Hub.stopRing(peer.id)
        }
    } else Box(
        Modifier.clip(RoundedCornerShape(20.dp)).clickable(role = Role.Button) {
            touch.performHapticFeedback(HapticFeedbackType.LongPress)
            Hub.ring(peer.id)
        }.semantics { contentDescription = "${peer.name} 폰 울리기" }.heightIn(min = 56.dp).padding(horizontal = 40.dp),
        contentAlignment = Alignment.Center,
    ) { Text("울리기", style = MaterialTheme.typography.headlineMedium, color = P.c.ink) }
}

@Composable
private fun Actions(peer: Peer, out: Outgoing?) {
    val shares by Hub.shareOut.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf(false) }
    val locating = out?.kind == RequestKind.LOCATE && out.active
    val sharing = shares[peer.id]?.busy == true
    val nudge = rememberNudge(peer)
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.Top) {
        Action(if (locating) "묻는 중" else "위치 보기", Icons.Rounded.LocationOn, !locating, "${peer.name}님 위치를 한 번 물어봐요", Modifier.weight(1f)) { Hub.locate(peer.id) }
        Action(if (sharing) "보내는 중" else "내 위치 보내기", Icons.Rounded.NearMe, !sharing, "내 위치를 한마디와 함께 보내요", Modifier.weight(1f)) { sheet = true }
        Action("콕 찌르기", Icons.Rounded.TouchApp, nudge.enabled, "짧은 진동과 소리로 ${peer.name}님을 불러요", Modifier.weight(1f), onRefused = nudge.explain) { Hub.nudge(peer.id) }
    }
    if (sheet) ShareSheet(peer.name, onDismiss = { sheet = false }) { note -> sheet = false; Hub.shareLocation(peer.id, note) }
}

@Composable
private fun Action(text: String, icon: ImageVector, enabled: Boolean, hint: String, modifier: Modifier, onRefused: (() -> Unit)? = null, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp))
            .clickable(enabled = enabled || onRefused != null, role = Role.Button, onClickLabel = hint) { if (enabled) onClick() else onRefused?.invoke() }
            .alpha(if (enabled) 1f else 0.5f).heightIn(min = 52.dp).padding(vertical = 6.dp, horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(icon, null, tint = P.c.ink, modifier = Modifier.size(22.dp))
        Words(text, style = MaterialTheme.typography.labelMedium, color = P.c.ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 3.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareSheet(name: String, onDismiss: () -> Unit, onPick: (ShareNote) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = P.c.sheet) {
        Column(Modifier.padding(horizontal = EDGE).padding(bottom = 28.dp)) {
            Text("내 위치 보내기", style = MaterialTheme.typography.headlineSmall, color = P.c.ink)
            Words("지금 위치를 한 번 잡아 ${name}님에게 한마디와 함께 보내요. ${name}님 폰 화면과 기록에 남아요.",
                style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft, modifier = Modifier.padding(top = 6.dp, bottom = 10.dp))
            ShareNote.pickable.forEach { note -> ListRow(note.label, onClick = { onPick(note) }) { Chevron() } }
        }
    }
}

// ---- 탁자 아래로 펼쳐 보는 것 -----------------------------------------------------------------

@Composable
private fun Panels(peer: Peer, out: Outgoing?, near: NearbyState) {
    val now = System.currentTimeMillis()
    val sharedAll by Hub.store.shared.collectAsStateWithLifecycle()
    AnimatedVisibility(near.shown, enter = fadeIn(), exit = fadeOut()) { NearbyDetails(peer, near) }
    val asked = out?.result?.takeIf { out.kind == RequestKind.LOCATE }
    // Days later "잘 도착했어요" says nothing any more; 기록 still has it.
    val sent = sharedAll[peer.id]?.takeIf { now - it.receivedAt < SHARED_CARD_MS }
    // The newer of "what I asked for" and "what they sent on their own" is the one worth showing.
    when {
        asked != null && (sent == null || asked.fixAt >= sent.fixAt) ->
            Place(asked.reqId, asked.lat, asked.lng, asked.accuracyM, asked.fixAt, "${peer.name}님은 여기 있어요", peer.name)
        sent != null -> Place("shared:${sent.receivedAt}", sent.lat, sent.lng, sent.accuracyM, sent.fixAt,
            "${peer.name}님: ${sent.note.label}", peer.name, onClose = { Hub.store.dismissShared(peer.id) })
    }
}

/** 탁자에 펼친 지도와 그 자리의 이름. */
@Composable
private fun Place(key: String, lat: Double, lng: Double, accuracyM: Float, fixAt: Long, title: String, name: String, onClose: (() -> Unit)? = null) {
    val context = LocalContext.current
    var address by remember(key) { mutableStateOf<String?>(null) }
    LaunchedEffect(key) {
        address = withContext(Dispatchers.IO) {
            runCatching {
                @Suppress("DEPRECATION")
                Geocoder(context, Locale.KOREA).getFromLocation(lat, lng, 1)?.firstOrNull()?.getAddressLine(0)
            }.getOrNull()
        }
    }
    Column(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 24.dp)) {
        MiniMap(lat, lng, accuracyM, Modifier.fillMaxWidth().height(230.dp))
        Row(Modifier.padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.headlineSmall, color = P.c.ink, modifier = Modifier.weight(1f).semantics { heading() })
            if (onClose != null) IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "지도 닫기", tint = P.c.ink) }
        }
        Text(address ?: String.format(Locale.US, "%.5f, %.5f", lat, lng), style = MaterialTheme.typography.bodyLarge, color = P.c.ink, modifier = Modifier.padding(top = 4.dp))
        // A low-battery last location can be an hour old: how old it is matters as much as where.
        val now by produceState(System.currentTimeMillis(), fixAt) {
            while (true) { delay(60_000); value = System.currentTimeMillis() }
        }
        Text(fixAge(fixAt, now), style = MaterialTheme.typography.titleSmall, color = if (now - fixAt > STALE_FIX_MS) P.c.warn else P.c.good, modifier = Modifier.padding(top = 8.dp))
        Text("${clockTime(fixAt, now)} 기준 · 오차 약 ${accuracyM.toInt()}m", style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
        PillButton("지도 앱에서 길찾기", Modifier.fillMaxWidth().padding(top = 18.dp), icon = Icons.Rounded.Directions) {
            val uri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(name)})")
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                .onFailure { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=$lat,$lng"))) }
        }
    }
}
