package com.example.ui

import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ads.AdManager
import com.example.domain.GameMode
import com.example.ui.screens.GameplayScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LevelSelectSheet
import com.example.ui.screens.SettingsDialog
import com.example.ui.screens.ThemesSheet
import com.example.ui.theme.SlipPathTheme
import com.example.ui.viewmodel.GameplayOverlay
import com.example.ui.viewmodel.ScreenRoute
import com.example.ui.viewmodel.SlipPathEvent
import com.example.ui.viewmodel.SlipPathViewModel
import kotlinx.coroutines.launch

@Composable
fun SlipPathApp(
    viewModel: SlipPathViewModel,
    adManager: AdManager,
    activity: Activity
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val privacyOptionsRequired by adManager.isPrivacyOptionsRequired.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val adUnavailableMsg = stringResource(R.string.ad_unavailable_message)
    val dailyCopiedMsg = stringResource(R.string.daily_result_copied)
    val lifecycleOwner = LocalLifecycleOwner.current

    var isTransitioningNext by remember { mutableStateOf(false) }

    val showShortSnackbar: (String) -> Unit = { message ->
        scope.launch {
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(
                message = message,
                duration = SnackbarDuration.Short
            )
        }
    }

    LaunchedEffect(state.route, state.isLoadingLevel, state.overlay) {
        if (!state.isLoadingLevel && (state.route == ScreenRoute.HOME || state.overlay != GameplayOverlay.LEVEL_COMPLETE)) {
            isTransitioningNext = false
        }
    }

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.onAppResumed()
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is SlipPathEvent.ShowMessage -> {
                    val formatted = if (event.args.isEmpty()) {
                        context.getString(event.resId)
                    } else {
                        context.getString(event.resId, *event.args.toTypedArray())
                    }
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = formatted,
                        duration = SnackbarDuration.Short
                    )
                }
                is SlipPathEvent.LevelFinishedForAds -> {
                    if (event.mode == GameMode.CLASSIC || event.mode == GameMode.ZEN) {
                        adManager.recordLevelCompleted()
                    }
                }
            }
        }
    }

    BackHandler(
        enabled = state.route == ScreenRoute.GAMEPLAY &&
            state.overlay == GameplayOverlay.NONE &&
            !state.showSettingsDialog &&
            !state.showThemesSheet &&
            !state.showLevelSelectSheet
    ) {
        viewModel.goHome()
    }

    SlipPathTheme(palette = state.activePalette) {
        val smoothPalette = com.example.ui.theme.LocalSlipPathPalette.current
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(hostState = snackbarHostState)
            },
            bottomBar = {
                com.example.ads.BannerAdSlot(adManager = adManager)
            },
            containerColor = smoothPalette.background
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                AnimatedContent(
                    targetState = state.route,
                    transitionSpec = {
                        (fadeIn(tween(240)) + scaleIn(initialScale = 0.97f, animationSpec = tween(240))) togetherWith
                            (fadeOut(tween(180)) + scaleOut(targetScale = 0.98f, animationSpec = tween(180)))
                    },
                    label = "route_transition"
                ) { route ->
                    when (route) {
                        ScreenRoute.HOME -> HomeScreen(
                            state = state,
                            adManager = adManager,
                            onPlayClassic = { viewModel.startClassic() },
                            onPlayDaily = { viewModel.startDaily() },
                            onPlayZen = { viewModel.startZen() },
                            onOpenLevels = { viewModel.setLevelSelectSheetVisible(true) },
                            onOpenThemes = { viewModel.setThemesSheetVisible(true) },
                            onOpenSettings = { viewModel.setSettingsDialogVisible(true) },
                            onToggleSound = { viewModel.toggleSound() },
                            onToggleMusic = { viewModel.toggleMusic() },
                            onMotifTap = { v -> viewModel.playMotifChime(v) }
                        )

                        ScreenRoute.GAMEPLAY -> GameplayScreen(
                            state = state,
                            adManager = adManager,
                            onGoHome = { viewModel.goHome() },
                            onToggleSound = { viewModel.toggleSound() },
                            onToggleMusic = { viewModel.toggleMusic() },
                            onHoldPreviewStart = { v -> viewModel.playHoldTick(v) },
                            onTileTap = { tile, v -> viewModel.onTileTapped(tile, v) },
                            onHint = { v -> viewModel.useHint(v) },
                            onUndo = { v -> viewModel.useUndo(v) },
                            onShuffle = { v -> viewModel.useShuffle(v) },
                            onShield = { v -> viewModel.onShieldButtonTapped(v) },
                            onRequestReset = { viewModel.requestResetConfirmation() },
                            onConfirmReset = { viewModel.restartCurrentLevel() },
                            onDismissOverlay = { viewModel.dismissOverlay() },
                            onNextLevel = {
                                if (state.isLoadingLevel || isTransitioningNext) return@GameplayScreen
                                isTransitioningNext = true
                                val active = state.activeLevel
                                if (active != null && (active.data.mode == GameMode.CLASSIC || active.data.mode == GameMode.ZEN)) {
                                    adManager.maybeShowInterstitial(
                                        activity = activity,
                                        completedLevelNumber = active.data.levelNumber
                                    ) {
                                        viewModel.onNextLevelAfterComplete()
                                    }
                                } else {
                                    viewModel.onNextLevelAfterComplete()
                                }
                            },
                            onWatchAdHint = {
                                adManager.showRewarded(
                                    activity = activity,
                                    onRewardEarned = { viewModel.grantHintFromAd() },
                                    onUnavailable = {
                                        viewModel.dismissOverlay()
                                        showShortSnackbar(adUnavailableMsg)
                                    }
                                )
                            },
                            onWatchAdShield = {
                                adManager.showRewarded(
                                    activity = activity,
                                    onRewardEarned = { viewModel.grantShieldOrHeartFromAd() },
                                    onUnavailable = {
                                        viewModel.dismissOverlay()
                                        showShortSnackbar(adUnavailableMsg)
                                    }
                                )
                            },
                            onWatchAdRevive = {
                                adManager.showRewarded(
                                    activity = activity,
                                    onRewardEarned = { viewModel.reviveWithAd() },
                                    onUnavailable = { showShortSnackbar(adUnavailableMsg) }
                                )
                            },
                            onWatchAdSkip = {
                                adManager.showRewarded(
                                    activity = activity,
                                    onRewardEarned = { viewModel.skipLevelWithAd() },
                                    onUnavailable = { showShortSnackbar(adUnavailableMsg) }
                                )
                            },
                            onWatchAdDoubleCoins = {
                                adManager.showRewarded(
                                    activity = activity,
                                    onRewardEarned = { viewModel.claimDoubleCoinsBonus() },
                                    onUnavailable = { showShortSnackbar(adUnavailableMsg) }
                                )
                            },
                            onShareCopied = {
                                if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
                                    showShortSnackbar(dailyCopiedMsg)
                                }
                            }
                        )
                    }
                }

                if (state.showLevelSelectSheet) {
                    LevelSelectSheet(
                        highestClassicLevel = state.progress.highestClassicLevel,
                        currentClassicLevel = state.progress.currentClassicLevel,
                        levelStars = state.progress.levelStars,
                        bestScores = state.progress.bestScores,
                        onSelectLevel = { lvl -> viewModel.startClassicLevel(lvl) },
                        onDismiss = { viewModel.setLevelSelectSheetVisible(false) }
                    )
                }

                if (state.showThemesSheet) {
                    ThemesSheet(
                        coins = state.progress.coins,
                        unlockedThemeIds = state.progress.unlockedThemeIds,
                        selectedThemeId = state.progress.selectedThemeId,
                        onSelectOrUnlock = { viewModel.selectOrUnlockTheme(it) },
                        onDismiss = { viewModel.setThemesSheetVisible(false) }
                    )
                }

                if (state.showSettingsDialog) {
                    SettingsDialog(
                        soundEnabled = state.progress.soundEnabled,
                        musicEnabled = state.progress.musicEnabled,
                        musicVolume = state.progress.musicVolume,
                        hapticsEnabled = state.progress.hapticsEnabled,
                        colorBlindCuesEnabled = state.progress.colorBlindCuesEnabled,
                        showPrivacyOptionsButton = privacyOptionsRequired,
                        onToggleSound = { viewModel.toggleSound() },
                        onToggleMusic = { viewModel.toggleMusic() },
                        onMusicVolumeChange = { viewModel.previewMusicVolume(it) },
                        onMusicVolumeCommit = { viewModel.commitMusicVolume() },
                        onToggleHaptics = { viewModel.toggleHaptics() },
                        onToggleColorBlindCues = { viewModel.toggleColorBlindCues() },
                        onOpenPrivacyOptions = {
                            adManager.showPrivacyOptionsForm(activity)
                        },
                        onDismiss = { viewModel.setSettingsDialogVisible(false) }
                    )
                }
            }
        }
    }
}
