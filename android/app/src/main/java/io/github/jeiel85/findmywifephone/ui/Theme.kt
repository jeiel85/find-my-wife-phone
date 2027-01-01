package io.github.jeiel85.findmywifephone.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.jeiel85.findmywifephone.R
import io.github.jeiel85.findmywifephone.core.Hub
import io.github.jeiel85.findmywifephone.data.ThemeMode

/*
 * 한 거실. 첫 화면과 울림 화면은 언제나 밤의 그 방이고(scene/), 나머지 화면은 같은 방의 벽이다.
 * '어둡게'는 달빛이 든 벽, '밝게'는 같은 창으로 해가 든 낮의 벽.
 */
@Immutable
data class Palette(
    val dark: Boolean,
    /** 벽의 밑색. 그림이 없어도 글자가 읽히는 기준이 된다. */
    val wall: Color,
    /** 시트와 대화상자. */
    val sheet: Color,
    val ink: Color,
    val inkSoft: Color,
    /** 나눔선, 꺼진 자리. */
    val faint: Color,
    val accent: Color,
    val primary: Color,
    val onPrimary: Color,
    val cool: Color,
    val good: Color,
    val warn: Color,
    val bad: Color,
)

/** 밤: 달빛 벽. 첫 화면과 울림 화면은 늘 이 색을 쓴다. */
val Night = Palette(
    dark = true,
    wall = Color(0xFF0B0F19),
    sheet = Color(0xFF1B1E2A),
    ink = Color(0xFFFFF4E4),
    inkSoft = Color(0xFFCFC6BA),
    faint = Color(0x2EFFF4E4),
    accent = Color(0xFFFFB46E),
    primary = Color(0xFFFFF1DC),
    onPrimary = Color(0xFF3A1C0C),
    cool = Color(0xFFAEC2FF),
    good = Color(0xFFFFD98A),
    warn = Color(0xFFFFC46A),
    bad = Color(0xFFFFA593),
)

/** 낮: 해가 든 벽. */
private val Day = Palette(
    dark = false,
    wall = Color(0xFFEFE6D8),
    sheet = Color(0xFFFBF6EC),
    ink = Color(0xFF2C1A10),
    inkSoft = Color(0xFF665242),
    faint = Color(0x242C1A10),
    accent = Color(0xFF9E3B18),
    primary = Color(0xFFBF4526),
    onPrimary = Color(0xFFFFFFFF),
    cool = Color(0xFF2E3F94),
    good = Color(0xFF2C6440),
    warn = Color(0xFF7D4B00),
    bad = Color(0xFFAB2418),
)

/** 아직 [AppTheme] 밖이라는 표시. 테마를 겹쳐 쓸 때 크기를 두 번 키우지 않으려고 둔다. */
private val Unset = Night.copy()
val LocalPalette = staticCompositionLocalOf { Unset }

object P {
    val c: Palette @Composable get() = LocalPalette.current
}

@OptIn(ExperimentalTextApi::class)
private fun weight(w: Int) = Font(R.font.ponerdi_sans, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))

/** Pretendard(OFL)에서 쓸 글자만 남긴 글꼴. 없는 글자는 시스템 글꼴이 대신한다. */
val Sans = FontFamily(weight(400), weight(500), weight(600), weight(700), weight(800))

private val Type = Typography().let { b ->
    fun TextStyle.of(size: Int, line: Int, w: Int, spacing: Float = -0.02f) = copy(
        fontFamily = Sans, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(w), letterSpacing = (size * spacing).sp,
        lineBreak = if (size >= 18) LineBreak.Heading else LineBreak.Paragraph)
    b.copy(
        displaySmall = b.displaySmall.of(32, 40, 800, -0.03f),
        headlineLarge = b.headlineLarge.of(30, 37, 800, -0.03f),
        headlineMedium = b.headlineMedium.of(25, 32, 800, -0.025f),
        headlineSmall = b.headlineSmall.of(21, 28, 700),
        titleLarge = b.titleLarge.of(18, 25, 700),
        titleMedium = b.titleMedium.of(16, 23, 600),
        titleSmall = b.titleSmall.of(15, 21, 700),
        bodyLarge = b.bodyLarge.of(16, 24, 500),
        bodyMedium = b.bodyMedium.of(15, 22, 500),
        bodySmall = b.bodySmall.of(13, 19, 500),
        labelLarge = b.labelLarge.of(16, 22, 700),
        labelMedium = b.labelMedium.of(13, 18, 600),
        labelSmall = b.labelSmall.of(12, 16, 600),
    )
}

/** The theme setting wins over the system's dark mode. */
@Composable
fun isAppDark(): Boolean {
    val settings by Hub.store.settings.collectAsStateWithLifecycle()
    return when (settings.theme) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
}

/** [night]: 설정과 상관없이 밤의 방으로 그린다(첫 화면, 울림 화면). */
@Composable
fun AppTheme(night: Boolean = false, content: @Composable () -> Unit) {
    val p = if (night || isAppDark()) Night else Day
    val scheme = (if (p.dark) darkColorScheme() else lightColorScheme()).copy(
        primary = p.accent, onPrimary = if (p.dark) p.onPrimary else Color.White, secondary = p.cool,
        background = p.wall, onBackground = p.ink, surface = p.sheet, onSurface = p.ink,
        surfaceVariant = p.sheet, onSurfaceVariant = p.inkSoft, outline = p.inkSoft, outlineVariant = p.faint,
        error = p.bad, surfaceContainerLow = p.sheet, surfaceContainer = p.sheet, surfaceContainerHigh = p.sheet, surfaceContainerHighest = p.sheet,
        surfaceTint = Color.Transparent,
    )
    // 태블릿은 멀리 두고 본다. 폰에서 정한 크기를 조금 키운다.
    val d = LocalDensity.current
    val far = LocalConfiguration.current.smallestScreenWidthDp >= 600 && LocalPalette.current === Unset
    CompositionLocalProvider(LocalPalette provides p, LocalDensity provides if (far) Density(d.density * 1.3f, d.fontScale) else d) {
        MaterialTheme(colorScheme = scheme, typography = Type, content = content)
    }
}

/** 그 방의 벽 앞에 놓인 화면. 글이 놓이는 곳이라 창의 빛은 낮춰 둔다. */
@Composable
fun Wall(content: @Composable () -> Unit) {
    val dark = P.c.dark
    Box(Modifier.fillMaxSize().background(P.c.wall)) {
        Image(painterResource(if (dark) R.drawable.wall_night else R.drawable.wall_day), null, Modifier.fillMaxSize(),
            contentScale = ContentScale.Crop, alignment = Alignment.TopStart)
        content()
    }
}

/** 탁자 아래로 이어지는 어두운 나무색. 장면 밑에 글이 더 이어질 때의 바탕. */
val TableShade = Color(0xFF140A06)
val tableFade: Brush get() = Brush.verticalGradient(listOf(Color.Transparent, TableShade))
