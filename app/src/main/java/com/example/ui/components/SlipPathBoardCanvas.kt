package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.CellPos
import com.example.domain.Deflector
import com.example.domain.DeflectorType
import com.example.domain.Direction
import com.example.domain.PortalEndpoint
import com.example.domain.PortalPair
import com.example.domain.RaySegment
import com.example.domain.RayTraceResult
import com.example.domain.RayTracer
import com.example.domain.Tile
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.LocalSlipPathPalette
import com.example.ui.theme.SlipPathPalette
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin

@Immutable
private data class HoldPreviewState(
    val groupIds: Set<Int>,
    val primaryTileId: Int,
    val primaryGroupId: Int?,
    val eval: Map<Int, RayTraceResult>,
    val isFrozen: Boolean,
    val lockedKeyCells: List<CellPos>,
    val cancelled: Boolean,
    val startedNanos: Long
)

private data class SegmentSample(
    val x: Float,
    val y: Float,
    val dirX: Float,
    val dirY: Float
)

@Composable
fun SlipPathBoardCanvas(
    size: Int,
    maskCells: Set<CellPos>,
    tiles: List<Tile>,
    portals: List<PortalPair>,
    deflectors: List<Deflector> = emptyList(),
    wallCells: Set<CellPos> = emptySet(),
    hintTileIds: Set<Int>,
    onboardingTileId: Int?,
    colorBlindCues: Boolean,
    levelSpawnNanos: Long,
    flyingAnims: List<FlyingTileAnim>,
    nudgeAnims: List<BlockedNudgeAnim>,
    blockedRays: List<BlockedRayAnim>,
    hintRays: List<HintRayAnim>,
    particles: List<ParticleBurst>,
    flashes: List<FlashPulse>,
    thawPops: List<ThawPopAnim>,
    unlockPops: List<UnlockPopAnim> = emptyList(),
    rotatePops: List<RotatePopAnim> = emptyList(),
    recoilAnim: BoardRecoilAnim?,
    trayRipple: TrayRippleWave?,
    popups: List<FloatingTextPopup>,
    onHoldPreviewStart: () -> Unit,
    onTileTapped: (Tile) -> Unit,
    modifier: Modifier = Modifier,
    interactionEnabled: Boolean = true
) {
    val palette = LocalSlipPathPalette.current
    val animationsEnabled = rememberAnimationsEnabled()
    val textMeasurer = rememberTextMeasurer()
    val currentTiles by rememberUpdatedState(tiles)
    val currentOnTileTapped by rememberUpdatedState(onTileTapped)
    val currentOnHoldPreviewStart by rememberUpdatedState(onHoldPreviewStart)
    val currentInteractionEnabled by rememberUpdatedState(interactionEnabled)

    val deflectorMap = remember(deflectors) { deflectors.associate { it.cell to it.type } }
    val portalMap = remember(portals) { RayTracer.buildPortalMap(portals) }
    val solidWalls = remember(size, maskCells, wallCells) {
        RayTracer.computeSolidWalls(size, maskCells, wallCells)
    }

    var holdPreview by remember(size, portals, deflectors, levelSpawnNanos) {
        mutableStateOf<HoldPreviewState?>(null)
    }
    LaunchedEffect(interactionEnabled, tiles) {
        if (!interactionEnabled || holdPreview != null) holdPreview = null
    }

    val dealInWindowMs = remember(size, animationsEnabled) {
        if (!animationsEnabled) 0L else (size * 2) * 18L + 300L
    }
    var dealInActive by remember(levelSpawnNanos, animationsEnabled, dealInWindowMs) {
        mutableStateOf(animationsEnabled && dealInWindowMs > 0L)
    }
    LaunchedEffect(levelSpawnNanos, animationsEnabled, dealInWindowMs) {
        if (animationsEnabled && dealInWindowMs > 0L) {
            val elapsedMs = ((System.nanoTime() - levelSpawnNanos) / 1_000_000L).coerceAtLeast(0L)
            val remainMs = (dealInWindowMs - elapsedMs).coerceAtLeast(0L)
            if (remainMs > 0L) {
                kotlinx.coroutines.delay(remainMs + 40L)
            }
            dealInActive = false
        } else {
            dealInActive = false
        }
    }

    val latestStartNanos = remember(
        levelSpawnNanos,
        flyingAnims,
        nudgeAnims,
        blockedRays,
        hintRays,
        particles,
        flashes,
        thawPops,
        unlockPops,
        rotatePops,
        recoilAnim,
        trayRipple,
        popups,
        holdPreview
    ) {
        var maxTs = levelSpawnNanos
        flyingAnims.forEach { if (it.startNanos > maxTs) maxTs = it.startNanos }
        nudgeAnims.forEach { if (it.startNanos > maxTs) maxTs = it.startNanos }
        blockedRays.forEach { if (it.startNanos > maxTs) maxTs = it.startNanos }
        hintRays.forEach { if (it.startNanos > maxTs) maxTs = it.startNanos }
        particles.forEach { if (it.startNanos > maxTs) maxTs = it.startNanos }
        flashes.forEach { if (it.startNanos > maxTs) maxTs = it.startNanos }
        thawPops.forEach { if (it.startNanos > maxTs) maxTs = it.startNanos }
        unlockPops.forEach { if (it.startNanos > maxTs) maxTs = it.startNanos }
        rotatePops.forEach { if (it.startNanos > maxTs) maxTs = it.startNanos }
        recoilAnim?.let { if (it.startNanos > maxTs) maxTs = it.startNanos }
        trayRipple?.let { if (it.startNanos > maxTs) maxTs = it.startNanos }
        popups.forEach { if (it.startNanos > maxTs) maxTs = it.startNanos }
        holdPreview?.let { if (it.startedNanos > maxTs) maxTs = it.startedNanos }
        maxTs
    }

    val hasActiveAnims = flyingAnims.isNotEmpty() ||
        nudgeAnims.isNotEmpty() ||
        blockedRays.isNotEmpty() ||
        hintRays.isNotEmpty() ||
        particles.isNotEmpty() ||
        flashes.isNotEmpty() ||
        thawPops.isNotEmpty() ||
        unlockPops.isNotEmpty() ||
        rotatePops.isNotEmpty() ||
        recoilAnim != null ||
        trayRipple != null ||
        popups.isNotEmpty() ||
        holdPreview != null ||
        dealInActive

    var frameNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(hasActiveAnims, latestStartNanos) {
        if (hasActiveAnims) {
            frameNanos = System.nanoTime()
            while (true) {
                withFrameNanos { frameNanos = it }
            }
        }
    }

    val needsAmbientPulse = portals.isNotEmpty() ||
        deflectors.isNotEmpty() ||
        hintTileIds.isNotEmpty() ||
        onboardingTileId != null ||
        hintRays.isNotEmpty() ||
        holdPreview != null
    val pulse: Float = if (animationsEnabled && needsAmbientPulse) {
        val pulseTransition = rememberInfiniteTransition(label = "ring_pulse")
        val animatedPulse by pulseTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1150, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "pulse_t"
        )
        animatedPulse
    } else {
        0.5f
    }

    // Pre-allocated Paths & PathEffects outside draw loop for smooth 120 fps rendering
    val arrowPath = remember { Path() }
    val shardPath = remember { Path() }
    val runePath = remember { Path() }
    val arcPath = remember { Path() }

    val tetherEffects = remember {
        arrayOf(
            PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f),
            PathEffect.dashPathEffect(floatArrayOf(4f, 10f), 0f),
            PathEffect.dashPathEffect(floatArrayOf(14f, 6f, 4f, 6f), 0f),
            PathEffect.dashPathEffect(floatArrayOf(7f, 11f), 0f)
        )
    }

    val popupStyle = remember {
        TextStyle(
            fontFamily = DisplayFontFamily,
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.2.sp
        )
    }
    val comboPopupStyle = remember {
        TextStyle(
            fontFamily = DisplayFontFamily,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
    }
    val iceLayerStyle = remember {
        TextStyle(
            fontFamily = DisplayFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }

    val density = androidx.compose.ui.platform.LocalDensity.current
    val popupLayoutCache = remember(density, textMeasurer) { HashMap<Int, TextLayoutResult>() }
    val iceLayoutCache = remember(density, textMeasurer, iceLayerStyle) {
        mapOf(
            2 to textMeasurer.measure("2", iceLayerStyle),
            3 to textMeasurer.measure("3", iceLayerStyle)
        )
    }
    val twinGroups = remember(tiles) {
        tiles.filter { it.linkGroupId != null }.groupBy { it.linkGroupId!! }
    }
    val pairIndexByGroupId = remember(twinGroups) {
        twinGroups.keys.sorted().withIndex().associate { (idx, gid) -> gid to idx }
    }
    val keyLockIndexById = remember(tiles) {
        tiles.mapNotNull { it.lockId ?: it.keyId }.distinct().sorted().withIndex().associate { (idx, kid) -> kid to idx }
    }
    val activePortalIds = remember(holdPreview) {
        val hp = holdPreview
        if (hp != null && !hp.cancelled) {
            hp.eval.values.flatMap { it.usedPortalIds }.toHashSet()
        } else emptySet()
    }

    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .fillMaxSize()
            .semantics {
                contentDescription = "Puzzle board, ${size} by ${size}, ${tiles.size} arrows remaining"
            }
            .pointerInput(size, portalMap, maskCells, wallCells, deflectorMap) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!currentInteractionEnabled) return@awaitEachGesture
                    val tilesSnapshot = currentTiles
                    val minSide = minOf(this.size.width, this.size.height).toFloat()
                    val outerPad = minSide * 0.06f
                    val gridSide = minSide - outerPad * 2f
                    val cellPx = gridSide / size
                    val originX = (this.size.width - minSide) / 2f + outerPad
                    val originY = (this.size.height - minSide) / 2f + outerPad

                    val col = floor((down.position.x - originX) / cellPx).toInt()
                    val row = floor((down.position.y - originY) / cellPx).toInt()
                    val tapped = if (row in 0 until size && col in 0 until size) {
                        tilesSnapshot.firstOrNull { it.row == row && it.col == col }
                    } else null

                    if (tapped == null) return@awaitEachGesture

                    val group = RayTracer.getTileGroup(tapped, tilesSnapshot)
                    val eval = RayTracer.evaluateGroup(
                        size = size,
                        group = group,
                        allTiles = tilesSnapshot,
                        portalMap = portalMap,
                        maskCells = maskCells,
                        wallCells = wallCells,
                        deflectors = deflectorMap
                    )
                    val isFrozen = group.any { it.isFrozen }
                    val lockedKeyCells = group.mapNotNull { it.lockId }.flatMap { lid ->
                        tilesSnapshot.filter { it.keyId == lid }.map { it.pos }
                    }
                    val tileCenterX = originX + (tapped.col + 0.5f) * cellPx
                    val tileCenterY = originY + (tapped.row + 0.5f) * cellPx
                    val cancelRadius = maxOf(cellPx * 0.78f, 36.dp.toPx())

                    currentOnHoldPreviewStart()

                    var cancelled = false
                    holdPreview = HoldPreviewState(
                        groupIds = group.map { it.id }.toSet(),
                        primaryTileId = tapped.id,
                        primaryGroupId = tapped.linkGroupId,
                        eval = eval,
                        isFrozen = isFrozen,
                        lockedKeyCells = lockedKeyCells,
                        cancelled = false,
                        startedNanos = System.nanoTime()
                    )

                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) {
                            break
                        }
                        val dist = hypot(change.position.x - tileCenterX, change.position.y - tileCenterY)
                        val shouldCancel = dist > cancelRadius
                        if (shouldCancel != cancelled) {
                            cancelled = shouldCancel
                            holdPreview = holdPreview?.copy(cancelled = shouldCancel)
                        }
                    }

                    holdPreview = null
                    if (!cancelled) {
                        val liveTile = currentTiles.firstOrNull { it.id == tapped.id }
                        if (liveTile != null) {
                            currentOnTileTapped(liveTile)
                        }
                    }
                }
            }
    ) {
        val now = if (frameNanos == 0L || frameNanos < latestStartNanos) System.nanoTime() else frameNanos

        // Directional damped 3.dp micro-recoil across the entire board on blocked taps
        var recoilX = 0f
        var recoilY = 0f
        if (recoilAnim != null && animationsEnabled) {
            val rt = ((now - recoilAnim.startNanos).toFloat() / recoilAnim.durationNanos).coerceIn(0f, 1f)
            if (rt < 1f) {
                val kickPx = 3.dp.toPx() * sin(rt * PI * 2.0).toFloat() * (1f - rt)
                recoilX = recoilAnim.direction.dc * kickPx
                recoilY = recoilAnim.direction.dr * kickPx
            }
        }

        val boardSide = minOf(this.size.width, this.size.height)
        val outerPad = boardSide * 0.06f
        val originX = (this.size.width - boardSide) / 2f + outerPad + recoilX
        val originY = (this.size.height - boardSide) / 2f + outerPad + recoilY
        val gridSide = boardSide - outerPad * 2f
        val cellPx = gridSide / size
        val cellGap = cellPx * 0.075f
        val cellInner = cellPx - cellGap * 2f
        val cellCorner = CornerRadius(cellInner * 0.25f, cellInner * 0.25f)

        // 0. Carved outer board chassis silhouette giving masked boards cohesive physical presence
        val chassisExpand = cellPx * 0.09f
        val chassisSize = cellPx + chassisExpand * 2f
        val chassisCorner = CornerRadius(cellPx * 0.30f, cellPx * 0.30f)
        val chassisShadowColor = Color.Black.copy(alpha = if (palette.isDark) 0.42f else 0.14f)
        val chassisRimColor = lerp(palette.surface, palette.outline, 0.55f)
        val chassisFaceColor = lerp(palette.background, palette.surface, 0.85f)

        for (cell in maskCells) {
            val bx = originX + cell.col * cellPx - chassisExpand
            val by = originY + cell.row * cellPx - chassisExpand
            drawRoundRect(
                color = chassisShadowColor,
                topLeft = Offset(bx, by + cellPx * 0.09f),
                size = Size(chassisSize, chassisSize),
                cornerRadius = chassisCorner
            )
        }
        for (cell in maskCells) {
            val bx = originX + cell.col * cellPx - chassisExpand
            val by = originY + cell.row * cellPx - chassisExpand
            drawRoundRect(
                color = chassisRimColor,
                topLeft = Offset(bx, by),
                size = Size(chassisSize, chassisSize),
                cornerRadius = chassisCorner
            )
        }
        val chassisInset = (chassisExpand * 0.42f).coerceAtLeast(1.5f)
        val innerChassisSize = chassisSize - chassisInset * 2f
        for (cell in maskCells) {
            val bx = originX + cell.col * cellPx - chassisExpand + chassisInset
            val by = originY + cell.row * cellPx - chassisExpand + chassisInset
            drawRoundRect(
                color = chassisFaceColor,
                topLeft = Offset(bx, by),
                size = Size(innerChassisSize, innerChassisSize),
                cornerRadius = CornerRadius(cellPx * 0.26f, cellPx * 0.26f)
            )
        }

        // 1. Subtle recessed milled board tray sockets (+ finale staggered outward ripple)
        for (cell in maskCells) {
            val left = originX + cell.col * cellPx + cellGap
            val top = originY + cell.row * cellPx + cellGap

            val isWallCell = cell in wallCells
            if (isWallCell) {
                drawSolidWallCell(
                    topLeft = Offset(left, top),
                    cellInner = cellInner,
                    corner = cellCorner,
                    palette = palette
                )
                continue
            }

            drawRoundRect(
                color = palette.surface.copy(alpha = if (palette.isDark) 0.94f else 0.98f),
                topLeft = Offset(left, top),
                size = Size(cellInner, cellInner),
                cornerRadius = cellCorner
            )
            drawRoundRect(
                color = Color.Black.copy(alpha = if (palette.isDark) 0.20f else 0.06f),
                topLeft = Offset(left + 1f, top + 1f),
                size = Size((cellInner - 2f).coerceAtLeast(1f), cellInner * 0.26f),
                cornerRadius = cellCorner
            )
            drawRoundRect(
                color = palette.outline.copy(alpha = if (palette.isDark) 0.62f else 0.72f),
                topLeft = Offset(left, top),
                size = Size(cellInner, cellInner),
                cornerRadius = cellCorner,
                style = Stroke(width = 1.5f)
            )

            if (trayRipple != null && animationsEnabled) {
                val distCells = abs(cell.row - trayRipple.origin.row) + abs(cell.col - trayRipple.origin.col)
                val delayNs = distCells * 35_000_000L
                val rt = ((now - trayRipple.startNanos - delayNs).toFloat() / 320_000_000f)
                if (rt in 0f..1f) {
                    val rippleAlpha = sin(rt * PI).toFloat() * 0.36f
                    drawRoundRect(
                        color = trayRipple.color.copy(alpha = rippleAlpha),
                        topLeft = Offset(left, top),
                        size = Size(cellInner, cellInner),
                        cornerRadius = cellCorner
                    )
                }
            }
        }

        // 1b. Interior hole solid bumpers (e.g. center hole of RING) so players clearly see blocked walls
        for (hole in solidWalls) {
            if (hole in wallCells) continue
            val left = originX + hole.col * cellPx + cellGap
            val top = originY + hole.row * cellPx + cellGap
            drawSolidWallCell(
                topLeft = Offset(left, top),
                cellInner = cellInner,
                corner = cellCorner,
                palette = palette
            )
        }

        // 1c. 45° Angled Deflector Mirrors
        for (def in deflectors) {
            drawDeflectorMirror(
                cell = def.cell,
                type = def.type,
                originX = originX,
                originY = originY,
                cellPx = cellPx,
                cellInner = cellInner,
                palette = palette,
                pulse = pulse
            )
        }

        // 2. Linked twin tethers — 4 distinct colors & dash/dot patterns + travelling pulse dot on hold
        val activeHold = holdPreview
        for ((gid, group) in twinGroups) {
            if (group.size >= 2) {
                val groupIdx = pairIndexByGroupId[gid] ?: 0
                val tetherColor = twinPairColor(groupIdx, palette)
                val tetherEffect = tetherEffects[groupIdx % tetherEffects.size]

                val p1 = Offset(
                    originX + (group[0].col + 0.5f) * cellPx,
                    originY + (group[0].row + 0.5f) * cellPx
                )
                val p2 = Offset(
                    originX + (group[1].col + 0.5f) * cellPx,
                    originY + (group[1].row + 0.5f) * cellPx
                )
                val isHeldPair = activeHold != null && !activeHold.cancelled && activeHold.primaryGroupId == gid
                drawLine(
                    color = tetherColor.copy(alpha = if (isHeldPair) 0.84f else 0.44f),
                    start = p1,
                    end = p2,
                    strokeWidth = if (isHeldPair) cellPx * 0.088f else cellPx * 0.062f,
                    cap = StrokeCap.Round,
                    pathEffect = tetherEffect
                )
                if (isHeldPair && animationsEnabled) {
                    val fromFirst = group[0].id == activeHold.primaryTileId
                    val travel = ((now - activeHold.startedNanos) % 460_000_000L).toFloat() / 460_000_000f
                    val frac = if (fromFirst) travel else 1f - travel
                    val dotPos = Offset(
                        x = p1.x + (p2.x - p1.x) * frac,
                        y = p1.y + (p2.y - p1.y) * frac
                    )
                    drawCircle(color = tetherColor.copy(alpha = 0.45f), radius = cellPx * 0.16f, center = dotPos)
                    drawCircle(color = Color.White, radius = cellPx * 0.085f, center = dotPos)
                }
            }
        }

        // 3. Multi-pair portal gates with unified pair colors, rune markers, and hover linking energy arcs
        for (pair in portals) {
            val pColor = portalPairColor(pair.pairId, palette)
            val isActive = pair.pairId in activePortalIds
            if (isActive) {
                val pA = portalEdgeMidpoint(pair.a, originX, originY, cellPx)
                val pB = portalEdgeMidpoint(pair.b, originX, originY, cellPx)
                val mid = Offset((pA.x + pB.x) * 0.5f, (pA.y + pB.y) * 0.5f)
                val ctrl = Offset(mid.x, mid.y - cellPx * 0.45f)
                arcPath.reset()
                arcPath.moveTo(pA.x, pA.y)
                arcPath.quadraticTo(ctrl.x, ctrl.y, pB.x, pB.y)
                drawPath(
                    path = arcPath,
                    color = pColor.copy(alpha = 0.36f + 0.18f * sin(pulse * 2f * PI).toFloat()),
                    style = Stroke(width = cellPx * 0.07f, cap = StrokeCap.Round, pathEffect = tetherEffects[0])
                )
            }
            drawPortalGate(pair.a, pColor, pair.pairId, originX, originY, cellPx, pulse, isActive, runePath)
            drawPortalGate(pair.b, pColor, pair.pairId, originX, originY, cellPx, pulse, isActive, runePath)
        }

        // 4. Hint clear sightline preview
        for (hint in hintRays) {
            val ht = ((now - hint.startNanos).toFloat() / hint.durationNanos).coerceIn(0f, 1f)
            if (ht >= 1f) continue
            val fadeAlpha = when {
                ht < 0.12f -> ht / 0.12f
                ht > 0.72f -> (1f - ht) / 0.28f
                else -> 1f
            }.coerceIn(0f, 1f)
            for (seg in hint.segments) {
                val start = Offset(
                    originX + (seg.fromCol + 0.5f) * cellPx,
                    originY + (seg.fromRow + 0.5f) * cellPx
                )
                val end = Offset(
                    originX + (seg.toCol + 0.5f) * cellPx,
                    originY + (seg.toRow + 0.5f) * cellPx
                )
                drawLine(
                    color = hint.color.copy(alpha = 0.24f * fadeAlpha),
                    start = start,
                    end = end,
                    strokeWidth = cellPx * 0.22f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = hint.color.copy(alpha = 0.78f * fadeAlpha),
                    start = start,
                    end = end,
                    strokeWidth = cellPx * 0.085f,
                    cap = StrokeCap.Round,
                    pathEffect = tetherEffects[0]
                )
            }
        }

        // 5. Press-and-hold animated ray sightline preview (+ matching key highlight for locked tiles)
        if (activeHold != null && !activeHold.cancelled) {
            if (activeHold.lockedKeyCells.isNotEmpty()) {
                for (kc in activeHold.lockedKeyCells) {
                    val kx = originX + (kc.col + 0.5f) * cellPx
                    val ky = originY + (kc.row + 0.5f) * cellPx
                    drawRoundRect(
                        color = palette.warning.copy(alpha = 0.90f),
                        topLeft = Offset(kx - cellInner * 0.55f, ky - cellInner * 0.55f),
                        size = Size(cellInner * 1.10f, cellInner * 1.10f),
                        cornerRadius = CornerRadius(cellInner * 0.28f),
                        style = Stroke(width = cellPx * 0.075f)
                    )
                }
            } else {
                val allGroupClear = !activeHold.isFrozen && activeHold.eval.values.all { it.isClear }
                for ((tileId, ray) in activeHold.eval) {
                    val tile = tiles.firstOrNull { it.id == tileId } ?: continue
                    val rayColor = when {
                        activeHold.isFrozen -> palette.iceTint
                        allGroupClear && ray.isClear -> palette.colorFor(tile.direction)
                        else -> palette.warning
                    }
                    for (seg in ray.segments) {
                        val start = Offset(
                            originX + (seg.fromCol + 0.5f) * cellPx,
                            originY + (seg.fromRow + 0.5f) * cellPx
                        )
                        val end = Offset(
                            originX + (seg.toCol + 0.5f) * cellPx,
                            originY + (seg.toRow + 0.5f) * cellPx
                        )
                        drawLine(
                            color = rayColor.copy(alpha = 0.22f),
                            start = start,
                            end = end,
                            strokeWidth = cellPx * 0.25f,
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = rayColor.copy(alpha = 0.92f),
                            start = start,
                            end = end,
                            strokeWidth = cellPx * 0.092f,
                            cap = StrokeCap.Round,
                            pathEffect = tetherEffects[0]
                        )
                        seg.bouncedAtDeflector?.let { bc ->
                            drawCircle(
                                color = Color.White.copy(alpha = 0.85f),
                                radius = cellPx * 0.09f,
                                center = Offset(originX + (bc.col + 0.5f) * cellPx, originY + (bc.row + 0.5f) * cellPx)
                            )
                        }
                    }
                    val blocker = ray.blockerPos
                    if (!allGroupClear && blocker != null) {
                        val bx = originX + (blocker.col + 0.5f) * cellPx
                        val by = originY + (blocker.row + 0.5f) * cellPx
                        drawRoundRect(
                            color = palette.warning.copy(alpha = 0.86f),
                            topLeft = Offset(bx - cellInner * 0.54f, by - cellInner * 0.54f),
                            size = Size(cellInner * 1.08f, cellInner * 1.08f),
                            cornerRadius = CornerRadius(cellInner * 0.28f),
                            style = Stroke(width = cellPx * 0.07f)
                        )
                    }
                }
            }
        }

        // 6. Brief blocked amber sightline
        for (ray in blockedRays) {
            val t = ((now - ray.startNanos).toFloat() / ray.durationNanos).coerceIn(0f, 1f)
            if (t >= 1f) continue
            val rayAlpha = (1f - t) * 0.82f
            for (seg in ray.segments) {
                val start = Offset(
                    originX + (seg.fromCol + 0.5f) * cellPx,
                    originY + (seg.fromRow + 0.5f) * cellPx
                )
                val end = Offset(
                    originX + (seg.toCol + 0.5f) * cellPx,
                    originY + (seg.toRow + 0.5f) * cellPx
                )
                drawLine(
                    color = palette.warning.copy(alpha = rayAlpha),
                    start = start,
                    end = end,
                    strokeWidth = cellPx * 0.11f,
                    cap = StrokeCap.Round
                )
            }
        }

        // 7. Static + nudging + pressed + deal-in + thawed + unlocked + spinning 3D keycaps
        for (tile in tiles) {
            var offsetX = 0f
            var offsetY = 0f
            var amberPulse = 0f

            for (nudge in nudgeAnims) {
                if (nudge.tileId == tile.id) {
                    val t = ((now - nudge.startNanos).toFloat() / nudge.durationNanos).coerceIn(0f, 1f)
                    if (t < 1f) {
                        val bounce = sin(t * PI).toFloat()
                        offsetX += nudge.direction.dc * cellPx * 0.24f * bounce
                        offsetY += nudge.direction.dr * cellPx * 0.24f * bounce
                        amberPulse = maxOf(amberPulse, bounce)
                    }
                }
            }

            var spawnScale = 1f
            var spawnAlpha = 1f
            if (animationsEnabled) {
                val spawnDelayNs = (tile.row + tile.col) * 18_000_000L
                val rawSpawnT = (now - levelSpawnNanos - spawnDelayNs).toFloat() / 240_000_000f
                if (rawSpawnT < 1f) {
                    val clamped = rawSpawnT.coerceIn(0f, 1f)
                    spawnScale = if (clamped <= 0f) {
                        0.01f
                    } else {
                        1f - (1f - clamped) * (1f - clamped) * (1f - 1.3f * clamped)
                    }.coerceIn(0.01f, 1.10f)
                    spawnAlpha = clamped
                }
            }

            var thawScale = 1f
            for (tp in thawPops) {
                if (tp.cell == tile.pos) {
                    val t = ((now - tp.startNanos).toFloat() / tp.durationNanos).coerceIn(0f, 1f)
                    if (t < 1f) {
                        thawScale = maxOf(thawScale, 1f + 0.16f * sin(t * PI).toFloat())
                    }
                }
            }
            for (up in unlockPops) {
                if (up.cell == tile.pos) {
                    val t = ((now - up.startNanos).toFloat() / up.durationNanos).coerceIn(0f, 1f)
                    if (t < 1f) {
                        thawScale = maxOf(thawScale, 1f + 0.20f * sin(t * PI).toFloat())
                    }
                }
            }

            var arrowSpinOffsetDeg = 0f
            for (rp in rotatePops) {
                if (rp.tileId == tile.id) {
                    val t = ((now - rp.startNanos).toFloat() / rp.durationNanos).coerceIn(0f, 1f)
                    if (t < 1f) {
                        val easeOut = 1f - (1f - t) * (1f - t) * (1f - t)
                        arrowSpinOffsetDeg += rp.fromDegrees * (1f - easeOut)
                    }
                }
            }

            val isPressed = activeHold != null && !activeHold.cancelled && tile.id in activeHold.groupIds
            val pressShiftY = if (isPressed) cellInner * 0.06f else 0f
            val pressScale = if (isPressed) 0.945f else 1f
            val finalScale = pressScale * spawnScale * thawScale

            val cx = originX + (tile.col + 0.5f) * cellPx + offsetX
            val cy = originY + (tile.row + 0.5f) * cellPx + offsetY + pressShiftY

            val isHinted = tile.id in hintTileIds
            val isOnboard = tile.id == onboardingTileId
            if ((isHinted || isOnboard) && spawnAlpha > 0.8f) {
                val ringColor = if (isHinted) palette.warning else palette.primary
                val expand = 1f + pulse * 0.22f
                drawRoundRect(
                    color = ringColor.copy(alpha = (1f - pulse) * 0.78f),
                    topLeft = Offset(cx - cellInner * 0.5f * expand, cy - cellInner * 0.5f * expand),
                    size = Size(cellInner * expand, cellInner * expand),
                    cornerRadius = CornerRadius(cellInner * 0.28f * expand),
                    style = Stroke(width = cellPx * 0.065f)
                )
            }

            val pairIndex = tile.linkGroupId?.let { gid -> pairIndexByGroupId[gid] ?: 0 } ?: 0
            val keyLockIndex = (tile.lockId ?: tile.keyId)?.let { kid -> keyLockIndexById[kid] ?: 0 } ?: 0

            drawArrowTile3D(
                tile = tile,
                center = Offset(cx, cy),
                tileSize = cellInner * finalScale,
                palette = palette,
                colorBlindCues = colorBlindCues,
                amberPulse = amberPulse,
                isHighlighted = isHinted || isPressed,
                isPressed = isPressed,
                pairIndex = pairIndex,
                keyLockIndex = keyLockIndex,
                arrowSpinOffsetDeg = arrowSpinOffsetDeg,
                arrowPath = arrowPath,
                runePath = runePath,
                iceLayoutCache = iceLayoutCache,
                alpha = spawnAlpha
            )
        }

        // 8. Flying escape animations with post-warp / post-bounce directional squash-and-stretch
        for (anim in flyingAnims) {
            val tRaw = ((now - anim.startNanos).toFloat() / anim.durationNanos).coerceIn(0f, 1f)
            if (tRaw >= 1f) continue
            val t = tRaw * tRaw * (3f - 2f * tRaw)
            val sample = interpolateSegments(anim.segments, t) ?: continue
            val cx = originX + (sample.x + 0.5f) * cellPx
            val cy = originY + (sample.y + 0.5f) * cellPx

            val tailMid = interpolateSegments(anim.segments, (t - 0.09f).coerceAtLeast(0f))
            val tailFar = interpolateSegments(anim.segments, (t - 0.19f).coerceAtLeast(0f))
            val trailBase = palette.colorFor(anim.tile.direction)
            val trailFade = (1f - tRaw)
            if (tailFar != null && tailMid != null) {
                drawLine(
                    color = trailBase.copy(alpha = 0.24f * trailFade),
                    start = Offset(originX + (tailFar.x + 0.5f) * cellPx, originY + (tailFar.y + 0.5f) * cellPx),
                    end = Offset(originX + (tailMid.x + 0.5f) * cellPx, originY + (tailMid.y + 0.5f) * cellPx),
                    strokeWidth = cellInner * 0.36f,
                    cap = StrokeCap.Round
                )
            }
            if (tailMid != null) {
                drawLine(
                    color = trailBase.copy(alpha = 0.54f * trailFade),
                    start = Offset(originX + (tailMid.x + 0.5f) * cellPx, originY + (tailMid.y + 0.5f) * cellPx),
                    end = Offset(cx, cy),
                    strokeWidth = cellInner * 0.46f,
                    cap = StrokeCap.Round
                )
            }

            // Stretch along the ACTUAL instantaneous segment axis (accurate after portal warps & mirror bounces!)
            val stretchAmount = if (tRaw in 0.12f..0.85f) {
                sin(((tRaw - 0.12f) / 0.73f) * PI).toFloat()
            } else 0f
            val isHorizontal = abs(sample.dirX) >= abs(sample.dirY)
            val scaleX = if (isHorizontal) 1f + 0.17f * stretchAmount else 1f - 0.12f * stretchAmount
            val scaleY = if (isHorizontal) 1f - 0.12f * stretchAmount else 1f + 0.17f * stretchAmount

            val pairIndex = anim.tile.linkGroupId?.let { gid -> pairIndexByGroupId[gid] ?: 0 } ?: 0
            val keyLockIndex = (anim.tile.lockId ?: anim.tile.keyId)?.let { kid -> keyLockIndexById[kid] ?: 0 } ?: 0

            withTransform({
                scale(scaleX, scaleY, pivot = Offset(cx, cy))
            }) {
                drawArrowTile3D(
                    tile = anim.tile,
                    center = Offset(cx, cy),
                    tileSize = cellInner * (1f - tRaw * 0.12f),
                    palette = palette,
                    colorBlindCues = colorBlindCues,
                    amberPulse = 0f,
                    isHighlighted = false,
                    isPressed = false,
                    pairIndex = pairIndex,
                    keyLockIndex = keyLockIndex,
                    arrowSpinOffsetDeg = 0f,
                    arrowPath = arrowPath,
                    runePath = runePath,
                    iceLayoutCache = iceLayoutCache,
                    alpha = (1f - (tRaw * tRaw * 0.85f)).coerceIn(0f, 1f)
                )
            }
        }

        // 9. Flash pulses
        for (flash in flashes) {
            val elapsed = now - flash.startNanos - flash.delayNanos
            if (elapsed < 0L) continue
            val t = (elapsed.toFloat() / flash.durationNanos).coerceIn(0f, 1f)
            if (t >= 1f) continue
            val cx = originX + (flash.cell.col + 0.5f) * cellPx
            val cy = originY + (flash.cell.row + 0.5f) * cellPx
            drawCircle(
                color = flash.color.copy(alpha = (1f - t) * 0.82f),
                radius = cellPx * (0.28f + t * 0.50f),
                center = Offset(cx, cy),
                style = Stroke(width = cellPx * 0.075f * (1f - t * 0.5f))
            )
        }

        // 10. Micro particle bursts + gravity-driven diamond ice shatter shards
        for (burst in particles) {
            val elapsed = now - burst.startNanos - burst.delayNanos
            if (elapsed < 0L) continue
            val t = (elapsed.toFloat() / burst.durationNanos).coerceIn(0f, 1f)
            if (t >= 1f) continue
            val ox = originX + (burst.originCol + 0.5f) * cellPx
            val oy = originY + (burst.originRow + 0.5f) * cellPx
            val count = if (burst.isIceShard) 8 else 10
            for (k in 0 until count) {
                val angle = (k * (2.0 * PI / count)) + (burst.seed % 10) * 0.2
                val dist = cellPx * (0.14f + 1.05f * t * (0.72f + (k % 3) * 0.18f))
                val gravityDrop = if (burst.isIceShard) cellPx * 0.92f * t * t else 0f
                val px = ox + cos(angle).toFloat() * dist
                val py = oy + sin(angle).toFloat() * dist + gravityDrop
                if (burst.isIceShard) {
                    val r = cellPx * 0.10f * (1f - t * 0.45f)
                    shardPath.reset()
                    shardPath.moveTo(px, py - r * 1.45f)
                    shardPath.lineTo(px + r * 0.8f, py)
                    shardPath.lineTo(px, py + r * 1.45f)
                    shardPath.lineTo(px - r * 0.8f, py)
                    shardPath.close()
                    drawPath(path = shardPath, color = Color.White.copy(alpha = (1f - t) * 0.92f))
                    drawPath(path = shardPath, color = burst.color.copy(alpha = (1f - t) * 0.65f))
                } else {
                    drawCircle(
                        color = burst.color.copy(alpha = (1f - t) * 0.88f),
                        radius = cellPx * 0.072f * (1f - t * 0.65f),
                        center = Offset(px, py)
                    )
                }
            }
        }

        // 11. Floating score & mechanic popups (cached TextLayoutResult per popup ID)
        if (popupLayoutCache.size > popups.size + 4) {
            val activeIds = HashSet<Int>(popups.size)
            for (p in popups) activeIds.add(p.id)
            popupLayoutCache.keys.retainAll(activeIds)
        } else if (popups.isEmpty() && popupLayoutCache.isNotEmpty()) {
            popupLayoutCache.clear()
        }

        val shadowBaseAlpha = if (palette.isDark) 0.72f else 0.28f
        for (popup in popups) {
            val t = ((now - popup.startNanos).toFloat() / popup.durationNanos).coerceIn(0f, 1f)
            if (t >= 1f) continue
            val easeOut = 1f - (1f - t) * (1f - t)
            val popScale = if (t < 0.18f) {
                0.70f + (t / 0.18f) * 0.42f
            } else {
                1.12f - ((t - 0.18f) / 0.82f) * 0.14f
            }
            val alpha = when {
                t < 0.14f -> t / 0.14f
                t > 0.65f -> (1f - t) / 0.35f
                else -> 1f
            }.coerceIn(0f, 1f)

            val ox = originX + (popup.originCol + 0.5f) * cellPx
            val oy = originY + (popup.originRow + 0.5f) * cellPx - cellPx * (0.20f + easeOut * 1.15f)
            val cached = popupLayoutCache.getOrPut(popup.id) {
                val baseStyle = if (popup.isCombo) comboPopupStyle else popupStyle
                textMeasurer.measure(text = popup.text, style = baseStyle)
            }
            val tx = ox - cached.size.width / 2f
            val ty = oy - cached.size.height / 2f

            withTransform({
                scale(popScale, popScale, pivot = Offset(ox, oy))
            }) {
                drawText(
                    textLayoutResult = cached,
                    color = Color.Black.copy(alpha = shadowBaseAlpha * alpha),
                    topLeft = Offset(tx, ty + 2f)
                )
                drawText(
                    textLayoutResult = cached,
                    color = popup.color.copy(alpha = alpha),
                    topLeft = Offset(tx, ty)
                )
            }
        }
    }
}

private fun portalPairColor(pairId: Int, palette: SlipPathPalette): Color = when (pairId % 3) {
    0 -> palette.portalA
    1 -> palette.portalB
    else -> palette.warning
}

private fun twinPairColor(pairIdx: Int, palette: SlipPathPalette): Color = when (pairIdx % 4) {
    0 -> palette.primary
    1 -> palette.portalA
    2 -> palette.warning
    else -> palette.arrowLeft
}

private fun keyLockColor(pairIdx: Int, palette: SlipPathPalette): Color = when (pairIdx % 3) {
    0 -> palette.warning
    1 -> palette.portalB
    else -> palette.arrowLeft
}

private fun portalEdgeMidpoint(
    endpoint: PortalEndpoint,
    originX: Float,
    originY: Float,
    cellPx: Float
): Offset {
    val cx = originX + (endpoint.cell.col + 0.5f) * cellPx
    val cy = originY + (endpoint.cell.row + 0.5f) * cellPx
    val edge = cellPx * 0.5f
    return Offset(cx + endpoint.side.dc * edge, cy + endpoint.side.dr * edge)
}

private fun interpolateSegments(segments: List<RaySegment>, progress: Float): SegmentSample? {
    if (segments.isEmpty()) return null
    val lengths = FloatArray(segments.size)
    var total = 0f
    for (i in segments.indices) {
        val s = segments[i]
        val d = hypot(s.toCol - s.fromCol, s.toRow - s.fromRow).coerceAtLeast(0.001f)
        lengths[i] = d
        total += d
    }
    var target = progress.coerceIn(0f, 1f) * total
    for (i in segments.indices) {
        val s = segments[i]
        val len = lengths[i]
        if (target <= len || i == segments.lastIndex) {
            val f = (target / len).coerceIn(0f, 1f)
            val dx = s.toCol - s.fromCol
            val dy = s.toRow - s.fromRow
            return SegmentSample(
                x = s.fromCol + dx * f,
                y = s.fromRow + dy * f,
                dirX = dx / len,
                dirY = dy / len
            )
        }
        target -= len
    }
    val last = segments.last()
    val len = hypot(last.toCol - last.fromCol, last.toRow - last.fromRow).coerceAtLeast(0.001f)
    return SegmentSample(last.toCol, last.toRow, (last.toCol - last.fromCol) / len, (last.toRow - last.fromRow) / len)
}

private fun DrawScope.drawSolidWallCell(
    topLeft: Offset,
    cellInner: Float,
    corner: CornerRadius,
    palette: SlipPathPalette
) {
    val wallBase = lerp(palette.background, palette.outline, if (palette.isDark) 0.45f else 0.58f)
    val wallInner = lerp(wallBase, Color.Black, if (palette.isDark) 0.30f else 0.14f)
    drawRoundRect(
        color = wallBase,
        topLeft = topLeft,
        size = Size(cellInner, cellInner),
        cornerRadius = corner
    )
    val pad = cellInner * 0.12f
    drawRoundRect(
        color = wallInner,
        topLeft = Offset(topLeft.x + pad, topLeft.y + pad),
        size = Size(cellInner - pad * 2f, cellInner - pad * 2f),
        cornerRadius = CornerRadius(cellInner * 0.16f)
    )
    val hatch = Color.White.copy(alpha = if (palette.isDark) 0.10f else 0.22f)
    drawLine(
        color = hatch,
        start = Offset(topLeft.x + cellInner * 0.28f, topLeft.y + cellInner * 0.28f),
        end = Offset(topLeft.x + cellInner * 0.72f, topLeft.y + cellInner * 0.72f),
        strokeWidth = cellInner * 0.06f,
        cap = StrokeCap.Round
    )
    drawLine(
        color = hatch,
        start = Offset(topLeft.x + cellInner * 0.72f, topLeft.y + cellInner * 0.28f),
        end = Offset(topLeft.x + cellInner * 0.28f, topLeft.y + cellInner * 0.72f),
        strokeWidth = cellInner * 0.06f,
        cap = StrokeCap.Round
    )
    drawRoundRect(
        color = palette.outline.copy(alpha = 0.8f),
        topLeft = topLeft,
        size = Size(cellInner, cellInner),
        cornerRadius = corner,
        style = Stroke(width = 2f)
    )
}

private fun DrawScope.drawDeflectorMirror(
    cell: CellPos,
    type: DeflectorType,
    originX: Float,
    originY: Float,
    cellPx: Float,
    cellInner: Float,
    palette: SlipPathPalette,
    pulse: Float
) {
    val cx = originX + (cell.col + 0.5f) * cellPx
    val cy = originY + (cell.row + 0.5f) * cellPx
    val span = cellInner * 0.34f
    val start: Offset
    val end: Offset
    if (type == DeflectorType.SLASH) {
        start = Offset(cx - span, cy + span)
        end = Offset(cx + span, cy - span)
    } else {
        start = Offset(cx - span, cy - span)
        end = Offset(cx + span, cy + span)
    }

    val glowAlpha = 0.22f + 0.14f * sin(pulse * 2f * PI).toFloat()
    val mirrorColor = palette.arrowRight

    // Soft glass halo + metallic backing + specular core + corner pins
    drawLine(color = mirrorColor.copy(alpha = glowAlpha), start = start, end = end, strokeWidth = cellInner * 0.24f, cap = StrokeCap.Round)
    drawLine(color = Color.Black.copy(alpha = 0.38f), start = Offset(start.x, start.y + 3f), end = Offset(end.x, end.y + 3f), strokeWidth = cellInner * 0.15f, cap = StrokeCap.Round)
    drawLine(color = lerp(mirrorColor, palette.onBackground, 0.35f), start = start, end = end, strokeWidth = cellInner * 0.14f, cap = StrokeCap.Round)
    drawLine(color = Color.White.copy(alpha = 0.90f), start = start, end = end, strokeWidth = cellInner * 0.055f, cap = StrokeCap.Round)
    drawCircle(color = palette.outline, radius = cellInner * 0.075f, center = start)
    drawCircle(color = Color.White.copy(alpha = 0.85f), radius = cellInner * 0.036f, center = start)
    drawCircle(color = palette.outline, radius = cellInner * 0.075f, center = end)
    drawCircle(color = Color.White.copy(alpha = 0.85f), radius = cellInner * 0.036f, center = end)
}

private fun DrawScope.drawPortalGate(
    endpoint: PortalEndpoint,
    color: Color,
    pairId: Int,
    originX: Float,
    originY: Float,
    cellPx: Float,
    pulse: Float,
    isActive: Boolean,
    runePath: Path
) {
    val cx = originX + (endpoint.cell.col + 0.5f) * cellPx
    val cy = originY + (endpoint.cell.row + 0.5f) * cellPx
    val edge = cellPx * 0.5f
    val span = cellPx * 0.34f
    val strokeW = cellPx * (if (isActive) 0.13f else 0.105f)

    val start: Offset
    val end: Offset
    val dotOffset: Offset
    when (endpoint.side) {
        Direction.UP -> {
            start = Offset(cx - span, cy - edge)
            end = Offset(cx + span, cy - edge)
            dotOffset = Offset(cx, cy - edge - strokeW * 0.85f)
        }
        Direction.DOWN -> {
            start = Offset(cx - span, cy + edge)
            end = Offset(cx + span, cy + edge)
            dotOffset = Offset(cx, cy + edge + strokeW * 0.85f)
        }
        Direction.LEFT -> {
            start = Offset(cx - edge, cy - span)
            end = Offset(cx - edge, cy + span)
            dotOffset = Offset(cx - edge - strokeW * 0.85f, cy)
        }
        Direction.RIGHT -> {
            start = Offset(cx + edge, cy - span)
            end = Offset(cx + edge, cy + span)
            dotOffset = Offset(cx + edge + strokeW * 0.85f, cy)
        }
    }

    val glowAlpha = (if (isActive) 0.48f else 0.25f) + 0.16f * sin(pulse * 2f * PI).toFloat()
    drawLine(color = color.copy(alpha = glowAlpha), start = start, end = end, strokeWidth = strokeW * 2.9f, cap = StrokeCap.Round)
    drawLine(color = color, start = start, end = end, strokeWidth = strokeW, cap = StrokeCap.Round)
    drawLine(color = Color.White.copy(alpha = 0.65f), start = start, end = end, strokeWidth = strokeW * 0.30f, cap = StrokeCap.Round)

    // Matching geometric rune marker on both gates of a pair for instant colorblind matching
    val r = strokeW * 0.68f
    drawCircle(color = color.copy(alpha = glowAlpha + 0.18f), radius = strokeW * 1.15f, center = dotOffset)
    when (pairId % 3) {
        0 -> drawCircle(color = color, radius = r, center = dotOffset)
        1 -> {
            runePath.reset()
            runePath.moveTo(dotOffset.x, dotOffset.y - r * 1.15f)
            runePath.lineTo(dotOffset.x + r * 1.15f, dotOffset.y)
            runePath.lineTo(dotOffset.x, dotOffset.y + r * 1.15f)
            runePath.lineTo(dotOffset.x - r * 1.15f, dotOffset.y)
            runePath.close()
            drawPath(path = runePath, color = color)
        }
        else -> {
            runePath.reset()
            runePath.moveTo(dotOffset.x, dotOffset.y - r * 1.15f)
            runePath.lineTo(dotOffset.x + r * 1.1f, dotOffset.y + r * 0.9f)
            runePath.lineTo(dotOffset.x - r * 1.1f, dotOffset.y + r * 0.9f)
            runePath.close()
            drawPath(path = runePath, color = color)
        }
    }
    drawCircle(color = Color.White.copy(alpha = 0.85f), radius = r * 0.32f, center = dotOffset)
}

private fun DrawScope.drawArrowTile3D(
    tile: Tile,
    center: Offset,
    tileSize: Float,
    palette: SlipPathPalette,
    colorBlindCues: Boolean,
    amberPulse: Float,
    isHighlighted: Boolean,
    isPressed: Boolean,
    pairIndex: Int,
    keyLockIndex: Int,
    arrowSpinOffsetDeg: Float,
    arrowPath: Path,
    runePath: Path,
    iceLayoutCache: Map<Int, TextLayoutResult>,
    alpha: Float = 1f
) {
    val half = tileSize * 0.5f
    val topLeft = Offset(center.x - half, center.y - half)
    val radius = CornerRadius(tileSize * 0.24f, tileSize * 0.24f)
    val lipDepth = if (isPressed) tileSize * 0.035f else tileSize * 0.095f

    val fillBase = palette.colorFor(tile.direction)
    val baseAdjusted = if (tile.isLocked) lerp(fillBase, palette.surface, 0.14f) else fillBase
    val tileColor = if (amberPulse > 0.01f) {
        lerp(baseAdjusted, palette.warning, amberPulse * 0.72f)
    } else {
        baseAdjusted
    }
    val topColor = lerp(tileColor, Color.White, if (palette.isDark) 0.22f else 0.16f)
    val bottomFaceColor = lerp(tileColor, Color.Black, if (palette.isDark) 0.14f else 0.08f)
    val lipColor = lerp(tileColor, Color.Black, 0.38f)

    // 1. Grounded contact shadow underneath keycap lip
    drawRoundRect(
        color = Color.Black.copy(alpha = (if (palette.isDark) 0.48f else 0.22f) * alpha),
        topLeft = Offset(topLeft.x, topLeft.y + lipDepth + tileSize * 0.048f),
        size = Size(tileSize, tileSize),
        cornerRadius = radius
    )

    // 2. Layered 3D bottom keycap bevel lip
    drawRoundRect(
        color = lipColor.copy(alpha = alpha),
        topLeft = Offset(topLeft.x, topLeft.y + lipDepth),
        size = Size(tileSize, tileSize),
        cornerRadius = radius
    )

    // 3. Top keycap face
    drawRoundRect(
        color = tileColor.copy(alpha = alpha),
        topLeft = topLeft,
        size = Size(tileSize, tileSize),
        cornerRadius = radius
    )

    // 4. Sculpted dual-zone sheen + bottom bevel vignette + specular pill glint
    drawRoundRect(
        color = topColor.copy(alpha = 0.56f * alpha),
        topLeft = Offset(topLeft.x + tileSize * 0.04f, topLeft.y + tileSize * 0.04f),
        size = Size(tileSize * 0.92f, tileSize * 0.44f),
        cornerRadius = CornerRadius(tileSize * 0.20f, tileSize * 0.20f)
    )
    drawRoundRect(
        color = bottomFaceColor.copy(alpha = 0.26f * alpha),
        topLeft = Offset(topLeft.x + tileSize * 0.04f, topLeft.y + tileSize * 0.58f),
        size = Size(tileSize * 0.92f, tileSize * 0.36f),
        cornerRadius = CornerRadius(tileSize * 0.16f, tileSize * 0.16f)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.26f * alpha),
        topLeft = Offset(topLeft.x + tileSize * 0.12f, topLeft.y + tileSize * 0.08f),
        size = Size(tileSize * 0.50f, tileSize * 0.12f),
        cornerRadius = CornerRadius(tileSize * 0.08f, tileSize * 0.08f)
    )

    // 5. Crisp top-edge highlight rim & lock band
    drawRoundRect(
        color = Color.White.copy(alpha = (if (isHighlighted) 0.58f else 0.26f) * alpha),
        topLeft = topLeft,
        size = Size(tileSize, tileSize),
        cornerRadius = radius,
        style = Stroke(width = tileSize * 0.042f)
    )
    if (isHighlighted) {
        drawRoundRect(
            color = (if (isPressed) Color.White else palette.warning).copy(alpha = 0.90f * alpha),
            topLeft = topLeft,
            size = Size(tileSize, tileSize),
            cornerRadius = radius,
            style = Stroke(width = tileSize * 0.07f)
        )
    }

    // 6. Geometric arrow silhouette (rotates smoothly during Spinner transitions!)
    arrowPath.reset()
    val s = tileSize * 0.25f
    val shaftW = tileSize * 0.092f
    val baseRotation = when (tile.direction) {
        Direction.UP -> 0f
        Direction.RIGHT -> 90f
        Direction.DOWN -> 180f
        Direction.LEFT -> 270f
    }
    arrowPath.moveTo(center.x, center.y - s)
    arrowPath.lineTo(center.x + s * 0.88f, center.y + s * 0.04f)
    arrowPath.lineTo(center.x + shaftW, center.y + s * 0.04f)
    arrowPath.lineTo(center.x + shaftW, center.y + s)
    arrowPath.lineTo(center.x - shaftW, center.y + s)
    arrowPath.lineTo(center.x - shaftW, center.y + s * 0.04f)
    arrowPath.lineTo(center.x - s * 0.88f, center.y + s * 0.04f)
    arrowPath.close()

    withTransform({
        rotate(baseRotation + arrowSpinOffsetDeg, pivot = center)
    }) {
        drawPath(
            path = arrowPath,
            color = palette.tileInk.copy(alpha = alpha),
            style = Stroke(width = tileSize * 0.055f, join = StrokeJoin.Round, cap = StrokeCap.Round)
        )
        drawPath(path = arrowPath, color = palette.tileInk.copy(alpha = alpha))
        if (colorBlindCues) {
            drawCircle(
                color = palette.tileInk.copy(alpha = 0.55f * alpha),
                radius = tileSize * 0.04f,
                center = Offset(center.x, center.y + half * 0.72f)
            )
        }
    }

    // 7. Linked Twin badge — 4 distinct shapes & colors (grayscale readable)
    if (tile.linkGroupId != null) {
        val badgeColor = twinPairColor(pairIndex, palette)
        val bx = center.x + half * 0.62f
        val by = center.y - half * 0.62f
        val r = tileSize * 0.095f
        drawCircle(
            color = palette.background.copy(alpha = 0.94f * alpha),
            radius = tileSize * 0.155f,
            center = Offset(bx, by)
        )
        when (pairIndex % 4) {
            0 -> drawCircle(color = badgeColor.copy(alpha = alpha), radius = r, center = Offset(bx, by))
            1 -> drawCircle(
                color = badgeColor.copy(alpha = alpha),
                radius = r,
                center = Offset(bx, by),
                style = Stroke(width = tileSize * 0.048f)
            )
            2 -> {
                runePath.reset()
                runePath.moveTo(bx, by - r * 1.15f)
                runePath.lineTo(bx + r * 1.15f, by)
                runePath.lineTo(bx, by + r * 1.15f)
                runePath.lineTo(bx - r * 1.15f, by)
                runePath.close()
                drawPath(path = runePath, color = badgeColor.copy(alpha = alpha))
            }
            else -> {
                runePath.reset()
                runePath.moveTo(bx, by - r * 1.1f)
                runePath.lineTo(bx + r * 1.05f, by + r * 0.9f)
                runePath.lineTo(bx - r * 1.05f, by + r * 0.9f)
                runePath.close()
                drawPath(path = runePath, color = badgeColor.copy(alpha = alpha))
            }
        }
    }

    // 8. Spinner badge (clockwise rotation arc anchored in bottom-right corner)
    if (tile.rotateOnNeighborClear) {
        val sx = center.x + half * 0.58f
        val sy = center.y + half * 0.58f
        val arcR = tileSize * 0.105f
        drawCircle(
            color = palette.background.copy(alpha = 0.88f * alpha),
            radius = tileSize * 0.155f,
            center = Offset(sx, sy)
        )
        drawArc(
            color = palette.primary.copy(alpha = alpha),
            startAngle = -55f,
            sweepAngle = 250f,
            useCenter = false,
            topLeft = Offset(sx - arcR, sy - arcR),
            size = Size(arcR * 2f, arcR * 2f),
            style = Stroke(width = tileSize * 0.044f, cap = StrokeCap.Round)
        )
        drawCircle(
            color = Color.White.copy(alpha = alpha),
            radius = tileSize * 0.036f,
            center = Offset(sx + arcR * 0.62f, sy - arcR * 0.80f)
        )
    }

    // 9. Key badge (top-left) or Lock clasp overlay
    if (tile.keyId != null) {
        val klColor = keyLockColor(keyLockIndex, palette)
        val kx = center.x - half * 0.58f
        val ky = center.y - half * 0.58f
        drawCircle(
            color = palette.background.copy(alpha = 0.94f * alpha),
            radius = tileSize * 0.165f,
            center = Offset(kx, ky)
        )
        drawCircle(
            color = klColor.copy(alpha = alpha),
            radius = tileSize * 0.075f,
            center = Offset(kx - tileSize * 0.03f, ky),
            style = Stroke(width = tileSize * 0.042f)
        )
        drawLine(
            color = klColor.copy(alpha = alpha),
            start = Offset(kx + tileSize * 0.04f, ky),
            end = Offset(kx + tileSize * 0.105f, ky),
            strokeWidth = tileSize * 0.042f,
            cap = StrokeCap.Round
        )
    }

    if (tile.isLocked) {
        val klColor = keyLockColor(keyLockIndex, palette)
        drawRoundRect(
            color = klColor.copy(alpha = 0.82f * alpha),
            topLeft = topLeft,
            size = Size(tileSize, tileSize),
            cornerRadius = radius,
            style = Stroke(width = tileSize * 0.075f)
        )
        val lx = center.x - half * 0.56f
        val ly = center.y - half * 0.56f
        drawCircle(
            color = palette.background.copy(alpha = 0.95f * alpha),
            radius = tileSize * 0.175f,
            center = Offset(lx, ly)
        )
        // Tiny padlock shackle + body
        drawArc(
            color = klColor.copy(alpha = alpha),
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = Offset(lx - tileSize * 0.055f, ly - tileSize * 0.105f),
            size = Size(tileSize * 0.11f, tileSize * 0.11f),
            style = Stroke(width = tileSize * 0.036f, cap = StrokeCap.Round)
        )
        drawRoundRect(
            color = klColor.copy(alpha = alpha),
            topLeft = Offset(lx - tileSize * 0.08f, ly - tileSize * 0.03f),
            size = Size(tileSize * 0.16f, tileSize * 0.12f),
            cornerRadius = CornerRadius(tileSize * 0.03f)
        )
    }

    // 10. Multi-layer crystalline ice shell (layers 1 / 2 / 3 with cracks & numeric badge!)
    if (tile.isFrozen) {
        val shellAlpha = when {
            tile.iceLayers >= 3 -> 0.54f
            tile.iceLayers == 2 -> 0.44f
            else -> 0.34f
        }
        drawRoundRect(
            color = palette.iceTint.copy(alpha = shellAlpha * alpha),
            topLeft = topLeft,
            size = Size(tileSize, tileSize),
            cornerRadius = radius
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.30f * alpha),
            topLeft = Offset(topLeft.x + tileSize * 0.05f, topLeft.y + tileSize * 0.05f),
            size = Size(tileSize * 0.90f, tileSize * 0.42f),
            cornerRadius = CornerRadius(tileSize * 0.18f, tileSize * 0.18f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.90f * alpha),
            topLeft = topLeft,
            size = Size(tileSize, tileSize),
            cornerRadius = radius,
            style = Stroke(width = tileSize * (if (tile.iceLayers >= 2) 0.092f else 0.072f))
        )
        drawLine(
            color = Color.White.copy(alpha = 0.80f * alpha),
            start = Offset(topLeft.x + tileSize * 0.16f, topLeft.y + tileSize * 0.42f),
            end = Offset(topLeft.x + tileSize * 0.42f, topLeft.y + tileSize * 0.16f),
            strokeWidth = tileSize * 0.055f,
            cap = StrokeCap.Round
        )
        if (tile.iceLayers >= 2) {
            drawLine(
                color = Color.White.copy(alpha = 0.72f * alpha),
                start = Offset(topLeft.x + tileSize * 0.58f, topLeft.y + tileSize * 0.84f),
                end = Offset(topLeft.x + tileSize * 0.84f, topLeft.y + tileSize * 0.58f),
                strokeWidth = tileSize * 0.05f,
                cap = StrokeCap.Round
            )
            if (tile.iceLayers >= 3) {
                drawLine(
                    color = palette.iceTint.copy(alpha = 0.95f * alpha),
                    start = Offset(topLeft.x + tileSize * 0.22f, topLeft.y + tileSize * 0.78f),
                    end = Offset(topLeft.x + tileSize * 0.78f, topLeft.y + tileSize * 0.22f),
                    strokeWidth = tileSize * 0.045f,
                    cap = StrokeCap.Round
                )
            }
            val ix = center.x - half * 0.58f
            val iy = center.y + half * 0.58f
            val badgeRadius = tileSize * 0.18f
            drawCircle(
                color = palette.background.copy(alpha = 0.94f * alpha),
                radius = badgeRadius,
                center = Offset(ix, iy)
            )
            val layout = iceLayoutCache[tile.iceLayers.coerceIn(2, 3)]
            if (layout != null) {
                val maxDim = maxOf(layout.size.width, layout.size.height).coerceAtLeast(1)
                val targetDim = badgeRadius * 1.45f
                val fitScale = (targetDim / maxDim.toFloat()).coerceIn(0.45f, 1.35f)
                withTransform({
                    scale(fitScale, fitScale, pivot = Offset(ix, iy))
                }) {
                    drawText(
                        textLayoutResult = layout,
                        color = palette.iceTint.copy(alpha = alpha),
                        topLeft = Offset(ix - layout.size.width / 2f, iy - layout.size.height / 2f)
                    )
                }
            }
        }
    }
}
