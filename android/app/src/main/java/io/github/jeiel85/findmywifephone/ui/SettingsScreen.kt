package io.github.jeiel85.findmywifephone.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.ViewAgenda
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jeiel85.findmywifephone.BuildConfig
import io.github.jeiel85.findmywifephone.core.BATTERY_CRITICAL_PCT
import io.github.jeiel85.findmywifephone.core.BATTERY_LOW_PCT
import io.github.jeiel85.findmywifephone.core.BatteryWatch
import io.github.jeiel85.findmywifephone.core.Clock
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.core.LocationPolicy
import io.github.jeiel85.findmywifephone.core.PeerStatus
import io.github.jeiel85.findmywifephone.core.Registration
import io.github.jeiel85.findmywifephone.data.LEAD_LENGTHS
import io.github.jeiel85.findmywifephone.data.Peer
import io.github.jeiel85.findmywifephone.data.RING_LENGTHS
import io.github.jeiel85.findmywifephone.data.ThemeMode
import io.github.jeiel85.findmywifephone.net.RelayResult
import io.github.jeiel85.findmywifephone.quick.QuickTile
import io.github.jeiel85.findmywifephone.quick.RingWidget
import io.github.jeiel85.findmywifephone.quick.Shortcuts
import io.github.jeiel85.findmywifephone.ring.Flash
import io.github.jeiel85.findmywifephone.ring.RingService
import java.util.Calendar
import kotlinx.coroutines.launch

private val LOCATION_CHOICES = listOf(
    Triple(LocationPolicy.AUTO, "알리고 10초 뒤 보내기", "그사이 거절할 수 있어요. 폰을 잃어버렸을 때도 찾을 수 있어요."),
    Triple(LocationPolicy.ASK, "내가 허용할 때만 보내기", "1분 안에 허용하지 않으면 보내지 않아요."),
    Triple(LocationPolicy.OFF, "보내지 않기", "위치 요청은 모두 거절돼요."),
)

/** Everything the owner can change, grouped by what it is about. */
@Composable
fun SettingsScreen(onBack: () -> Unit, onPair: () -> Unit, onHistory: () -> Unit) {
    val settings by Hub.store.settings.collectAsStateWithLifecycle()
    val peers by Hub.store.peers.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var snoozeSheet by remember { mutableStateOf(false) }
    var locationSheet by remember { mutableStateOf(false) }
    var editName by remember { mutableStateOf(false) }
    var unpair by remember { mutableStateOf<Peer?>(null) }
    var removeRelay by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf(false) }
    var removeError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val registration by Hub.registration.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val tick = rememberResumeTick() // permissions, location switch and checks change while we are away
    fun open(url: String) = context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    Wall { Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).safeDrawingPadding().padding(horizontal = 20.dp)) {
        ScreenTitle("설정", onBack)
        ThisPhone(settings.myName, peers.size, settings.snoozeUntil, onEdit = { editName = true })

        Group("받는 요청") {
            ListRow("요청 받지 않기",
                if (settings.snoozeUntil > now) snoozeLabel(settings.snoozeUntil) else "꺼짐 · 요청을 받는 중",
                Icons.Rounded.Bedtime, P.c.warn, onClick = { snoozeSheet = true }) { Chevron() }
            ListRow("위치 요청에 응답하는 방법", LOCATION_CHOICES.first { it.first == settings.locationPolicy }.second,
                Icons.Rounded.LocationOn, P.c.cool, onClick = { locationSheet = true }) { Chevron() }
        }
        Note("어떤 방법이든 위치를 보낼 때마다 알림이 뜨고 기록에 남아요.")

        Group("가족에게 알리기") {
            ToggleRow("배터리가 부족하면 알리기", "$BATTERY_LOW_PCT% 아래로 떨어지면 한 번 알려요. 꺼지기 전에 울리거나 위치를 확인할 수 있게요",
                Icons.Rounded.BatteryAlert, P.c.bad, settings.batteryWarn) { on ->
                Hub.store.updateSettings { it.copy(batteryWarn = on) }
            }
            if (settings.batteryWarn) {
                ToggleRow("마지막 위치도 함께 보내기",
                    if (settings.locationPolicy == LocationPolicy.AUTO)
                        "$BATTERY_LOW_PCT%와 $BATTERY_CRITICAL_PCT%에서 지금 위치를 한 번씩 함께 보내요. 보낼 때마다 알림이 떠요"
                    else "위치 응답 방법이 \u2018알리고 10초 뒤 보내기\u2019일 때만 보내요. 지금은 배터리 숫자만 알려요",
                    Icons.Rounded.LocationOn, P.c.cool, settings.batteryLocation) { on ->
                    Hub.store.updateSettings { it.copy(batteryLocation = on) }
                }
            }
        }
        if (settings.batteryWarn) BatteryNotes(settings, tick)

        if (peers.isNotEmpty()) {
            Group("바로 울리기") {
                if (RingWidget.canPin(context)) {
                    ListRow("홈 화면에 울리기 위젯 놓기", "한 번 누르면 고른 가족의 폰이 울려요",
                        Icons.Rounded.Widgets, P.c.accent, onClick = { RingWidget.pin(context) }) { Chevron() }
                }
                if (Shortcuts.canPin(context)) {
                    peers.forEach { p ->
                        ListRow("홈 화면에 \u2018${p.name} 폰 울리기\u2019 추가", "앱을 열지 않고 아이콘 한 번으로 울려요",
                            Icons.Rounded.PhoneAndroid, P.c.accent, onClick = { Shortcuts.pinRing(context, p) }) { Chevron() }
                    }
                }
                if (QuickTile.canRequest()) {
                    ListRow("빠른 설정에 타일 추가", "화면 위에서 쓸어내려 어느 앱에서든 울려요",
                        Icons.Rounded.ViewAgenda, P.c.cool, onClick = { QuickTile.request(context) }) { Chevron() }
                }
            }
            if (remember(tick, peers) { Hub.store.shortcutSyncFailed }) {
                Note("홈 화면 런처가 바로가기 변경을 받아 주지 않았어요. 길게 눌러 보이는 이름이 옛것이면 앱을 다시 열어 주세요.")
            }
            Note("앱 아이콘을 길게 눌러도 울리기와 위치 보기가 바로 나와요." +
                if (QuickTile.canRequest()) "" else " 빠른 설정의 연필 버튼을 눌러 \u2018폰 울리기\u2019 타일을 끌어다 놓을 수도 있어요.")
        }

        val lead = RingService.leadOf(context, settings)
        val hasFlash = remember { Flash.exists(context) }
        val hasVibrator = remember { RingService.canVibrate(context) }
        if (hasFlash || hasVibrator) {
            Group("소리가 나기 전") {
                val lengths = LEAD_LENGTHS.map { it to if (it == 0) "안 함" else "${it}초" }
                if (hasFlash) {
                    ListRow("번쩍임", "플래시가 2초마다 번쩍번쩍해요", Icons.Rounded.FlashlightOn, P.c.warn)
                    Choices(lengths, selected = settings.leadFlashSec, modifier = Modifier.padding(bottom = 10.dp)) { sec ->
                        Hub.store.updateSettings { it.copy(leadFlashSec = sec) }
                    }
                }
                if (hasVibrator) {
                    ListRow("진동", if (lead.flashes) "계속 번쩍이면서 소리 없이 진동해요" else "소리 없이 먼저 진동해요", Icons.Rounded.Vibration, P.c.cool)
                    Choices(lengths, selected = settings.leadVibrateSec, modifier = Modifier.padding(bottom = 10.dp)) { sec ->
                        Hub.store.updateSettings { it.copy(leadVibrateSec = sec) }
                    }
                }
            }
            Note("지금 순서는 ${leadWords(lead)}예요. " + if (lead.stretched) "거절할 시간 ${RingService.COUNTDOWN_SEC}초를 채우려고 마지막 단계를 늘렸어요."
                else "소리가 나기 전 ${RingService.COUNTDOWN_SEC}초는 거절할 수 있게 늘 남겨 둬요.")
        }

        Group("소리가 날 때") {
            ListRow("울리는 시간", "‘찾았어요’를 누르지 않으면 이만큼 울리고 멈춰요", Icons.Rounded.Timer, P.c.accent)
            Choices(
                RING_LENGTHS.map { it to if (it < 60) "${it}초" else "${it / 60}분" },
                selected = settings.ringSeconds,
                modifier = Modifier.padding(bottom = 10.dp),
            ) { sec -> Hub.store.updateSettings { it.copy(ringSeconds = sec) } }
            ToggleRow("진동도 함께", "소리와 같이 진동해요", Icons.Rounded.Vibration, P.c.cool, settings.ringVibrate) { on ->
                Hub.store.updateSettings { it.copy(ringVibrate = on) }
            }
            ToggleRow("플래시도 함께", "울리는 동안 깜빡이지 않고 켜 둬요. 쿠션 밑에서도 빛이 새어 나와요", Icons.Rounded.FlashlightOn, P.c.warn, settings.ringFlash) { on ->
                Hub.store.updateSettings { it.copy(ringFlash = on) }
            }
            val ringing by RingService.ui.collectAsStateWithLifecycle()
            ListRow("내 폰 울려 보기", (if (lead.flashes || lead.vibrates) "고른 순서를 ${RingService.TEST_STEP_SEC}초씩 해 보고, " else "") +
                "실제 요청처럼 ${RingService.TEST_SEC}초 동안 울려요. 무음·방해 금지에서도 울리는지 확인해 보세요.",
                Icons.Rounded.NotificationsActive, P.c.accent)
            PillButton(if (ringing?.test == true) "울리는 중" else "울려 보기", Modifier.fillMaxWidth().padding(bottom = 10.dp), enabled = ringing == null,
                container = P.c.soft(P.c.accent), content = P.c.accent, height = 50.dp) { RingService.test(context) }
        }

        Group("가족") {
            if (peers.isEmpty()) ListRow("아직 연결된 가족이 없어요", "QR로 한 번만 연결하면 돼요", Icons.Rounded.PhoneAndroid, P.c.inkSoft)
            peers.forEach { p ->
                ListRow(p.name, "${p.model.ifBlank { "기기" }} · ${relativeTime(p.pairedAt)} 연결", Icons.Rounded.PhoneAndroid, P.c.accent) {
                    QuietButton("연결 해제", color = P.c.bad) { unpair = p }
                }
            }
            ListRow("새 기기 연결", null, Icons.Rounded.Add, P.c.good, onClick = onPair) { Chevron() }
        }

        Group("확실히 울리게 하는 설정") {
            if (Clock.skewed()) ClockRow(Clock.offsetMs()) {
                runCatching { context.startActivity(Intent(android.provider.Settings.ACTION_DATE_SETTINGS)) }
            }
            PermissionList(settings.locationPolicy)
        }

        Group("화면") {
            Text("밝기", style = MaterialTheme.typography.titleMedium, color = P.c.ink, modifier = Modifier.padding(top = 10.dp, bottom = 8.dp))
            Choices(
                listOf(ThemeMode.SYSTEM to "시스템 따라", ThemeMode.LIGHT to "밝게", ThemeMode.DARK to "어둡게"),
                selected = settings.theme,
                modifier = Modifier.padding(bottom = 10.dp),
            ) { mode -> Hub.store.updateSettings { it.copy(theme = mode) } }
        }

        Group("업데이트") { UpdateSection(settings) }

        Group("기록과 정보") {
            ListRow("기록", "누가 언제 울리고 위치를 확인했는지", Icons.AutoMirrored.Rounded.ReceiptLong, P.c.ink, onClick = onHistory) { Chevron() }
            ListRow("개인정보와 보안", "중계 서버가 알 수 있는 것과 없는 것", Icons.Rounded.Security, P.c.cool,
                onClick = { open("https://jeiel85.github.io/find-my-wife-phone/#privacy") }) { Chevron() }
            ListRow("오픈소스 · GitHub", "버전 ${BuildConfig.VERSION_NAME} · MIT 라이선스", Icons.Rounded.Code, P.c.ink,
                onClick = { open("https://github.com/jeiel85/find-my-wife-phone") }) { Chevron() }
            val pending = remember(registration, removing) { Hub.removalPending() }
            if (registration == Registration.Removed && pending) {
                // Pairs are gone already; only the relay's copy is left. Tapping retries the delete.
                ListRow("서버에서 아직 지우지 못했어요", removeError ?: "인터넷에 연결되면 앱을 열 때 다시 지워요. 눌러서 지금 다시 시도할 수 있어요",
                    Icons.Rounded.DeleteForever, P.c.bad, onClick = {
                        if (!removing) {
                            removing = true
                            scope.launch {
                                removeError = (Hub.removeFromRelay() as? RelayResult.Fail)?.let { "지우지 못했어요 · ${errorText(it.code)}" }
                                removing = false
                            }
                        }
                    }) { Chevron() }
            } else if (registration == Registration.Removed) {
                ListRow("서버에서 이 폰을 지웠어요", "다시 쓰려면 새 기기 연결로 QR을 주고받으세요", Icons.Rounded.DeleteForever, P.c.inkSoft)
            } else if (registration != Registration.NotConfigured) {
                ListRow("서버에서 이 폰 지우기", removeError ?: "앱을 지우기 전에 누르면 중계 서버에 남은 기기 ID·푸시 토큰·연결이 모두 지워져요",
                    Icons.Rounded.DeleteForever, P.c.bad, onClick = { removeRelay = true }) { Chevron() }
            }
        }
        Spacer(Modifier.height(40.dp))
    } }

    if (snoozeSheet) SnoozeSheet(onDismiss = { snoozeSheet = false })
    if (locationSheet) LocationSheet(settings.locationPolicy, onDismiss = { locationSheet = false })
    if (editName) NameDialog(settings.myName, onDismiss = { editName = false })
    if (removeRelay) {
        AlertDialog(
            onDismissRequest = { if (!removing) removeRelay = false },
            title = { Text("서버에서 이 폰을 지울까요?") },
            text = {
                Text(
                    (if (peers.isEmpty()) "" else "연결된 가족(${peers.joinToString { it.name }})과의 연결도 모두 해제돼요. ") +
                        "중계 서버에서 이 폰의 기기 ID, 푸시 토큰, 연결 정보를 지우고, 다시 연결하기 전까지 서버에 등록하지 않아요. " +
                        "인터넷이 끊겨 서버에서 바로 지우지 못하면 다음에 앱을 열 때 다시 지워요. " +
                        "폰에 남은 기록은 그대로예요.",
                )
            },
            confirmButton = {
                TextButton(enabled = !removing, onClick = {
                    removing = true
                    scope.launch {
                        val r = Hub.removeFromRelay()
                        removing = false
                        removeRelay = false
                        removeError = (r as? RelayResult.Fail)?.let { "지우지 못했어요 · ${errorText(it.code)}" }
                    }
                }) { Text(if (removing) "지우는 중" else "지우기", color = P.c.bad) }
            },
            dismissButton = { TextButton(enabled = !removing, onClick = { removeRelay = false }) { Text("취소") } },
        )
    }
    unpair?.let { p ->
        AlertDialog(
            onDismissRequest = { unpair = null },
            title = { Text("${p.name}님과 연결을 해제할까요?") },
            text = { Text("서로 폰을 울리거나 위치를 확인할 수 없게 돼요. 다시 쓰려면 QR로 다시 연결해야 해요.") },
            confirmButton = { TextButton(onClick = { Hub.unpair(p.id); unpair = null }) { Text("해제", color = P.c.bad) } },
            dismissButton = { TextButton(onClick = { unpair = null }) { Text("취소") } },
        )
    }
}

// ---- this phone ------------------------------------------------------------------------------

/** 맨 위의 이름표: 가족에게 이 폰이 어떻게 보이는지. */
@Composable
private fun ThisPhone(name: String, familyCount: Int, snoozeUntil: Long, onEdit: () -> Unit) {
    val registration by Hub.registration.collectAsStateWithLifecycle()
    val snoozed = snoozeUntil > System.currentTimeMillis()
    Row(Modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(26.dp)).background(P.c.sheet).clickable(onClickLabel = "이름 바꾸기", role = Role.Button, onClick = onEdit).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically) {
        BuddyBadge(if (snoozed) Mood.SLEEP else Mood.PEEK, P.c.soft(if (snoozed) P.c.warn else P.c.coral), 64.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name.ifBlank { "이름 없음" }, style = MaterialTheme.typography.headlineSmall, color = P.c.ink, modifier = Modifier.weight(1f, fill = false))
            Icon(Icons.Rounded.Edit, "이름 바꾸기", tint = P.c.inkSoft, modifier = Modifier.padding(start = 10.dp).size(20.dp))
        }
        Text("${Hub.deviceLabel()} · 버전 ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft)
        val link = when (registration) {
            Registration.Ready -> "푸시 연결됨" to P.c.good
            Registration.Working -> "푸시 연결 중" to P.c.inkSoft
            Registration.NotConfigured -> "푸시 설정 없음" to P.c.bad
            is Registration.Failed -> "푸시 연결 안 됨" to P.c.bad
            Registration.Removed -> "서버에서 지움" to P.c.inkSoft
        }
        Text(buildAnnotatedString {
            withStyle(SpanStyle(color = if (snoozed) P.c.warn else P.c.good)) { append(if (snoozed) "받지 않는 중" else "요청 받는 중") }
            append("  ·  ")
            append(if (familyCount == 0) "연결 전" else "가족 ${familyCount}명")
            append("  ·  ")
            withStyle(SpanStyle(color = link.second)) { append(link.first) }
        }, style = MaterialTheme.typography.labelMedium, color = P.c.inkSoft, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

// ---- building blocks -------------------------------------------------------------------------

@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    SectionTitle(title)
    Card { content() }
}

/**
 * This phone's clock is off from the relay's by [offsetMs] (relay minus phone). Requests between two
 * v0.3.6+ apps are judged on corrected time, but an older peer stamps or checks with its own clock.
 */
@Composable
private fun ClockRow(offsetMs: Long, onClick: () -> Unit) {
    val minutes = maxOf(1L, kotlin.math.abs(offsetMs) / 60_000)
    val off = if (offsetMs > 0) "${minutes}분 느려요" else "${minutes}분 빨라요"
    ListRow("이 폰 시계가 $off", "옛 버전 앱과 주고받는 찾기 요청이 늦게 온 것으로 무시될 수 있어요. 눌러서 날짜와 시간을 자동으로 맞추세요",
        Icons.Rounded.Schedule, P.c.bad, onClick = onClick) { Chevron() }
}

/**
 * Under "가족에게 알리기": why the last location would not go along right now, and whether this
 * phone's checks have been running late (Doze) — both silent otherwise until the day it matters.
 */
@Composable
private fun BatteryNotes(settings: io.github.jeiel85.findmywifephone.data.Settings, tick: Int) {
    val now = System.currentTimeMillis()
    val block = remember(tick, settings) { Hub.lastLocationBlock() }
    val reason = when (block) {
        Hub.LastLocationBlock.SNOOZED -> "요청 받지 않기 중이라"
        Hub.LastLocationBlock.PERMISSION -> "위치 권한이 ‘항상 허용’이 아니라"
        Hub.LastLocationBlock.LOCATION_OFF -> "폰의 위치(GPS)가 꺼져 있어서"
        else -> null // OFF and POLICY: the switch and its subtitle already say so
    }
    if (reason != null) WarnNote("지금은 마지막 위치를 보낼 수 없어요 · $reason 배터리 숫자만 알려요")

    val (gap, gapAt) = remember(tick) { Hub.store.batteryLongestGap }
    val missedAt = remember(tick) { Hub.store.batteryMissedCriticalAt }
    val late = gap >= BatteryWatch.LATE_GAP_MS && now - gapAt < BatteryWatch.DIAGNOSTIC_KEEP_MS
    val missed = missedAt > 0 && now - missedAt < BatteryWatch.DIAGNOSTIC_KEEP_MS
    if (late || missed) {
        val exempt = remember(tick) {
            Hub.context.getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(Hub.context.packageName)
        }
        val what = if (missed) "지난번에는 $BATTERY_CRITICAL_PCT% 알림을 보내기 전에 폰이 꺼졌어요"
            else "절전 때문에 배터리 확인이 최대 ${gapText(gap)} 늦어졌어요"
        WarnNote(if (exempt) "$what. 앱 정보 → 배터리에서 ‘제한 없음’인지, 삼성 폰이면 ‘절전 예외 앱’에 포너디가 있는지 봐 주세요"
            else "$what. 아래 권한 점검에서 ‘배터리 최적화 제외’를 허용하면 더 자주 확인해요")
    }
}

private fun gapText(ms: Long): String = if (ms >= 2 * 3_600_000) "${ms / 3_600_000}시간" else "${ms / 60_000}분"

@Composable
private fun WarnNote(text: String) =
    Words(text, style = MaterialTheme.typography.labelMedium, color = P.c.warn, modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp))

@Composable
private fun Note(text: String) =
    Words(text, style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft, modifier = Modifier.padding(start = 6.dp, end = 6.dp, top = 8.dp))

// ---- sheets and dialogs ------------------------------------------------------------------------

@Composable
private fun NameDialog(current: String, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("가족에게 보이는 이름") },
        text = {
            OutlinedTextField(name, { name = it.take(20) }, singleLine = true, shape = RoundedCornerShape(14.dp),
                placeholder = { Text("예: 아내, 남편, 엄마") })
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                Hub.store.updateSettings { it.copy(myName = name.trim()) }
                Hub.broadcastStatus()
                onDismiss()
            }) { Text("저장") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("취소") } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LocationSheet(current: LocationPolicy, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = P.c.sheet) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("위치 요청에 응답하는 방법", style = MaterialTheme.typography.headlineSmall, color = P.c.ink)
            Spacer(Modifier.height(6.dp))
            Words("가족이 ‘위치 보기’를 눌렀을 때 이 폰이 어떻게 할지 정해요.", style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft)
            Spacer(Modifier.height(12.dp))
            LOCATION_CHOICES.forEach { (policy, title, sub) ->
                ListRow(title, sub, onClick = {
                    Hub.store.updateSettings { it.copy(locationPolicy = policy) }
                    Hub.broadcastStatus()
                    onDismiss()
                }) {
                    RadioButton(selected = current == policy, onClick = null,
                        colors = RadioButtonDefaults.colors(selectedColor = P.c.accent))
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnoozeSheet(onDismiss: () -> Unit) {
    val settings by Hub.store.settings.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    fun set(until: Long) {
        Hub.store.updateSettings { it.copy(snoozeUntil = until) }
        Hub.broadcastStatus()
        onDismiss()
    }
    val tomorrow8 = Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, if (get(Calendar.HOUR_OF_DAY) < 8) 0 else 1)
        set(Calendar.HOUR_OF_DAY, 8); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = P.c.sheet) {
        Column(Modifier.padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("요청 받지 않기", style = MaterialTheme.typography.headlineSmall, color = P.c.ink)
            Spacer(Modifier.height(6.dp))
            Words("이 시간 동안은 가족이 '울리기'나 '위치 보기'를 눌러도 소리를 내거나 위치를 보내지 않아요. 상대 화면에도 받지 않는 중이라고 보여요.",
                style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft)
            Spacer(Modifier.height(12.dp))
            listOf(
                "30분" to now + 30 * 60_000L,
                "1시간" to now + 3_600_000L,
                "3시간" to now + 3 * 3_600_000L,
                "내일 아침 8시까지" to tomorrow8,
                "직접 끌 때까지" to PeerStatus.FOREVER,
            ).forEach { (label, until) -> ListRow(label, onClick = { set(until) }) }
            if (settings.snoozeUntil > now) {
                Spacer(Modifier.height(8.dp))
                PillButton("다시 요청 받기", Modifier.fillMaxWidth()) { set(0) }
            }
        }
    }
}
