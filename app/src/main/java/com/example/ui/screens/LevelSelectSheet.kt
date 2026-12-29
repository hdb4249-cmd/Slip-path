package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.GameMode
import com.example.domain.LevelGenerator
import com.example.ui.theme.LocalSlipPathPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LevelSelectSheet(
    highestClassicLevel: Int,
    currentClassicLevel: Int,
    levelStars: Map<Int, Int>,
    bestScores: Map<String, Int> = emptyMap(),
    onSelectLevel: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSlipPathPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val levels = remember(highestClassicLevel) {
        (1..highestClassicLevel.coerceAtLeast(1)).toList()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
        contentColor = palette.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = stringResource(R.string.level_select_title),
                style = MaterialTheme.typography.headlineSmall,
                color = palette.onBackground
            )
            Text(
                text = stringResource(R.string.level_select_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = palette.onMuted
            )

            Spacer(Modifier.height(4.dp))

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 72.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
            ) {
                items(levels, key = { it }) { lvl ->
                    val stars = levelStars[lvl] ?: 0
                    val bestScore = bestScores["${GameMode.CLASSIC}_$lvl"] ?: 0
                    val tier = remember(lvl) {
                        LevelGenerator.specForLevel(GameMode.CLASSIC, lvl).complexityRating
                    }
                    val tierDotColor = when (tier) {
                        1 -> palette.success
                        2 -> palette.arrowRight
                        3 -> palette.warning
                        4 -> palette.arrowLeft
                        else -> palette.portalA
                    }
                    val isCurrent = lvl == currentClassicLevel
                    val cd = stringResource(R.string.level_select_cd, lvl, stars)
                    Surface(
                        modifier = Modifier
                            .defaultMinSize(minWidth = 68.dp, minHeight = 76.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .semantics { contentDescription = cd }
                            .clickable(role = Role.Button) { onSelectLevel(lvl) }
                            .testTag("level_select_item_$lvl"),
                        color = if (isCurrent) palette.primary.copy(alpha = 0.14f) else palette.card,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(
                            width = if (isCurrent) 2.dp else 1.dp,
                            color = if (isCurrent) palette.primary else palette.outline
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = lvl.toString(),
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = if (isCurrent) palette.primary else palette.onBackground
                                )
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .background(tierDotColor, CircleShape)
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
                                for (s in 1..3) {
                                    Icon(
                                        imageVector = if (s <= stars) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                        contentDescription = null,
                                        tint = if (s <= stars) palette.warning else palette.outline,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                            if (bestScore > 0) {
                                Text(
                                    text = "$bestScore",
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = palette.onMuted,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
