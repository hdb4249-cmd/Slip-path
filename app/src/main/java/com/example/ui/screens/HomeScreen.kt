package com.example.ui.screens

import android.view.View
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ads.AdManager
import com.example.ads.BannerAdSlot
import com.example.audio.ThemeMusicSynth
import com.example.ui.components.AmbientBackdrop
import com.example.ui.components.CoinPill
import com.example.ui.components.HudIconBadgeButton
import com.example.ui.components.rememberAnimationsEnabled
import com.example.ui.theme.LocalSlipPathPalette
import com.example.ui.viewmodel.SlipPathUiState
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(
    state: SlipPathUiState,
    adManager: AdManager,
    onPlayClassic: () -> Unit,
    onPlayDaily: () -> Unit,
    onPlayZen: () -> Unit,
    onOpenLevels: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenSettings: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleMusic: () -> Unit,
    onMotifTap: (View) -> Unit
) {
    val palette = LocalSlipPathPalette.current
    val view = LocalView.current
    val trackSpec = remember(state.progress.selectedThemeId) {
        ThemeMusicSynth.specFor(state.progress.selectedThemeId)
    }
    val hasResume = state.progress.savedClassicSession?.let {
        it.levelNumber == state.progress.currentClassicLevel && it.currentTiles.isNotEmpty()
    } == true

    AmbientBackdrop(intensity = 1f) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top HUD bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CoinPill(coins = state.progress.coins)

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudIconBadgeButton(
                        icon = if (state.progress.musicEnabled) Icons.Rounded.MusicNote else Icons.Rounded.MusicOff,
                        contentDescription = stringResource(R.string.toggle_music_cd),
                        tint = if (state.progress.musicEnabled) palette.primary else palette.onMuted,
                        onClick = onToggleMusic,
                        modifier = Modifier.testTag("home_music_toggle")
                    )
                    HudIconBadgeButton(
                        icon = if (state.progress.soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                        contentDescription = stringResource(R.string.toggle_sound_cd),
                        onClick = onToggleSound,
                        modifier = Modifier.testTag("home_sound_toggle")
                    )
                    HudIconBadgeButton(
                        icon = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        onClick = onOpenSettings,
                        modifier = Modifier.testTag("settings_button")
                    )
                }
            }

            // Scrollable center content for small phones, split-screen, & tablets
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                FloatingArrowMotif(
                    onTap = { onMotifTap(view) },
                    modifier = Modifier.size(152.dp)
                )

                Spacer(Modifier.height(14.dp))

                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 42.sp),
                    color = palette.onBackground
                )
                Text(
                    text = stringResource(R.string.home_subtitle),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 3.2.sp),
                    color = palette.primary
                )

                Spacer(Modifier.height(10.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 32.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(role = Role.Button, onClick = onOpenLevels)
                            .testTag("home_levels_chip"),
                        color = palette.card.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, palette.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = palette.warning,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.home_stars_count, state.progress.totalStars),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.onBackground
                            )
                            Icon(
                                imageVector = Icons.Rounded.GridView,
                                contentDescription = stringResource(R.string.home_levels_button),
                                tint = palette.onMuted,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }

                    // Active soundtrack pill — opens Themes drawer to preview moods
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 32.dp)
                            .clip(RoundedCornerShape(50))
                            .clickable(role = Role.Button, onClick = onOpenThemes),
                        color = palette.card.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, palette.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = if (state.progress.musicEnabled) Icons.Rounded.MusicNote else Icons.Rounded.MusicOff,
                                contentDescription = stringResource(R.string.toggle_music_cd),
                                tint = if (state.progress.musicEnabled) palette.primary else palette.onMuted,
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = trackSpec.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.onBackground
                            )
                        }
                    }
                }

                Spacer(Modifier.height(30.dp))

                // Primary PLAY / RESUME CTA gated by hydration to prevent cold-start Level 1 flash
                Button(
                    onClick = onPlayClassic,
                    enabled = state.isHydrated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp)
                        .testTag("play_classic_button"),
                    shape = RoundedCornerShape(22.dp),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 6.dp, pressedElevation = 1.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = palette.onPrimary
                    )
                ) {
                    if (!state.isHydrated) {
                        CircularProgressIndicator(
                            color = palette.onPrimary,
                            strokeWidth = 2.5.dp,
                            modifier = Modifier.size(22.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        val ctaPrefix = if (hasResume) stringResource(R.string.home_resume) else stringResource(R.string.home_play)
                        Text(
                            text = "$ctaPrefix  •  LEVEL ${state.progress.currentClassicLevel}",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.ExtraBold)
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                // Daily Seeded Puzzle Card
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable(onClick = onPlayDaily)
                        .testTag("daily_puzzle_card"),
                    color = palette.card.copy(alpha = if (palette.isDark) 0.90f else 0.95f),
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, palette.outline)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .background(palette.surface, RoundedCornerShape(14.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (state.isDailyCompletedToday) {
                                        Icons.Rounded.Check
                                    } else {
                                        Icons.Rounded.CalendarToday
                                    },
                                    contentDescription = stringResource(R.string.home_daily_title),
                                    tint = if (state.isDailyCompletedToday) palette.success else palette.arrowRight,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = stringResource(R.string.home_daily_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = palette.onBackground
                                )
                                Text(
                                    text = if (state.isDailyCompletedToday) {
                                        stringResource(R.string.home_daily_done)
                                    } else {
                                        stringResource(R.string.home_daily_fresh)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = palette.onMuted
                                )
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier
                                .background(palette.surface, RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = "Daily streak",
                                tint = palette.warning,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "${state.progress.dailyStreak}",
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.onBackground
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                // Zen Mode & Themes row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(onClick = onPlayZen)
                            .testTag("zen_mode_button"),
                        color = palette.card.copy(alpha = if (palette.isDark) 0.90f else 0.95f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, palette.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 15.dp, horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SelfImprovement,
                                contentDescription = null,
                                tint = palette.arrowUp,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = stringResource(R.string.home_zen_mode),
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.onBackground
                            )
                        }
                    }

                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 52.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable(onClick = onOpenThemes)
                            .testTag("themes_button"),
                        color = palette.card.copy(alpha = if (palette.isDark) 0.90f else 0.95f),
                        shape = RoundedCornerShape(18.dp),
                        border = BorderStroke(1.dp, palette.outline)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 15.dp, horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Palette,
                                contentDescription = null,
                                tint = palette.arrowLeft,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.size(8.dp))
                            Text(
                                text = stringResource(R.string.home_themes),
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.onBackground
                            )
                        }
                    }
                }

                Spacer(Modifier.height(16.dp))
            }

            // Safely separated slim 50dp Banner strip
            BannerAdSlot(adManager = adManager)
        }
    }
}

@Composable
private fun FloatingArrowMotif(
    onTap: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlipPathPalette.current
    val animationsEnabled = rememberAnimationsEnabled()
    val drift: Float = if (animationsEnabled) {
        val transition = rememberInfiniteTransition(label = "motif")
        val animated by transition.animateFloat(
            initialValue = -1f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(2200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "drift"
        )
        animated
    } else {
        0f
    }
    var tapCount by remember { mutableIntStateOf(0) }
    var bouncing by remember { mutableStateOf(false) }

    LaunchedEffect(tapCount) {
        if (tapCount > 0) {
            bouncing = true
            delay(130L)
            bouncing = false
        }
    }

    val bounceScale by animateFloatAsState(
        targetValue = if (bouncing) 1.09f else 1f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMedium),
        label = "motif_bounce"
    )

    val path = remember { Path() }
    val interactionSource = remember { MutableInteractionSource() }
    val emblemCd = stringResource(R.string.home_emblem_cd)

    Canvas(
        modifier = modifier
            .scale(bounceScale)
            .semantics {
                contentDescription = emblemCd
                role = Role.Button
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = {
                    tapCount++
                    onTap()
                }
            )
    ) {
        val tile = size.minDimension * 0.39f
        val gap = size.minDimension * 0.085f
        val ox = (size.width - (tile * 2f + gap)) / 2f
        val oy = (size.height - (tile * 2f + gap)) / 2f
        val dPx = drift * 3.dp.toPx()
        val lipDepth = tile * 0.10f

        val specs = listOf(
            Triple(Offset(ox, oy + dPx), palette.arrowUp, 0f),
            Triple(Offset(ox + tile + gap + dPx, oy), palette.arrowRight, 90f),
            Triple(Offset(ox - dPx, oy + tile + gap), palette.arrowLeft, 270f),
            Triple(Offset(ox + tile + gap, oy + tile + gap - dPx), palette.arrowDown, 180f)
        )

        for ((topLeft, fill, deg) in specs) {
            val corner = CornerRadius(tile * 0.28f, tile * 0.28f)
            val topColor = lerp(fill, Color.White, if (palette.isDark) 0.20f else 0.14f)
            val lipColor = lerp(fill, Color.Black, 0.34f)

            // Grounded shadow
            drawRoundRect(
                color = Color.Black.copy(alpha = if (palette.isDark) 0.44f else 0.18f),
                topLeft = Offset(topLeft.x, topLeft.y + lipDepth + 5f),
                size = Size(tile, tile),
                cornerRadius = corner
            )
            // 3D bottom lip
            drawRoundRect(
                color = lipColor,
                topLeft = Offset(topLeft.x, topLeft.y + lipDepth),
                size = Size(tile, tile),
                cornerRadius = corner
            )
            // Gradient keycap face
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(topColor, fill),
                    startY = topLeft.y,
                    endY = topLeft.y + tile
                ),
                topLeft = topLeft,
                size = Size(tile, tile),
                cornerRadius = corner
            )
            // Top specular sheen
            drawRoundRect(
                color = Color.White.copy(alpha = 0.26f),
                topLeft = topLeft,
                size = Size(tile, tile),
                cornerRadius = corner,
                style = Stroke(width = tile * 0.04f)
            )
            val cx = topLeft.x + tile / 2f
            val cy = topLeft.y + tile / 2f
            val s = tile * 0.26f
            val shaft = tile * 0.095f
            path.reset()
            when (deg) {
                0f -> {
                    path.moveTo(cx, cy - s)
                    path.lineTo(cx + s * 0.88f, cy + s * 0.05f)
                    path.lineTo(cx + shaft, cy + s * 0.05f)
                    path.lineTo(cx + shaft, cy + s)
                    path.lineTo(cx - shaft, cy + s)
                    path.lineTo(cx - shaft, cy + s * 0.05f)
                    path.lineTo(cx - s * 0.88f, cy + s * 0.05f)
                }
                90f -> {
                    path.moveTo(cx + s, cy)
                    path.lineTo(cx - s * 0.05f, cy - s * 0.88f)
                    path.lineTo(cx - s * 0.05f, cy - shaft)
                    path.lineTo(cx - s, cy - shaft)
                    path.lineTo(cx - s, cy + shaft)
                    path.lineTo(cx - s * 0.05f, cy + shaft)
                    path.lineTo(cx - s * 0.05f, cy + s * 0.88f)
                }
                180f -> {
                    path.moveTo(cx, cy + s)
                    path.lineTo(cx + s * 0.88f, cy - s * 0.05f)
                    path.lineTo(cx + shaft, cy - s * 0.05f)
                    path.lineTo(cx + shaft, cy - s)
                    path.lineTo(cx - shaft, cy - s)
                    path.lineTo(cx - shaft, cy - s * 0.05f)
                    path.lineTo(cx - s * 0.88f, cy - s * 0.05f)
                }
                else -> {
                    path.moveTo(cx - s, cy)
                    path.lineTo(cx + s * 0.05f, cy - s * 0.88f)
                    path.lineTo(cx + s * 0.05f, cy - shaft)
                    path.lineTo(cx + s, cy - shaft)
                    path.lineTo(cx + s, cy + shaft)
                    path.lineTo(cx + s * 0.05f, cy + shaft)
                    path.lineTo(cx + s * 0.05f, cy + s * 0.88f)
                }
            }
            path.close()
            drawPath(path = path, color = palette.tileInk)
        }
    }
}
