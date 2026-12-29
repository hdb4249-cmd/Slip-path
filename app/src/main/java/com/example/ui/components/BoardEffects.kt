package com.example.ui.components

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.example.domain.CellPos
import com.example.domain.Direction
import com.example.domain.RaySegment

@Immutable
data class FlyingTileAnim(
    val tile: com.example.domain.Tile,
    val segments: List<RaySegment>,
    val startNanos: Long,
    val durationNanos: Long = 380_000_000L
)

@Immutable
data class BlockedNudgeAnim(
    val tileId: Int,
    val direction: Direction,
    val startNanos: Long,
    val durationNanos: Long = 290_000_000L
)

@Immutable
data class BlockedRayAnim(
    val segments: List<RaySegment>,
    val startNanos: Long,
    val durationNanos: Long = 300_000_000L
)

@Immutable
data class HintRayAnim(
    val segments: List<RaySegment>,
    val color: Color,
    val startNanos: Long,
    val durationNanos: Long = 1_800_000_000L
)

@Immutable
data class ParticleBurst(
    val originRow: Float,
    val originCol: Float,
    val color: Color,
    val startNanos: Long,
    val seed: Int,
    val isIceShard: Boolean = false,
    val delayNanos: Long = 0L,
    val durationNanos: Long = 480_000_000L
)

@Immutable
data class FlashPulse(
    val cell: CellPos,
    val color: Color,
    val startNanos: Long,
    val delayNanos: Long = 0L,
    val durationNanos: Long = 420_000_000L
)

@Immutable
data class ThawPopAnim(
    val cell: CellPos,
    val startNanos: Long,
    val durationNanos: Long = 260_000_000L
)

@Immutable
data class UnlockPopAnim(
    val cell: CellPos,
    val startNanos: Long,
    val durationNanos: Long = 340_000_000L
)

@Immutable
data class RotatePopAnim(
    val tileId: Int,
    val fromDegrees: Float,
    val startNanos: Long,
    val durationNanos: Long = 280_000_000L
)

@Immutable
data class BoardRecoilAnim(
    val direction: Direction,
    val startNanos: Long,
    val durationNanos: Long = 180_000_000L
)

@Immutable
data class TrayRippleWave(
    val origin: CellPos,
    val color: Color,
    val startNanos: Long,
    val durationNanos: Long = 520_000_000L
)

@Immutable
data class FloatingTextPopup(
    val id: Int,
    val originRow: Float,
    val originCol: Float,
    val text: String,
    val color: Color,
    val startNanos: Long,
    val isCombo: Boolean = false,
    val durationNanos: Long = 860_000_000L
)
