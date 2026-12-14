package com.prabhu.kaalam.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.core.view.WindowCompat
import com.prabhu.kaalam.R
import com.prabhu.kaalam.data.EventType
import com.prabhu.kaalam.security.Prefs

/** The six colour themes (Admin › Appearance). */
enum class Accent(val label: String, val primary: Long, val mid: Long, val dark: Long, val deep: Long, val light: Long) {
    TEAL("Teal", 0xFF0F6E78, 0xFF13838E, 0xFF0A4E56, 0xFF083E44, 0xFFE3F3F4),
    OCEAN("Ocean blue", 0xFF1F4FD1, 0xFF3A6CF0, 0xFF1A3FA6, 0xFF122C78, 0xFFE3EAFD),
    ROSE("Rose", 0xFFC2416B, 0xFFE0607F, 0xFF962B50, 0xFF6E1C3A, 0xFFFBE6EC),
    PURPLE("Royal purple", 0xFF6D42E0, 0xFF8B5CF6, 0xFF4E2BB0, 0xFF361C80, 0xFFEFE9FE),
    FOREST("Forest green", 0xFF1E7A4F, 0xFF2E9A66, 0xFF15593A, 0xFF0E3F29, 0xFFE2F4EA),
    SAFFRON("Saffron", 0xFFD9730D, 0xFFF08C24, 0xFFA65607, 0xFF7A3F05, 0xFFFDEEDC),
}

enum class Mode(val label: String) { SYSTEM("Same as phone"), LIGHT("Light"), DARK("Dark") }

/** Current theme. Reading these inside composables makes screens redraw when the theme changes. */
object ThemeState {
    var accent by mutableStateOf(Accent.TEAL)
    var mode by mutableStateOf(Mode.SYSTEM)
    var systemDark by mutableStateOf(false)
    val dark: Boolean get() = mode == Mode.DARK || (mode == Mode.SYSTEM && systemDark)

    fun load() {
        accent = runCatching { Accent.valueOf(Prefs.themeAccent) }.getOrDefault(Accent.TEAL)
        mode = runCatching { Mode.valueOf(Prefs.themeMode) }.getOrDefault(Mode.SYSTEM)
    }
}

object K {
    private val a get() = ThemeState.accent
    private val d get() = ThemeState.dark
    private fun c(l: Long) = Color(l)

    // Brand colour (from the chosen theme)
    val Teal: Color get() = if (d) lerp(c(a.primary), Color.White, 0.25f) else c(a.primary)
    /** Gradient colours (headers, lock screen) — the same in light and dark mode. */
    val GradTop: Color get() = c(a.mid)
    val GradBottom: Color get() = c(a.dark)
    val GradDeep: Color get() = c(a.deep)
    /** Strong text colour for headings. */
    val TealDark: Color get() = if (d) lerp(c(a.light), Color.White, 0.3f) else c(a.dark)
    val TealMid: Color get() = c(a.mid)
    val TealDeep: Color get() = c(a.deep)
    val TealLight: Color get() = if (d) lerp(c(0xFF1A2426), c(a.primary), 0.28f) else c(a.light)

    // Surfaces & text
    val Bg: Color get() = if (d) c(0xFF0E1516) else lerp(c(0xFFF2F7F8), c(a.light), 0.35f)
    val Card: Color get() = if (d) c(0xFF192325) else Color.White
    val CardAlt: Color get() = if (d) c(0xFF1F2B2D) else lerp(Color.White, c(a.light), 0.45f)
    val Ink: Color get() = if (d) c(0xFFE6F0F1) else c(0xFF0E2A2E)
    val Muted: Color get() = if (d) c(0xFF9DB2B6) else c(0xFF6B8287)
    val Faint: Color get() = if (d) c(0xFF6F8589) else c(0xFF9AB0B4)
    val Line: Color get() = if (d) c(0xFF2A3A3D) else c(0xFFE1EBEC)

    // Event colours
    val Coral = c(0xFFFF7A59)
    val CoralBg: Color get() = if (d) c(0xFF3A2520) else c(0xFFFFE9E2)
    val CoralInk: Color get() = if (d) c(0xFFFFA48C) else c(0xFFE05A36)
    val Purple = c(0xFF8B5CF6)
    val PurpleBg: Color get() = if (d) c(0xFF2A2342) else c(0xFFEFE9FE)
    val PurpleInk: Color get() = if (d) c(0xFFB9A0FF) else c(0xFF6D42E0)
    val Amber = c(0xFFF5A524)
    val AmberBg: Color get() = if (d) c(0xFF3A2E17) else c(0xFFFEF3DC)
    val AmberInk: Color get() = if (d) c(0xFFF7C46A) else c(0xFFB7791F)
    val Star = c(0xFFE0457B)
    val StarBg: Color get() = if (d) c(0xFF3A1F2A) else c(0xFFFDE4EE)
    val StarInk: Color get() = if (d) c(0xFFFF9EC0) else c(0xFFB8285A)
    val Green = c(0xFF1E9E57)
    val GreenBg: Color get() = if (d) c(0xFF173326) else c(0xFFDFF6E8)
    val WhatsApp = c(0xFF25D366)
    val Red = c(0xFFD9483B)
    val Gold = c(0xFFFFC857)
    val Blue = c(0xFF3B82F6)

    /** A soft tinted square behind icons, that also works in dark mode. */
    fun tint(color: Color): Color = if (d) lerp(c(0xFF192325), color, 0.25f) else lerp(Color.White, color, 0.15f)

    val avatarColors = listOf(
        c(0xFFFF7A59), c(0xFF8B5CF6), c(0xFFF5A524), c(0xFF14A3A0), c(0xFF3B82F6), c(0xFFEC4899), c(0xFF10B981), c(0xFF6366F1),
    )

    fun avatar(i: Int): Color = avatarColors[((i % avatarColors.size) + avatarColors.size) % avatarColors.size]
}

val HeaderBrush: Brush get() = Brush.linearGradient(listOf(K.GradTop, K.GradBottom))
val DeepBrush: Brush get() = Brush.linearGradient(listOf(K.GradTop, K.GradBottom, K.GradDeep))

fun EventType.color(): Color = when (this) {
    EventType.BIRTHDAY -> K.Coral
    EventType.ANNIVERSARY -> K.Purple
    EventType.CUSTOM -> K.Amber
    EventType.STAR -> K.Star
}

fun EventType.bg(): Color = when (this) {
    EventType.BIRTHDAY -> K.CoralBg
    EventType.ANNIVERSARY -> K.PurpleBg
    EventType.CUSTOM -> K.AmberBg
    EventType.STAR -> K.StarBg
}

fun EventType.ink(): Color = when (this) {
    EventType.BIRTHDAY -> K.CoralInk
    EventType.ANNIVERSARY -> K.PurpleInk
    EventType.CUSTOM -> K.AmberInk
    EventType.STAR -> K.StarInk
}

val Poppins = FontFamily(
    Font(R.font.poppins_regular, FontWeight.Normal),
    Font(R.font.poppins_medium, FontWeight.Medium),
    Font(R.font.poppins_bold, FontWeight.SemiBold),
    Font(R.font.poppins_bold, FontWeight.Bold),
)

private fun TextStyle.p() = copy(fontFamily = Poppins)

private val typography = Typography().let { t ->
    Typography(
        displayLarge = t.displayLarge.p(), displayMedium = t.displayMedium.p(), displaySmall = t.displaySmall.p(),
        headlineLarge = t.headlineLarge.p(), headlineMedium = t.headlineMedium.p(), headlineSmall = t.headlineSmall.p(),
        titleLarge = t.titleLarge.p(), titleMedium = t.titleMedium.p(), titleSmall = t.titleSmall.p(),
        bodyLarge = t.bodyLarge.p(), bodyMedium = t.bodyMedium.p(), bodySmall = t.bodySmall.p(),
        labelLarge = t.labelLarge.p(), labelMedium = t.labelMedium.p(), labelSmall = t.labelSmall.p(),
    )
}

@Composable
fun KaalamTheme(content: @Composable () -> Unit) {
    val sys = isSystemInDarkTheme()
    if (ThemeState.systemDark != sys) ThemeState.systemDark = sys
    val dark = ThemeState.dark
    val scheme = if (dark) darkColorScheme(
        primary = K.Teal, onPrimary = Color.White, primaryContainer = K.TealLight, onPrimaryContainer = K.TealDark,
        secondary = K.TealDark, secondaryContainer = K.TealLight, onSecondaryContainer = K.TealDark,
        background = K.Bg, onBackground = K.Ink, surface = K.Card, onSurface = K.Ink,
        surfaceVariant = K.TealLight, onSurfaceVariant = K.Muted,
        surfaceContainer = K.Card, surfaceContainerHigh = K.CardAlt, surfaceContainerHighest = K.CardAlt,
        surfaceContainerLow = K.Card, surfaceContainerLowest = K.Bg,
        outline = K.Line, outlineVariant = K.Line, error = K.Red,
    ) else lightColorScheme(
        primary = K.Teal, onPrimary = Color.White, primaryContainer = K.TealLight, onPrimaryContainer = K.TealDark,
        secondary = K.TealDark, secondaryContainer = K.TealLight, onSecondaryContainer = K.TealDark,
        background = K.Bg, onBackground = K.Ink, surface = K.Card, onSurface = K.Ink,
        surfaceVariant = K.TealLight, onSurfaceVariant = K.Muted,
        surfaceContainer = Color.White, surfaceContainerHigh = Color.White, surfaceContainerHighest = K.Bg,
        surfaceContainerLow = Color.White, surfaceContainerLowest = Color.White,
        outline = K.Line, outlineVariant = K.Line, error = K.Red,
    )
    MaterialTheme(colorScheme = scheme, typography = typography, content = content)
}

/** White status-bar icons over coloured headers / dark mode, dark icons over light screens. */
@Composable
fun StatusBarIcons(lightIcons: Boolean) {
    val view = LocalView.current
    val light = lightIcons || ThemeState.dark
    DisposableEffect(light) {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !light
        }
        onDispose { }
    }
}
