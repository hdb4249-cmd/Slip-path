package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.OndemandVideo
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.ads.AdManager
import com.example.domain.GameMode
import com.example.domain.RayTracer
import com.example.domain.ScoringEngine
import com.example.domain.Tile
import com.example.ui.components.AmbientBackdrop
import com.example.ui.components.DockActionButton
import com.example.ui.components.HudIconBadgeButton
import com.example.ui.components.SlipPathBoardCanvas
import com.example.ui.components.rememberAnimationsEnabled
import com.example.ui.components.tactilePressScale
import com.example.ui.theme.LocalSlipPathPalette
import com.example.ui.theme.SlipPathPalettes
import com.example.ui.theme.TabularNumerals
import com.example.ui.viewmodel.ActiveLevelState
import com.example.ui.viewmodel.GameplayOverlay
import com.example.ui.viewmodel.SlipPathUiState
import kotlinx.coroutines.delay

@Composable
fun GameplayScreen(
    state: SlipPathUiState,
    @Suppress("UNUSED_PARAMETER") adManager: AdManager,
    onGoHome: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleMusic: () -> Unit,
    onHoldPreviewStart: (View) -> Unit,
    onTileTap: (Tile, View) -> Unit,
    onHint: (View) -> Unit,
    onUndo: (View) -> Unit,
    onShuffle: (View) -> Unit,
    onShield: (View) -> Unit,
    onRequestReset: () -> Unit,
    onConfirmReset: () -> Unit,
    onDismissOverlay: () -> Unit,
    onNextLevel: () -> Unit,
    onWatchAdHint: () -> Unit,
    onWatchAdShield: () -> Unit,
    onWatchAdRevive: () -> Unit,
    onWatchAdSkip: () -> Unit,
    onWatchAdDoubleCoins: () -> Unit,
    onShareCopied: () -> Unit
) {
    val palette = LocalSlipPathPalette.current
    val view = LocalView.current
    val context = LocalContext.current
    val active = state.activeLevel

    AmbientBackdrop(intensity = 0.72f, animate = false) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            val isWideLandscape = maxWidth >= 720.dp && maxWidth > maxHeight

            if (isWideLandscape && active != null && !state.isLoadingLevel) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left: Centered large puzzle board
                    Box(
                        modifier = Modifier
                            .weight(1.2f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        BoardArea(
                            state = state,
                            active = active,
                            onHoldPreviewStart = { onHoldPreviewStart(view) },
                            onTileTap = { tile -> onTileTap(tile, view) }
                        )
                    }

                    // Right: scrollable HUD & utility dock rail (safe on short rotated phones & large fonts)
                    Column(
                        modifier = Modifier
                            .weight(0.8f)
                            .widthIn(max = 320.dp)
                            .fillMaxHeight()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        GameplayTopHud(
                            state = state,
                            active = active,
                            onGoHome = onGoHome,
                            onToggleSound = onToggleSound,
                            onToggleMusic = onToggleMusic,
                            onUndo = { onUndo(view) },
                            onShuffle = { onShuffle(view) }
                        )
                        GameplayBottomDock(
                            state = state,
                            onHint = { onHint(view) },
                            onShield = { onShield(view) },
                            onRequestReset = onRequestReset
                        )
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    GameplayTopHud(
                        state = state,
                        active = active,
                        onGoHome = onGoHome,
                        onToggleSound = onToggleSound,
                        onToggleMusic = onToggleMusic,
                        onUndo = { onUndo(view) },
                        onShuffle = { onShuffle(view) },
                        modifier = Modifier
                            .widthIn(max = 620.dp)
                            .padding(horizontal = 16.dp, vertical = 10.dp)
                    )

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        if (state.isLoadingLevel || active == null) {
                            CircularProgressIndicator(color = palette.primary)
                        } else {
                            BoardArea(
                                state = state,
                                active = active,
                                onHoldPreviewStart = { onHoldPreviewStart(view) },
                                onTileTap = { tile -> onTileTap(tile, view) }
                            )
                        }
                    }

                    if (active != null) {
                        GameplayBottomDock(
                            state = state,
                            onHint = { onHint(view) },
                            onShield = { onShield(view) },
                            onRequestReset = onRequestReset,
                            modifier = Modifier
                                .widthIn(max = 520.dp)
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
        }
    }

    // Overlays & Dialogs (all wrapped in verticalScroll to prevent clipping)
    when (state.overlay) {
        GameplayOverlay.LEVEL_COMPLETE -> if (active != null) {
            LevelCompleteDialog(
                active = active,
                totalCoins = state.progress.coins,
                unlockedThemeIds = state.progress.unlockedThemeIds,
                onNext = onNextLevel,
                onDoubleCoins = onWatchAdDoubleCoins,
                onCopyShare = {
                    val text = active.shareCardText ?: return@LevelCompleteDialog
                    val cm = context.getSystemService(ClipboardManager::class.java)
                    cm?.setPrimaryClip(ClipData.newPlainText("SlipPath Daily", text))
                    onShareCopied()
                },
                onSystemShare = {
                    val text = active.shareCardText ?: return@LevelCompleteDialog
                    val chooserTitle = context.getString(R.string.share_result_chooser)
                    runCatching {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                        }
                        context.startActivity(Intent.createChooser(intent, chooserTitle))
                    }
                }
            )
        }

        GameplayOverlay.OUT_OF_HEARTS -> if (active != null) {
            OutOfHeartsDialog(
                canRevive = !active.revivedThisLevel,
                canSkip = state.canSkipCurrentLevel,
                isDaily = active.data.mode == GameMode.DAILY,
                onReviveAd = onWatchAdRevive,
                onSkipAd = onWatchAdSkip,
                onRetry = onConfirmReset,
                onHome = onGoHome
            )
        }

        GameplayOverlay.REWARDED_PROMPT_HINT -> RewardedOfferDialog(
            title = stringResource(R.string.hint_offer_title),
            body = stringResource(R.string.hint_offer_body),
            onWatch = onWatchAdHint,
            onDismiss = onDismissOverlay
        )

        GameplayOverlay.REWARDED_PROMPT_SHIELD -> RewardedOfferDialog(
            title = stringResource(R.string.shield_offer_title),
            body = stringResource(R.string.shield_offer_body),
            onWatch = onWatchAdShield,
            onDismiss = onDismissOverlay
        )

        GameplayOverlay.CONFIRM_RESET -> Dialog(
            onDismissRequest = onDismissOverlay,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            DialogPopSurface(
                palette = palette,
                shape = RoundedCornerShape(24.dp)
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.restart_title),
                        style = MaterialTheme.typography.headlineSmall,
                        color = palette.onBackground
                    )
                    Text(
                        text = stringResource(R.string.restart_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.onMuted,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onDismissOverlay,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("cancel_reset_button")
                        ) {
                            Text(stringResource(R.string.action_cancel))
                        }
                        val confirmInteraction = remember { MutableInteractionSource() }
                        Button(
                            onClick = onConfirmReset,
                            interactionSource = confirmInteraction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.onPrimary
                            ),
                            modifier = Modifier
                                .tactilePressScale(interactionSource = confirmInteraction, pressedScale = 0.95f)
                                .weight(1f)
                                .testTag("confirm_reset_button")
                        ) {
                            Text(stringResource(R.string.action_restart))
                        }
                    }
                }
            }
        }

        GameplayOverlay.NONE -> Unit
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GameplayTopHud(
    state: SlipPathUiState,
    active: ActiveLevelState?,
    onGoHome: () -> Unit,
    onToggleSound: () -> Unit,
    onToggleMusic: () -> Unit,
    onUndo: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlipPathPalette.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudIconBadgeButton(
                icon = Icons.Rounded.Home,
                contentDescription = stringResource(R.string.action_home),
                onClick = onGoHome,
                modifier = Modifier.testTag("home_button")
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val title = when (active?.data?.mode) {
                    GameMode.DAILY -> "Daily #${active.data.displayNumber}"
                    GameMode.ZEN -> "Zen ${active.data.displayNumber}"
                    else -> "Level ${active?.data?.displayNumber ?: state.progress.currentClassicLevel}"
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.onBackground,
                    maxLines = 1
                )
                if (active != null && active.data.complexityRating >= 2) {
                    val (tierRes, tierColor) = when (active.data.complexityRating) {
                        2 -> R.string.difficulty_medium to palette.arrowRight
                        3 -> R.string.difficulty_hard to palette.warningText
                        4 -> R.string.difficulty_expert to palette.arrowLeft
                        else -> R.string.difficulty_master to palette.portalA
                    }
                    Surface(
                        color = tierColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, tierColor.copy(alpha = 0.50f)),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        Text(
                            text = stringResource(tierRes),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = tierColor,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 1.dp)
                        )
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HudIconBadgeButton(
                    icon = if (state.progress.musicEnabled) Icons.Rounded.MusicNote else Icons.Rounded.MusicOff,
                    contentDescription = stringResource(R.string.toggle_music_cd),
                    tint = if (state.progress.musicEnabled) palette.primary else palette.onMuted,
                    onClick = onToggleMusic,
                    modifier = Modifier.testTag("gameplay_music_toggle")
                )
                HudIconBadgeButton(
                    icon = if (state.progress.soundEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                    contentDescription = stringResource(R.string.toggle_sound_cd),
                    onClick = onToggleSound,
                    modifier = Modifier.testTag("gameplay_sound_toggle")
                )
            }
        }

        if (active != null) {
            val bestScore = state.progress.bestScores["${active.data.mode}_${active.data.levelNumber}"] ?: 0
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    color = palette.card.copy(alpha = if (palette.isDark) 0.72f else 0.88f),
                    shape = RoundedCornerShape(50),
                    border = BorderStroke(1.dp, palette.outline.copy(alpha = 0.65f))
                ) {
                    FlowRow(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = ScoringEngine.formatDuration(active.elapsedSeconds),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.SemiBold,
                                fontFeatureSettings = TabularNumerals
                            ),
                            color = if (active.data.parTimeSeconds > 0 && active.elapsedSeconds > active.data.parTimeSeconds) {
                                palette.warningText
                            } else palette.onBackground
                        )
                        if (active.data.parTimeSeconds > 0) {
                            Text(
                                text = stringResource(R.string.par_time_label, ScoringEngine.formatDuration(active.data.parTimeSeconds)),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = TabularNumerals
                                ),
                                color = palette.onMuted
                            )
                        }
                        Text(
                            text = "${active.score} pts",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontWeight = FontWeight.Bold,
                                fontFeatureSettings = TabularNumerals
                            ),
                            color = palette.primary
                        )
                        if (bestScore > 0) {
                            Text(
                                text = stringResource(R.string.best_score_label, bestScore),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = TabularNumerals
                                ),
                                color = palette.onMuted
                            )
                        }
                        if (active.combo >= 2) {
                            Text(
                                text = "${active.combo}x COMBO",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFeatureSettings = TabularNumerals
                                ),
                                color = palette.warningText
                            )
                        }
                    }
                }
                ComboRhythmMeter(
                    combo = active.combo,
                    lastClearTimeMs = active.lastClearTimeMs,
                    isClearing = active.isLevelClearing
                )
            }
        }

        if (active != null) {
            val animationsEnabled = rememberAnimationsEnabled()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (active.data.mode == GameMode.ZEN) {
                        Text(
                            text = stringResource(R.string.gameplay_zen_hearts),
                            style = MaterialTheme.typography.labelLarge,
                            color = palette.primary
                        )
                    } else {
                        for (i in 0 until 3) {
                            val filled = i < active.heartsRemaining
                            val heartScale = remember { Animatable(1f) }
                            var prevFilled by remember { mutableStateOf(filled) }
                            LaunchedEffect(filled) {
                                if (filled != prevFilled && animationsEnabled) {
                                    heartScale.snapTo(if (filled) 0.65f else 1.28f)
                                    heartScale.animateTo(
                                        targetValue = 1f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioMediumBouncy,
                                            stiffness = Spring.StiffnessMedium
                                        )
                                    )
                                }
                                prevFilled = filled
                            }
                            val heartTint by animateColorAsState(
                                targetValue = if (filled) palette.danger else palette.outline,
                                animationSpec = tween(durationMillis = 200),
                                label = "heart_tint_$i"
                            )
                            Icon(
                                imageVector = if (filled) {
                                    Icons.Rounded.Favorite
                                } else {
                                    Icons.Rounded.FavoriteBorder
                                },
                                contentDescription = if (filled) "Heart remaining" else "Heart lost",
                                tint = heartTint,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer {
                                        val s = heartScale.value
                                        scaleX = s
                                        scaleY = s
                                    }
                            )
                        }
                        if (active.shieldsRemaining > 0) {
                            Spacer(Modifier.size(6.dp))
                            Icon(
                                imageVector = Icons.Rounded.Shield,
                                contentDescription = "Active shield",
                                tint = palette.arrowRight,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "${active.shieldsRemaining}",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontFeatureSettings = TabularNumerals
                                ),
                                color = palette.arrowRight
                            )
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HudIconBadgeButton(
                        icon = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = stringResource(R.string.action_undo),
                        badgeCount = active.undosLeft,
                        enabled = active.undosLeft > 0 && active.undoStack.isNotEmpty(),
                        onClick = onUndo,
                        modifier = Modifier.testTag("undo_button")
                    )
                    HudIconBadgeButton(
                        icon = Icons.Rounded.Shuffle,
                        contentDescription = stringResource(R.string.action_shuffle),
                        badgeCount = active.shufflesLeft,
                        enabled = active.shufflesLeft > 0 && active.tiles.size > 1,
                        onClick = onShuffle,
                        modifier = Modifier.testTag("shuffle_button")
                    )
                }
            }

            // Sleek GPU-scaled cleared-tiles progress bar with tabular remaining count
            val totalTiles = active.data.initialTiles.size.coerceAtLeast(1)
            val remainingTiles = active.tiles.size.coerceIn(0, totalTiles)
            val targetProgress = ((totalTiles - remainingTiles).toFloat() / totalTiles.toFloat()).coerceIn(0f, 1f)
            val animatedProgress by animateFloatAsState(
                targetValue = targetProgress,
                animationSpec = if (animationsEnabled) {
                    spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                } else {
                    tween(durationMillis = 0)
                },
                label = "tiles_progress"
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(4.dp)
                        .clip(RoundedCornerShape(50))
                        .background(palette.outline.copy(alpha = 0.42f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = animatedProgress
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .background(palette.primary, RoundedCornerShape(50))
                    )
                }
                Text(
                    text = stringResource(R.string.tiles_remaining_label, remainingTiles),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = TabularNumerals
                    ),
                    color = palette.onMuted,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ComboRhythmMeter(
    combo: Int,
    lastClearTimeMs: Long,
    isClearing: Boolean
) {
    val palette = LocalSlipPathPalette.current
    val remainingFrac = remember(combo, lastClearTimeMs) {
        mutableFloatStateOf(if (combo >= 1 && lastClearTimeMs > 0L && !isClearing) 1f else 0f)
    }

    LaunchedEffect(combo, lastClearTimeMs, isClearing) {
        if (combo < 1 || lastClearTimeMs <= 0L || isClearing) {
            remainingFrac.floatValue = 0f
            return@LaunchedEffect
        }
        while (true) {
            val elapsed = System.currentTimeMillis() - lastClearTimeMs
            val frac = (1f - elapsed.toFloat() / ScoringEngine.COMBO_WINDOW_MS.toFloat()).coerceIn(0f, 1f)
            remainingFrac.floatValue = frac
            if (frac <= 0f) break
            withFrameMillis { }
        }
    }

    val isUrgent by remember(combo, lastClearTimeMs) {
        derivedStateOf { remainingFrac.floatValue < 0.25f }
    }
    val barColor by animateColorAsState(
        targetValue = if (isUrgent) palette.warning else palette.primary,
        animationSpec = tween(durationMillis = 160),
        label = "combo_meter_color"
    )

    // Always reserve slot height and scale/fade strictly on GPU to avoid per-frame relayout/jitter
    Box(
        modifier = Modifier
            .padding(top = 3.dp)
            .width(96.dp)
            .height(3.dp)
            .graphicsLayer {
                val f = remainingFrac.floatValue
                alpha = if (f > 0.01f) (f * 4f).coerceIn(0f, 1f) else 0f
            }
            .clip(RoundedCornerShape(50))
            .background(palette.outline.copy(alpha = 0.45f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = remainingFrac.floatValue
                    transformOrigin = TransformOrigin(0f, 0.5f)
                }
                .background(barColor, RoundedCornerShape(50))
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BoardArea(
    state: SlipPathUiState,
    active: ActiveLevelState,
    onHoldPreviewStart: () -> Unit,
    onTileTap: (Tile) -> Unit
) {
    val palette = LocalSlipPathPalette.current
    val animationsEnabled = rememberAnimationsEnabled()
    val maskSet = remember(active.data) { active.data.maskSet }
    val wallSet = remember(active.data) { active.data.wallSet }
    val deflectorMap = remember(active.data) { active.data.deflectorMap }
    val onboardingStarterId = remember(active.data, active.tiles, active.movesTaken) {
        if (active.data.mode == GameMode.CLASSIC && active.data.levelNumber == 1 && active.movesTaken == 0) {
            RayTracer.findNextHintTileId(
                size = active.data.size,
                tiles = active.tiles,
                portals = active.data.portals,
                maskCells = maskSet,
                wallCells = wallSet,
                deflectors = deflectorMap
            )
        } else null
    }
    val boardEnter = remember(active.levelSpawnNanos) { Animatable(if (animationsEnabled) 0f else 1f) }
    LaunchedEffect(active.levelSpawnNanos) {
        if (animationsEnabled) {
            boardEnter.snapTo(0f)
            boardEnter.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing)
            )
        } else {
            boardEnter.snapTo(1f)
        }
    }

    Column(
        modifier = Modifier.widthIn(max = 540.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        AnimatedVisibility(visible = onboardingStarterId != null) {
            Surface(
                color = palette.card,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.55f)),
                modifier = Modifier.padding(bottom = 10.dp)
            ) {
                Text(
                    text = stringResource(R.string.onboarding_caption),
                    style = MaterialTheme.typography.labelLarge,
                    color = palette.primary,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                )
            }
        }

        val hasPortals = active.data.portals.isNotEmpty()
        val hasMirrors = active.data.deflectors.isNotEmpty()
        val hasTwins = remember(active.tiles) { active.tiles.any { it.linkGroupId != null } }
        val hasIce = remember(active.tiles) { active.tiles.any { it.isFrozen } }
        val hasLocks = remember(active.tiles) { active.tiles.any { it.isLocked || it.keyId != null } }
        val hasSpinners = remember(active.tiles) { active.tiles.any { it.rotateOnNeighborClear } }
        if (onboardingStarterId == null && (hasPortals || hasMirrors || hasTwins || hasIce || hasLocks || hasSpinners)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                if (hasPortals) TwistTag(stringResource(R.string.twist_portals), palette.portalA)
                if (hasMirrors) TwistTag(stringResource(R.string.twist_mirrors), palette.arrowRight)
                if (hasTwins) TwistTag(stringResource(R.string.twist_linked_twins), palette.primary)
                if (hasIce) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AcUnit,
                            contentDescription = null,
                            tint = palette.iceTint,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.twist_ice),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onMuted
                        )
                    }
                }
                if (hasLocks) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VpnKey,
                            contentDescription = null,
                            tint = palette.warning,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.twist_locks),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onMuted
                        )
                    }
                }
                if (hasSpinners) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Autorenew,
                            contentDescription = null,
                            tint = palette.primary,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = stringResource(R.string.twist_spinners),
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.onMuted
                        )
                    }
                }
            }
        }

        SlipPathBoardCanvas(
            size = active.data.size,
            maskCells = maskSet,
            tiles = active.tiles,
            portals = active.data.portals,
            deflectors = active.data.deflectors,
            wallCells = wallSet,
            hintTileIds = active.hintTileIds,
            onboardingTileId = onboardingStarterId,
            colorBlindCues = state.progress.colorBlindCuesEnabled,
            levelSpawnNanos = active.levelSpawnNanos,
            flyingAnims = state.flyingAnims,
            nudgeAnims = state.nudgeAnims,
            blockedRays = state.blockedRays,
            hintRays = state.hintRays,
            particles = state.particles,
            flashes = state.flashes,
            thawPops = state.thawPops,
            unlockPops = state.unlockPops,
            rotatePops = state.rotatePops,
            recoilAnim = state.recoilAnim,
            trayRipple = state.trayRipple,
            popups = state.popups,
            interactionEnabled = state.overlay == GameplayOverlay.NONE &&
                !active.isLevelClearing &&
                !state.isLoadingLevel &&
                !state.showSettingsDialog &&
                !state.showThemesSheet &&
                !state.showLevelSelectSheet,
            onHoldPreviewStart = onHoldPreviewStart,
            onTileTapped = onTileTap,
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer {
                    val p = boardEnter.value
                    alpha = p
                    val s = 0.96f + 0.04f * p
                    scaleX = s
                    scaleY = s
                    translationY = (1f - p) * 14f
                }
                .testTag("puzzle_board_canvas")
        )
    }
}

@Composable
private fun GameplayBottomDock(
    state: SlipPathUiState,
    onHint: () -> Unit,
    onShield: () -> Unit,
    onRequestReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlipPathPalette.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DockActionButton(
            icon = Icons.Rounded.Lightbulb,
            label = stringResource(R.string.action_hint),
            subLabel = if (state.progress.hints > 0) {
                stringResource(R.string.dock_left_count, state.progress.hints)
            } else {
                stringResource(R.string.dock_watch_video)
            },
            accent = palette.warning,
            onClick = onHint,
            modifier = Modifier
                .weight(1f)
                .testTag("hint_button")
        )
        DockActionButton(
            icon = Icons.Rounded.Shield,
            label = stringResource(R.string.action_shield),
            subLabel = if (state.progress.shields > 0) {
                stringResource(R.string.dock_ready_count, state.progress.shields)
            } else {
                stringResource(R.string.dock_shield_ad)
            },
            accent = palette.arrowRight,
            onClick = onShield,
            modifier = Modifier
                .weight(1f)
                .testTag("shield_button")
        )
        DockActionButton(
            icon = Icons.Rounded.Refresh,
            label = stringResource(R.string.action_reset),
            subLabel = stringResource(R.string.dock_restart),
            accent = palette.onMuted,
            onClick = onRequestReset,
            modifier = Modifier
                .weight(1f)
                .testTag("reset_button")
        )
    }
}

@Composable
private fun TwistTag(label: String, color: Color) {
    val palette = LocalSlipPathPalette.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(color, RoundedCornerShape(50))
        )
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = palette.onMuted)
    }
}

@Composable
private fun LevelCompleteDialog(
    active: ActiveLevelState,
    totalCoins: Int,
    unlockedThemeIds: Set<String>,
    onNext: () -> Unit,
    onDoubleCoins: () -> Unit,
    onCopyShare: () -> Unit,
    onSystemShare: () -> Unit
) {
    val palette = LocalSlipPathPalette.current
    val animationsEnabled = rememberAnimationsEnabled()
    var showStar1 by remember { mutableStateOf(!animationsEnabled) }
    var showStar2 by remember { mutableStateOf(!animationsEnabled) }
    var showStar3 by remember { mutableStateOf(!animationsEnabled) }
    var coinsTarget by remember(active.lastCoinsEarned) {
        mutableStateOf(if (animationsEnabled) 0 else active.lastCoinsEarned)
    }

    LaunchedEffect(active.lastStarsEarned, active.lastCoinsEarned, animationsEnabled) {
        coinsTarget = active.lastCoinsEarned
        if (!animationsEnabled) {
            showStar1 = true
            showStar2 = true
            showStar3 = true
        } else {
            delay(120L)
            showStar1 = true
            delay(160L)
            showStar2 = true
            delay(160L)
            showStar3 = true
        }
    }

    val animatedCoins by animateIntAsState(
        targetValue = coinsTarget,
        animationSpec = tween(durationMillis = if (animationsEnabled) 520 else 0),
        label = "coin_countup"
    )

    val nextLockedTheme = remember(unlockedThemeIds) {
        SlipPathPalettes.all
            .filter { it.id !in unlockedThemeIds }
            .minByOrNull { it.cost }
    }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DialogPopSurface(
            palette = palette,
            shape = RoundedCornerShape(26.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (active.data.mode == GameMode.DAILY) {
                        stringResource(R.string.gameplay_daily_complete_title)
                    } else {
                        stringResource(R.string.gameplay_cleared_title)
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.onBackground
                )

                if (active.data.mode == GameMode.DAILY && active.isNewDailyBest) {
                    Surface(
                        color = palette.warning.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, palette.warningText.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = stringResource(R.string.new_best_badge),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = palette.warningText,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                if (active.isNewBestScore || active.parBonusCoins > 0) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (active.isNewBestScore) {
                            Surface(
                                color = palette.primary.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, palette.primary.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = stringResource(R.string.new_best_score_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                    color = palette.primary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                        if (active.parBonusCoins > 0) {
                            Surface(
                                color = palette.success.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(1.dp, palette.success.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = stringResource(R.string.par_bonus_badge, active.parBonusCoins),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontWeight = FontWeight.ExtraBold,
                                        fontFeatureSettings = TabularNumerals
                                    ),
                                    color = palette.success,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val starFlags = listOf(showStar1, showStar2, showStar3)
                    for (i in 1..3) {
                        val earned = i <= active.lastStarsEarned
                        val revealed = starFlags[i - 1]
                        val starScale by animateFloatAsState(
                            targetValue = if (revealed && earned) 1f else if (revealed) 0.92f else 0.45f,
                            animationSpec = spring(
                                dampingRatio = Spring.DampingRatioMediumBouncy,
                                stiffness = Spring.StiffnessMediumLow
                            ),
                            label = "star_scale_$i"
                        )
                        Icon(
                            imageVector = if (earned) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = null,
                            tint = if (earned) palette.warning else palette.outline,
                            modifier = Modifier
                                .size(38.dp)
                                .scale(starScale)
                        )
                    }
                }

                Text(
                    text = "${stringResource(R.string.score_label)}: ${active.score}",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFeatureSettings = TabularNumerals
                    ),
                    color = palette.onBackground
                )

                val rewardText = when {
                    active.isReplay && active.lastCoinsEarned > 0 ->
                        "${ScoringEngine.formatDuration(active.elapsedSeconds)}  •  " +
                            stringResource(R.string.replay_new_stars_bonus, animatedCoins)
                    active.isReplay ->
                        "${ScoringEngine.formatDuration(active.elapsedSeconds)}  •  " +
                            stringResource(R.string.replay_no_new_coins)
                    else ->
                        "${ScoringEngine.formatDuration(active.elapsedSeconds)}  •  +$animatedCoins " +
                            stringResource(R.string.coins_label)
                }
                Text(
                    text = rewardText,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFeatureSettings = TabularNumerals
                    ),
                    color = palette.primary,
                    textAlign = TextAlign.Center
                )

                if (nextLockedTheme != null) {
                    val progressFrac = (totalCoins.toFloat() / nextLockedTheme.cost.coerceAtLeast(1)).coerceIn(0f, 1f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(palette.card, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (totalCoins >= nextLockedTheme.cost) {
                                stringResource(R.string.theme_progress_ready, nextLockedTheme.name)
                            } else {
                                stringResource(
                                    R.string.theme_progress_label,
                                    nextLockedTheme.name,
                                    totalCoins,
                                    nextLockedTheme.cost
                                )
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFeatureSettings = TabularNumerals
                            ),
                            color = if (totalCoins >= nextLockedTheme.cost) palette.success else palette.onMuted
                        )
                        LinearProgressIndicator(
                            progress = { progressFrac },
                            color = if (totalCoins >= nextLockedTheme.cost) palette.success else palette.primary,
                            trackColor = palette.outline.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                        )
                    }
                }

                if (active.shareCardText != null) {
                    Surface(
                        color = palette.card,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, palette.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = active.shareCardText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.onBackground,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onCopyShare,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("copy_daily_share_button")
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(stringResource(R.string.action_copy))
                        }
                        OutlinedButton(
                            onClick = onSystemShare,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("share_daily_button")
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.size(6.dp))
                            Text(stringResource(R.string.action_share))
                        }
                    }
                }

                if (!active.doubleCoinsClaimed && active.lastCoinsEarned > 0) {
                    OutlinedButton(
                        onClick = onDoubleCoins,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("double_coins_ad_button"),
                        border = BorderStroke(1.dp, palette.warningText)
                    ) {
                        Icon(
                            Icons.Rounded.OndemandVideo,
                            contentDescription = null,
                            tint = palette.warningText,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.double_coins_ad_label),
                            color = palette.warningText,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                val nextInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onNext,
                    interactionSource = nextInteraction,
                    modifier = Modifier
                        .tactilePressScale(interactionSource = nextInteraction, pressedScale = 0.96f)
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("next_level_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = palette.onPrimary
                    )
                ) {
                    Text(
                        text = if (active.data.mode == GameMode.DAILY) {
                            stringResource(R.string.action_back_home)
                        } else {
                            stringResource(R.string.action_next_level)
                        },
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun OutOfHeartsDialog(
    canRevive: Boolean,
    canSkip: Boolean,
    isDaily: Boolean,
    onReviveAd: () -> Unit,
    onSkipAd: () -> Unit,
    onRetry: () -> Unit,
    onHome: () -> Unit
) {
    val palette = LocalSlipPathPalette.current
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DialogPopSurface(
            palette = palette,
            shape = RoundedCornerShape(26.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FavoriteBorder,
                    contentDescription = null,
                    tint = palette.danger,
                    modifier = Modifier.size(40.dp)
                )
                Text(
                    text = stringResource(R.string.out_of_hearts_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.onBackground
                )
                Text(
                    text = if (isDaily) {
                        stringResource(R.string.out_of_hearts_daily_body)
                    } else {
                        stringResource(R.string.out_of_hearts_body)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.onMuted,
                    textAlign = TextAlign.Center
                )

                if (canRevive) {
                    val reviveInteraction = remember { MutableInteractionSource() }
                    Button(
                        onClick = onReviveAd,
                        interactionSource = reviveInteraction,
                        modifier = Modifier
                            .tactilePressScale(interactionSource = reviveInteraction, pressedScale = 0.96f)
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("revive_ad_button"),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = palette.onPrimary
                        )
                    ) {
                        Icon(Icons.Rounded.OndemandVideo, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.revive_ad_label))
                    }
                }

                if (canSkip) {
                    OutlinedButton(
                        onClick = onSkipAd,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("skip_level_ad_button")
                    ) {
                        Icon(Icons.Rounded.FastForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.size(8.dp))
                        Text(stringResource(R.string.skip_level_ad_label))
                    }
                }

                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("retry_level_button")
                ) {
                    Text(
                        text = if (isDaily) {
                            stringResource(R.string.retry_daily_label)
                        } else {
                            stringResource(R.string.retry_level_label)
                        }
                    )
                }

                TextButton(
                    onClick = onHome,
                    modifier = Modifier.testTag("out_of_hearts_home_button")
                ) {
                    Text(stringResource(R.string.action_home), color = palette.onMuted)
                }
            }
        }
    }
}

@Composable
private fun RewardedOfferDialog(
    title: String,
    body: String,
    onWatch: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSlipPathPalette.current
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        DialogPopSurface(
            palette = palette,
            shape = RoundedCornerShape(24.dp)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(title, style = MaterialTheme.typography.headlineSmall, color = palette.onBackground)
                Text(body, style = MaterialTheme.typography.bodyMedium, color = palette.onMuted, textAlign = TextAlign.Center)
                val watchInteraction = remember { MutableInteractionSource() }
                Button(
                    onClick = onWatch,
                    interactionSource = watchInteraction,
                    modifier = Modifier
                        .tactilePressScale(interactionSource = watchInteraction, pressedScale = 0.96f)
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("watch_rewarded_confirm_button"),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = palette.onPrimary
                    )
                ) {
                    Icon(Icons.Rounded.OndemandVideo, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.action_watch_video))
                }
                TextButton(onClick = onDismiss) {
                    Text(stringResource(R.string.action_not_now), color = palette.onMuted)
                }
            }
        }
    }
}

@Composable
private fun DialogPopSurface(
    palette: com.example.ui.theme.SlipPathPalette,
    shape: RoundedCornerShape,
    content: @Composable () -> Unit
) {
    val animationsEnabled = rememberAnimationsEnabled()
    val progress = remember { Animatable(if (animationsEnabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animationsEnabled) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        } else {
            progress.snapTo(1f)
        }
    }
    Surface(
        color = palette.surface,
        shape = shape,
        border = BorderStroke(1.dp, palette.outline),
        modifier = Modifier
            .graphicsLayer {
                val p = progress.value
                scaleX = 0.93f + 0.07f * p
                scaleY = 0.93f + 0.07f * p
                alpha = p.coerceIn(0f, 1f)
            }
            .padding(20.dp)
            .widthIn(max = 420.dp)
            .fillMaxWidth(),
        content = content
    )
}
