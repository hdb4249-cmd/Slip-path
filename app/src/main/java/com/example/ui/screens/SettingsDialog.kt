package com.example.ui.screens

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Policy
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.StarRate
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.LocalSlipPathPalette

@Composable
fun SettingsDialog(
    soundEnabled: Boolean,
    musicEnabled: Boolean,
    musicVolume: Float,
    hapticsEnabled: Boolean,
    colorBlindCuesEnabled: Boolean,
    showPrivacyOptionsButton: Boolean,
    onToggleSound: () -> Unit,
    onToggleMusic: () -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onMusicVolumeCommit: (Float) -> Unit,
    onToggleHaptics: () -> Unit,
    onToggleColorBlindCues: () -> Unit,
    onOpenPrivacyOptions: () -> Unit,
    onDismiss: () -> Unit
) {
    val palette = LocalSlipPathPalette.current
    val context = LocalContext.current
    val privacyPolicyUrl = stringResource(R.string.privacy_policy_url)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = palette.surface,
            shape = RoundedCornerShape(26.dp),
            border = BorderStroke(1.dp, palette.outline),
            modifier = Modifier
                .padding(20.dp)
                .widthIn(max = 420.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.settings_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = palette.onBackground
                )

                ToggleRow(
                    label = stringResource(R.string.settings_sound),
                    checked = soundEnabled,
                    onToggle = onToggleSound,
                    modifier = Modifier.testTag("toggle_sound")
                )
                ToggleRow(
                    label = stringResource(R.string.settings_music),
                    checked = musicEnabled,
                    onToggle = onToggleMusic,
                    modifier = Modifier.testTag("toggle_music")
                )
                if (musicEnabled) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = stringResource(R.string.settings_music_volume),
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.onMuted
                            )
                            Text(
                                text = "${(musicVolume * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.primary
                            )
                        }
                        Slider(
                            value = musicVolume,
                            onValueChange = onMusicVolumeChange,
                            onValueChangeFinished = { onMusicVolumeCommit(musicVolume) },
                            valueRange = 0f..1f,
                            modifier = Modifier.testTag("music_volume_slider")
                        )
                    }
                }
                ToggleRow(
                    label = stringResource(R.string.settings_haptics),
                    checked = hapticsEnabled,
                    onToggle = onToggleHaptics,
                    modifier = Modifier.testTag("toggle_haptics")
                )
                ToggleRow(
                    label = stringResource(R.string.settings_color_blind),
                    checked = colorBlindCuesEnabled,
                    onToggle = onToggleColorBlindCues,
                    modifier = Modifier.testTag("toggle_color_blind")
                )

                HorizontalDivider(color = palette.outline, modifier = Modifier.padding(vertical = 4.dp))

                if (showPrivacyOptionsButton) {
                    ActionRow(
                        icon = Icons.Rounded.PrivacyTip,
                        label = stringResource(R.string.settings_privacy_choices),
                        onClick = onOpenPrivacyOptions,
                        modifier = Modifier.testTag("privacy_choices_row")
                    )
                }

                ActionRow(
                    icon = Icons.Rounded.Policy,
                    label = stringResource(R.string.settings_privacy_policy),
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, privacyPolicyUrl.toUri()))
                        }
                    },
                    modifier = Modifier.testTag("privacy_policy_row")
                )

                ActionRow(
                    icon = Icons.Rounded.StarRate,
                    label = stringResource(R.string.settings_rate_us),
                    onClick = {
                        runCatching {
                            val pkg = context.packageName
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, "market://details?id=$pkg".toUri())
                            )
                        }.onFailure {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        "https://play.google.com/store/apps/details?id=${context.packageName}".toUri()
                                    )
                                )
                            }
                        }
                    },
                    modifier = Modifier.testTag("rate_us_row")
                )

                ActionRow(
                    icon = Icons.Rounded.Share,
                    label = stringResource(R.string.settings_share),
                    onClick = {
                        val chooserTitle = context.getString(R.string.share_slippath_chooser)
                        runCatching {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(
                                    Intent.EXTRA_TEXT,
                                    "Try SlipPath: Arrow Escape — a crisp minimalist offline puzzle game! https://play.google.com/store/apps/details?id=${context.packageName}"
                                )
                            }
                            context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
                        }
                    },
                    modifier = Modifier.testTag("share_app_row")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "v${BuildConfig.VERSION_NAME} • BRGV Labs",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.onMuted
                    )
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("settings_done_button")
                    ) {
                        Text(stringResource(R.string.settings_done), color = palette.primary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlipPathPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onToggle)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.titleMedium, color = palette.onBackground)
        Switch(checked = checked, onCheckedChange = { onToggle() })
    }
}

@Composable
private fun ActionRow(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSlipPathPalette.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = palette.onMuted)
        Text(label, style = MaterialTheme.typography.titleMedium, color = palette.onBackground)
    }
}
