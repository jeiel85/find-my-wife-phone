package io.github.jeiel85.findmywifephone.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.SouthEast
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jeiel85.findmywifephone.BuildConfig
import io.github.jeiel85.findmywifephone.data.Peer
import io.github.jeiel85.findmywifephone.nearby.Closeness
import io.github.jeiel85.findmywifephone.nearby.NearbyPermissions
import io.github.jeiel85.findmywifephone.nearby.NearbyReading
import io.github.jeiel85.findmywifephone.nearby.NearbyScanner
import io.github.jeiel85.findmywifephone.nearby.Trend

/** Debug builds only: DemoActivity shows the gauge with a fixed reading (no Bluetooth needed). */
object NearbyDebug { var reading: NearbyReading? = null }

/** 거리를 보여 줄 수 없을 때, 왜인지와 무엇을 하면 되는지. */
internal class NearbyNeed(val title: String, val detail: String?, val action: String? = null, val run: () -> Unit = {})

/**
 * 가까이 찾기의 지금. 방(숨은 자리로 다가가며 밝아진다)과 벽의 눈금, 아래쪽 설명이 모두 이 하나를 본다.
 * [warmth]는 신호가 없으면 -1.
 */
internal class NearbyState(val shown: Boolean, val reading: NearbyReading = NearbyReading(), val need: NearbyNeed? = null) {
    val warmth get() = if (shown && need == null && reading.heard && reading.closeness != Closeness.NONE) reading.warmth else -1f
}

/** While the other phone rings ([active]): listens for its Bluetooth beacon, or says what is missing for that. */
@Composable
internal fun rememberNearby(peer: Peer?, active: Boolean): NearbyState {
    if (peer == null || !active) return NearbyState(false)
    val context = LocalContext.current
    val tick = rememberResumeTick()
    var refresh by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh++ }
    val permitted = remember(tick, refresh) { NearbyPermissions.granted(context) }
    val btOn = remember(tick, refresh) { NearbyPermissions.bluetoothOn(context) }
    val needsLocation = remember(tick, refresh) { NearbyPermissions.locationServicesNeeded(context) }
    val preview = NearbyDebug.reading.takeIf { BuildConfig.DEBUG }
    return when {
        preview != null -> NearbyState(true, preview)
        peer.status?.beacon == false -> NearbyState(true, need = NearbyNeed("거리는 알 수 없어요",
            "${peer.name}님 폰이 블루투스 신호를 보내지 못하고 있어요. 꺼져 있거나 권한이 없을 수 있어요. 소리를 따라가 보세요."))
        !permitted -> NearbyState(true, need = NearbyNeed("얼마나 가까운지도 볼 수 있어요", "근처 기기 권한을 허용하면 블루투스로 거리를 어림해요.", "허용하기") {
            ask.launch(NearbyPermissions.required)
        })
        !btOn -> NearbyState(true, need = NearbyNeed("블루투스를 켜면 거리를 볼 수 있어요", null, "블루투스 설정") {
            context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
        })
        needsLocation -> NearbyState(true, need = NearbyNeed("위치를 켜면 거리를 볼 수 있어요", "Android 11 이하에서는 블루투스 검색에 위치 서비스가 켜져 있어야 해요.", "위치 설정") {
            context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        })
        else -> live(peer)
    }
}

@Composable
private fun live(peer: Peer): NearbyState {
    val context = LocalContext.current
    val scanner = remember(peer.id) { NearbyScanner(context.applicationContext, peer.pairKey) }
    // Scan only while the gauge is actually visible: Home or screen-off keeps the composition
    // alive, so disposal alone would leave Bluetooth scanning in the background (D-8).
    val owner = LocalLifecycleOwner.current
    DisposableEffect(scanner, owner) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_START -> scanner.start()
                Lifecycle.Event.ON_STOP -> scanner.stop()
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(observer) // replays ON_START when already visible
        onDispose {
            owner.lifecycle.removeObserver(observer)
            scanner.stop()
        }
    }
    val r by scanner.reading.collectAsStateWithLifecycle()
    val failure by scanner.failure.collectAsStateWithLifecycle()
    return NearbyState(true, r, failure?.let { NearbyNeed(it, "소리를 따라가 보세요.") })
}

/** 걸음 아래의 눈금 한 줄. */
@Composable
internal fun NearLine(near: NearbyState, modifier: Modifier = Modifier) {
    near.need?.let { n ->
        Row(modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled = n.action != null, role = Role.Button, onClick = n.run).heightIn(min = 44.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.BluetoothSearching, null, tint = P.c.ink.copy(alpha = 0.8f), modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(n.title, style = MaterialTheme.typography.labelMedium, color = P.c.ink.copy(alpha = 0.86f), modifier = Modifier.weight(1f, fill = false))
            if (n.action != null) Text("  ${n.action}", style = MaterialTheme.typography.titleSmall, color = P.c.accent)
        }
        return
    }
    val r = near.reading
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(if (r.heard) r.closeness.label else "신호를 찾고 있어요", style = MaterialTheme.typography.titleLarge, color = if (r.closeness == Closeness.RIGHT_HERE) P.c.accent else P.c.ink,
                modifier = Modifier.weight(1f))
            if (r.heard && r.trend != Trend.STEADY && r.closeness != Closeness.NONE) {
                val warmer = r.trend == Trend.WARMER
                Icon(if (warmer) Icons.Rounded.NorthEast else Icons.Rounded.SouthEast, null, tint = if (warmer) P.c.accent else P.c.cool, modifier = Modifier.size(16.dp))
                Text(if (warmer) " 가까워져요" else " 멀어져요", style = MaterialTheme.typography.titleSmall, color = if (warmer) P.c.accent else P.c.cool)
            }
        }
        Gauge(r, Modifier.padding(top = 4.dp))
    }
}

/** 차가운 쪽(달빛)에서 뜨거운 쪽(등불)으로. */
@Composable
private fun Gauge(r: NearbyReading, modifier: Modifier = Modifier) {
    val warmth by animateFloatAsState(r.warmth, tween(600), label = "warmth")
    BoxWithConstraints(modifier.fillMaxWidth().height(18.dp).semantics { contentDescription = "가까운 정도 ${(r.warmth * 100).toInt()}%" }) {
        Box(Modifier.fillMaxWidth().height(5.dp).align(Alignment.Center).clip(CircleShape)
            .background(Brush.horizontalGradient(listOf(P.c.cool.copy(alpha = 0.55f), P.c.warn, P.c.accent, P.c.bad))))
        val dot = 18.dp
        Box(Modifier.offset(x = (maxWidth - dot) * warmth).size(dot).clip(CircleShape).background(if (r.heard) P.c.ink else P.c.inkSoft)
            .border(3.dp, P.c.wall, CircleShape))
    }
}

/** 탁자 아래의 설명: 무엇을 해 보면 되는지. */
@Composable
internal fun NearbyDetails(peer: Peer, near: NearbyState) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 20.dp)) {
        SectionTitle("가까이 찾기", Modifier)
        val n = near.need
        if (n != null) {
            Words(n.title, style = MaterialTheme.typography.titleLarge, color = P.c.ink)
            if (n.detail != null) Words(n.detail, style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft, modifier = Modifier.padding(top = 4.dp))
            if (n.action != null) PillButton(n.action, Modifier.padding(top = 14.dp), height = 48.dp, onClick = n.run)
            return@Column
        }
        val r = near.reading
        Words(if (r.heard) r.closeness.hint else "몇 초 걸릴 수 있어요", style = MaterialTheme.typography.titleLarge, color = P.c.ink)
        Words(when {
            !r.heard || r.closeness == Closeness.NONE -> "폰을 들고 천천히 방을 옮겨 다녀 보세요."
            r.trend == Trend.WARMER -> "가까워지고 있어요. 그대로 가 보세요."
            r.trend == Trend.COLDER -> "멀어지고 있어요. 돌아서 보세요."
            else -> "그대로예요. 다른 방향으로 움직여 보세요."
        }, style = MaterialTheme.typography.bodyMedium, color = P.c.ink, modifier = Modifier.padding(top = 4.dp))
        Words("${peer.name}님 폰의 블루투스 세기로 어림잡은 거리라 벽이나 쿠션에 따라 달라질 수 있어요.", style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft,
            modifier = Modifier.padding(top = 8.dp))
    }
}
