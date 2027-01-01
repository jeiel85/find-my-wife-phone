package io.github.jeiel85.findmywifephone.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jeiel85.findmywifephone.R
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.data.Direction
import io.github.jeiel85.findmywifephone.data.HistoryEntry
import io.github.jeiel85.findmywifephone.data.Kind

/** 누가 언제 무엇을 했는지. 줄마다 그때의 방을 작게 걸어 둔다. */
@Composable
fun HistoryScreen(onBack: () -> Unit) {
    val entries by Hub.history.entries.collectAsStateWithLifecycle()
    var filter by rememberSaveable { mutableIntStateOf(0) }
    val shown = when (filter) {
        1 -> entries.filter { it.direction == Direction.IN }
        2 -> entries.filter { it.direction == Direction.OUT }
        else -> entries
    }
    Wall {
        LazyColumn(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
            item {
                ScreenTitle("기록", onBack)
                Words("누가 내 폰을 울리거나 위치를 확인했는지 모두 여기 남아요. 받은 요청 기록은 지울 수 없어요.",
                    style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft, modifier = Modifier.padding(top = 2.dp))
                Choices(listOf(0 to "전체", 1 to "받은 요청", 2 to "보낸 요청"), filter, Modifier.padding(top = 10.dp, bottom = 12.dp)) { filter = it }
            }
            if (shown.isEmpty()) item { CenterNote("아직 기록이 없어요", "폰을 울리거나 위치를 확인하면 여기에 남아요.") }
            items(shown, key = { it.reqId + it.direction }) { HistoryRow(it) }
            item { Spacer(Modifier.navigationBarsPadding().height(32.dp)) }
        }
    }
}

@Composable
private fun HistoryRow(e: HistoryEntry) {
    val context = LocalContext.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .then(if (e.lat != null && e.lng != null) Modifier.clickable(onClickLabel = "지도에서 보기") {
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${e.lat},${e.lng}?q=${e.lat},${e.lng}"))) }
            } else Modifier)
            .padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(58.dp).clip(RoundedCornerShape(15.dp))) {
            Image(painterResource(roomOf(e)), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        }
        Spacer(Modifier.width(15.dp))
        Column(Modifier.weight(1f)) {
            Text(headline(e), style = MaterialTheme.typography.titleMedium, color = P.c.ink)
            Text(outcomeText(e), style = MaterialTheme.typography.labelMedium, color = outcomeColor(e), modifier = Modifier.padding(top = 1.dp))
            Text(clockTime(e.at), style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft)
        }
    }
}

/** 그 일이 끝났을 때의 방: 찾았으면 등이 켜져 있고, 답이 없었으면 어둡다. */
private fun roomOf(e: HistoryEntry): Int = when {
    e.outcome == "found" || e.outcome == "paired" -> R.drawable.past_found
    e.outcome == "shared" || e.outcome == "asking" -> R.drawable.past_located
    e.outcome in setOf("ringing", "timeout", "stopped") -> R.drawable.past_rang
    e.outcome == "snoozed" -> R.drawable.past_snoozed
    else -> R.drawable.past_quiet
}

private fun headline(e: HistoryEntry): String = when (e.kind) {
    Kind.RING -> if (e.direction == Direction.IN) "${e.peerName}님이 내 폰을 울렸어요" else "${e.peerName}님 폰을 울렸어요"
    Kind.LOCATE -> if (e.direction == Direction.IN) "${e.peerName}님이 내 위치를 요청했어요" else "${e.peerName}님 위치를 요청했어요"
    Kind.PAIR -> "${e.peerName}님과 연결"
    Kind.UNPAIR -> "${e.peerName}님과 연결 해제"
    Kind.SHARE -> if (e.direction == Direction.IN) "${e.peerName}님이 위치를 보냈어요" else "${e.peerName}님에게 내 위치를 보냈어요"
    Kind.BATTERY -> if (e.direction == Direction.IN) "${e.peerName}님 폰 배터리가 부족해요" else "${e.peerName}님에게 배터리 부족을 알렸어요"
}

private fun outcomeText(e: HistoryEntry): String = when {
    e.outcome == "shared" && e.kind == Kind.BATTERY ->
        if (e.direction == Direction.IN) "마지막 위치를 받았어요 (눌러서 보기)" else "마지막 위치를 함께 보냈어요 (눌러서 보기)"
    e.outcome == "shared" && e.kind == Kind.SHARE ->
        if (e.direction == Direction.IN) "위치를 받았어요 (눌러서 보기)" else "보냈어요 (눌러서 보기)"
    e.outcome == "shared" -> if (e.direction == Direction.IN) "위치를 보냈어요 (눌러서 보기)" else "위치를 받았어요 (눌러서 보기)"
    e.outcome.startsWith("failed:") -> "보내지 못함 · ${errorText(e.outcome.removePrefix("failed:"))}"
    else -> when (e.outcome) {
        "sent" -> "보냄"
        "received" -> "받음"
        "late" -> "늦게 도착해서 무시했어요"
        "no_response" -> "응답 없음"
        "countdown" -> "확인 대기"
        "asking" -> "허용 대기"
        "ringing" -> "울렸어요"
        "found" -> "찾았어요"
        "declined" -> "거절"
        "snoozed" -> "요청 받지 않기 중"
        "stopped" -> "중간에 멈춤"
        "timeout" -> "울리는 시간이 다 돼서 멈춤" // the length set then (1, 2 or 5 min) is not recorded
        "busy" -> "다른 요청 처리 중"
        "off" -> "위치 공유 꺼짐"
        "unavailable" -> "위치를 가져올 수 없음"
        "paired" -> "연결됨"
        "unpaired" -> "해제됨"
        else -> "오류"
    }
}

@Composable
private fun outcomeColor(e: HistoryEntry): Color = when (e.outcome) {
    "found", "shared", "paired" -> P.c.good
    "declined", "no_response", "error", "unavailable" -> P.c.bad
    "snoozed" -> P.c.warn
    else -> if (e.outcome.startsWith("failed:")) P.c.bad else P.c.inkSoft
}
