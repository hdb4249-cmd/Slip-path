package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.audio.ThemeMusicSynth
import com.example.ui.theme.LocalSlipPathPalette
import com.example.ui.theme.SlipPathPalette
import com.example.ui.theme.SlipPathPalettes

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemesSheet(
    coins: Int,
    unlockedThemeIds: Set<String>,
    selectedThemeId: String,
    onSelectOrUnlock: (SlipPathPalette) -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSlipPathPalette.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = palette.surface,
        contentColor = palette.onBackground
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.home_themes),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.onBackground
                )
                Text(
                    text = stringResource(R.string.coins_amount, coins),
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.warningText
                )
            }

            SlipPathPalettes.all.forEach { item ->
                val isUnlocked = item.id in unlockedThemeIds
                val isSelected = item.id == selectedThemeId
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .clickable { onSelectOrUnlock(item) }
                        .testTag("theme_item_${item.id}"),
                    color = palette.card,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) palette.primary else palette.outline
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                            Text(
                                text = item.name,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.onBackground
                            )
                            val track = ThemeMusicSynth.specFor(item.id)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = null,
                                    tint = if (isSelected) palette.primary else palette.onMuted,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = "${track.title} • ${track.mood}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = palette.onMuted
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(
                                    item.background,
                                    item.arrowUp,
                                    item.arrowRight,
                                    item.arrowDown,
                                    item.arrowLeft
                                ).forEach { swatch ->
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .background(swatch, CircleShape)
                                    )
                                }
                            }
                        }

                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = stringResource(R.string.theme_selected),
                                tint = palette.primary,
                                modifier = Modifier.size(24.dp)
                            )
                        } else if (isUnlocked) {
                            Text(
                                text = stringResource(R.string.theme_use),
                                style = MaterialTheme.typography.labelLarge,
                                color = palette.primary
                            )
                        } else {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = stringResource(R.string.theme_locked),
                                    tint = palette.onMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.MonetizationOn,
                                    contentDescription = null,
                                    tint = palette.warning,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = "${item.cost}",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = palette.onBackground
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
