package com.example.ui.viewmodel

import android.view.View
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.audio.MusicEngine
import com.example.audio.SoundEngine
import com.example.data.local.GamePreferencesRepository
import com.example.domain.CellPos
import com.example.domain.Direction
import com.example.domain.GameMode
import com.example.domain.LevelData
import com.example.domain.LevelGenerator
import com.example.domain.PlayerProgress
import com.example.domain.RaySegment
import com.example.domain.RayTracer
import com.example.domain.SavedLevelSession
import com.example.domain.SavedMoveSnapshot
import com.example.domain.ScoringEngine
import com.example.domain.Tile
import com.example.ui.components.BlockedNudgeAnim
import com.example.ui.components.BlockedRayAnim
import com.example.ui.components.BoardRecoilAnim
import com.example.ui.components.FlashPulse
import com.example.ui.components.FloatingTextPopup
import com.example.ui.components.FlyingTileAnim
import com.example.ui.components.HintRayAnim
import com.example.ui.components.ParticleBurst
import com.example.ui.components.RotatePopAnim
import com.example.ui.components.ThawPopAnim
import com.example.ui.components.TrayRippleWave
import com.example.ui.components.UnlockPopAnim
import com.example.ui.theme.SlipPathPalette
import com.example.ui.theme.SlipPathPalettes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.hypot
import kotlin.math.roundToInt

enum class ScreenRoute { HOME, GAMEPLAY }

enum class GameplayOverlay {
    NONE,
    LEVEL_COMPLETE,
    OUT_OF_HEARTS,
    REWARDED_PROMPT_HINT,
    REWARDED_PROMPT_SHIELD,
    CONFIRM_RESET
}

data class ActiveLevelState(
    val data: LevelData,
    val tiles: List<Tile>,
    val heartsRemaining: Int = 3,
    val shieldsRemaining: Int = 0,
    val mistakes: Int = 0,
    val elapsedSeconds: Int = 0,
    val score: Int = 0,
    val combo: Int = 0,
    val lastClearTimeMs: Long = 0L,
    val undosLeft: Int = 2,
    val shufflesLeft: Int = 1,
    val revivedThisLevel: Boolean = false,
    val movesTaken: Int = 0,
    val undoStack: List<SavedMoveSnapshot> = emptyList(),
    val hintTileIds: Set<Int> = emptySet(),
    val doubleCoinsClaimed: Boolean = false,
    val lastCoinsEarned: Int = 0,
    val parBonusCoins: Int = 0,
    val lastStarsEarned: Int = 3,
    val isReplay: Boolean = false,
    val isNewDailyBest: Boolean = false,
    val isNewBestScore: Boolean = false,
    val beatParTime: Boolean = false,
    val shareCardText: String? = null,
    val isLevelClearing: Boolean = false,
    val levelSpawnNanos: Long = System.nanoTime()
)

data class SlipPathUiState(
    val route: ScreenRoute = ScreenRoute.HOME,
    val isHydrated: Boolean = false,
    val isLoadingLevel: Boolean = false,
    val todayIso: String = LocalDate.now().toString(),
    val progress: PlayerProgress = PlayerProgress(),
    val activeLevel: ActiveLevelState? = null,
    val overlay: GameplayOverlay = GameplayOverlay.NONE,
    val showThemesSheet: Boolean = false,
    val showLevelSelectSheet: Boolean = false,
    val showSettingsDialog: Boolean = false,
    val flyingAnims: List<FlyingTileAnim> = emptyList(),
    val nudgeAnims: List<BlockedNudgeAnim> = emptyList(),
    val blockedRays: List<BlockedRayAnim> = emptyList(),
    val hintRays: List<HintRayAnim> = emptyList(),
    val particles: List<ParticleBurst> = emptyList(),
    val flashes: List<FlashPulse> = emptyList(),
    val thawPops: List<ThawPopAnim> = emptyList(),
    val unlockPops: List<UnlockPopAnim> = emptyList(),
    val rotatePops: List<RotatePopAnim> = emptyList(),
    val recoilAnim: BoardRecoilAnim? = null,
    val trayRipple: TrayRippleWave? = null,
    val popups: List<FloatingTextPopup> = emptyList()
) {
    val activePalette: SlipPathPalette
        get() = SlipPathPalettes.byId(progress.selectedThemeId)

    val isDailyCompletedToday: Boolean
        get() = progress.lastDailyCompletedIso == todayIso

    val canSkipCurrentLevel: Boolean
        get() {
            val lvl = activeLevel ?: return false
            if (lvl.data.mode != GameMode.CLASSIC || lvl.isReplay) return false
            val key = "${lvl.data.mode}_${lvl.data.levelNumber}"
            return (progress.consecutiveFailures[key] ?: 0) >= 2
        }
}

sealed interface SlipPathEvent {
    data class ShowMessage(@StringRes val resId: Int, val args: List<Any> = emptyList()) : SlipPathEvent
    data class LevelFinishedForAds(val mode: GameMode, val levelNumber: Int) : SlipPathEvent
}

class SlipPathViewModel(
    private val repository: GamePreferencesRepository,
    private val soundEngine: SoundEngine,
    private val musicEngine: MusicEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(SlipPathUiState())
    val uiState: StateFlow<SlipPathUiState> = _uiState.asStateFlow()

    private val _events = MutableSharedFlow<SlipPathEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<SlipPathEvent> = _events.asSharedFlow()

    private var timerJob: Job? = null
    private var levelGenJob: Job? = null
    private var clearFinaleJob: Job? = null
    private var animCleanupJob: Job? = null
    private var comboExpiryJob: Job? = null
    private var persistJob: Job? = null
    private var hintJob: Job? = null
    private var shuffleJob: Job? = null
    private var skipJob: Job? = null
    private var deadlockCheckJob: Job? = null
    @Volatile private var isEquippingShield: Boolean = false
    @Volatile private var isAppInForeground: Boolean = true
    private var lastMusicSettings: Triple<String, Boolean, Float>? = null
    private var lastPreviewMusicVolume: Float = 0.45f
    private var burstSeed = 1
    private var nextPopupId = 1

    init {
        viewModelScope.launch {
            repository.progressFlow.collect { progress ->
                soundEngine.soundEnabled = progress.soundEnabled
                soundEngine.hapticsEnabled = progress.hapticsEnabled
                lastPreviewMusicVolume = progress.musicVolume

                val nextMusic = Triple(progress.selectedThemeId, progress.musicEnabled, progress.musicVolume)
                if (nextMusic != lastMusicSettings) {
                    lastMusicSettings = nextMusic
                    musicEngine.applySettings(
                        themeId = progress.selectedThemeId,
                        enabled = progress.musicEnabled,
                        volume = progress.musicVolume
                    )
                }
                _uiState.update { it.copy(progress = progress, isHydrated = true) }
            }
        }
    }

    fun refreshToday() {
        val currentToday = LocalDate.now().toString()
        if (_uiState.value.todayIso != currentToday) {
            _uiState.update { it.copy(todayIso = currentToday) }
        }
    }

    fun onAppResumed() {
        isAppInForeground = true
        refreshToday()
        val active = _uiState.value.activeLevel
        if (active != null && active.combo > 0 && active.lastClearTimeMs > 0L && !active.isLevelClearing) {
            scheduleComboExpiry(active.lastClearTimeMs)
        }
    }

    fun onAppBackgrounded() {
        isAppInForeground = false
        comboExpiryJob?.cancel()
        comboExpiryJob = null
        persistActiveSession(immediate = true)
    }

    fun startClassic(resumeIfAvailable: Boolean = true) {
        val state = _uiState.value
        if (!state.isHydrated) return
        val prog = state.progress
        val saved = prog.savedClassicSession
        if (resumeIfAvailable && saved != null && saved.levelNumber == prog.currentClassicLevel && saved.currentTiles.isNotEmpty()) {
            openSavedSession(saved)
        } else {
            generateAndStart(GameMode.CLASSIC, prog.currentClassicLevel, prog.currentClassicLevel, isReplay = false)
        }
    }

    fun startClassicLevel(levelNumber: Int) {
        val state = _uiState.value
        if (!state.isHydrated) return
        val clamped = levelNumber.coerceIn(1, state.progress.highestClassicLevel.coerceAtLeast(1))
        val isReplay = clamped < state.progress.highestClassicLevel
        _uiState.update { it.copy(showLevelSelectSheet = false) }
        generateAndStart(GameMode.CLASSIC, clamped, clamped, isReplay = isReplay)
    }

    fun startDaily() {
        val state = _uiState.value
        if (!state.isHydrated) return
        val today = LocalDate.now()
        val seedInt = LevelGenerator.dateToSeedInt(today)
        val displayNum = LevelGenerator.dailyDisplayNumber(today)
        val saved = state.progress.savedDailySession
        if (saved != null && saved.levelNumber == seedInt && saved.currentTiles.isNotEmpty()) {
            openSavedSession(saved)
        } else {
            generateAndStart(GameMode.DAILY, seedInt, displayNum, isReplay = false)
        }
    }

    fun startZen() {
        val state = _uiState.value
        if (!state.isHydrated) return
        val lvl = state.progress.zenLevel
        generateAndStart(GameMode.ZEN, lvl, lvl, isReplay = false)
    }

    fun goHome() {
        levelGenJob?.cancel()
        levelGenJob = null
        clearFinaleJob?.cancel()
        clearFinaleJob = null
        animCleanupJob?.cancel()
        animCleanupJob = null
        comboExpiryJob?.cancel()
        comboExpiryJob = null
        hintJob?.cancel()
        hintJob = null
        shuffleJob?.cancel()
        shuffleJob = null
        skipJob?.cancel()
        skipJob = null
        deadlockCheckJob?.cancel()
        deadlockCheckJob = null
        persistActiveSession(immediate = true)
        stopTimer()
        _uiState.update {
            it.copy(
                route = ScreenRoute.HOME,
                isLoadingLevel = false,
                overlay = GameplayOverlay.NONE,
                todayIso = LocalDate.now().toString(),
                flyingAnims = emptyList(),
                nudgeAnims = emptyList(),
                blockedRays = emptyList(),
                hintRays = emptyList(),
                particles = emptyList(),
                flashes = emptyList(),
                thawPops = emptyList(),
                unlockPops = emptyList(),
                rotatePops = emptyList(),
                recoilAnim = null,
                trayRipple = null,
                popups = emptyList()
            )
        }
    }

    private fun openSavedSession(saved: SavedLevelSession) {
        levelGenJob?.cancel()
        levelGenJob = null
        clearFinaleJob?.cancel()
        clearFinaleJob = null
        animCleanupJob?.cancel()
        animCleanupJob = null
        comboExpiryJob?.cancel()
        comboExpiryJob = null
        hintJob?.cancel()
        hintJob = null
        shuffleJob?.cancel()
        shuffleJob = null
        deadlockCheckJob?.cancel()
        deadlockCheckJob = null
        val levelData = LevelData(
            mode = saved.mode,
            levelNumber = saved.levelNumber,
            size = saved.size,
            mask = saved.mask,
            activeMaskCells = saved.activeMaskCells,
            portals = saved.portals,
            initialTiles = saved.initialTiles,
            initialSolutionOrder = emptyList(),
            displayNumber = saved.displayNumber,
            deflectors = saved.deflectors,
            wallCells = saved.wallCells,
            parTimeSeconds = saved.parTimeSeconds,
            complexityRating = saved.complexityRating
        )
        val initialOverlay = if (saved.mode != GameMode.ZEN && saved.heartsRemaining <= 0) {
            GameplayOverlay.OUT_OF_HEARTS
        } else {
            GameplayOverlay.NONE
        }
        val isReplay = saved.mode == GameMode.CLASSIC &&
            saved.levelNumber < _uiState.value.progress.highestClassicLevel
        // Restore combo only when time remains in the window so HUD never displays a phantom expired combo
        val hasLiveCombo = saved.remainingComboMs > 0L && saved.combo > 0
        val restoredCombo = if (hasLiveCombo) saved.combo else 0
        val restoredLastClearMs = if (hasLiveCombo) {
            System.currentTimeMillis() - (ScoringEngine.COMBO_WINDOW_MS - saved.remainingComboMs.coerceAtMost(ScoringEngine.COMBO_WINDOW_MS))
        } else 0L

        _uiState.update {
            it.copy(
                route = ScreenRoute.GAMEPLAY,
                isLoadingLevel = false,
                overlay = initialOverlay,
                activeLevel = ActiveLevelState(
                    data = levelData,
                    tiles = saved.currentTiles,
                    heartsRemaining = saved.heartsRemaining,
                    shieldsRemaining = saved.shieldsRemaining,
                    mistakes = saved.mistakes,
                    elapsedSeconds = saved.elapsedSeconds,
                    score = saved.score,
                    combo = restoredCombo,
                    lastClearTimeMs = restoredLastClearMs,
                    undosLeft = saved.undosLeft,
                    shufflesLeft = saved.shufflesLeft,
                    revivedThisLevel = saved.revivedThisLevel,
                    movesTaken = saved.movesTaken,
                    undoStack = saved.undoStack,
                    isReplay = isReplay,
                    levelSpawnNanos = System.nanoTime()
                ),
                flyingAnims = emptyList(),
                nudgeAnims = emptyList(),
                blockedRays = emptyList(),
                hintRays = emptyList(),
                particles = emptyList(),
                flashes = emptyList(),
                thawPops = emptyList(),
                unlockPops = emptyList(),
                rotatePops = emptyList(),
                recoilAnim = null,
                trayRipple = null,
                popups = emptyList()
            )
        }
        if (initialOverlay == GameplayOverlay.NONE) {
            startTimer()
            if (hasLiveCombo) scheduleComboExpiry(restoredLastClearMs)
        } else {
            stopTimer()
        }
    }

    private fun generateAndStart(mode: GameMode, levelNumber: Int, displayNumber: Int, isReplay: Boolean) {
        levelGenJob?.cancel()
        clearFinaleJob?.cancel()
        clearFinaleJob = null
        animCleanupJob?.cancel()
        animCleanupJob = null
        comboExpiryJob?.cancel()
        comboExpiryJob = null
        persistJob?.cancel()
        persistJob = null
        hintJob?.cancel()
        hintJob = null
        shuffleJob?.cancel()
        shuffleJob = null
        deadlockCheckJob?.cancel()
        deadlockCheckJob = null
        stopTimer()
        _uiState.update {
            it.copy(
                route = ScreenRoute.GAMEPLAY,
                isLoadingLevel = true,
                overlay = GameplayOverlay.NONE,
                flyingAnims = emptyList(),
                nudgeAnims = emptyList(),
                blockedRays = emptyList(),
                hintRays = emptyList(),
                particles = emptyList(),
                flashes = emptyList(),
                thawPops = emptyList(),
                unlockPops = emptyList(),
                rotatePops = emptyList(),
                recoilAnim = null,
                trayRipple = null,
                popups = emptyList()
            )
        }

        levelGenJob = viewModelScope.launch {
            val data = withContext(Dispatchers.Default) {
                LevelGenerator.generate(mode, levelNumber, displayNumber)
            }
            val active = ActiveLevelState(
                data = data,
                tiles = data.initialTiles,
                heartsRemaining = if (mode == GameMode.ZEN) 99 else 3,
                shieldsRemaining = 0,
                isReplay = isReplay,
                levelSpawnNanos = System.nanoTime()
            )
            _uiState.update {
                it.copy(isLoadingLevel = false, activeLevel = active)
            }
            persistActiveSession()
            startTimer()
        }
    }

    private fun startTimer() {
        stopTimer()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1_000L)
                val current = _uiState.value
                val lvl = current.activeLevel
                if (isAppInForeground &&
                    current.route == ScreenRoute.GAMEPLAY &&
                    current.overlay == GameplayOverlay.NONE &&
                    !current.showSettingsDialog &&
                    !current.showThemesSheet &&
                    !current.showLevelSelectSheet &&
                    !current.isLoadingLevel &&
                    lvl != null &&
                    !lvl.isLevelClearing
                ) {
                    _uiState.update { state ->
                        state.activeLevel?.takeIf { !it.isLevelClearing }?.let { activeLvl ->
                            state.copy(activeLevel = activeLvl.copy(elapsedSeconds = activeLvl.elapsedSeconds + 1))
                        } ?: state
                    }
                }
            }
        }
    }

    private fun stopTimer() {
        timerJob?.cancel()
        timerJob = null
    }

    private fun scheduleComboExpiry(clearTimeMs: Long) {
        comboExpiryJob?.cancel()
        val elapsed = (System.currentTimeMillis() - clearTimeMs).coerceAtLeast(0L)
        val remaining = (ScoringEngine.COMBO_WINDOW_MS - elapsed).coerceAtLeast(0L)
        comboExpiryJob = viewModelScope.launch {
            delay(remaining + 30L)
            _uiState.update { state ->
                val live = state.activeLevel ?: return@update state
                if (live.lastClearTimeMs == clearTimeMs && !live.isLevelClearing) {
                    state.copy(activeLevel = live.copy(combo = 0, lastClearTimeMs = 0L))
                } else {
                    state
                }
            }
        }
    }

    fun playHoldTick(view: View? = null) {
        soundEngine.playHoldTick(view)
    }

    fun onTileTapped(tile: Tile, view: View? = null) {
        val state = _uiState.value
        val active = state.activeLevel ?: return
        if (state.overlay != GameplayOverlay.NONE || state.isLoadingLevel || active.isLevelClearing) return

        val group = RayTracer.getTileGroup(tile, active.tiles)
        if (group.any { it.isFrozen }) {
            handleBlockedTap(
                active = active,
                group = group,
                recoilDir = tile.direction,
                blockerCells = emptyList(),
                rayAnims = emptyList(),
                view = view,
                hintMsgRes = R.string.msg_ice_locked
            )
            return
        }

        val lockedTile = group.firstOrNull { it.isLocked }
        if (lockedTile != null) {
            val matchingKeyCells = active.tiles.filter { it.keyId == lockedTile.lockId }.map { it.pos }
            handleBlockedTap(
                active = active,
                group = group,
                recoilDir = tile.direction,
                blockerCells = matchingKeyCells,
                rayAnims = emptyList(),
                view = view,
                hintMsgRes = R.string.msg_locked_tile
            )
            return
        }

        val portalMap = RayTracer.buildPortalMap(active.data.portals)
        val maskSet = active.data.maskSet
        val wallSet = active.data.wallSet
        val deflectorMap = active.data.deflectorMap
        val eval = RayTracer.evaluateGroup(
            size = active.data.size,
            group = group,
            allTiles = active.tiles,
            portalMap = portalMap,
            maskCells = maskSet,
            wallCells = wallSet,
            deflectors = deflectorMap
        )
        val allClear = eval.values.all { it.isClear }

        if (!allClear) {
            val blockedMsgRes = if (group.size > 1) R.string.msg_twins_blocked else null
            val blockerCells = eval.values.mapNotNull { it.blockerPos }
            val rayAnims = eval.values.filter { !it.isClear && it.segments.isNotEmpty() }.map {
                BlockedRayAnim(segments = it.segments, startNanos = System.nanoTime())
            }
            handleBlockedTap(
                active = active,
                group = group,
                recoilDir = tile.direction,
                blockerCells = blockerCells,
                rayAnims = rayAnims,
                view = view,
                hintMsgRes = blockedMsgRes
            )
            return
        }

        // CLEAR! Launch animation, portal warp bursts, deflector sparks, ice shards, unlocks, spins & harmonic chime
        val nowNanos = System.nanoTime()
        val nowMs = System.currentTimeMillis()
        val scoreRes = ScoringEngine.evaluateClear(
            previousCombo = active.combo,
            lastClearTimestampMs = active.lastClearTimeMs,
            nowMs = nowMs,
            tilesClearedInMove = group.size
        )

        val usedPortal = eval.values.any { it.usedPortalIds.isNotEmpty() }
        val usedDeflector = eval.values.any { it.bouncedDeflectors.isNotEmpty() }
        when {
            usedPortal -> soundEngine.playWarp(view)
            usedDeflector -> soundEngine.playDeflect(view)
            else -> soundEngine.playClear(scoreRes.soundPitchRate, view)
        }

        val groupIds = group.map { it.id }.toHashSet()
        val remainingRaw = active.tiles.filterNot { it.id in groupIds }
        val effects = RayTracer.applyMoveEffects(remainingRaw, group)
        val remainingTiles = effects.updatedTiles
        val meltedPositions = effects.meltedPositions
        val unlockedPositions = effects.unlockedPositions
        val rotatedPositions = effects.rotatedPositions

        if (meltedPositions.isNotEmpty()) {
            soundEngine.playIceMelt()
        }
        if (unlockedPositions.isNotEmpty()) {
            soundEngine.playUnlock()
        }
        if (rotatedPositions.isNotEmpty()) {
            soundEngine.playSpin()
        }

        val palette = state.activePalette
        val newFlying = group.mapNotNull { t ->
            eval[t.id]?.let { ray ->
                FlyingTileAnim(tile = t, segments = ray.segments, startNanos = nowNanos)
            }
        }
        val newParticles = ArrayList<ParticleBurst>(group.size + meltedPositions.size + unlockedPositions.size + 4)
        val newFlashes = ArrayList<FlashPulse>(meltedPositions.size + unlockedPositions.size + 6)

        for (t in group) {
            newParticles.add(
                ParticleBurst(
                    originRow = t.row.toFloat(),
                    originCol = t.col.toFloat(),
                    color = palette.colorFor(t.direction),
                    startNanos = nowNanos,
                    seed = burstSeed++
                )
            )
            val ray = eval[t.id]
            if (ray != null && ray.segments.size >= 2) {
                spawnPortalBursts(ray.segments, active.data.size, palette, nowNanos, newFlashes, newParticles)
                spawnDeflectorSparks(ray.segments, palette, nowNanos, newFlashes, newParticles)
            }
        }

        val newThawPops = ArrayList<ThawPopAnim>(meltedPositions.size)
        for (pos in meltedPositions) {
            newFlashes.add(FlashPulse(cell = pos, color = palette.iceTint, startNanos = nowNanos))
            newParticles.add(
                ParticleBurst(
                    originRow = pos.row.toFloat(),
                    originCol = pos.col.toFloat(),
                    color = palette.iceTint,
                    startNanos = nowNanos,
                    seed = burstSeed++,
                    isIceShard = true,
                    durationNanos = 540_000_000L
                )
            )
            newThawPops.add(ThawPopAnim(cell = pos, startNanos = nowNanos))
        }

        val newUnlockPops = ArrayList<UnlockPopAnim>(unlockedPositions.size)
        for (pos in unlockedPositions) {
            newFlashes.add(FlashPulse(cell = pos, color = palette.warning, startNanos = nowNanos))
            newParticles.add(
                ParticleBurst(
                    originRow = pos.row.toFloat(),
                    originCol = pos.col.toFloat(),
                    color = palette.warning,
                    startNanos = nowNanos,
                    seed = burstSeed++,
                    durationNanos = 460_000_000L
                )
            )
            newUnlockPops.add(UnlockPopAnim(cell = pos, startNanos = nowNanos))
        }

        val prevById = remainingRaw.associateBy { it.id }
        val newRotatePops = ArrayList<RotatePopAnim>(rotatedPositions.size)
        for (pos in rotatedPositions) {
            val nextTile = remainingTiles.firstOrNull { it.pos == pos } ?: continue
            val prevTile = prevById[nextTile.id] ?: continue
            newFlashes.add(FlashPulse(cell = pos, color = palette.primary, startNanos = nowNanos, durationNanos = 320_000_000L))
            // Visual delta from previous direction into new CW direction using true clockwise steps (not enum ordinal!)
            val cwSteps = effects.rotatedSteps[pos]
                ?: prevTile.direction.clockwiseStepsTo(nextTile.direction).takeIf { it > 0 }
                ?: 1
            val fromDeg = -90f * cwSteps
            newRotatePops.add(RotatePopAnim(tileId = nextTile.id, fromDegrees = fromDeg, startNanos = nowNanos))
        }

        val anchor = group.first()
        val secondaryPopupRow = if (anchor.row == 0) anchor.row + 0.55f else anchor.row - 0.55f
        val newPopups = ArrayList<FloatingTextPopup>(4)
        newPopups.add(
            FloatingTextPopup(
                id = nextPopupId++,
                originRow = anchor.row.toFloat(),
                originCol = anchor.col.toFloat(),
                text = "+${scoreRes.pointsAdded}",
                color = if (palette.isDark) palette.onBackground else palette.primary,
                startNanos = nowNanos
            )
        )
        if (scoreRes.nextCombo >= 2) {
            newPopups.add(
                FloatingTextPopup(
                    id = nextPopupId++,
                    originRow = secondaryPopupRow,
                    originCol = anchor.col.toFloat(),
                    text = "${scoreRes.nextCombo}x COMBO!",
                    color = palette.warningText,
                    startNanos = nowNanos,
                    isCombo = true
                )
            )
        } else if (usedPortal) {
            newPopups.add(
                FloatingTextPopup(
                    id = nextPopupId++,
                    originRow = secondaryPopupRow,
                    originCol = anchor.col.toFloat(),
                    text = "WARP!",
                    color = palette.portalA,
                    startNanos = nowNanos,
                    isCombo = true
                )
            )
        } else if (usedDeflector) {
            newPopups.add(
                FloatingTextPopup(
                    id = nextPopupId++,
                    originRow = secondaryPopupRow,
                    originCol = anchor.col.toFloat(),
                    text = "BOUNCE!",
                    color = palette.arrowRight,
                    startNanos = nowNanos,
                    isCombo = true
                )
            )
        }
        for (pos in meltedPositions.take(1)) {
            newPopups.add(
                FloatingTextPopup(
                    id = nextPopupId++,
                    originRow = pos.row.toFloat(),
                    originCol = pos.col.toFloat(),
                    text = "THAW!",
                    color = palette.iceTint,
                    startNanos = nowNanos,
                    isCombo = true
                )
            )
        }
        for (pos in unlockedPositions.take(1)) {
            newPopups.add(
                FloatingTextPopup(
                    id = nextPopupId++,
                    originRow = pos.row.toFloat(),
                    originCol = pos.col.toFloat(),
                    text = "UNLOCK!",
                    color = palette.warningText,
                    startNanos = nowNanos,
                    isCombo = true
                )
            )
        }
        for (pos in rotatedPositions.take(1)) {
            newPopups.add(
                FloatingTextPopup(
                    id = nextPopupId++,
                    originRow = pos.row.toFloat(),
                    originCol = pos.col.toFloat(),
                    text = "SPIN!",
                    color = palette.primary,
                    startNanos = nowNanos,
                    isCombo = true
                )
            )
        }

        val newUndoStack = (
            active.undoStack + SavedMoveSnapshot(
                tiles = active.tiles,
                movesTaken = active.movesTaken,
                score = active.score,
                combo = active.combo
            )
            ).takeLast(12)

        val updatedActive = active.copy(
            tiles = remainingTiles,
            score = active.score + scoreRes.pointsAdded,
            combo = scoreRes.nextCombo,
            lastClearTimeMs = nowMs,
            movesTaken = active.movesTaken + 1,
            undoStack = newUndoStack,
            hintTileIds = active.hintTileIds - groupIds
        )

        val isBoardCleared = remainingTiles.isEmpty()
        val ripple = if (isBoardCleared) {
            TrayRippleWave(origin = anchor.pos, color = palette.primary, startNanos = nowNanos)
        } else null

        _uiState.update {
            it.copy(
                activeLevel = updatedActive,
                flyingAnims = (it.flyingAnims.filter { a -> nowNanos - a.startNanos < a.durationNanos } + newFlying),
                particles = (it.particles.filter { p -> nowNanos - p.startNanos < p.delayNanos + p.durationNanos } + newParticles),
                flashes = (it.flashes.filter { f -> nowNanos - f.startNanos < f.delayNanos + f.durationNanos } + newFlashes),
                thawPops = (it.thawPops.filter { tp -> nowNanos - tp.startNanos < tp.durationNanos } + newThawPops),
                unlockPops = (it.unlockPops.filter { up -> nowNanos - up.startNanos < up.durationNanos } + newUnlockPops),
                rotatePops = (it.rotatePops.filter { rp -> nowNanos - rp.startNanos < rp.durationNanos } + newRotatePops),
                hintRays = if (isBoardCleared || (active.hintTileIds.isNotEmpty() && groupIds.any { id -> id in active.hintTileIds })) {
                    emptyList()
                } else {
                    it.hintRays.filter { h -> nowNanos - h.startNanos < h.durationNanos }
                },
                trayRipple = ripple ?: it.trayRipple,
                popups = (it.popups.filter { pop -> nowNanos - pop.startNanos < pop.durationNanos } + newPopups).takeLast(12)
            )
        }
        scheduleAnimCleanup()

        if (isBoardCleared) {
            comboExpiryJob?.cancel()
            comboExpiryJob = null
            deadlockCheckJob?.cancel()
            deadlockCheckJob = null
            completeLevel(updatedActive, view)
        } else {
            scheduleComboExpiry(nowMs)
            persistActiveSession(immediate = false)
            if (rotatedPositions.isNotEmpty() || remainingTiles.any { it.rotateOnNeighborClear }) {
                scheduleDeadlockCheck(updatedActive)
            }
        }
    }

    private fun scheduleDeadlockCheck(active: ActiveLevelState) {
        deadlockCheckJob?.cancel()
        if (active.tiles.isEmpty()) return
        val expectedMode = active.data.mode
        val expectedLevel = active.data.levelNumber
        val expectedMoves = active.movesTaken
        deadlockCheckJob = viewModelScope.launch {
            val noMovesLeft = withContext(Dispatchers.Default) {
                RayTracer.countAvailableMoves(
                    size = active.data.size,
                    tiles = active.tiles,
                    portals = active.data.portals,
                    maskCells = active.data.maskSet,
                    wallCells = active.data.wallSet,
                    deflectors = active.data.deflectorMap
                ) == 0
            }
            if (noMovesLeft) {
                val live = _uiState.value.activeLevel ?: return@launch
                if (_uiState.value.overlay == GameplayOverlay.NONE &&
                    !live.isLevelClearing &&
                    live.data.mode == expectedMode &&
                    live.data.levelNumber == expectedLevel &&
                    live.movesTaken == expectedMoves
                ) {
                    _events.tryEmit(SlipPathEvent.ShowMessage(R.string.msg_deadlock_detected))
                }
            }
        }
    }

    /**
     * Inverts cubic smoothstep s*s*(3 - 2*s) on [0, 1] so burst delays hit the exact frame
     * the eased flying tile reaches a portal gate or deflector mirror.
     */
    private fun invertSmoothstep(targetProgress: Float): Float {
        val y = targetProgress.coerceIn(0f, 1f)
        var lo = 0f
        var hi = 1f
        repeat(10) {
            val mid = (lo + hi) * 0.5f
            val valMid = mid * mid * (3f - 2f * mid)
            if (valMid < y) lo = mid else hi = mid
        }
        return (lo + hi) * 0.5f
    }

    private fun spawnPortalBursts(
        segments: List<RaySegment>,
        boardSize: Int,
        palette: SlipPathPalette,
        nowNanos: Long,
        outFlashes: MutableList<FlashPulse>,
        outParticles: MutableList<ParticleBurst>
    ) {
        val segLengths = FloatArray(segments.size)
        var totalLen = 0f
        for (i in segments.indices) {
            val s = segments[i]
            val d = hypot(s.toCol - s.fromCol, s.toRow - s.fromRow).coerceAtLeast(0.001f)
            segLengths[i] = d
            totalLen += d
        }
        val maxIdx = (boardSize - 1).coerceAtLeast(0)
        val animDurationNanos = 380_000_000f
        var cumulative = 0f
        for (i in 0 until segments.lastIndex) {
            val seg = segments[i]
            cumulative += segLengths[i]
            val portalId = seg.exitsViaPortalId ?: continue
            val delayNanos = (invertSmoothstep(cumulative / totalLen) * animDurationNanos).toLong().coerceAtLeast(0L)
            // Use roundToInt() and clamp inside board so +/-0.55f edge offsets map back to the exact portal cell
            val exitPos = CellPos(
                seg.toRow.roundToInt().coerceIn(0, maxIdx),
                seg.toCol.roundToInt().coerceIn(0, maxIdx)
            )
            val nextSeg = segments[i + 1]
            val enterPos = CellPos(
                nextSeg.fromRow.roundToInt().coerceIn(0, maxIdx),
                nextSeg.fromCol.roundToInt().coerceIn(0, maxIdx)
            )
            val pairColor = when (portalId % 3) {
                0 -> palette.portalA
                1 -> palette.portalB
                else -> palette.warning
            }

            outFlashes.add(FlashPulse(cell = exitPos, color = pairColor, startNanos = nowNanos, delayNanos = delayNanos))
            outParticles.add(
                ParticleBurst(
                    originRow = seg.toRow,
                    originCol = seg.toCol,
                    color = pairColor,
                    startNanos = nowNanos,
                    seed = burstSeed++,
                    delayNanos = delayNanos,
                    durationNanos = 380_000_000L
                )
            )
            outFlashes.add(
                FlashPulse(cell = enterPos, color = pairColor, startNanos = nowNanos, delayNanos = delayNanos + 28_000_000L)
            )
            outParticles.add(
                ParticleBurst(
                    originRow = nextSeg.fromRow,
                    originCol = nextSeg.fromCol,
                    color = pairColor,
                    startNanos = nowNanos,
                    seed = burstSeed++,
                    delayNanos = delayNanos + 28_000_000L,
                    durationNanos = 380_000_000L
                )
            )
        }
    }

    private fun spawnDeflectorSparks(
        segments: List<RaySegment>,
        palette: SlipPathPalette,
        nowNanos: Long,
        outFlashes: MutableList<FlashPulse>,
        outParticles: MutableList<ParticleBurst>
    ) {
        val segLengths = FloatArray(segments.size)
        var totalLen = 0f
        for (i in segments.indices) {
            val s = segments[i]
            val d = hypot(s.toCol - s.fromCol, s.toRow - s.fromRow).coerceAtLeast(0.001f)
            segLengths[i] = d
            totalLen += d
        }
        val animDurationNanos = 380_000_000f
        var cumulative = 0f
        for (i in 0 until segments.lastIndex) {
            val seg = segments[i]
            cumulative += segLengths[i]
            val bounceCell = seg.bouncedAtDeflector ?: continue
            val delayNanos = (invertSmoothstep(cumulative / totalLen) * animDurationNanos).toLong().coerceAtLeast(0L)
            outFlashes.add(FlashPulse(cell = bounceCell, color = palette.arrowRight, startNanos = nowNanos, delayNanos = delayNanos, durationNanos = 320_000_000L))
            outParticles.add(
                ParticleBurst(
                    originRow = bounceCell.row.toFloat(),
                    originCol = bounceCell.col.toFloat(),
                    color = palette.arrowRight,
                    startNanos = nowNanos,
                    seed = burstSeed++,
                    delayNanos = delayNanos,
                    durationNanos = 300_000_000L
                )
            )
        }
    }

    /**
     * Prunes finished animation lists from state once the longest active effect expires
     * so SlipPathBoardCanvas stops its withFrameNanos loop and idles at 0 fps.
     */
    private fun scheduleAnimCleanup() {
        animCleanupJob?.cancel()
        animCleanupJob = viewModelScope.launch {
            val s = _uiState.value
            val now = System.nanoTime()
            var maxEnd = now
            s.flyingAnims.forEach { end -> maxEnd = maxOf(maxEnd, end.startNanos + end.durationNanos) }
            s.nudgeAnims.forEach { end -> maxEnd = maxOf(maxEnd, end.startNanos + end.durationNanos) }
            s.blockedRays.forEach { end -> maxEnd = maxOf(maxEnd, end.startNanos + end.durationNanos) }
            s.hintRays.forEach { end -> maxEnd = maxOf(maxEnd, end.startNanos + end.durationNanos) }
            s.particles.forEach { end -> maxEnd = maxOf(maxEnd, end.startNanos + end.delayNanos + end.durationNanos) }
            s.flashes.forEach { end -> maxEnd = maxOf(maxEnd, end.startNanos + end.delayNanos + end.durationNanos) }
            s.thawPops.forEach { end -> maxEnd = maxOf(maxEnd, end.startNanos + end.durationNanos) }
            s.unlockPops.forEach { end -> maxEnd = maxOf(maxEnd, end.startNanos + end.durationNanos) }
            s.rotatePops.forEach { end -> maxEnd = maxOf(maxEnd, end.startNanos + end.durationNanos) }
            s.recoilAnim?.let { maxEnd = maxOf(maxEnd, it.startNanos + it.durationNanos) }
            s.trayRipple?.let { maxEnd = maxOf(maxEnd, it.startNanos + it.durationNanos) }
            s.popups.forEach { end -> maxEnd = maxOf(maxEnd, end.startNanos + end.durationNanos) }

            val waitMs = ((maxEnd - now) / 1_000_000L).coerceAtLeast(0L) + 40L
            delay(waitMs)
            val cutoff = System.nanoTime()
            _uiState.update { cur ->
                cur.copy(
                    flyingAnims = cur.flyingAnims.filter { cutoff - it.startNanos < it.durationNanos },
                    nudgeAnims = cur.nudgeAnims.filter { cutoff - it.startNanos < it.durationNanos },
                    blockedRays = cur.blockedRays.filter { cutoff - it.startNanos < it.durationNanos },
                    hintRays = cur.hintRays.filter { cutoff - it.startNanos < it.durationNanos },
                    particles = cur.particles.filter { cutoff - it.startNanos < it.delayNanos + it.durationNanos },
                    flashes = cur.flashes.filter { cutoff - it.startNanos < it.delayNanos + it.durationNanos },
                    thawPops = cur.thawPops.filter { cutoff - it.startNanos < it.durationNanos },
                    unlockPops = cur.unlockPops.filter { cutoff - it.startNanos < it.durationNanos },
                    rotatePops = cur.rotatePops.filter { cutoff - it.startNanos < it.durationNanos },
                    recoilAnim = cur.recoilAnim?.takeIf { cutoff - it.startNanos < it.durationNanos },
                    trayRipple = cur.trayRipple?.takeIf { cutoff - it.startNanos < it.durationNanos },
                    popups = cur.popups.filter { cutoff - it.startNanos < it.durationNanos }
                )
            }
        }
    }

    private fun handleBlockedTap(
        active: ActiveLevelState,
        group: List<Tile>,
        recoilDir: Direction,
        blockerCells: List<CellPos>,
        rayAnims: List<BlockedRayAnim>,
        view: View?,
        @StringRes hintMsgRes: Int?
    ) {
        comboExpiryJob?.cancel()
        comboExpiryJob = null
        soundEngine.playBlocked(view)
        val nowNanos = System.nanoTime()
        val palette = _uiState.value.activePalette
        val nudges = group.map { BlockedNudgeAnim(it.id, it.direction, nowNanos) }
        val flashTargets = (group.map { it.pos } + blockerCells).distinct()
        val blockerFlashes = flashTargets.map { FlashPulse(it, palette.warning, nowNanos) }
        val recoil = BoardRecoilAnim(direction = recoilDir, startNanos = nowNanos)

        if (active.data.mode == GameMode.ZEN) {
            _uiState.update {
                it.copy(
                    activeLevel = active.copy(combo = 0, lastClearTimeMs = 0L),
                    nudgeAnims = it.nudgeAnims.filter { n -> nowNanos - n.startNanos < n.durationNanos } + nudges,
                    blockedRays = it.blockedRays.filter { r -> nowNanos - r.startNanos < r.durationNanos } + rayAnims,
                    flashes = it.flashes.filter { f -> nowNanos - f.startNanos < f.delayNanos + f.durationNanos } + blockerFlashes,
                    recoilAnim = recoil
                )
            }
            scheduleAnimCleanup()
            if (hintMsgRes != null) _events.tryEmit(SlipPathEvent.ShowMessage(hintMsgRes))
            return
        }

        if (active.shieldsRemaining > 0) {
            val shielded = active.copy(shieldsRemaining = active.shieldsRemaining - 1, combo = 0, lastClearTimeMs = 0L)
            _uiState.update {
                it.copy(
                    activeLevel = shielded,
                    nudgeAnims = it.nudgeAnims.filter { n -> nowNanos - n.startNanos < n.durationNanos } + nudges,
                    blockedRays = it.blockedRays.filter { r -> nowNanos - r.startNanos < r.durationNanos } + rayAnims,
                    flashes = it.flashes.filter { f -> nowNanos - f.startNanos < f.delayNanos + f.durationNanos } + blockerFlashes,
                    recoilAnim = recoil
                )
            }
            scheduleAnimCleanup()
            _events.tryEmit(SlipPathEvent.ShowMessage(R.string.msg_shield_absorbed))
            persistActiveSession()
            return
        }

        val nextHearts = (active.heartsRemaining - 1).coerceAtLeast(0)
        val nextMistakes = active.mistakes + 1
        val updated = active.copy(
            heartsRemaining = nextHearts,
            mistakes = nextMistakes,
            combo = 0,
            lastClearTimeMs = 0L
        )

        if (nextHearts == 0) {
            stopTimer()
            if (!active.isReplay && active.data.mode == GameMode.CLASSIC) {
                val failKey = "${active.data.mode}_${active.data.levelNumber}"
                viewModelScope.launch {
                    repository.update { prog ->
                        val count = (prog.consecutiveFailures[failKey] ?: 0) + 1
                        prog.copy(consecutiveFailures = prog.consecutiveFailures + (failKey to count))
                    }
                }
            }
            _uiState.update {
                it.copy(
                    activeLevel = updated,
                    overlay = GameplayOverlay.OUT_OF_HEARTS,
                    nudgeAnims = it.nudgeAnims.filter { n -> nowNanos - n.startNanos < n.durationNanos } + nudges,
                    blockedRays = it.blockedRays.filter { r -> nowNanos - r.startNanos < r.durationNanos } + rayAnims,
                    flashes = it.flashes.filter { f -> nowNanos - f.startNanos < f.delayNanos + f.durationNanos } + blockerFlashes,
                    recoilAnim = recoil
                )
            }
            scheduleAnimCleanup()
            persistActiveSession()
        } else {
            _uiState.update {
                it.copy(
                    activeLevel = updated,
                    nudgeAnims = it.nudgeAnims.filter { n -> nowNanos - n.startNanos < n.durationNanos } + nudges,
                    blockedRays = it.blockedRays.filter { r -> nowNanos - r.startNanos < r.durationNanos } + rayAnims,
                    flashes = it.flashes.filter { f -> nowNanos - f.startNanos < f.delayNanos + f.durationNanos } + blockerFlashes,
                    recoilAnim = recoil
                )
            }
            scheduleAnimCleanup()
            if (hintMsgRes != null) _events.tryEmit(SlipPathEvent.ShowMessage(hintMsgRes))
            persistActiveSession()
        }
    }

    private fun completeLevel(active: ActiveLevelState, view: View?) {
        stopTimer()
        clearFinaleJob?.cancel()
        comboExpiryJob?.cancel()
        comboExpiryJob = null
        persistJob?.cancel()
        persistJob = null
        soundEngine.playVictory(view)

        val stars = ScoringEngine.calculateStars(active.data.mode, active.mistakes)
        val progSnapshot = _uiState.value.progress
        val prevStars = if (active.data.mode == GameMode.CLASSIC) {
            progSnapshot.levelStars[active.data.levelNumber] ?: 0
        } else 0
        val baseCoins = if (active.data.mode == GameMode.CLASSIC) {
            ScoringEngine.calculateClassicCompletionReward(active.data.size, prevStars, stars)
        } else {
            ScoringEngine.calculateCoinReward(active.data.mode, active.data.size, stars)
        }
        val beatPar = active.data.parTimeSeconds > 0 && active.elapsedSeconds <= active.data.parTimeSeconds
        val parBonus = ScoringEngine.calculateParBonusCoins(
            mode = active.data.mode,
            elapsedSeconds = active.elapsedSeconds,
            parTimeSeconds = active.data.parTimeSeconds,
            isReplay = active.isReplay,
            previousStars = prevStars
        )
        val coins = baseCoins + parBonus

        val scoreKey = "${active.data.mode}_${active.data.levelNumber}"
        val prevBestScore = progSnapshot.bestScores[scoreKey] ?: 0
        val isNewBestScore = active.score > prevBestScore && active.score > 0
        val failKey = scoreKey

        val dailyDate = if (active.data.mode == GameMode.DAILY) {
            parseDailyDate(active.data.levelNumber)
        } else null
        val shareCard = if (dailyDate != null) {
            val todayIso = dailyDate.toString()
            val yesterdayIso = dailyDate.minusDays(1).toString()
            val projectedStreak = when {
                progSnapshot.lastDailyCompletedIso == todayIso -> progSnapshot.dailyStreak.coerceAtLeast(1)
                progSnapshot.lastDailyCompletedIso == yesterdayIso -> progSnapshot.dailyStreak + 1
                else -> 1
            }
            ScoringEngine.buildDailyShareCard(
                dailyNumber = active.data.displayNumber,
                mistakes = active.mistakes,
                elapsedSeconds = active.elapsedSeconds,
                streak = projectedStreak,
                score = active.score,
                beatPar = beatPar
            )
        } else null

        val clearing = active.copy(isLevelClearing = true)
        _uiState.update { it.copy(activeLevel = clearing) }
        _events.tryEmit(SlipPathEvent.LevelFinishedForAds(active.data.mode, active.data.levelNumber))

        clearFinaleJob = viewModelScope.launch {
            var isNewDailyBest = false
            // Persist immediately so closing the app during the 480ms finale never loses rewards.
            when (active.data.mode) {
                GameMode.CLASSIC -> {
                    if (!active.isReplay) {
                        repository.clearSession(GameMode.CLASSIC)
                    }
                    repository.update { p ->
                        val existingStars = p.levelStars[active.data.levelNumber] ?: 0
                        val updatedStars = p.levelStars + (active.data.levelNumber to maxOf(existingStars, stars))
                        val nextLvl = if (active.isReplay) p.currentClassicLevel else active.data.levelNumber + 1
                        val existingScore = p.bestScores[scoreKey] ?: 0
                        val updatedScores = if (active.score > existingScore) {
                            p.bestScores + (scoreKey to active.score)
                        } else p.bestScores
                        p.copy(
                            coins = p.coins + coins,
                            currentClassicLevel = nextLvl,
                            highestClassicLevel = maxOf(p.highestClassicLevel, active.data.levelNumber + 1),
                            levelStars = updatedStars,
                            bestScores = updatedScores,
                            consecutiveFailures = p.consecutiveFailures - failKey
                        )
                    }
                }
                GameMode.DAILY -> {
                    isNewDailyBest = repository.recordDailyCompletion(
                        today = dailyDate ?: LocalDate.now(),
                        elapsedSeconds = active.elapsedSeconds,
                        shareCard = shareCard.orEmpty(),
                        coinsEarned = coins,
                        scoreKey = scoreKey,
                        score = active.score,
                        boardSize = active.data.size
                    )
                }
                GameMode.ZEN -> {
                    repository.update { p ->
                        val existingScore = p.bestScores[scoreKey] ?: 0
                        val updatedScores = if (active.score > existingScore) {
                            p.bestScores + (scoreKey to active.score)
                        } else p.bestScores
                        p.copy(
                            coins = p.coins + coins,
                            zenLevel = p.zenLevel + 1,
                            bestScores = updatedScores
                        )
                    }
                }
            }

            delay(480L)
            _uiState.update { current ->
                val live = current.activeLevel ?: return@update current
                current.copy(
                    activeLevel = live.copy(
                        lastCoinsEarned = coins,
                        parBonusCoins = parBonus,
                        lastStarsEarned = stars,
                        isNewDailyBest = isNewDailyBest,
                        isNewBestScore = isNewBestScore,
                        beatParTime = beatPar,
                        shareCardText = shareCard
                    ),
                    overlay = GameplayOverlay.LEVEL_COMPLETE
                )
            }
        }
    }

    private fun parseDailyDate(seedInt: Int): LocalDate =
        runCatching {
            val year = seedInt / 10000
            val month = (seedInt / 100) % 100
            val day = seedInt % 100
            LocalDate.of(year, month, day)
        }.getOrElse { LocalDate.now() }

    fun onNextLevelAfterComplete() {
        val active = _uiState.value.activeLevel ?: return
        when (active.data.mode) {
            GameMode.CLASSIC -> {
                val nextNum = active.data.levelNumber + 1
                val isReplay = nextNum < _uiState.value.progress.highestClassicLevel
                generateAndStart(GameMode.CLASSIC, nextNum, nextNum, isReplay = isReplay)
            }
            GameMode.ZEN -> generateAndStart(GameMode.ZEN, active.data.levelNumber + 1, active.data.levelNumber + 1, isReplay = false)
            GameMode.DAILY -> goHome()
        }
    }

    fun claimDoubleCoinsBonus() {
        var bonus = 0
        _uiState.update { current ->
            bonus = 0
            val live = current.activeLevel ?: return@update current
            if (live.doubleCoinsClaimed || live.lastCoinsEarned <= 0) return@update current
            bonus = live.lastCoinsEarned
            current.copy(activeLevel = live.copy(doubleCoinsClaimed = true, lastCoinsEarned = bonus * 2))
        }
        if (bonus <= 0) return
        viewModelScope.launch {
            repository.update { it.copy(coins = it.coins + bonus) }
        }
        _events.tryEmit(SlipPathEvent.ShowMessage(R.string.msg_bonus_coins, listOf(bonus)))
    }

    fun useHint(view: View? = null) {
        val state = _uiState.value
        val active = state.activeLevel ?: return
        if (state.overlay != GameplayOverlay.NONE || active.isLevelClearing || hintJob?.isActive == true) return
        soundEngine.playTap(view)

        if (state.progress.hints <= 0) {
            _uiState.update { it.copy(overlay = GameplayOverlay.REWARDED_PROMPT_HINT) }
            return
        }

        val expectedMode = active.data.mode
        val expectedLevel = active.data.levelNumber
        val expectedMoves = active.movesTaken

        hintJob = viewModelScope.launch {
            val hintId = withContext(Dispatchers.Default) {
                RayTracer.findNextHintTileId(
                    size = active.data.size,
                    tiles = active.tiles,
                    portals = active.data.portals,
                    maskCells = active.data.maskSet,
                    wallCells = active.data.wallSet,
                    deflectors = active.data.deflectorMap
                )
            }
            val live = _uiState.value.activeLevel ?: return@launch
            if (_uiState.value.overlay != GameplayOverlay.NONE ||
                live.isLevelClearing ||
                live.data.mode != expectedMode ||
                live.data.levelNumber != expectedLevel ||
                live.movesTaken != expectedMoves
            ) {
                return@launch
            }
            if (hintId == null) {
                _events.tryEmit(SlipPathEvent.ShowMessage(R.string.msg_try_shuffle))
                return@launch
            }
            if (!repository.tryConsumeHint()) {
                _uiState.update { it.copy(overlay = GameplayOverlay.REWARDED_PROMPT_HINT) }
                return@launch
            }
            val freshState = _uiState.value
            val freshLive = freshState.activeLevel
            if (freshLive == null ||
                freshState.overlay != GameplayOverlay.NONE ||
                freshLive.isLevelClearing ||
                freshLive.data.mode != expectedMode ||
                freshLive.data.levelNumber != expectedLevel ||
                freshLive.movesTaken != expectedMoves ||
                freshLive.tiles.none { it.id == hintId }
            ) {
                // Refund consumed hint if the board changed during persistence.
                repository.update { it.copy(hints = it.hints + 1) }
                return@launch
            }
            applyHintHighlight(freshLive, hintId)
        }
    }

    fun grantHintFromAd() {
        _uiState.update { it.copy(overlay = GameplayOverlay.NONE) }
        val active = _uiState.value.activeLevel ?: return
        if (hintJob?.isActive == true) return
        val expectedMode = active.data.mode
        val expectedLevel = active.data.levelNumber
        val expectedMoves = active.movesTaken

        hintJob = viewModelScope.launch {
            val hintId = withContext(Dispatchers.Default) {
                RayTracer.findNextHintTileId(
                    size = active.data.size,
                    tiles = active.tiles,
                    portals = active.data.portals,
                    maskCells = active.data.maskSet,
                    wallCells = active.data.wallSet,
                    deflectors = active.data.deflectorMap
                )
            }
            if (hintId != null) {
                val live = _uiState.value.activeLevel
                if (live != null &&
                    !live.isLevelClearing &&
                    live.data.mode == expectedMode &&
                    live.data.levelNumber == expectedLevel &&
                    live.movesTaken == expectedMoves
                ) {
                    applyHintHighlight(live, hintId)
                    _events.tryEmit(SlipPathEvent.ShowMessage(R.string.msg_hint_highlighted))
                } else {
                    repository.update { it.copy(hints = it.hints + 1) }
                }
            } else {
                // Never leave a player empty-handed after watching a rewarded video ad.
                repository.update { it.copy(hints = it.hints + 1) }
                _events.tryEmit(SlipPathEvent.ShowMessage(R.string.msg_try_shuffle))
            }
        }
    }

    private fun applyHintHighlight(active: ActiveLevelState, hintId: Int) {
        val tile = active.tiles.firstOrNull { it.id == hintId } ?: return
        val group = RayTracer.getTileGroup(tile, active.tiles)
        val groupIds = group.map { it.id }.toSet()
        val portalMap = RayTracer.buildPortalMap(active.data.portals)
        val eval = RayTracer.evaluateGroup(
            size = active.data.size,
            group = group,
            allTiles = active.tiles,
            portalMap = portalMap,
            maskCells = active.data.maskSet,
            wallCells = active.data.wallSet,
            deflectors = active.data.deflectorMap
        )
        val palette = _uiState.value.activePalette
        val nowNanos = System.nanoTime()
        val rays = group.mapNotNull { t ->
            eval[t.id]?.takeIf { it.segments.isNotEmpty() }?.let { r ->
                HintRayAnim(segments = r.segments, color = palette.colorFor(t.direction), startNanos = nowNanos)
            }
        }
        _uiState.update {
            it.copy(
                activeLevel = active.copy(hintTileIds = groupIds),
                hintRays = rays
            )
        }
        scheduleAnimCleanup()
    }

    fun useUndo(view: View? = null) {
        val active = _uiState.value.activeLevel ?: return
        if (active.isLevelClearing || active.undosLeft <= 0 || active.undoStack.isEmpty()) return
        comboExpiryJob?.cancel()
        comboExpiryJob = null
        deadlockCheckJob?.cancel()
        deadlockCheckJob = null
        var didUndo = false
        _uiState.update { current ->
            didUndo = false
            val live = current.activeLevel ?: return@update current
            if (live.isLevelClearing || live.undosLeft <= 0 || live.undoStack.isEmpty()) return@update current
            val snap = live.undoStack.last()
            didUndo = true
            current.copy(
                activeLevel = live.copy(
                    tiles = snap.tiles,
                    movesTaken = snap.movesTaken,
                    score = snap.score,
                    undoStack = live.undoStack.dropLast(1),
                    undosLeft = live.undosLeft - 1,
                    hintTileIds = emptySet(),
                    combo = 0,
                    lastClearTimeMs = 0L
                ),
                hintRays = emptyList()
            )
        }
        if (didUndo) {
            soundEngine.playTap(view)
            persistActiveSession()
        }
    }

    fun useShuffle(view: View? = null) {
        val active = _uiState.value.activeLevel ?: return
        if (active.isLevelClearing || active.shufflesLeft <= 0 || shuffleJob?.isActive == true) return
        soundEngine.playTap(view)

        val expectedMode = active.data.mode
        val expectedLevel = active.data.levelNumber
        val expectedMoves = active.movesTaken

        shuffleJob = viewModelScope.launch {
            val reshuffled = withContext(Dispatchers.Default) {
                LevelGenerator.reshuffleRemaining(
                    size = active.data.size,
                    remainingTiles = active.tiles,
                    portals = active.data.portals,
                    saltSeed = System.nanoTime(),
                    maskCells = active.data.maskSet,
                    wallCells = active.data.wallSet,
                    deflectors = active.data.deflectorMap
                )
            }
            if (reshuffled != null) {
                var applied = false
                _uiState.update { current ->
                    applied = false
                    val live = current.activeLevel
                    if (live == null ||
                        current.overlay != GameplayOverlay.NONE ||
                        live.isLevelClearing ||
                        live.data.mode != expectedMode ||
                        live.data.levelNumber != expectedLevel ||
                        live.movesTaken != expectedMoves ||
                        live.shufflesLeft <= 0
                    ) {
                        current
                    } else {
                        applied = true
                        current.copy(
                            activeLevel = live.copy(
                                tiles = reshuffled,
                                shufflesLeft = live.shufflesLeft - 1,
                                hintTileIds = emptySet(),
                                undoStack = emptyList()
                            ),
                            hintRays = emptyList()
                        )
                    }
                }
                if (applied) {
                    persistActiveSession()
                    _events.tryEmit(SlipPathEvent.ShowMessage(R.string.msg_reshuffled))
                }
            } else {
                _events.tryEmit(SlipPathEvent.ShowMessage(R.string.msg_clear_blocker_first))
            }
        }
    }

    fun onShieldButtonTapped(view: View? = null) {
        val state = _uiState.value
        val active = state.activeLevel ?: return
        if (state.overlay != GameplayOverlay.NONE || active.isLevelClearing || isEquippingShield) return
        soundEngine.playTap(view)
        if (active.data.mode == GameMode.ZEN) {
            _events.tryEmit(SlipPathEvent.ShowMessage(R.string.msg_zen_unlimited))
            return
        }
        if (state.progress.shields > 0) {
            isEquippingShield = true
            val expectedMode = active.data.mode
            val expectedLevel = active.data.levelNumber
            viewModelScope.launch {
                try {
                    if (repository.tryConsumeShield()) {
                        var equipped = false
                        _uiState.update { current ->
                            val live = current.activeLevel
                            if (live != null &&
                                !live.isLevelClearing &&
                                live.data.mode == expectedMode &&
                                live.data.levelNumber == expectedLevel
                            ) {
                                equipped = true
                                current.copy(activeLevel = live.copy(shieldsRemaining = live.shieldsRemaining + 1))
                            } else {
                                current
                            }
                        }
                        if (equipped) {
                            _events.tryEmit(SlipPathEvent.ShowMessage(R.string.msg_shield_equipped))
                            persistActiveSession()
                        } else {
                            // Refund if player left the level while consuming.
                            repository.update { it.copy(shields = it.shields + 1) }
                        }
                    } else {
                        _uiState.update { it.copy(overlay = GameplayOverlay.REWARDED_PROMPT_SHIELD) }
                    }
                } finally {
                    isEquippingShield = false
                }
            }
        } else {
            _uiState.update { it.copy(overlay = GameplayOverlay.REWARDED_PROMPT_SHIELD) }
        }
    }

    fun grantShieldOrHeartFromAd() {
        var granted = false
        _uiState.update { current ->
            granted = false
            val live = current.activeLevel ?: return@update current
            val restoredHearts = if (live.heartsRemaining < 3) live.heartsRemaining + 1 else live.heartsRemaining
            granted = true
            current.copy(
                overlay = GameplayOverlay.NONE,
                activeLevel = live.copy(
                    heartsRemaining = restoredHearts,
                    shieldsRemaining = live.shieldsRemaining + 1
                )
            )
        }
        if (!granted) return
        _events.tryEmit(SlipPathEvent.ShowMessage(R.string.msg_shield_granted))
        persistActiveSession()
    }

    fun reviveWithAd() {
        var revived = false
        _uiState.update { current ->
            revived = false
            val live = current.activeLevel ?: return@update current
            revived = true
            current.copy(
                overlay = GameplayOverlay.NONE,
                activeLevel = live.copy(heartsRemaining = 2, revivedThisLevel = true)
            )
        }
        if (!revived) return
        startTimer()
        persistActiveSession()
    }

    fun skipLevelWithAd() {
        if (skipJob?.isActive == true) return
        val active = _uiState.value.activeLevel ?: return
        if (active.data.mode != GameMode.CLASSIC || active.isReplay) return
        val failKey = "${active.data.mode}_${active.data.levelNumber}"
        val nextLvl = active.data.levelNumber + 1
        skipJob = viewModelScope.launch {
            // Await session clearing before starting the next level so clearSession never wipes the new session.
            repository.clearSession(GameMode.CLASSIC)
            repository.update { p ->
                p.copy(
                    currentClassicLevel = nextLvl,
                    highestClassicLevel = maxOf(p.highestClassicLevel, nextLvl),
                    consecutiveFailures = p.consecutiveFailures - failKey
                )
            }
            if (_uiState.value.route == ScreenRoute.GAMEPLAY) {
                generateAndStart(GameMode.CLASSIC, nextLvl, nextLvl, isReplay = false)
            }
        }
    }

    fun requestResetConfirmation() {
        val active = _uiState.value.activeLevel ?: return
        if (active.isLevelClearing) return
        _uiState.update { it.copy(overlay = GameplayOverlay.CONFIRM_RESET) }
    }

    fun dismissOverlay() {
        _uiState.update { it.copy(overlay = GameplayOverlay.NONE) }
    }

    fun restartCurrentLevel() {
        val active = _uiState.value.activeLevel ?: return
        clearFinaleJob?.cancel()
        clearFinaleJob = null
        animCleanupJob?.cancel()
        animCleanupJob = null
        comboExpiryJob?.cancel()
        comboExpiryJob = null
        hintJob?.cancel()
        hintJob = null
        shuffleJob?.cancel()
        shuffleJob = null
        deadlockCheckJob?.cancel()
        deadlockCheckJob = null
        _uiState.update {
            it.copy(
                overlay = GameplayOverlay.NONE,
                activeLevel = ActiveLevelState(
                    data = active.data,
                    tiles = active.data.initialTiles,
                    heartsRemaining = if (active.data.mode == GameMode.ZEN) 99 else 3,
                    isReplay = active.isReplay,
                    levelSpawnNanos = System.nanoTime()
                ),
                flyingAnims = emptyList(),
                nudgeAnims = emptyList(),
                blockedRays = emptyList(),
                hintRays = emptyList(),
                particles = emptyList(),
                flashes = emptyList(),
                thawPops = emptyList(),
                unlockPops = emptyList(),
                rotatePops = emptyList(),
                recoilAnim = null,
                trayRipple = null,
                popups = emptyList()
            )
        }
        startTimer()
        persistActiveSession(immediate = true)
    }

    fun toggleSound() {
        viewModelScope.launch {
            repository.update { it.copy(soundEnabled = !it.soundEnabled) }
        }
    }

    fun toggleMusic() {
        viewModelScope.launch {
            repository.update { it.copy(musicEnabled = !it.musicEnabled) }
        }
    }

    fun previewMusicVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        lastPreviewMusicVolume = clamped
        val prog = _uiState.value.progress
        lastMusicSettings = Triple(prog.selectedThemeId, prog.musicEnabled, clamped)
        musicEngine.applySettings(
            themeId = prog.selectedThemeId,
            enabled = prog.musicEnabled,
            volume = clamped
        )
        _uiState.update {
            it.copy(progress = it.progress.copy(musicVolume = clamped))
        }
    }

    fun commitMusicVolume() {
        val clamped = lastPreviewMusicVolume.coerceIn(0f, 1f)
        val prog = _uiState.value.progress
        lastMusicSettings = Triple(prog.selectedThemeId, prog.musicEnabled, clamped)
        musicEngine.applySettings(
            themeId = prog.selectedThemeId,
            enabled = prog.musicEnabled,
            volume = clamped
        )
        viewModelScope.launch {
            repository.update { it.copy(musicVolume = clamped) }
        }
    }

    fun playMotifChime(view: View? = null) {
        soundEngine.playClear(pitchRate = 1.26f, view = view)
    }

    fun toggleHaptics() {
        viewModelScope.launch {
            repository.update { it.copy(hapticsEnabled = !it.hapticsEnabled) }
        }
    }

    fun toggleColorBlindCues() {
        viewModelScope.launch {
            repository.update { it.copy(colorBlindCuesEnabled = !it.colorBlindCuesEnabled) }
        }
    }

    fun setThemesSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showThemesSheet = visible) }
    }

    fun setLevelSelectSheetVisible(visible: Boolean) {
        _uiState.update { it.copy(showLevelSelectSheet = visible) }
    }

    fun setSettingsDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showSettingsDialog = visible) }
    }

    fun selectOrUnlockTheme(palette: SlipPathPalette) {
        viewModelScope.launch {
            val ok = repository.unlockAndSelectTheme(palette.id, palette.cost)
            if (ok) {
                _events.tryEmit(SlipPathEvent.ShowMessage(R.string.msg_theme_equipped, listOf(palette.name)))
            } else {
                _events.tryEmit(
                    SlipPathEvent.ShowMessage(R.string.msg_theme_need_coins, listOf(palette.cost, palette.name))
                )
            }
        }
    }

    private fun persistActiveSession(immediate: Boolean = true) {
        val active = _uiState.value.activeLevel ?: return
        if (active.data.mode == GameMode.ZEN || active.isReplay || active.tiles.isEmpty()) return
        persistJob?.cancel()
        persistJob = viewModelScope.launch {
            if (!immediate) {
                delay(250L)
            }
            val live = _uiState.value.activeLevel ?: return@launch
            if (live.data.mode == GameMode.ZEN || live.isReplay || live.tiles.isEmpty()) return@launch
            val remainingComboMs = if (live.combo > 0 && live.lastClearTimeMs > 0L) {
                (ScoringEngine.COMBO_WINDOW_MS - (System.currentTimeMillis() - live.lastClearTimeMs)).coerceAtLeast(0L)
            } else 0L
            val session = SavedLevelSession(
                mode = live.data.mode,
                levelNumber = live.data.levelNumber,
                displayNumber = live.data.displayNumber,
                size = live.data.size,
                mask = live.data.mask,
                activeMaskCells = live.data.activeMaskCells,
                portals = live.data.portals,
                initialTiles = live.data.initialTiles,
                currentTiles = live.tiles,
                heartsRemaining = live.heartsRemaining,
                shieldsRemaining = live.shieldsRemaining,
                mistakes = live.mistakes,
                elapsedSeconds = live.elapsedSeconds,
                undosLeft = live.undosLeft,
                shufflesLeft = live.shufflesLeft,
                revivedThisLevel = live.revivedThisLevel,
                movesTaken = live.movesTaken,
                score = live.score,
                combo = if (remainingComboMs > 0L) live.combo else 0,
                undoStack = live.undoStack,
                deflectors = live.data.deflectors,
                wallCells = live.data.wallCells,
                parTimeSeconds = live.data.parTimeSeconds,
                complexityRating = live.data.complexityRating,
                remainingComboMs = remainingComboMs
            )
            repository.saveSession(session)
        }
    }

    override fun onCleared() {
        levelGenJob?.cancel()
        clearFinaleJob?.cancel()
        animCleanupJob?.cancel()
        comboExpiryJob?.cancel()
        persistJob?.cancel()
        hintJob?.cancel()
        shuffleJob?.cancel()
        skipJob?.cancel()
        deadlockCheckJob?.cancel()
        stopTimer()
        // Active session persistence is already triggered in onAppBackgrounded() (ON_STOP) while viewModelScope is live.
        super.onCleared()
    }
}

class SlipPathViewModelFactory(
    private val repository: GamePreferencesRepository,
    private val soundEngine: SoundEngine,
    private val musicEngine: MusicEngine
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return SlipPathViewModel(repository, soundEngine, musicEngine) as T
    }
}
