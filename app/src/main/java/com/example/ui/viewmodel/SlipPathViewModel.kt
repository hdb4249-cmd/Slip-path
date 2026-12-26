package com.example.ui.viewmodel

import android.view.View
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.audio.MusicEngine
import com.example.audio.SoundEngine
import com.example.data.local.GamePreferencesRepository
import com.example.domain.GameMode
import com.example.domain.LevelData
import com.example.domain.LevelGenerator
import com.example.domain.PlayerProgress
import com.example.domain.RayTracer
import com.example.domain.SavedLevelSession
import com.example.domain.SavedMoveSnapshot
import com.example.domain.ScoringEngine
import com.example.domain.Tile
import com.example.ui.components.BlockedNudgeAnim
import com.example.ui.components.BlockedRayAnim
import com.example.ui.components.FlashPulse
import com.example.ui.components.FloatingTextPopup
import com.example.ui.components.FlyingTileAnim
import com.example.ui.components.ParticleBurst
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
    val lastStarsEarned: Int = 3,
    val shareCardText: String? = null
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
    val showSettingsDialog: Boolean = false,
    val flyingAnims: List<FlyingTileAnim> = emptyList(),
    val nudgeAnims: List<BlockedNudgeAnim> = emptyList(),
    val blockedRays: List<BlockedRayAnim> = emptyList(),
    val particles: List<ParticleBurst> = emptyList(),
    val flashes: List<FlashPulse> = emptyList(),
    val popups: List<FloatingTextPopup> = emptyList()
) {
    val activePalette: SlipPathPalette
        get() = SlipPathPalettes.byId(progress.selectedThemeId)

    val isDailyCompletedToday: Boolean
        get() = progress.lastDailyCompletedIso == todayIso

    val canSkipCurrentLevel: Boolean
        get() {
            val lvl = activeLevel ?: return false
            if (lvl.data.mode != GameMode.CLASSIC) return false
            val key = "${lvl.data.mode}_${lvl.data.levelNumber}"
            return (progress.consecutiveFailures[key] ?: 0) >= 2
        }
}

sealed interface SlipPathEvent {
    data class ShowMessage(val message: String) : SlipPathEvent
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
    private var burstSeed = 1
    private var nextPopupId = 1

    init {
        viewModelScope.launch {
            repository.progressFlow.collect { progress ->
                soundEngine.soundEnabled = progress.soundEnabled
                soundEngine.hapticsEnabled = progress.hapticsEnabled
                musicEngine.applySettings(
                    themeId = progress.selectedThemeId,
                    enabled = progress.musicEnabled,
                    volume = progress.musicVolume
                )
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

    fun onAppBackgrounded() {
        persistActiveSession()
    }

    fun startClassic(resumeIfAvailable: Boolean = true) {
        val state = _uiState.value
        if (!state.isHydrated) return
        val prog = state.progress
        val saved = prog.savedClassicSession
        if (resumeIfAvailable && saved != null && saved.levelNumber == prog.currentClassicLevel && saved.currentTiles.isNotEmpty()) {
            openSavedSession(saved)
        } else {
            generateAndStart(GameMode.CLASSIC, prog.currentClassicLevel, prog.currentClassicLevel)
        }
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
            generateAndStart(GameMode.DAILY, seedInt, displayNum)
        }
    }

    fun startZen() {
        val state = _uiState.value
        if (!state.isHydrated) return
        val lvl = state.progress.zenLevel
        generateAndStart(GameMode.ZEN, lvl, lvl)
    }

    fun goHome() {
        levelGenJob?.cancel()
        levelGenJob = null
        persistActiveSession()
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
                particles = emptyList(),
                flashes = emptyList(),
                popups = emptyList()
            )
        }
    }

    private fun openSavedSession(saved: SavedLevelSession) {
        levelGenJob?.cancel()
        levelGenJob = null
        val levelData = LevelData(
            mode = saved.mode,
            levelNumber = saved.levelNumber,
            size = saved.size,
            mask = saved.mask,
            activeMaskCells = saved.activeMaskCells,
            portals = saved.portals,
            initialTiles = saved.initialTiles,
            initialSolutionOrder = emptyList(),
            displayNumber = saved.displayNumber
        )
        val initialOverlay = if (saved.mode != GameMode.ZEN && saved.heartsRemaining <= 0) {
            GameplayOverlay.OUT_OF_HEARTS
        } else {
            GameplayOverlay.NONE
        }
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
                    combo = saved.combo,
                    undosLeft = saved.undosLeft,
                    shufflesLeft = saved.shufflesLeft,
                    revivedThisLevel = saved.revivedThisLevel,
                    movesTaken = saved.movesTaken,
                    undoStack = saved.undoStack
                ),
                flyingAnims = emptyList(),
                nudgeAnims = emptyList(),
                blockedRays = emptyList(),
                particles = emptyList(),
                flashes = emptyList(),
                popups = emptyList()
            )
        }
        if (initialOverlay == GameplayOverlay.NONE) {
            startTimer()
        } else {
            stopTimer()
        }
    }

    private fun generateAndStart(mode: GameMode, levelNumber: Int, displayNumber: Int) {
        levelGenJob?.cancel()
        stopTimer()
        _uiState.update {
            it.copy(
                route = ScreenRoute.GAMEPLAY,
                isLoadingLevel = true,
                overlay = GameplayOverlay.NONE,
                flyingAnims = emptyList(),
                nudgeAnims = emptyList(),
                blockedRays = emptyList(),
                particles = emptyList(),
                flashes = emptyList(),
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
                shieldsRemaining = 0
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
                if (current.route == ScreenRoute.GAMEPLAY &&
                    current.overlay == GameplayOverlay.NONE &&
                    !current.isLoadingLevel &&
                    current.activeLevel != null
                ) {
                    _uiState.update { state ->
                        state.activeLevel?.let { lvl ->
                            state.copy(activeLevel = lvl.copy(elapsedSeconds = lvl.elapsedSeconds + 1))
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

    fun onTileTapped(tile: Tile, view: View? = null) {
        val state = _uiState.value
        val active = state.activeLevel ?: return
        if (state.overlay != GameplayOverlay.NONE || state.isLoadingLevel) return

        val group = RayTracer.getTileGroup(tile, active.tiles)
        if (group.any { it.isFrozen }) {
            handleBlockedTap(active, group, emptyList(), emptyList(), view, "Ice-locked — clear an adjacent arrow")
            return
        }

        val portalMap = RayTracer.buildPortalMap(active.data.portals)
        val eval = RayTracer.evaluateGroup(active.data.size, group, active.tiles, portalMap)
        val allClear = eval.values.all { it.isClear }

        if (!allClear) {
            val blockedMsg = if (group.size > 1) "Both linked arrows need a clear path" else null
            val blockerCells = eval.values.mapNotNull { it.blockerPos }
            val rayAnims = eval.values.filter { !it.isClear && it.segments.isNotEmpty() }.map {
                BlockedRayAnim(segments = it.segments, startNanos = System.nanoTime())
            }
            handleBlockedTap(active, group, blockerCells, rayAnims, view, blockedMsg)
            return
        }

        // CLEAR! Launch animation, particles, harmonic chime, ice melt & undo snapshot
        val nowNanos = System.nanoTime()
        val nowMs = System.currentTimeMillis()
        val scoreRes = ScoringEngine.evaluateClear(
            previousCombo = active.combo,
            lastClearTimestampMs = active.lastClearTimeMs,
            nowMs = nowMs,
            tilesClearedInMove = group.size
        )

        val usedPortal = eval.values.any { it.usedPortalIds.isNotEmpty() }
        if (usedPortal) {
            soundEngine.playWarp(view)
        } else {
            soundEngine.playClear(scoreRes.soundPitchRate, view)
        }

        val groupIds = group.map { it.id }.toHashSet()
        val clearedPositions = group.map { it.pos }
        val remainingRaw = active.tiles.filterNot { it.id in groupIds }
        val (remainingTiles, meltedPositions) = RayTracer.meltAdjacentIce(remainingRaw, clearedPositions)
        if (meltedPositions.isNotEmpty()) {
            soundEngine.playIceMelt()
        }

        val palette = state.activePalette
        val newFlying = group.mapNotNull { t ->
            eval[t.id]?.let { ray ->
                FlyingTileAnim(tile = t, segments = ray.segments, startNanos = nowNanos)
            }
        }
        val newParticles = group.map { t ->
            ParticleBurst(
                originRow = t.row.toFloat(),
                originCol = t.col.toFloat(),
                color = palette.colorFor(t.direction),
                startNanos = nowNanos,
                seed = burstSeed++
            )
        }
        val newFlashes = meltedPositions.map { pos ->
            FlashPulse(cell = pos, color = palette.iceTint, startNanos = nowNanos)
        }

        val anchor = group.first()
        val newPopups = ArrayList<FloatingTextPopup>(3)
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
                    originRow = (anchor.row - 0.55f).coerceAtLeast(0.15f),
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
                    originRow = (anchor.row - 0.55f).coerceAtLeast(0.15f),
                    originCol = anchor.col.toFloat(),
                    text = "WARP!",
                    color = palette.portalA,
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

        val newUndoStack = (active.undoStack + SavedMoveSnapshot(active.tiles, active.movesTaken)).takeLast(12)
        val updatedActive = active.copy(
            tiles = remainingTiles,
            score = active.score + scoreRes.pointsAdded,
            combo = scoreRes.nextCombo,
            lastClearTimeMs = nowMs,
            movesTaken = active.movesTaken + 1,
            undoStack = newUndoStack,
            hintTileIds = active.hintTileIds - groupIds
        )

        _uiState.update {
            it.copy(
                activeLevel = updatedActive,
                flyingAnims = (it.flyingAnims.filter { a -> nowNanos - a.startNanos < a.durationNanos } + newFlying),
                particles = (it.particles.filter { p -> nowNanos - p.startNanos < p.durationNanos } + newParticles),
                flashes = (it.flashes.filter { f -> nowNanos - f.startNanos < f.durationNanos } + newFlashes),
                popups = (it.popups.filter { pop -> nowNanos - pop.startNanos < pop.durationNanos } + newPopups).takeLast(10)
            )
        }

        if (remainingTiles.isEmpty()) {
            completeLevel(updatedActive, view)
        } else {
            persistActiveSession()
        }
    }

    private fun handleBlockedTap(
        active: ActiveLevelState,
        group: List<Tile>,
        blockerCells: List<com.example.domain.CellPos>,
        rayAnims: List<BlockedRayAnim>,
        view: View?,
        hintMessage: String?
    ) {
        soundEngine.playBlocked(view)
        val nowNanos = System.nanoTime()
        val palette = _uiState.value.activePalette
        val nudges = group.map { BlockedNudgeAnim(it.id, it.direction, nowNanos) }
        val flashTargets = (group.map { it.pos } + blockerCells).distinct()
        val blockerFlashes = flashTargets.map { FlashPulse(it, palette.warning, nowNanos) }

        if (active.data.mode == GameMode.ZEN) {
            _uiState.update {
                it.copy(
                    activeLevel = active.copy(combo = 0),
                    nudgeAnims = it.nudgeAnims.filter { n -> nowNanos - n.startNanos < n.durationNanos } + nudges,
                    blockedRays = it.blockedRays.filter { r -> nowNanos - r.startNanos < r.durationNanos } + rayAnims,
                    flashes = it.flashes.filter { f -> nowNanos - f.startNanos < f.durationNanos } + blockerFlashes
                )
            }
            if (hintMessage != null) _events.tryEmit(SlipPathEvent.ShowMessage(hintMessage))
            return
        }

        if (active.shieldsRemaining > 0) {
            val shielded = active.copy(shieldsRemaining = active.shieldsRemaining - 1, combo = 0)
            _uiState.update {
                it.copy(
                    activeLevel = shielded,
                    nudgeAnims = it.nudgeAnims.filter { n -> nowNanos - n.startNanos < n.durationNanos } + nudges,
                    blockedRays = it.blockedRays.filter { r -> nowNanos - r.startNanos < r.durationNanos } + rayAnims,
                    flashes = it.flashes.filter { f -> nowNanos - f.startNanos < f.durationNanos } + blockerFlashes
                )
            }
            _events.tryEmit(SlipPathEvent.ShowMessage("Shield absorbed that hit!"))
            persistActiveSession()
            return
        }

        val nextHearts = (active.heartsRemaining - 1).coerceAtLeast(0)
        val nextMistakes = active.mistakes + 1
        val updated = active.copy(
            heartsRemaining = nextHearts,
            mistakes = nextMistakes,
            combo = 0
        )

        if (nextHearts == 0) {
            stopTimer()
            val failKey = "${active.data.mode}_${active.data.levelNumber}"
            viewModelScope.launch {
                repository.update { prog ->
                    val count = (prog.consecutiveFailures[failKey] ?: 0) + 1
                    prog.copy(consecutiveFailures = prog.consecutiveFailures + (failKey to count))
                }
            }
            _uiState.update {
                it.copy(
                    activeLevel = updated,
                    overlay = GameplayOverlay.OUT_OF_HEARTS,
                    nudgeAnims = it.nudgeAnims.filter { n -> nowNanos - n.startNanos < n.durationNanos } + nudges,
                    blockedRays = it.blockedRays.filter { r -> nowNanos - r.startNanos < r.durationNanos } + rayAnims,
                    flashes = it.flashes.filter { f -> nowNanos - f.startNanos < f.durationNanos } + blockerFlashes
                )
            }
            // Persist 0-heart state honestly so killing the app cannot give a free 1-heart rollback.
            persistActiveSession()
        } else {
            _uiState.update {
                it.copy(
                    activeLevel = updated,
                    nudgeAnims = it.nudgeAnims.filter { n -> nowNanos - n.startNanos < n.durationNanos } + nudges,
                    blockedRays = it.blockedRays.filter { r -> nowNanos - r.startNanos < r.durationNanos } + rayAnims,
                    flashes = it.flashes.filter { f -> nowNanos - f.startNanos < f.durationNanos } + blockerFlashes
                )
            }
            if (hintMessage != null) _events.tryEmit(SlipPathEvent.ShowMessage(hintMessage))
            persistActiveSession()
        }
    }

    private fun completeLevel(active: ActiveLevelState, view: View?) {
        stopTimer()
        soundEngine.playVictory(view)

        val stars = ScoringEngine.calculateStars(active.data.mode, active.mistakes)
        val coins = ScoringEngine.calculateCoinReward(active.data.mode, active.data.size, stars)
        val failKey = "${active.data.mode}_${active.data.levelNumber}"

        val shareCard = if (active.data.mode == GameMode.DAILY) {
            val todayIso = LocalDate.now().toString()
            val yesterdayIso = LocalDate.now().minusDays(1).toString()
            val p = _uiState.value.progress
            val projectedStreak = when {
                p.lastDailyCompletedIso == todayIso -> p.dailyStreak.coerceAtLeast(1)
                p.lastDailyCompletedIso == yesterdayIso -> p.dailyStreak + 1
                else -> 1
            }
            ScoringEngine.buildDailyShareCard(
                dailyNumber = active.data.displayNumber,
                mistakes = active.mistakes,
                elapsedSeconds = active.elapsedSeconds,
                streak = projectedStreak
            )
        } else null

        _uiState.update {
            it.copy(
                activeLevel = active.copy(
                    lastCoinsEarned = coins,
                    lastStarsEarned = stars,
                    shareCardText = shareCard
                ),
                overlay = GameplayOverlay.LEVEL_COMPLETE
            )
        }

        _events.tryEmit(SlipPathEvent.LevelFinishedForAds(active.data.mode, active.data.levelNumber))

        viewModelScope.launch {
            when (active.data.mode) {
                GameMode.CLASSIC -> {
                    repository.clearSession(GameMode.CLASSIC)
                    repository.update { p ->
                        val prevStars = p.levelStars[active.data.levelNumber] ?: 0
                        val updatedStars = p.levelStars + (active.data.levelNumber to maxOf(prevStars, stars))
                        val nextLvl = active.data.levelNumber + 1
                        p.copy(
                            coins = p.coins + coins,
                            currentClassicLevel = nextLvl,
                            highestClassicLevel = maxOf(p.highestClassicLevel, nextLvl),
                            levelStars = updatedStars,
                            consecutiveFailures = p.consecutiveFailures - failKey
                        )
                    }
                }
                GameMode.DAILY -> {
                    repository.recordDailyCompletion(
                        today = LocalDate.now(),
                        elapsedSeconds = active.elapsedSeconds,
                        shareCard = shareCard.orEmpty(),
                        coinsEarned = coins
                    )
                }
                GameMode.ZEN -> {
                    repository.update { p ->
                        p.copy(
                            coins = p.coins + coins,
                            zenLevel = p.zenLevel + 1
                        )
                    }
                }
            }
        }
    }

    fun onNextLevelAfterComplete() {
        val active = _uiState.value.activeLevel ?: return
        when (active.data.mode) {
            GameMode.CLASSIC -> generateAndStart(GameMode.CLASSIC, active.data.levelNumber + 1, active.data.levelNumber + 1)
            GameMode.ZEN -> generateAndStart(GameMode.ZEN, active.data.levelNumber + 1, active.data.levelNumber + 1)
            GameMode.DAILY -> goHome()
        }
    }

    fun claimDoubleCoinsBonus() {
        val active = _uiState.value.activeLevel ?: return
        if (active.doubleCoinsClaimed) return
        val bonus = active.lastCoinsEarned
        _uiState.update {
            it.copy(activeLevel = active.copy(doubleCoinsClaimed = true, lastCoinsEarned = bonus * 2))
        }
        viewModelScope.launch {
            repository.update { it.copy(coins = it.coins + bonus) }
        }
        _events.tryEmit(SlipPathEvent.ShowMessage("+$bonus bonus coins added!"))
    }

    fun useHint(view: View? = null) {
        val state = _uiState.value
        val active = state.activeLevel ?: return
        if (state.overlay != GameplayOverlay.NONE) return
        soundEngine.playTap(view)

        if (state.progress.hints <= 0) {
            _uiState.update { it.copy(overlay = GameplayOverlay.REWARDED_PROMPT_HINT) }
            return
        }

        val hintId = RayTracer.findNextHintTileId(active.data.size, active.tiles, active.data.portals)
        if (hintId == null) {
            _events.tryEmit(SlipPathEvent.ShowMessage("Try Shuffle to open a new path"))
            return
        }
        val tile = active.tiles.firstOrNull { it.id == hintId } ?: return
        val groupIds = RayTracer.getTileGroup(tile, active.tiles).map { it.id }.toSet()

        _uiState.update { it.copy(activeLevel = active.copy(hintTileIds = groupIds)) }
        viewModelScope.launch {
            repository.update { it.copy(hints = (it.hints - 1).coerceAtLeast(0)) }
        }
    }

    fun grantHintFromAd() {
        _uiState.update { it.copy(overlay = GameplayOverlay.NONE) }
        val active = _uiState.value.activeLevel ?: return
        val hintId = RayTracer.findNextHintTileId(active.data.size, active.tiles, active.data.portals)
        if (hintId != null) {
            val tile = active.tiles.firstOrNull { it.id == hintId }
            val ids = tile?.let { RayTracer.getTileGroup(it, active.tiles).map { g -> g.id }.toSet() } ?: emptySet()
            _uiState.update { it.copy(activeLevel = active.copy(hintTileIds = ids)) }
            _events.tryEmit(SlipPathEvent.ShowMessage("Next clear arrow highlighted!"))
        }
    }

    fun useUndo(view: View? = null) {
        val active = _uiState.value.activeLevel ?: return
        if (active.undosLeft <= 0 || active.undoStack.isEmpty()) return
        soundEngine.playTap(view)
        val snap = active.undoStack.last()
        _uiState.update {
            it.copy(
                activeLevel = active.copy(
                    tiles = snap.tiles,
                    movesTaken = snap.movesTaken,
                    undoStack = active.undoStack.dropLast(1),
                    undosLeft = active.undosLeft - 1,
                    hintTileIds = emptySet(),
                    combo = 0
                )
            )
        }
        persistActiveSession()
    }

    fun useShuffle(view: View? = null) {
        val active = _uiState.value.activeLevel ?: return
        if (active.shufflesLeft <= 0) return
        soundEngine.playTap(view)

        val expectedMode = active.data.mode
        val expectedLevel = active.data.levelNumber
        val expectedMoves = active.movesTaken

        viewModelScope.launch {
            val reshuffled = withContext(Dispatchers.Default) {
                LevelGenerator.reshuffleRemaining(
                    size = active.data.size,
                    remainingTiles = active.tiles,
                    portals = active.data.portals,
                    saltSeed = System.nanoTime()
                )
            }
            if (reshuffled != null) {
                var applied = false
                _uiState.update { current ->
                    applied = false
                    val live = current.activeLevel
                    if (live == null ||
                        current.overlay != GameplayOverlay.NONE ||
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
                            )
                        )
                    }
                }
                if (applied) {
                    persistActiveSession()
                    _events.tryEmit(SlipPathEvent.ShowMessage("Arrows reshuffled — guaranteed solvable!"))
                }
            } else {
                _events.tryEmit(SlipPathEvent.ShowMessage("Try clearing a blocker first"))
            }
        }
    }

    fun onShieldButtonTapped(view: View? = null) {
        val state = _uiState.value
        val active = state.activeLevel ?: return
        if (state.overlay != GameplayOverlay.NONE) return
        soundEngine.playTap(view)
        if (active.data.mode == GameMode.ZEN) {
            _events.tryEmit(SlipPathEvent.ShowMessage("Zen Mode already has unlimited hearts"))
            return
        }
        if (state.progress.shields > 0) {
            _uiState.update {
                it.copy(activeLevel = active.copy(shieldsRemaining = active.shieldsRemaining + 1))
            }
            viewModelScope.launch {
                repository.update { it.copy(shields = (it.shields - 1).coerceAtLeast(0)) }
            }
            _events.tryEmit(SlipPathEvent.ShowMessage("Shield equipped — next slip blocked!"))
            persistActiveSession()
        } else {
            _uiState.update { it.copy(overlay = GameplayOverlay.REWARDED_PROMPT_SHIELD) }
        }
    }

    fun grantShieldOrHeartFromAd() {
        val active = _uiState.value.activeLevel ?: return
        val restoredHearts = if (active.heartsRemaining < 3) active.heartsRemaining + 1 else active.heartsRemaining
        _uiState.update {
            it.copy(
                overlay = GameplayOverlay.NONE,
                activeLevel = active.copy(
                    heartsRemaining = restoredHearts,
                    shieldsRemaining = active.shieldsRemaining + 1
                )
            )
        }
        _events.tryEmit(SlipPathEvent.ShowMessage("+1 Shield equipped!"))
        persistActiveSession()
    }

    fun reviveWithAd() {
        val active = _uiState.value.activeLevel ?: return
        _uiState.update {
            it.copy(
                overlay = GameplayOverlay.NONE,
                activeLevel = active.copy(heartsRemaining = 2, revivedThisLevel = true)
            )
        }
        startTimer()
        persistActiveSession()
    }

    fun skipLevelWithAd() {
        val active = _uiState.value.activeLevel ?: return
        val failKey = "${active.data.mode}_${active.data.levelNumber}"
        val nextLvl = active.data.levelNumber + 1
        viewModelScope.launch {
            repository.clearSession(GameMode.CLASSIC)
            repository.update { p ->
                p.copy(
                    currentClassicLevel = nextLvl,
                    highestClassicLevel = maxOf(p.highestClassicLevel, nextLvl),
                    consecutiveFailures = p.consecutiveFailures - failKey
                )
            }
        }
        generateAndStart(GameMode.CLASSIC, nextLvl, nextLvl)
    }

    fun requestResetConfirmation() {
        _uiState.update { it.copy(overlay = GameplayOverlay.CONFIRM_RESET) }
    }

    fun dismissOverlay() {
        _uiState.update { it.copy(overlay = GameplayOverlay.NONE) }
    }

    fun restartCurrentLevel() {
        val active = _uiState.value.activeLevel ?: return
        _uiState.update {
            it.copy(
                overlay = GameplayOverlay.NONE,
                activeLevel = ActiveLevelState(
                    data = active.data,
                    tiles = active.data.initialTiles,
                    heartsRemaining = if (active.data.mode == GameMode.ZEN) 99 else 3
                ),
                flyingAnims = emptyList(),
                nudgeAnims = emptyList(),
                blockedRays = emptyList(),
                particles = emptyList(),
                flashes = emptyList(),
                popups = emptyList()
            )
        }
        startTimer()
        persistActiveSession()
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
        musicEngine.applySettings(
            themeId = _uiState.value.progress.selectedThemeId,
            enabled = _uiState.value.progress.musicEnabled,
            volume = clamped
        )
        _uiState.update {
            it.copy(progress = it.progress.copy(musicVolume = clamped))
        }
    }

    fun commitMusicVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        musicEngine.applySettings(
            themeId = _uiState.value.progress.selectedThemeId,
            enabled = _uiState.value.progress.musicEnabled,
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

    fun setSettingsDialogVisible(visible: Boolean) {
        _uiState.update { it.copy(showSettingsDialog = visible) }
    }

    fun selectOrUnlockTheme(palette: SlipPathPalette) {
        viewModelScope.launch {
            val ok = repository.unlockAndSelectTheme(palette.id, palette.cost)
            if (ok) {
                _events.tryEmit(SlipPathEvent.ShowMessage("${palette.name} equipped"))
            } else {
                _events.tryEmit(SlipPathEvent.ShowMessage("Need ${palette.cost} coins to unlock ${palette.name}"))
            }
        }
    }

    private fun persistActiveSession() {
        val active = _uiState.value.activeLevel ?: return
        if (active.data.mode == GameMode.ZEN || active.tiles.isEmpty()) return
        val session = SavedLevelSession(
            mode = active.data.mode,
            levelNumber = active.data.levelNumber,
            displayNumber = active.data.displayNumber,
            size = active.data.size,
            mask = active.data.mask,
            activeMaskCells = active.data.activeMaskCells,
            portals = active.data.portals,
            initialTiles = active.data.initialTiles,
            currentTiles = active.tiles,
            heartsRemaining = active.heartsRemaining,
            shieldsRemaining = active.shieldsRemaining,
            mistakes = active.mistakes,
            elapsedSeconds = active.elapsedSeconds,
            undosLeft = active.undosLeft,
            shufflesLeft = active.shufflesLeft,
            revivedThisLevel = active.revivedThisLevel,
            movesTaken = active.movesTaken,
            score = active.score,
            combo = active.combo,
            undoStack = active.undoStack
        )
        viewModelScope.launch {
            repository.saveSession(session)
        }
    }

    override fun onCleared() {
        levelGenJob?.cancel()
        persistActiveSession()
        stopTimer()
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
