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
import kotlin.math.hypot
import kotlin.math.sin

@Immutable
private data class HoldPreviewState(
    val groupIds: Set<Int>,
    val primaryTileId: Int,
    val primaryGroupId: Int?,
    val eval: Map<Int, RayTraceResult>,
    val isFrozen: Boolean,
    val cancelled: Boolean,
    val startedNanos: Long
)

@Composable
fun SlipPathBoardCanvas(
    size: Int,
    maskCells: Set<CellPos>,
    tiles: List<Tile>,
    portals: List<PortalPair>,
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
    recoilAnim: BoardRecoilAnim?,
    trayRipple: TrayRippleWave?,
    popups: List<FloatingTextPopup>,
    onHoldPreviewStart: () -> Unit,
    onTileTapped: (Tile) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlipPathPalette.current
    val animationsEnabled = rememberAnimationsEnabled()
    val textMeasurer = rememberTextMeasurer()
    val currentTiles by rememberUpdatedState(tiles)
    val currentOnTileTapped by rememberUpdatedState(onTileTapped)
    val currentOnHoldPreviewStart by rememberUpdatedState(onHoldPreviewStart)

    var holdPreview by remember(size, portals, levelSpawnNanos) { mutableStateOf<HoldPreviewState?>(null) }

    val dealInWindowNanos = remember(size, animationsEnabled) {
        if (!animationsEnabled) 0L else ((size * 2) * 18L + 280L) * 1_000_000L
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
        recoilAnim != null ||
        trayRipple != null ||
        popups.isNotEmpty() ||
        holdPreview != null ||
        (animationsEnabled && System.nanoTime() - levelSpawnNanos < dealInWindowNanos)

    var frameNanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(hasActiveAnims, latestStartNanos) {
        if (hasActiveAnims) {
            frameNanos = System.nanoTime()
            while (true) {
                withFrameNanos { frameNanos = it }
            }
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "ring_pulse")
    val pulse by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_t"
    )

    // Pre-allocated Path & PathEffects outside draw loop for smooth 120 fps rendering
    val arrowPath = remember { Path() }
    val shardPath = remember { Path() }
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    val dotEffect = remember { PathEffect.dashPathEffect(floatArrayOf(4f, 10f), 0f) }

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
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp
        )
    }

    val popupLayoutCache = remember { HashMap<Int, TextLayoutResult>() }
    val portalMap = remember(portals) { RayTracer.buildPortalMap(portals) }
    val distinctLinkGroups = remember(tiles) {
        tiles.mapNotNull { it.linkGroupId }.distinct().sorted()
    }

    Canvas(
        modifier = modifier
            .aspectRatio(1f)
            .fillMaxSize()
            .semantics {
                contentDescription = "Puzzle board, ${size} by ${size}, ${tiles.size} arrows remaining"
            }
            .pointerInput(size, portalMap) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val tilesSnapshot = currentTiles
                    val minSide = minOf(this.size.width, this.size.height).toFloat()
                    val outerPad = minSide * 0.06f
                    val gridSide = minSide - outerPad * 2f
                    val cellPx = gridSide / size
                    val originX = (this.size.width - minSide) / 2f + outerPad
                    val originY = (this.size.height - minSide) / 2f + outerPad

                    val col = ((down.position.x - originX) / cellPx).toInt()
                    val row = ((down.position.y - originY) / cellPx).toInt()
                    val tapped = if (row in 0 until size && col in 0 until size) {
                        tilesSnapshot.firstOrNull { it.row == row && it.col == col }
                    } else null

                    if (tapped == null) return@awaitEachGesture

                    val group = RayTracer.getTileGroup(tapped, tilesSnapshot)
                    val eval = RayTracer.evaluateGroup(size, group, tilesSnapshot, portalMap)
                    val isFrozen = group.any { it.isFrozen }
                    val tileCenterX = originX + (tapped.col + 0.5f) * cellPx
                    val tileCenterY = originY + (tapped.row + 0.5f) * cellPx
                    val cancelRadius = cellPx * 0.72f

                    currentOnHoldPreviewStart()

                    var cancelled = false
                    holdPreview = HoldPreviewState(
                        groupIds = group.map { it.id }.toSet(),
                        primaryTileId = tapped.id,
                        primaryGroupId = tapped.linkGroupId,
                        eval = eval,
                        isFrozen = isFrozen,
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
        // Fresh frame timestamp guard prevents frame-1 jump after idle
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
        val cellGap = cellPx * 0.08f
        val cellInner = cellPx - cellGap * 2f
        val cellCorner = CornerRadius(cellInner * 0.25f, cellInner * 0.25f)

        // 1. Subtle recessed milled board tray sockets (+ finale staggered outward ripple)
        for (cell in maskCells) {
            val left = originX + cell.col * cellPx + cellGap
            val top = originY + cell.row * cellPx + cellGap

            drawRoundRect(
                color = palette.surface.copy(alpha = if (palette.isDark) 0.92f else 0.96f),
                topLeft = Offset(left, top),
                size = Size(cellInner, cellInner),
                cornerRadius = cellCorner
            )
            drawRoundRect(
                color = Color.Black.copy(alpha = if (palette.isDark) 0.16f else 0.05f),
                topLeft = Offset(left + 1f, top + 1f),
                size = Size((cellInner - 2f).coerceAtLeast(1f), cellInner * 0.24f),
                cornerRadius = cellCorner
            )
            drawRoundRect(
                color = palette.outline.copy(alpha = if (palette.isDark) 0.62f else 0.70f),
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
                    val rippleAlpha = sin(rt * PI).toFloat() * 0.34f
                    drawRoundRect(
                        color = trayRipple.color.copy(alpha = rippleAlpha),
                        topLeft = Offset(left, top),
                        size = Size(cellInner, cellInner),
                        cornerRadius = cellCorner
                    )
                }
            }
        }

        // 2. Linked twin tethers — distinct color & dash/dot pattern per pair + travelling pulse dot on hold
        val activeHold = holdPreview
        val twinGroups = tiles.filter { it.linkGroupId != null }.groupBy { it.linkGroupId }
        for ((gid, group) in twinGroups) {
            if (group.size >= 2 && gid != null) {
                val groupIdx = distinctLinkGroups.indexOf(gid).coerceAtLeast(0)
                val isPrimaryPair = groupIdx % 2 == 0
                val tetherColor = if (isPrimaryPair) palette.primary else palette.portalA
                val tetherEffect = if (isPrimaryPair) dashEffect else dotEffect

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
                    color = tetherColor.copy(alpha = if (isHeldPair) 0.78f else 0.44f),
                    start = p1,
                    end = p2,
                    strokeWidth = if (isHeldPair) cellPx * 0.085f else cellPx * 0.065f,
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
                    drawCircle(color = tetherColor.copy(alpha = 0.42f), radius = cellPx * 0.16f, center = dotPos)
                    drawCircle(color = Color.White, radius = cellPx * 0.085f, center = dotPos)
                }
            }
        }

        // 3. Portal gates on outer cell borders with layered aura glow
        for (pair in portals) {
            drawPortalGate(pair.a, palette.portalA, originX, originY, cellPx, pulse)
            drawPortalGate(pair.b, palette.portalB, originX, originY, cellPx, pulse)
        }

        // 4. Hint clear sightline preview (~1.8s dotted path including portal warp segments)
        for (hint in hintRays) {
            val ht = ((now - hint.startNanos).toFloat() / hint.durationNanos).coerceIn(0f, 1f)
            if (ht >= 1f) continue
            val fadeAlpha = when {
                ht < 0.12f -> ht / 0.12f
                ht > 0.72f -> (1f - ht) / 0.28f
                else -> 1f
            }.coerceIn(0f, 1f)
            val hintEffect = PathEffect.dashPathEffect(
                floatArrayOf(cellPx * 0.12f, cellPx * 0.16f),
                phase = -pulse * cellPx * 0.56f
            )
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
                    color = hint.color.copy(alpha = 0.70f * fadeAlpha),
                    start = start,
                    end = end,
                    strokeWidth = cellPx * 0.08f,
                    cap = StrokeCap.Round,
                    pathEffect = hintEffect
                )
            }
        }

        // 5. Press-and-hold animated ray sightline preview (clear accent vs amber blocked)
        if (activeHold != null && !activeHold.cancelled) {
            val allGroupClear = !activeHold.isFrozen && activeHold.eval.values.all { it.isClear }
            val previewEffect = PathEffect.dashPathEffect(
                floatArrayOf(cellPx * 0.22f, cellPx * 0.16f),
                phase = -pulse * cellPx * 0.76f
            )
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
                        strokeWidth = cellPx * 0.24f,
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = rayColor.copy(alpha = 0.90f),
                        start = start,
                        end = end,
                        strokeWidth = cellPx * 0.09f,
                        cap = StrokeCap.Round,
                        pathEffect = previewEffect
                    )
                }
                val blocker = ray.blockerPos
                if (!allGroupClear && blocker != null) {
                    val bx = originX + (blocker.col + 0.5f) * cellPx
                    val by = originY + (blocker.row + 0.5f) * cellPx
                    drawRoundRect(
                        color = palette.warning.copy(alpha = 0.85f),
                        topLeft = Offset(bx - cellInner * 0.54f, by - cellInner * 0.54f),
                        size = Size(cellInner * 1.08f, cellInner * 1.08f),
                        cornerRadius = CornerRadius(cellInner * 0.28f),
                        style = Stroke(width = cellPx * 0.07f)
                    )
                }
            }
        }

        // 6. Brief blocked amber sightline showing players what blocked a tap
        for (ray in blockedRays) {
            val t = ((now - ray.startNanos).toFloat() / ray.durationNanos).coerceIn(0f, 1f)
            if (t >= 1f) continue
            val rayAlpha = (1f - t) * 0.78f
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

        // 7. Static + nudging + pressed + deal-in + thawed layered 3D tactile arrow keycaps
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

            // Diagonal deal-in spring wave on level spawn
            var spawnScale = 1f
            var spawnAlpha = 1f
            if (animationsEnabled) {
                val spawnDelayNs = (tile.row + tile.col) * 18_000_000L
                val rawSpawnT = (now - levelSpawnNanos - spawnDelayNs).toFloat() / 240_000_000f
                if (rawSpawnT < 1f) {
                    val clamped = rawSpawnT.coerceIn(0f, 1f)
                    // Gentle overshoot spring curve: 0 -> 1.08 -> 1.0
                    spawnScale = if (clamped <= 0f) {
                        0.01f
                    } else {
                        1f - (1f - clamped) * (1f - clamped) * (1f - 1.3f * clamped)
                    }.coerceIn(0.01f, 1.10f)
                    spawnAlpha = clamped
                }
            }

            // Thaw pop (1.0 -> 1.15 -> 1.0) right after adjacent clear melts ice
            var thawScale = 1f
            for (tp in thawPops) {
                if (tp.cell == tile.pos) {
                    val t = ((now - tp.startNanos).toFloat() / tp.durationNanos).coerceIn(0f, 1f)
                    if (t < 1f) {
                        thawScale = maxOf(thawScale, 1f + 0.15f * sin(t * PI).toFloat())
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

            val pairIndex = tile.linkGroupId?.let { gid -> distinctLinkGroups.indexOf(gid).coerceAtLeast(0) } ?: 0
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
                arrowPath = arrowPath,
                alpha = spawnAlpha
            )
        }

        // 8. Flying escape animations with squash-and-stretch and zero-Brush stepped motion trail
        for (anim in flyingAnims) {
            val tRaw = ((now - anim.startNanos).toFloat() / anim.durationNanos).coerceIn(0f, 1f)
            if (tRaw >= 1f) continue
            val t = tRaw * tRaw * (3f - 2f * tRaw)
            val pos = interpolateSegments(anim.segments, t) ?: continue
            val cx = originX + (pos.x + 0.5f) * cellPx
            val cy = originY + (pos.y + 0.5f) * cellPx

            val tailMid = interpolateSegments(anim.segments, (t - 0.09f).coerceAtLeast(0f))
            val tailFar = interpolateSegments(anim.segments, (t - 0.19f).coerceAtLeast(0f))
            val trailBase = palette.colorFor(anim.tile.direction)
            val trailFade = (1f - tRaw)
            if (tailFar != null && tailMid != null) {
                drawLine(
                    color = trailBase.copy(alpha = 0.22f * trailFade),
                    start = Offset(originX + (tailFar.x + 0.5f) * cellPx, originY + (tailFar.y + 0.5f) * cellPx),
                    end = Offset(originX + (tailMid.x + 0.5f) * cellPx, originY + (tailMid.y + 0.5f) * cellPx),
                    strokeWidth = cellInner * 0.36f,
                    cap = StrokeCap.Round
                )
            }
            if (tailMid != null) {
                drawLine(
                    color = trailBase.copy(alpha = 0.50f * trailFade),
                    start = Offset(originX + (tailMid.x + 0.5f) * cellPx, originY + (tailMid.y + 0.5f) * cellPx),
                    end = Offset(cx, cy),
                    strokeWidth = cellInner * 0.46f,
                    cap = StrokeCap.Round
                )
            }

            // Velocity squash-and-stretch along travel axis
            val stretchAmount = if (tRaw in 0.15f..0.82f) {
                sin(((tRaw - 0.15f) / 0.67f) * PI).toFloat()
            } else 0f
            val isHorizontal = anim.tile.direction == Direction.LEFT || anim.tile.direction == Direction.RIGHT
            val scaleX = if (isHorizontal) 1f + 0.16f * stretchAmount else 1f - 0.12f * stretchAmount
            val scaleY = if (isHorizontal) 1f - 0.12f * stretchAmount else 1f + 0.16f * stretchAmount

            val pairIndex = anim.tile.linkGroupId?.let { gid -> distinctLinkGroups.indexOf(gid).coerceAtLeast(0) } ?: 0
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
                    arrowPath = arrowPath,
                    alpha = (1f - (tRaw * tRaw * 0.85f)).coerceIn(0f, 1f)
                )
            }
        }

        // 9. Flash pulses (ice melt / blocker ring / delayed portal entry & exit)
        for (flash in flashes) {
            val elapsed = now - flash.startNanos - flash.delayNanos
            if (elapsed < 0L) continue
            val t = (elapsed.toFloat() / flash.durationNanos).coerceIn(0f, 1f)
            if (t >= 1f) continue
            val cx = originX + (flash.cell.col + 0.5f) * cellPx
            val cy = originY + (flash.cell.row + 0.5f) * cellPx
            drawCircle(
                color = flash.color.copy(alpha = (1f - t) * 0.80f),
                radius = cellPx * (0.28f + t * 0.48f),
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

        // 11. Crisp floating score & combo popups (cached TextLayoutResult per popup ID)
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

private fun interpolateSegments(segments: List<RaySegment>, progress: Float): Offset? {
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
            return Offset(
                x = s.fromCol + (s.toCol - s.fromCol) * f,
                y = s.fromRow + (s.toRow - s.fromRow) * f
            )
        }
        target -= len
    }
    val last = segments.last()
    return Offset(last.toCol, last.toRow)
}

private fun DrawScope.drawPortalGate(
    endpoint: PortalEndpoint,
    color: Color,
    originX: Float,
    originY: Float,
    cellPx: Float,
    pulse: Float
) {
    val cx = originX + (endpoint.cell.col + 0.5f) * cellPx
    val cy = originY + (endpoint.cell.row + 0.5f) * cellPx
    val edge = cellPx * 0.5f
    val span = cellPx * 0.34f
    val strokeW = cellPx * 0.11f

    val start: Offset
    val end: Offset
    val dotOffset: Offset
    when (endpoint.side) {
        Direction.UP -> {
            start = Offset(cx - span, cy - edge)
            end = Offset(cx + span, cy - edge)
            dotOffset = Offset(cx, cy - edge - strokeW * 0.9f)
        }
        Direction.DOWN -> {
            start = Offset(cx - span, cy + edge)
            end = Offset(cx + span, cy + edge)
            dotOffset = Offset(cx, cy + edge + strokeW * 0.9f)
        }
        Direction.LEFT -> {
            start = Offset(cx - edge, cy - span)
            end = Offset(cx - edge, cy + span)
            dotOffset = Offset(cx - edge - strokeW * 0.9f, cy)
        }
        Direction.RIGHT -> {
            start = Offset(cx + edge, cy - span)
            end = Offset(cx + edge, cy + span)
            dotOffset = Offset(cx + edge + strokeW * 0.9f, cy)
        }
    }

    val glowAlpha = 0.25f + 0.16f * sin(pulse * 2f * PI).toFloat()
    drawLine(color = color.copy(alpha = glowAlpha), start = start, end = end, strokeWidth = strokeW * 2.8f, cap = StrokeCap.Round)
    drawLine(color = color, start = start, end = end, strokeWidth = strokeW, cap = StrokeCap.Round)
    drawCircle(color = color.copy(alpha = glowAlpha + 0.2f), radius = strokeW * 1.1f, center = dotOffset)
    drawCircle(color = color, radius = strokeW * 0.62f, center = dotOffset)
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
    arrowPath: Path,
    alpha: Float = 1f
) {
    val half = tileSize * 0.5f
    val topLeft = Offset(center.x - half, center.y - half)
    val radius = CornerRadius(tileSize * 0.24f, tileSize * 0.24f)
    val lipDepth = if (isPressed) tileSize * 0.035f else tileSize * 0.09f

    val fillBase = palette.colorFor(tile.direction)
    val tileColor = if (amberPulse > 0.01f) {
        lerp(fillBase, palette.warning, amberPulse * 0.72f)
    } else {
        fillBase
    }
    val topColor = lerp(tileColor, Color.White, if (palette.isDark) 0.18f else 0.14f)
    val bottomFaceColor = lerp(tileColor, Color.Black, if (palette.isDark) 0.08f else 0.06f)
    val lipColor = lerp(tileColor, Color.Black, 0.34f)

    // 1. Grounded contact shadow underneath keycap lip
    drawRoundRect(
        color = Color.Black.copy(alpha = (if (palette.isDark) 0.44f else 0.20f) * alpha),
        topLeft = Offset(topLeft.x, topLeft.y + lipDepth + tileSize * 0.045f),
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

    // 4. Upper bevel sheen + specular pill glint
    drawRoundRect(
        color = topColor.copy(alpha = 0.52f * alpha),
        topLeft = Offset(topLeft.x + tileSize * 0.04f, topLeft.y + tileSize * 0.04f),
        size = Size(tileSize * 0.92f, tileSize * 0.44f),
        cornerRadius = CornerRadius(tileSize * 0.20f, tileSize * 0.20f)
    )
    drawRoundRect(
        color = bottomFaceColor.copy(alpha = 0.24f * alpha),
        topLeft = Offset(topLeft.x + tileSize * 0.04f, topLeft.y + tileSize * 0.58f),
        size = Size(tileSize * 0.92f, tileSize * 0.36f),
        cornerRadius = CornerRadius(tileSize * 0.16f, tileSize * 0.16f)
    )
    drawRoundRect(
        color = Color.White.copy(alpha = 0.22f * alpha),
        topLeft = Offset(topLeft.x + tileSize * 0.12f, topLeft.y + tileSize * 0.08f),
        size = Size(tileSize * 0.52f, tileSize * 0.13f),
        cornerRadius = CornerRadius(tileSize * 0.08f, tileSize * 0.08f)
    )

    // 5. Crisp top-edge highlight rim
    drawRoundRect(
        color = Color.White.copy(alpha = (if (isHighlighted) 0.55f else 0.24f) * alpha),
        topLeft = topLeft,
        size = Size(tileSize, tileSize),
        cornerRadius = radius,
        style = Stroke(width = tileSize * 0.042f)
    )
    if (isHighlighted) {
        drawRoundRect(
            color = (if (isPressed) Color.White else palette.warning).copy(alpha = 0.88f * alpha),
            topLeft = topLeft,
            size = Size(tileSize, tileSize),
            cornerRadius = radius,
            style = Stroke(width = tileSize * 0.07f)
        )
    }

    // 6. Geometric arrow silhouette
    arrowPath.reset()
    val s = tileSize * 0.26f
    val shaftW = tileSize * 0.095f
    when (tile.direction) {
        Direction.UP -> {
            arrowPath.moveTo(center.x, center.y - s)
            arrowPath.lineTo(center.x + s * 0.88f, center.y + s * 0.04f)
            arrowPath.lineTo(center.x + shaftW, center.y + s * 0.04f)
            arrowPath.lineTo(center.x + shaftW, center.y + s)
            arrowPath.lineTo(center.x - shaftW, center.y + s)
            arrowPath.lineTo(center.x - shaftW, center.y + s * 0.04f)
            arrowPath.lineTo(center.x - s * 0.88f, center.y + s * 0.04f)
            arrowPath.close()
        }
        Direction.DOWN -> {
            arrowPath.moveTo(center.x, center.y + s)
            arrowPath.lineTo(center.x + s * 0.88f, center.y - s * 0.04f)
            arrowPath.lineTo(center.x + shaftW, center.y - s * 0.04f)
            arrowPath.lineTo(center.x + shaftW, center.y - s)
            arrowPath.lineTo(center.x - shaftW, center.y - s)
            arrowPath.lineTo(center.x - shaftW, center.y - s * 0.04f)
            arrowPath.lineTo(center.x - s * 0.88f, center.y - s * 0.04f)
            arrowPath.close()
        }
        Direction.LEFT -> {
            arrowPath.moveTo(center.x - s, center.y)
            arrowPath.lineTo(center.x + s * 0.04f, center.y - s * 0.88f)
            arrowPath.lineTo(center.x + s * 0.04f, center.y - shaftW)
            arrowPath.lineTo(center.x + s, center.y - shaftW)
            arrowPath.lineTo(center.x + s, center.y + shaftW)
            arrowPath.lineTo(center.x + s * 0.04f, center.y + shaftW)
            arrowPath.lineTo(center.x + s * 0.04f, center.y + s * 0.88f)
            arrowPath.close()
        }
        Direction.RIGHT -> {
            arrowPath.moveTo(center.x + s, center.y)
            arrowPath.lineTo(center.x - s * 0.04f, center.y - s * 0.88f)
            arrowPath.lineTo(center.x - s * 0.04f, center.y - shaftW)
            arrowPath.lineTo(center.x - s, center.y - shaftW)
            arrowPath.lineTo(center.x - s, center.y + shaftW)
            arrowPath.lineTo(center.x - s * 0.04f, center.y + shaftW)
            arrowPath.lineTo(center.x - s * 0.04f, center.y + s * 0.88f)
            arrowPath.close()
        }
    }

    drawPath(
        path = arrowPath,
        color = palette.tileInk.copy(alpha = alpha),
        style = Stroke(width = tileSize * 0.055f, join = StrokeJoin.Round, cap = StrokeCap.Round)
    )
    drawPath(path = arrowPath, color = palette.tileInk.copy(alpha = alpha))

    if (colorBlindCues) {
        val pipOffset = when (tile.direction) {
            Direction.UP -> Offset(center.x, center.y + half * 0.72f)
            Direction.DOWN -> Offset(center.x, center.y - half * 0.72f)
            Direction.LEFT -> Offset(center.x + half * 0.72f, center.y)
            Direction.RIGHT -> Offset(center.x - half * 0.72f, center.y)
        }
        drawCircle(
            color = palette.tileInk.copy(alpha = 0.55f * alpha),
            radius = tileSize * 0.042f,
            center = pipOffset
        )
    }

    // Linked Twin badge — distinct SHAPE and color per pair (readable in grayscale!)
    if (tile.linkGroupId != null) {
        val isPrimaryPair = pairIndex % 2 == 0
        val bx = center.x + half * 0.62f
        val by = center.y - half * 0.62f
        drawCircle(
            color = palette.background.copy(alpha = 0.92f * alpha),
            radius = tileSize * 0.15f,
            center = Offset(bx, by)
        )
        if (isPrimaryPair) {
            drawCircle(
                color = Color.White.copy(alpha = alpha),
                radius = tileSize * 0.09f,
                center = Offset(bx, by)
            )
        } else {
            drawCircle(
                color = palette.portalA.copy(alpha = alpha),
                radius = tileSize * 0.09f,
                center = Offset(bx, by),
                style = Stroke(width = tileSize * 0.048f)
            )
        }
    }

    // Ice-locked crystalline shell overlay
    if (tile.isFrozen) {
        drawRoundRect(
            color = palette.iceTint.copy(alpha = 0.34f * alpha),
            topLeft = topLeft,
            size = Size(tileSize, tileSize),
            cornerRadius = radius
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.28f * alpha),
            topLeft = Offset(topLeft.x + tileSize * 0.05f, topLeft.y + tileSize * 0.05f),
            size = Size(tileSize * 0.90f, tileSize * 0.42f),
            cornerRadius = CornerRadius(tileSize * 0.18f, tileSize * 0.18f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.88f * alpha),
            topLeft = topLeft,
            size = Size(tileSize, tileSize),
            cornerRadius = radius,
            style = Stroke(width = tileSize * 0.075f)
        )
        drawLine(
            color = Color.White.copy(alpha = 0.78f * alpha),
            start = Offset(topLeft.x + tileSize * 0.16f, topLeft.y + tileSize * 0.42f),
            end = Offset(topLeft.x + tileSize * 0.42f, topLeft.y + tileSize * 0.16f),
            strokeWidth = tileSize * 0.06f,
            cap = StrokeCap.Round
        )
    }
}
