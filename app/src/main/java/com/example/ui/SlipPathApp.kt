package com.example.ui

import android.app.Activity
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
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
import com.example.ui.screens.SettingsDialog
import com.example.ui.screens.ThemesSheet
import com.example.ui.theme.SlipPathTheme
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

    val adUnavailableMsg = stringResource(R.string.ad_unavailable_message)
    val dailyCopiedMsg = stringResource(R.string.daily_result_copied)
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> viewModel.refreshToday()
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
                is SlipPathEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is SlipPathEvent.LevelFinishedForAds -> {
                    if (event.mode == GameMode.CLASSIC || event.mode == GameMode.ZEN) {
                        adManager.recordLevelCompleted()
                    }
                }
            }
        }
    }

    // Back press on gameplay returns cleanly to Home (never triggers an interstitial)
    BackHandler(enabled = state.route == ScreenRoute.GAMEPLAY) {
        viewModel.goHome()
    }

    SlipPathTheme(palette = state.activePalette) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.navigationBarsPadding()
                )
            },
            containerColor = state.activePalette.background
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when (state.route) {
                    ScreenRoute.HOME -> HomeScreen(
                        state = state,
                        adManager = adManager,
                        onPlayClassic = { viewModel.startClassic() },
                        onPlayDaily = { viewModel.startDaily() },
                        onPlayZen = { viewModel.startZen() },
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
                        onTileTap = { tile, v -> viewModel.onTileTapped(tile, v) },
                        onHint = { v -> viewModel.useHint(v) },
                        onUndo = { v -> viewModel.useUndo(v) },
                        onShuffle = { v -> viewModel.useShuffle(v) },
                        onShield = { v -> viewModel.onShieldButtonTapped(v) },
                        onRequestReset = { viewModel.requestResetConfirmation() },
                        onConfirmReset = { viewModel.restartCurrentLevel() },
                        onDismissOverlay = { viewModel.dismissOverlay() },
                        onNextLevel = {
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
                                    scope.launch { snackbarHostState.showSnackbar(adUnavailableMsg) }
                                }
                            )
                        },
                        onWatchAdShield = {
                            adManager.showRewarded(
                                activity = activity,
                                onRewardEarned = { viewModel.grantShieldOrHeartFromAd() },
                                onUnavailable = {
                                    viewModel.dismissOverlay()
                                    scope.launch { snackbarHostState.showSnackbar(adUnavailableMsg) }
                                }
                            )
                        },
                        onWatchAdRevive = {
                            adManager.showRewarded(
                                activity = activity,
                                onRewardEarned = { viewModel.reviveWithAd() },
                                onUnavailable = {
                                    scope.launch { snackbarHostState.showSnackbar(adUnavailableMsg) }
                                }
                            )
                        },
                        onWatchAdSkip = {
                            adManager.showRewarded(
                                activity = activity,
                                onRewardEarned = { viewModel.skipLevelWithAd() },
                                onUnavailable = {
                                    scope.launch { snackbarHostState.showSnackbar(adUnavailableMsg) }
                                }
                            )
                        },
                        onWatchAdDoubleCoins = {
                            adManager.showRewarded(
                                activity = activity,
                                onRewardEarned = { viewModel.claimDoubleCoinsBonus() },
                                onUnavailable = {
                                    scope.launch { snackbarHostState.showSnackbar(adUnavailableMsg) }
                                }
                            )
                        },
                        onShareCopied = {
                            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.S_V2) {
                                scope.launch { snackbarHostState.showSnackbar(dailyCopiedMsg) }
                            }
                        }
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
                        onMusicVolumeCommit = { viewModel.commitMusicVolume(it) },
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
