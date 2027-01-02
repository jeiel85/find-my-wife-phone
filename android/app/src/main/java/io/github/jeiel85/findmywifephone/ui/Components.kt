package io.github.jeiel85.findmywifephone.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 한글을 낱말 가운데서 끊지 않는 글. Android는 한글을 글자마다 끊을 수 있다고 보므로("있어 / 요"),
 * 낱말 안의 글자 사이를 보이지 않는 잇는 문자(U+2060)로 묶는다. 화면 읽기에는 원래 글을 넘긴다.
 */
@Composable
fun Words(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current, color: Color = Color.Unspecified, textAlign: TextAlign? = null) =
    // 가운데로 모은 글은 마지막 줄에 낱말 하나만 남지 않게 줄 길이를 고르게 나눈다.
    Text(remember(text) { tied(text) }, modifier.clearAndSetSemantics { this.text = AnnotatedString(text) }, color = color,
        style = if (textAlign == TextAlign.Center) style.copy(lineBreak = LineBreak.Heading) else style, textAlign = textAlign)

/** 열 글자가 넘는 덩어리(주소 같은 것)는 묶으면 화면을 넘칠 수 있어 그대로 둔다. */
internal fun tied(s: String): String = s.split(' ').joinToString(" ") { w ->
    if (w.length !in 2..10) w else buildString { w.forEachIndexed { i, c -> if (i > 0 && !c.isLowSurrogate() && w[i - 1] != '\n' && c != '\n') append('\u2060'); append(c) } }
}

/** 뒤로 가기와 화면 이름. */
@Composable
fun ScreenTitle(text: String, onBack: () -> Unit) {
    Row(Modifier.padding(top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "뒤로", tint = P.c.ink) }
        Spacer(Modifier.width(4.dp))
        Text(text, style = MaterialTheme.typography.headlineSmall, color = P.c.ink, modifier = Modifier.semantics { heading() })
    }
}

/** 화면에서 할 일 하나. 색을 채운 단추는 화면마다 하나만 둔다. */
@Composable
fun PillButton(
    text: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    container: Color = P.c.primary,
    content: Color = P.c.onPrimary,
    height: Dp = 56.dp,
    /** 울림 화면처럼 급한 곳의 큰 글자. */
    big: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .heightIn(min = height)
            .clip(RoundedCornerShape((height / 2).coerceAtMost(40.dp)))
            .background(if (enabled) container else container.copy(alpha = 0.35f))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 26.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        if (icon != null) {
            Icon(icon, null, tint = content, modifier = Modifier.size(21.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = content, textAlign = TextAlign.Center,
            style = if (!big) MaterialTheme.typography.labelLarge else if (height > 90.dp) MaterialTheme.typography.displaySmall else MaterialTheme.typography.headlineSmall)
    }
}

/** 두 번째로 할 일. 바탕 없이 글로만 둔다. */
@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, color: Color = P.c.accent, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(14.dp)).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = if (enabled) color else P.c.inkSoft, style = MaterialTheme.typography.titleSmall) }
}

/** 줄 끝의 작은 단추. */
@Composable
internal fun SmallButton(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    Spacer(Modifier.width(10.dp))
    PillButton(text, enabled = enabled, height = 42.dp, onClick = onClick)
}

/** 카드 위에 적은 묶음 이름. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier.padding(start = 6.dp, top = 26.dp, bottom = 9.dp).semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = P.c.inkSoft)
}

/** 흰 카드 한 장. 줄마다 위아래 여백이 있어 카드의 여백은 좁다. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(P.c.sheet).padding(horizontal = 16.dp, vertical = 6.dp), content = content)

/** 옅은 색 네모 안의 아이콘. */
@Composable
fun IconTile(icon: ImageVector, tint: Color, size: Dp = 40.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.34f)).background(P.c.soft(tint)), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = P.c.ink,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 56.dp)
            .padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            IconTile(icon, iconTint)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Words(title, style = MaterialTheme.typography.titleMedium, color = P.c.ink)
            if (subtitle != null) Words(subtitle, style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft, modifier = Modifier.padding(top = 1.dp))
        }
        trailing()
    }
}

@Composable
internal fun Chevron() = Icon(Icons.Rounded.ChevronRight, null, tint = P.c.inkSoft, modifier = Modifier.padding(start = 6.dp).size(22.dp))

@Composable
internal fun ToggleRow(title: String, subtitle: String, icon: ImageVector, tint: Color, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp).padding(vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, tint)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Words(title, style = MaterialTheme.typography.titleMedium, color = P.c.ink)
            Words(subtitle, style = MaterialTheme.typography.bodySmall, color = P.c.inkSoft, modifier = Modifier.padding(top = 1.dp))
        }
        Spacer(Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = null, colors = SwitchDefaults.colors(
            checkedTrackColor = P.c.good, checkedThumbColor = P.c.sheet, checkedBorderColor = P.c.good,
            uncheckedTrackColor = P.c.well, uncheckedThumbColor = P.c.inkSoft, uncheckedBorderColor = P.c.inkSoft))
    }
}

/** 하나만 고르는 줄. 고른 것이 홈 위로 떠오른다. */
@Composable
fun <T> Choices(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onSelect: (T) -> Unit) {
    Row(modifier.fillMaxWidth().height(IntrinsicSize.Min).clip(RoundedCornerShape(18.dp)).background(P.c.well).padding(4.dp).selectableGroup()) {
        options.forEach { (value, label) ->
            val on = value == selected
            val back by animateColorAsState(if (!on) P.c.sheet.copy(alpha = 0f) else if (P.c.dark) P.c.faint else P.c.sheet, label = "choice")
            Box(
                Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(back).selectable(on, role = Role.RadioButton) { onSelect(value) }
                    .heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Words(label, color = if (on) P.c.ink else P.c.inkSoft, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center) }
        }
    }
}

@Composable
fun CenterNote(title: String, body: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(vertical = 48.dp, horizontal = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Words(title, style = MaterialTheme.typography.titleLarge, color = P.c.ink, textAlign = TextAlign.Center)
        Spacer(Modifier.size(6.dp))
        Words(body, style = MaterialTheme.typography.bodyMedium, color = P.c.inkSoft, textAlign = TextAlign.Center)
    }
}

// ---- formatting --------------------------------------------------------------------------

fun relativeTime(at: Long, now: Long = System.currentTimeMillis()): String {
    val d = (now - at).coerceAtLeast(0)
    return when {
        at == 0L -> "아직 없음"
        d < 60_000 -> "방금"
        d < 3_600_000 -> "${d / 60_000}분 전"
        d < 86_400_000 -> "${d / 3_600_000}시간 전"
        else -> SimpleDateFormat("M월 d일", Locale.KOREA).format(Date(at))
    }
}

fun clockTime(at: Long, now: Long = System.currentTimeMillis()): String {
    val c = Calendar.getInstance().apply { timeInMillis = at }
    val today = Calendar.getInstance().apply { timeInMillis = now }
    val sameDay = c.get(Calendar.YEAR) == today.get(Calendar.YEAR) && c.get(Calendar.DAY_OF_YEAR) == today.get(Calendar.DAY_OF_YEAR)
    val time = SimpleDateFormat("a h:mm", Locale.KOREA).format(Date(at))
    return if (sameDay) time else SimpleDateFormat("M월 d일 ", Locale.KOREA).format(Date(at)) + time
}

fun snoozeLabel(until: Long): String =
    if (until == io.github.jeiel85.findmywifephone.core.PeerStatus.FOREVER) "직접 끌 때까지" else "${clockTime(until)}까지"
