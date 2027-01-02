package io.github.jeiel85.findmywifephone.ui

import android.content.Intent
import android.location.Geocoder
import android.net.Uri
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private val EDGE = 20.dp

/**
 * 첫 화면. 가운데 둥근 단추 하나가 울리기이고, 그 뒤에서 내다보는 폰의 표정이 지금 무슨 일인지 말한다.
 * 나머지 할 일은 아래 카드 셋. 물어본 위치가 도착하면 그 답인 지도가 단추보다 먼저 나온다.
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
    val scroll = rememberScrollState()
    val located = out?.kind == RequestKind.LOCATE && out.result != null
    // 다른 일을 보느라 내려가 있었어도, 답이 오면 지도가 있는 위로 돌아온다.
    LaunchedEffect(located) { if (located) scroll.animateScrollTo(0) }

    val head: @Composable () -> Unit = {
        TopLine(settings.snoozeUntil, onStatus = { snoozeSheet = true }, onHistory = onHistory, onSettings = onSettings)
        if (peers.size > 1 && peer != null) PeerTabs(peers, peer.id) { selected = it }
        if (peer == null) NoPeer() else PeerHeader(peer, out)
        RegistrationNote(registration)
        if (peer != null) Whispers(peer)
    }
    val below: @Composable () -> Unit = {
        if (peer != null) {
            if (out != null && !located) StatusCard(out, near)
            Actions(peer, out)
        }
    }

    Wall {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val full = maxHeight
            if (maxWidth > maxHeight) {
                // 눕힌 화면: 단추는 왼쪽에, 글과 카드는 오른쪽에.
                val d = minOf(full * 0.46f, maxWidth * 0.3f).coerceAtLeast(132.dp)
                Row(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                    Box(Modifier.weight(0.42f).fillMaxHeight().verticalScroll(rememberScrollState()).heightIn(min = full * 0.86f), contentAlignment = Alignment.Center) {
                        RingStage(peer, out, d, onPair)
                    }
                    Column(Modifier.weight(0.58f).fillMaxHeight().verticalScroll(scroll).padding(horizontal = EDGE), horizontalAlignment = Alignment.CenterHorizontally) {
                        head()
                        Spacer(Modifier.height(18.dp))
                        if (peer != null && located) Panels(peer, out, near)
                        below()
                        if (peer != null && !located) { Spacer(Modifier.height(14.dp)); Panels(peer, out, near) }
                        Spacer(Modifier.height(20.dp))
                    }
                }
            } else {
                val busy = out != null
                val d = (full * if (busy) 0.225f else 0.27f).coerceIn(140.dp, if (busy) 250.dp else 290.dp)
                Column(Modifier.fillMaxSize().verticalScroll(scroll), horizontalAlignment = Alignment.CenterHorizontally) {
                    Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().heightIn(min = full).statusBarsPadding().navigationBarsPadding().padding(horizontal = EDGE),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        head()
                        if (peer != null && located) { Spacer(Modifier.height(16.dp)); Panels(peer, out, near) }
                        Spacer(Modifier.weight(1f).heightIn(min = 14.dp))
                        RingStage(peer, out, d, onPair)
                        Spacer(Modifier.weight(1f).heightIn(min = 20.dp))
                        below()
                        Spacer(Modifier.height(18.dp))
                    }
                    if (peer != null && !located) Column(Modifier.widthIn(max = 560.dp).fillMaxWidth().navigationBarsPadding().padding(horizontal = EDGE)) { Panels(peer, out, near) }
                }
            }
        }
    }
    if (snoozeSheet) SnoozeSheet(onDismiss = { snoozeSheet = false })
}

// ---- 위쪽 ------------------------------------------------------------------------------------

@Composable
private fun TopLine(snoozeUntil: Long, onStatus: () -> Unit, onHistory: () -> Unit, onSettings: () -> Unit) {
    val snoozed = snoozeUntil > System.currentTimeMillis()
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).padding(end = 6.dp)) {
            Row(
                Modifier.clip(CircleShape).background(P.c.sheet).clickable(role = Role.Button, onClickLabel = "요청 받지 않기 정하기", onClick = onStatus)
                    .heightIn(min = 48.dp).padding(start = 14.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (snoozed) Icon(Icons.Rounded.Bedtime, null, tint = P.c.warn, modifier = Modifier.size(17.dp))
                else Box(Modifier.size(9.dp).clip(CircleShape).background(P.c.good))
                Spacer(Modifier.width(8.dp))
                Words(if (snoozed) "내 폰은 받지 않는 중 · ${snoozeLabel(snoozeUntil)}" else "내 폰은 요청 받는 중", style = MaterialTheme.typography.labelMedium, color = P.c.ink)
            }
        }
        IconButton(onClick = onHistory) { Icon(Icons.Rounded.History, "기록", tint = P.c.ink) }
        IconButton(onClick = onSettings) { Icon(Icons.Rounded.Settings, "설정", tint = P.c.ink) }
    }
}

@Composable
private fun PeerTabs(peers: List<Peer>, selected: String, onPick: (String) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(top = 10.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        peers.forEach { p ->
            val on = p.id == selected
            Box(Modifier.clip(CircleShape).background(if (on) P.c.accent else P.c.sheet).selectable(on, role = Role.Tab) { onPick(p.id) }
                .heightIn(min = 48.dp).padding(horizontal = 20.dp), contentAlignment = Alignment.Center) {
                Text(p.name, style = MaterialTheme.typography.titleSmall, color = if (!on) P.c.inkSoft else if (P.c.dark) P.c.wall else Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun NoPeer() {
    Words("가족 폰을 연결해 주세요", style = MaterialTheme.typography.headlineMedium, color = P.c.ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 18.dp).semantics { heading() })
    Words("한쪽 폰에서 QR을 띄우고 다른 폰으로 스캔하면 끝이에요. 그다음부터는 한 번 누르면 가족 폰이 울려요.",
        style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
}

/** 평소에는 누구의 폰인지, 요청이 있으면 지금 무슨 일이 일어나는지. */
@Composable
private fun PeerHeader(peer: Peer, out: Outgoing?) {
    val now = System.currentTimeMillis()
    if (out == null) {
        val st = peer.status
        Text(peer.name, style = MaterialTheme.typography.headlineLarge, color = P.c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 16.dp).semantics { heading() })
        val parts = listOfNotNull("응답 ${relativeTime(peer.seenAt)}", st?.battery?.takeIf { it >= 0 }?.let { "배터리 $it%" + if (st.charging) " 충전 중" else "" })
        val low = st != null && st.battery in 0..15 && !st.charging
        Words(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = if (low) P.c.bad else P.c.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        if (st?.snoozed(now) == true) Words("지금은 요청을 받지 않아요 · ${snoozeLabel(st.snoozeUntil)}", style = MaterialTheme.typography.titleSmall, color = P.c.warn,
            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        if (st != null && st.appVersion < BuildConfig.VERSION_CODE) {
            // Older phones miss newer fixes (e.g. 0.3.1 and below ring on when the stop overtakes the ring).
            Words("${peer.name}님 폰의 포너디가 옛 버전(${if (st.appVersion > 0) versionName(st.appVersion) else "0.3.4 이하"})이에요. 업데이트를 권해요",
                style = MaterialTheme.typography.bodySmall, color = P.c.warn, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        }
        return
    }
    val words = say(out, peer.name)
    Box(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        AnimatedContent(words, Modifier.fillMaxWidth().padding(horizontal = if (out.active) 0.dp else 44.dp),
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(140)) }, label = "words") { w ->
            Column(Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
                Words(w.title, style = MaterialTheme.typography.headlineMedium, color = if (w.bad) P.c.bad else P.c.ink, textAlign = TextAlign.Center)
                if (w.detail != null) Words(w.detail, style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
            }
        }
        if (!out.active) IconButton(onClick = { Hub.dismissOutgoing(peer.id) }, Modifier.align(Alignment.TopEnd)) { Icon(Icons.Rounded.Close, "닫기", tint = P.c.inkSoft) }
    }
}

// ---- 단추와 폰 -------------------------------------------------------------------------------

/** 둥근 단추와 그 뒤에서 내다보는 폰. 상대 폰이 정말 울리는 동안에만 고리가 퍼진다. */
@Composable
private fun RingStage(peer: Peer?, out: Outgoing?, d: Dp, onPair: () -> Unit) {
    val touch = LocalHapticFeedback.current
    val mood = if (peer?.status?.snoozed(System.currentTimeMillis()) == true && out == null) Mood.SLEEP else moodOf(out)
    // 위치를 묻는 동안에도 울릴 수 있다. 단추가 멈추기로 바뀌는 것은 이미 울리기를 보냈을 때뿐이다.
    val ringing = out?.active == true && out.kind == RequestKind.RING
    val width = d * 0.58f
    val peek by animateDpAsState(d * when (mood) { Mood.RING, Mood.FOUND -> 0.78f; Mood.SORRY, Mood.SLEEP -> 0.66f; else -> 0.74f },
        spring(0.55f, Spring.StiffnessLow), label = "peek")
    Box(Modifier.fillMaxWidth().height(d * 1.86f), contentAlignment = Alignment.BottomCenter) {
        if (mood == Mood.RING) Ripples(Modifier.size(d))
        Buddy(mood, width, Modifier.align(Alignment.TopCenter).offset(y = d * 0.86f - peek), tilt = if (mood == Mood.RING) 5f else -4f)
        if (peer == null) BigButton(d, "연결하기", Icons.Rounded.QrCodeScanner, "가족 폰 연결하기", onClick = onPair)
        else if (ringing) {
            val since = remember(out!!.reqId) { SystemClock.elapsedRealtime() }
            BigButton(d, when { out.stopping -> "멈추는 중"; out.ring == RingState.RINGING -> "그만 울리기"; else -> "취소" },
                if (out.ring == RingState.RINGING) Icons.Rounded.Stop else Icons.Rounded.Close, "울리기 멈추기", quiet = true, enabled = !out.stopping) {
                // '울리기'를 두 번 두드린 손이 바로 취소로 이어지지 않게 한다.
                if (SystemClock.elapsedRealtime() - since > 600) Hub.stopRing(peer.id)
            }
        } else BigButton(d, "울리기", Icons.Rounded.NotificationsActive, "${peer.name} 폰 울리기") {
            touch.performHapticFeedback(HapticFeedbackType.LongPress)
            Hub.ring(peer.id)
        }
    }
}

private val CoralButton = listOf(Color(0xFFFF7A6A), Color(0xFFF25A48), Color(0xFFE24534))
private val QuietButtonInk = listOf(Color(0xFF454B70), Color(0xFF2B2F4C), Color(0xFF1F2235))

@Composable
private fun BigButton(d: Dp, text: String, icon: ImageVector, description: String, quiet: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    val down by press.collectIsPressedAsState()
    val k by animateFloatAsState(if (down && enabled) 0.94f else 1f, spring(0.5f, Spring.StiffnessMedium), label = "press")
    val px = with(LocalDensity.current) { d.toPx() }
    val colors = if (quiet) QuietButtonInk else CoralButton
    val glow = if (quiet) Color(0xFF1F2235) else Color(0xFFE24534)
    Box(
        Modifier.size(d).graphicsLayer { scaleX = k; scaleY = k }
            .shadow(if (down) 6.dp else 16.dp, CircleShape, ambientColor = glow, spotColor = glow)
            .background(Brush.radialGradient(colors, Offset(px * 0.35f, px * 0.22f), px * 0.9f), CircleShape)
            .border(2.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.38f), Color.Transparent)), CircleShape)
            .clip(CircleShape)
            .clickable(press, ripple(color = Color.White), enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        // 동그라미 안이라 글자 크기 설정은 1.2배까지만 따른다. 이미 크다.
        val base = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(base.density, base.fontScale.coerceAtMost(1.2f))) {
            Column(Modifier.alpha(if (enabled) 1f else 0.6f), horizontalAlignment = Alignment.CenterHorizontally) {
                Icon(icon, null, tint = Color.White, modifier = Modifier.size(d * 0.24f))
                val size = d.value * if (text.length > 4) 0.115f else 0.138f
                Text(text, color = Color.White, maxLines = 1, style = MaterialTheme.typography.headlineMedium.copy(fontSize = size.sp, lineHeight = (size * 1.25f).sp), modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun Ripples(modifier: Modifier) {
    val color = P.c.coral
    val t = if (rememberCalm()) null else rememberInfiniteTransition(label = "ripple").animateFloat(0f, 1f, infiniteRepeatable(tween(2_400, easing = LinearEasing)), label = "ripple")
    Canvas(modifier) {
        for (i in 0..2) {
            val k = ((t?.value ?: 0.1f) + i / 3f) % 1f
            drawCircle(color.copy(alpha = 0.55f * (1 - k) * (1 - k)), size.width / 2 * (1.06f + 0.62f * k), style = Stroke(3.dp.toPx()))
        }
    }
}

// ---- 요청이 온 길 ------------------------------------------------------------------------------

/** 요청이 지나온 네 걸음과, 울리는 동안의 가까이 찾기. */
@Composable
private fun StatusCard(out: Outgoing, near: NearbyState) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(26.dp)).background(P.c.sheet).padding(18.dp)) {
        Steps(progress(out))
        if (near.shown) NearLine(near, Modifier.padding(top = 18.dp))
    }
}

@Composable
private fun Steps(p: Progress, modifier: Modifier = Modifier) {
    val now = p.steps[p.current]
    // 네 칸에 나눠 적는 짧은 말이라, 글자가 커져도 잘리지 않을 만큼만 키운다.
    val base = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(base.density, base.fontScale.coerceAtMost(1.2f))) { Row(modifier.fillMaxWidth().clearAndSetSemantics {
        contentDescription = "${p.steps.size}단계 중 ${p.current + 1}단계, $now" + if (p.failedAt != null) "에서 멈췄어요" else ""
    }, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        p.steps.forEachIndexed { i, label ->
            val color by animateColorAsState(when {
                p.failedAt == i -> P.c.bad
                i == p.current -> P.c.coral
                i < p.current -> P.c.coral.copy(alpha = 0.45f)
                else -> P.c.faint
            }, tween(400), label = "step")
            Column(Modifier.weight(1f)) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(color))
                Text(label, style = if (i == p.current) MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.ExtraBold) else MaterialTheme.typography.labelMedium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, color = if (i == p.current) P.c.bad else P.c.inkSoft, modifier = Modifier.padding(top = 7.dp))
            }
        }
    } }
}

// ---- 이름 아래 한 줄 ------------------------------------------------------------------------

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
    Row(Modifier.padding(top = 10.dp).clip(RoundedCornerShape(18.dp)).background(P.c.sheet).heightIn(min = 46.dp).padding(start = 16.dp, end = if (onClose == null) 16.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Words(text, style = MaterialTheme.typography.labelMedium, color = color, modifier = Modifier.weight(1f, fill = false).padding(vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite })
        if (action != null) QuietButton(action.first, onClick = action.second)
        if (onClose != null) IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, "닫기", tint = P.c.inkSoft, modifier = Modifier.size(20.dp)) }
    }
}

// ---- 카드 셋 ---------------------------------------------------------------------------------

@Composable
private fun Actions(peer: Peer, out: Outgoing?) {
    val shares by Hub.shareOut.collectAsStateWithLifecycle()
    var sheet by remember { mutableStateOf(false) }
    val locating = out?.kind == RequestKind.LOCATE && out.active
    val sharing = shares[peer.id]?.busy == true
    val nudge = rememberNudge(peer)
    val small = out != null
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Action(if (locating) "묻는 중" else "위치 보기", Icons.Rounded.LocationOn, P.c.cool, !locating, "${peer.name}님 위치를 한 번 물어봐요", small) { Hub.locate(peer.id) }
        Action(if (sharing) "보내는 중" else "내 위치 보내기", Icons.Rounded.NearMe, P.c.good, !sharing, "내 위치를 한마디와 함께 보내요", small) { sheet = true }
        Action("콕 찌르기", Icons.Rounded.TouchApp, P.c.warn, nudge.enabled, "짧은 진동과 소리로 ${peer.name}님을 불러요", small, onRefused = nudge.explain) { Hub.nudge(peer.id) }
    }
    if (sheet) ShareSheet(peer.name, onDismiss = { sheet = false }) { note -> sheet = false; Hub.shareLocation(peer.id, note) }
}

@Composable
private fun RowScope.Action(text: String, icon: ImageVector, tint: Color, enabled: Boolean, hint: String, small: Boolean, onRefused: (() -> Unit)? = null, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(26.dp)).background(P.c.sheet)
            .clickable(enabled = enabled || onRefused != null, role = Role.Button, onClickLabel = hint) { if (enabled) onClick() else onRefused?.invoke() }
            .alpha(if (enabled) 1f else 0.5f).padding(horizontal = 8.dp, vertical = if (small) 12.dp else 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconTile(icon, tint, if (small) 38.dp else 46.dp)
        Box(Modifier.weight(1f).heightIn(min = if (small) 34.dp else 42.dp).padding(top = 6.dp), contentAlignment = Alignment.Center) {
            Words(text, style = if (small) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleSmall.copy(lineHeight = 18.sp), color = P.c.ink, textAlign = TextAlign.Center)
        }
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

// ---- 아래로 펼쳐 보는 것 ----------------------------------------------------------------------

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

/** 지도와 그 자리의 이름. */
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
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).clip(RoundedCornerShape(26.dp)).background(P.c.sheet).padding(16.dp)) {
        MiniMap(lat, lng, accuracyM, Modifier.fillMaxWidth().height(190.dp))
        Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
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
        PillButton("지도 앱에서 길찾기", Modifier.fillMaxWidth().padding(top = 18.dp), icon = Icons.Rounded.Directions,
            container = P.c.accent, content = if (P.c.dark) P.c.wall else Color.White) {
            val uri = Uri.parse("geo:$lat,$lng?q=$lat,$lng(${Uri.encode(name)})")
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                .onFailure { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://maps.google.com/?q=$lat,$lng"))) }
        }
    }
}
