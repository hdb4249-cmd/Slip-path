package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import android.app.Activity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.example.R
import com.example.domain.Direction

val DisplayFontFamily = FontFamily(
    Font(R.font.space_grotesk, FontWeight.Normal),
    Font(R.font.space_grotesk, FontWeight.Medium),
    Font(R.font.space_grotesk, FontWeight.Bold)
)

val BodyFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold)
)

@Immutable
data class SlipPathPalette(
    val id: String,
    val name: String,
    val cost: Int,
    val isDark: Boolean,
    val background: Color,
    val surface: Color,
    val card: Color,
    val outline: Color,
    val onBackground: Color,
    val onMuted: Color,
    val primary: Color,
    val onPrimary: Color,
    val arrowUp: Color,
    val arrowRight: Color,
    val arrowDown: Color,
    val arrowLeft: Color,
    val tileInk: Color,
    val portalA: Color,
    val portalB: Color,
    val iceTint: Color,
    val danger: Color,
    val warning: Color,
    val warningText: Color,
    val success: Color
) {
    fun colorFor(direction: Direction): Color = when (direction) {
        Direction.UP -> arrowUp
        Direction.RIGHT -> arrowRight
        Direction.DOWN -> arrowDown
        Direction.LEFT -> arrowLeft
    }
}

object SlipPathPalettes {
    val ObsidianPulse = SlipPathPalette(
        id = "obsidian_pulse",
        name = "Obsidian Pulse",
        cost = 0,
        isDark = true,
        background = Color(0xFF0B0F17),
        surface = Color(0xFF131A26),
        card = Color(0xFF1A2333),
        outline = Color(0xFF2B3950),
        onBackground = Color(0xFFF1F5F9),
        onMuted = Color(0xFF94A3B8),
        primary = Color(0xFF2DD4BF),
        onPrimary = Color(0xFF042F2E),
        arrowUp = Color(0xFF2DD4BF),
        arrowRight = Color(0xFF38BDF8),
        arrowDown = Color(0xFFFBBF24),
        arrowLeft = Color(0xFFFB7185),
        tileInk = Color(0xFF0A1019),
        portalA = Color(0xFFC084FC),
        portalB = Color(0xFF22D3EE),
        iceTint = Color(0xFFBAE6FD),
        danger = Color(0xFFFB7185),
        warning = Color(0xFFFBBF24),
        warningText = Color(0xFFFCD34D),
        success = Color(0xFF34D399)
    )

    val WarmAlabaster = SlipPathPalette(
        id = "warm_alabaster",
        name = "Warm Alabaster",
        cost = 100,
        isDark = false,
        background = Color(0xFFF7F5F0),
        surface = Color(0xFFEDE9DF),
        card = Color(0xFFFFFFFF),
        outline = Color(0xFFD6CFC0),
        onBackground = Color(0xFF1E293B),
        onMuted = Color(0xFF475569),
        primary = Color(0xFF047857),
        onPrimary = Color(0xFFFFFFFF),
        arrowUp = Color(0xFF047857),
        arrowRight = Color(0xFF0369A1),
        arrowDown = Color(0xFFB45309),
        arrowLeft = Color(0xFF9A3412),
        tileInk = Color(0xFFFFFFFF),
        portalA = Color(0xFF7C3AED),
        portalB = Color(0xFF0E7490),
        iceTint = Color(0xFF0369A1),
        danger = Color(0xFFB91C1C),
        warning = Color(0xFFB45309),
        warningText = Color(0xFF92400E),
        success = Color(0xFF047857)
    )

    val MidnightSynth = SlipPathPalette(
        id = "midnight_synth",
        name = "Midnight Synth",
        cost = 180,
        isDark = true,
        background = Color(0xFF0E0C1D),
        surface = Color(0xFF171330),
        card = Color(0xFF211B42),
        outline = Color(0xFF372E69),
        onBackground = Color(0xFFF5F3FF),
        onMuted = Color(0xFFA5B4FC),
        primary = Color(0xFF22D3EE),
        onPrimary = Color(0xFF082F49),
        arrowUp = Color(0xFF22D3EE),
        arrowRight = Color(0xFFA78BFA),
        arrowDown = Color(0xFFA3E635),
        arrowLeft = Color(0xFFF472B6),
        tileInk = Color(0xFF0D0A1A),
        portalA = Color(0xFFE879F9),
        portalB = Color(0xFF38BDF8),
        iceTint = Color(0xFFE0F2FE),
        danger = Color(0xFFF472B6),
        warning = Color(0xFFFACC15),
        warningText = Color(0xFFFDE047),
        success = Color(0xFF4ADE80)
    )

    val MatchaPaper = SlipPathPalette(
        id = "matcha_paper",
        name = "Matcha Paper",
        cost = 240,
        isDark = false,
        background = Color(0xFFF4F1EA),
        surface = Color(0xFFE9E4D8),
        card = Color(0xFFFCFAF5),
        outline = Color(0xFFCEC7B7),
        onBackground = Color(0xFF1B2621),
        onMuted = Color(0xFF4A5A51),
        primary = Color(0xFF2D6A4F),
        onPrimary = Color(0xFFFFFFFF),
        arrowUp = Color(0xFF2D6A4F),
        arrowRight = Color(0xFF3D5A80),
        arrowDown = Color(0xFFB45309),
        arrowLeft = Color(0xFF9A3412),
        tileInk = Color(0xFFFFFFFF),
        portalA = Color(0xFF6D28D9),
        portalB = Color(0xFF0F766E),
        iceTint = Color(0xFF1D4ED8),
        danger = Color(0xFFB91C1C),
        warning = Color(0xFFB45309),
        warningText = Color(0xFF92400E),
        success = Color(0xFF2D6A4F)
    )

    val all: List<SlipPathPalette> = listOf(
        ObsidianPulse,
        WarmAlabaster,
        MidnightSynth,
        MatchaPaper
    )

    fun byId(id: String): SlipPathPalette = all.firstOrNull { it.id == id } ?: ObsidianPulse
}

val LocalSlipPathPalette = staticCompositionLocalOf { SlipPathPalettes.ObsidianPulse }

private val SlipPathTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontSize = 34.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.5).sp
    ),
    headlineSmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontSize = 22.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp
    ),
    titleMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontSize = 14.sp,
        fontWeight = FontWeight.Normal,
        lineHeight = 20.sp
    ),
    labelSmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.4.sp
    )
)

const val TabularNumerals = "tnum"

@Composable
fun SlipPathTheme(
    palette: SlipPathPalette,
    content: @Composable () -> Unit
) {
    val animSpec = tween<Color>(durationMillis = 420)
    val bg by animateColorAsState(palette.background, animSpec, label = "theme_bg")
    val surface by animateColorAsState(palette.surface, animSpec, label = "theme_surface")
    val card by animateColorAsState(palette.card, animSpec, label = "theme_card")
    val outline by animateColorAsState(palette.outline, animSpec, label = "theme_outline")
    val onBg by animateColorAsState(palette.onBackground, animSpec, label = "theme_on_bg")
    val onMuted by animateColorAsState(palette.onMuted, animSpec, label = "theme_on_muted")
    val primary by animateColorAsState(palette.primary, animSpec, label = "theme_primary")
    val onPrimary by animateColorAsState(palette.onPrimary, animSpec, label = "theme_on_primary")
    val arrowUp by animateColorAsState(palette.arrowUp, animSpec, label = "theme_up")
    val arrowRight by animateColorAsState(palette.arrowRight, animSpec, label = "theme_right")
    val arrowDown by animateColorAsState(palette.arrowDown, animSpec, label = "theme_down")
    val arrowLeft by animateColorAsState(palette.arrowLeft, animSpec, label = "theme_left")
    val portalA by animateColorAsState(palette.portalA, animSpec, label = "theme_pa")
    val portalB by animateColorAsState(palette.portalB, animSpec, label = "theme_pb")
    val iceTint by animateColorAsState(palette.iceTint, animSpec, label = "theme_ice")
    val danger by animateColorAsState(palette.danger, animSpec, label = "theme_danger")
    val warning by animateColorAsState(palette.warning, animSpec, label = "theme_warning")
    val warningText by animateColorAsState(palette.warningText, animSpec, label = "theme_warning_text")
    val success by animateColorAsState(palette.success, animSpec, label = "theme_success")
    val tileInk by animateColorAsState(palette.tileInk, animSpec, label = "theme_tile_ink")

    val smoothPalette = palette.copy(
        background = bg,
        surface = surface,
        card = card,
        outline = outline,
        onBackground = onBg,
        onMuted = onMuted,
        primary = primary,
        onPrimary = onPrimary,
        arrowUp = arrowUp,
        arrowRight = arrowRight,
        arrowDown = arrowDown,
        arrowLeft = arrowLeft,
        tileInk = tileInk,
        portalA = portalA,
        portalB = portalB,
        iceTint = iceTint,
        danger = danger,
        warning = warning,
        warningText = warningText,
        success = success
    )

    val colorScheme = if (smoothPalette.isDark) {
        darkColorScheme(
            primary = smoothPalette.primary,
            onPrimary = smoothPalette.onPrimary,
            background = smoothPalette.background,
            onBackground = smoothPalette.onBackground,
            surface = smoothPalette.surface,
            onSurface = smoothPalette.onBackground,
            surfaceVariant = smoothPalette.card,
            onSurfaceVariant = smoothPalette.onMuted,
            outline = smoothPalette.outline,
            error = smoothPalette.danger
        )
    } else {
        lightColorScheme(
            primary = smoothPalette.primary,
            onPrimary = smoothPalette.onPrimary,
            background = smoothPalette.background,
            onBackground = smoothPalette.onBackground,
            surface = smoothPalette.surface,
            onSurface = smoothPalette.onBackground,
            surfaceVariant = smoothPalette.card,
            onSurfaceVariant = smoothPalette.onMuted,
            outline = smoothPalette.outline,
            error = smoothPalette.danger
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !smoothPalette.isDark
            controller.isAppearanceLightNavigationBars = !smoothPalette.isDark
        }
    }

    CompositionLocalProvider(LocalSlipPathPalette provides smoothPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SlipPathTypography,
            content = content
        )
    }
}
