package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.OverlayPreferences
import com.example.model.TargetColorFilter
import com.example.overlay.OverlayRuntimeState
import com.example.ui.theme.*
import kotlin.math.roundToInt

@Composable
fun FloatingHudScreen(
    canDrawOverlays: Boolean,
    overlayRuntime: OverlayRuntimeState,
    preferences: OverlayPreferences,
    onRequestOverlayPermission: () -> Unit,
    onToggleOverlayService: () -> Unit,
    onRequestMediaProjection: () -> Unit,
    onUpdatePreferences: ((OverlayPreferences) -> OverlayPreferences) -> Unit,
    onOpenBuildGuide: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Floating Assistant Launch Control Card
        item {
            Surface(
                color = TacticalCard,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(
                    1.2.dp,
                    if (overlayRuntime.isServiceRunning) EmeraldLock else ElectricCyan.copy(alpha = 0.6f)
                )
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "FLOATING SHOT ASSISTANT PANEL",
                                style = MaterialTheme.typography.headlineSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = if (overlayRuntime.isServiceRunning) {
                                    "Active over apps • Draggable HUD + Settings gear ready"
                                } else {
                                    "Stays visible over Carrom Pool by Miniclip with hardware-accelerated lines"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                        AssistChip(
                            onClick = {},
                            label = {
                                Text(
                                    text = if (overlayRuntime.isServiceRunning) "LIVE" else "OFF",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (overlayRuntime.isServiceRunning) EmeraldLock else TextMuted
                                )
                            }
                        )
                    }

                    if (!canDrawOverlays) {
                        Button(
                            onClick = onRequestOverlayPermission,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("grant_overlay_permission_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ChampionshipGold,
                                contentColor = ObsidianBg
                            ),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(Icons.Filled.Layers, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_grant_overlay), style = MaterialTheme.typography.labelLarge)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = onToggleOverlayService,
                                modifier = Modifier
                                    .weight(1.2f)
                                    .height(48.dp)
                                    .testTag("launch_overlay_button"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (overlayRuntime.isServiceRunning) QueenCrimson else ElectricCyan,
                                    contentColor = if (overlayRuntime.isServiceRunning) TextPrimary else ObsidianBg
                                ),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(
                                    imageVector = if (overlayRuntime.isServiceRunning) Icons.Filled.Stop else Icons.Filled.PictureInPictureAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (overlayRuntime.isServiceRunning) {
                                        stringResource(R.string.action_stop_overlay)
                                    } else {
                                        stringResource(R.string.action_start_overlay)
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            OutlinedButton(
                                onClick = onRequestMediaProjection,
                                modifier = Modifier
                                    .weight(0.9f)
                                    .height(48.dp),
                                border = BorderStroke(
                                    1.dp,
                                    if (overlayRuntime.hasMediaProjection) EmeraldLock else BorderHairline
                                ),
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = if (overlayRuntime.hasMediaProjection) EmeraldLock else TextPrimary
                                ),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Icon(Icons.Filled.Screenshot, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (overlayRuntime.hasMediaProjection) "Scan Ready" else "Screen Scan",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Low-Latency Overlay Settings Card
        item {
            Surface(
                color = TacticalCard,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, BorderHairline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Filled.Settings, contentDescription = null, tint = ChampionshipGold)
                        Text(
                            text = "FLOATING HUD & PERFORMANCE SETTINGS",
                            style = MaterialTheme.typography.labelLarge,
                            color = ChampionshipGold
                        )
                    }

                    // Line Opacity Slider
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Guide Line Opacity", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("${(preferences.overlayAlpha * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = ElectricCyan)
                        }
                        Slider(
                            value = preferences.overlayAlpha,
                            onValueChange = { v -> onUpdatePreferences { it.copy(overlayAlpha = v) } },
                            valueRange = 0.25f..1.0f,
                            colors = SliderDefaults.colors(thumbColor = ElectricCyan, activeTrackColor = ElectricCyan)
                        )
                    }

                    // Board Frame Scale Slider
                    Column {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Board Calibration Scale", style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                            Text("${(preferences.guideScale * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium, color = ChampionshipGold)
                        }
                        Slider(
                            value = preferences.guideScale,
                            onValueChange = { v -> onUpdatePreferences { it.copy(guideScale = v) } },
                            valueRange = 0.75f..1.10f,
                            colors = SliderDefaults.colors(thumbColor = ChampionshipGold, activeTrackColor = ChampionshipGold)
                        )
                    }

                    SettingSwitchRow(
                        title = "360° Aim Guide Ring",
                        subtitle = "Show circular degree protractor around striker",
                        checked = preferences.show360Guide,
                        onCheckedChange = { c -> onUpdatePreferences { it.copy(show360Guide = c) } }
                    )

                    SettingSwitchRow(
                        title = "Rebound & Bank Lines",
                        subtitle = "Project 2-rail cushion bounce angles in gold",
                        checked = preferences.showBankLines,
                        onCheckedChange = { c -> onUpdatePreferences { it.copy(showBankLines = c) } }
                    )

                    SettingSwitchRow(
                        title = "Touch Pass-Through Lock",
                        subtitle = "Let all touches pass directly to Carrom Pool while aiming",
                        checked = preferences.touchPassThrough,
                        onCheckedChange = { c -> onUpdatePreferences { it.copy(touchPassThrough = c) } }
                    )

                    SettingSwitchRow(
                        title = "Low-Latency Hardware Layer",
                        subtitle = "Zero-allocation GPU Canvas rendering during gaming sessions",
                        checked = preferences.lowLatencyHud,
                        onCheckedChange = { c -> onUpdatePreferences { it.copy(lowLatencyHud = c) } }
                    )

                    Text("Default Coin Focus", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TargetColorFilter.entries.forEach { filter ->
                            val selected = preferences.targetFilter == filter
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdatePreferences { it.copy(targetFilter = filter) } },
                                label = { Text(filter.label, style = MaterialTheme.typography.labelSmall) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }

        // 3. APK Build Instructions & Miniclip Compliance Card
        item {
            Surface(
                color = SlateSurface,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, BorderHairline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "ANDROID STUDIO & APK BUILD GUIDE",
                        style = MaterialTheme.typography.labelLarge,
                        color = ElectricCyan
                    )
                    Text(
                        text = stringResource(R.string.compliance_notice),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    OutlinedButton(
                        onClick = onOpenBuildGuide,
                        border = BorderStroke(1.dp, ElectricCyan),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = ElectricCyan),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Filled.Build, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("View APK Build Instructions", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
            Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = TextMuted)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = ElectricCyan,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = ElevatedControl
            )
        )
    }
}
