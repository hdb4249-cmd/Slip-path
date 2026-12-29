package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.LocalSlipPathPalette
import com.example.ui.theme.TabularNumerals
import kotlinx.coroutines.delay

/**
 * Shared spring press-scale modifier giving tactile keycap-like response on interactive controls.
 * Runs exclusively in graphicsLayer so layout never re-measures during press animations.
 */
@Composable
fun Modifier.tactilePressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.94f,
    enabled: Boolean = true
): Modifier {
    val animationsEnabled = rememberAnimationsEnabled()
    val pressed by interactionSource.collectIsPressedAsState()
    val target = if (enabled && pressed && animationsEnabled) pressedScale else 1f
    val scale by animateFloatAsState(
        targetValue = target,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "tactile_press_scale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun CoinPill(
    coins: Int,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlipPathPalette.current
    val animationsEnabled = rememberAnimationsEnabled()
    val displayedCoins by animateIntAsState(
        targetValue = coins,
        animationSpec = tween(durationMillis = if (animationsEnabled) 420 else 0),
        label = "coin_pill_count"
    )
    var lastCoins by remember { mutableIntStateOf(coins) }
    var pulsing by remember { mutableStateOf(false) }

    LaunchedEffect(coins) {
        if (coins > lastCoins && animationsEnabled) {
            pulsing = true
            delay(160L)
            pulsing = false
        }
        lastCoins = coins
    }

    val popScale by animateFloatAsState(
        targetValue = if (pulsing) 1.09f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "coin_pill_pop"
    )

    Surface(
        modifier = modifier.graphicsLayer {
            scaleX = popScale
            scaleY = popScale
        },
        color = palette.card,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, palette.outline)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.MonetizationOn,
                contentDescription = stringResource(R.string.coins_label),
                tint = palette.warning,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = displayedCoins.toString(),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontFeatureSettings = TabularNumerals
                ),
                color = palette.onBackground,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun HudIconBadgeButton(
    icon: ImageVector,
    contentDescription: String,
    badgeCount: Int? = null,
    enabled: Boolean = true,
    tint: Color? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlipPathPalette.current
    val interactionSource = remember { MutableInteractionSource() }
    val targetAlpha = if (enabled) 1f else 0.38f
    val iconAlpha by animateFloatAsState(
        targetValue = targetAlpha,
        animationSpec = tween(durationMillis = 160),
        label = "hud_icon_alpha"
    )
    val baseTint by animateColorAsState(
        targetValue = tint ?: palette.onBackground,
        animationSpec = tween(durationMillis = 180),
        label = "hud_icon_tint"
    )
    Box(
        modifier = modifier
            .tactilePressScale(interactionSource = interactionSource, pressedScale = 0.90f, enabled = enabled)
            .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(1.dp, palette.outline, RoundedCornerShape(14.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = baseTint.copy(alpha = iconAlpha),
            modifier = Modifier.size(22.dp)
        )
        if (badgeCount != null) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = (-3).dp, y = 3.dp)
                    .background(
                        color = if (badgeCount > 0) palette.primary else palette.outline,
                        shape = CircleShape
                    )
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (badgeCount > 0) badgeCount.toString() else "AD",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFeatureSettings = TabularNumerals
                    ),
                    color = if (badgeCount > 0) palette.onPrimary else palette.onBackground
                )
            }
        }
    }
}

@Composable
fun DockActionButton(
    icon: ImageVector,
    label: String,
    subLabel: String? = null,
    accent: Color? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlipPathPalette.current
    val fg = accent ?: palette.onBackground
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .tactilePressScale(interactionSource = interactionSource, pressedScale = 0.94f)
            .defaultMinSize(minWidth = 48.dp, minHeight = 56.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true),
                role = Role.Button,
                onClick = onClick
            ),
        color = palette.card,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.dp, palette.outline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(22.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = palette.onBackground,
                maxLines = 1
            )
            if (!subLabel.isNullOrBlank()) {
                Text(
                    text = subLabel,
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
