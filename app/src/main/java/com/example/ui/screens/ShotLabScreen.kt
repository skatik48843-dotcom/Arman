package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.*
import com.example.ui.components.CarromBoardCanvas
import com.example.ui.theme.*
import com.example.viewmodel.CarromUiState
import kotlin.math.roundToInt

@Composable
fun ShotLabScreen(
    state: CarromUiState,
    targetFilter: TargetColorFilter,
    onSelectPreset: (BoardPreset) -> Unit,
    onAimAngleChange: (Float) -> Unit,
    onStrikerXChange: (Float) -> Unit,
    onCoinMoved: (String, Float, Float) -> Unit,
    onPlaceCoin: (Float, Float, CoinType) -> Unit,
    onSelectPlacementTool: (CoinType?) -> Unit,
    onRemoveLastCoin: () -> Unit,
    onToggleRebound: () -> Unit,
    onToggle360Protractor: () -> Unit,
    onOneTapAnalyze: () -> Unit,
    onSimulateShot: () -> Unit,
    onApplySuggestion: (ShotSuggestion) -> Unit,
    onTargetFilterChange: (TargetColorFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val analysis = state.analysis

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Preset Scenarios Ribbon
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                BoardPreset.entries.forEach { preset ->
                    val selected = state.selectedPreset == preset
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectPreset(preset) },
                        label = {
                            Text(
                                text = preset.title,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        leadingIcon = if (selected) {
                            { Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        } else null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = TacticalCard,
                            labelColor = TextSecondary,
                            selectedContainerColor = CyanMuted,
                            selectedLabelColor = ElectricCyan,
                            selectedLeadingIconColor = ElectricCyan
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = BorderHairline,
                            selectedBorderColor = ElectricCyan
                        )
                    )
                }
            }
        }

        // 2. Live Telemetry HUD Strip (Aim Angle, Cut Angle, Power %, Best Pocket)
        item {
            TelemetryHudStrip(
                aimAngleDeg = state.aimAngleDeg,
                cutAngleDeg = analysis.activeCutAngleDeg,
                powerPct = analysis.recommendedPowerPct,
                bestPocket = analysis.bestPocket,
                bestScore = analysis.bestPocketScore,
                willPocket = analysis.willPocketCoin,
                pocketedCoinType = analysis.pocketedCoinType
            )
        }

        // 3. Interactive Carrom Pool Board
        item {
            CarromBoardCanvas(
                coins = state.simulatedCoins ?: state.coins,
                analysis = analysis,
                aimAngleDeg = state.aimAngleDeg,
                show360Protractor = state.show360Protractor,
                isSimulating = state.isSimulating,
                selectedPlacementTool = state.selectedCoinTool,
                onAimAngleChange = onAimAngleChange,
                onCoinMoved = onCoinMoved,
                onPlaceCoin = onPlaceCoin
            )
        }

        // Obstruction or Pocket Lock Alert Banner
        if (analysis.obstructionWarning != null || analysis.willPocketCoin) {
            item {
                val isSuccess = analysis.willPocketCoin && analysis.obstructionWarning == null
                val tint = if (isSuccess) EmeraldLock else QueenCrimson
                Surface(
                    color = tint.copy(alpha = 0.14f),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, tint.copy(alpha = 0.6f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = if (isSuccess) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                            contentDescription = null,
                            tint = tint,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = analysis.obstructionWarning
                                ?: "Pocket Trajectory Locked: ${analysis.pocketedCoinType?.label} -> ${analysis.pocketedTargetPocket?.label}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                }
            }
        }

        // 4. Primary One-Tap Shot Analysis & Simulate Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onOneTapAnalyze,
                    modifier = Modifier
                        .weight(1.35f)
                        .height(48.dp)
                        .testTag("one_tap_analyze_button"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = ElectricCyan,
                        contentColor = ObsidianBg
                    ),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(Icons.Filled.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.action_one_tap_analyze),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                OutlinedButton(
                    onClick = onSimulateShot,
                    enabled = !state.isSimulating,
                    modifier = Modifier
                        .weight(0.95f)
                        .height(48.dp)
                        .testTag("simulate_shot_button"),
                    border = BorderStroke(1.dp, ChampionshipGold),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ChampionshipGold),
                    shape = MaterialTheme.shapes.small
                ) {
                    Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (state.isSimulating) "Running..." else "Simulate",
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1
                    )
                }
            }
        }

        // 5. 360° Aim & Baseline Striker Controls + Coin Placement Tools
        item {
            Surface(
                color = TacticalCard,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(1.dp, BorderHairline)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // 360° Aim Slider + Fine Tuning
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "360° AIM GUIDE: ${String.format("%.1f°", state.aimAngleDeg)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = ElectricCyan
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            SmallStepButton("-1°") { onAimAngleChange(state.aimAngleDeg - 1f) }
                            SmallStepButton("+1°") { onAimAngleChange(state.aimAngleDeg + 1f) }
                        }
                    }

                    Slider(
                        value = state.aimAngleDeg,
                        onValueChange = onAimAngleChange,
                        valueRange = 0f..359.9f,
                        colors = SliderDefaults.colors(
                            thumbColor = ElectricCyan,
                            activeTrackColor = ElectricCyan,
                            inactiveTrackColor = ElevatedControl
                        )
                    )

                    // Striker Baseline Position
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "STRIKER BASELINE POSITION",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextSecondary
                        )
                        Text(
                            text = "${(state.strikerX * 100).roundToInt()}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = ChampionshipGold
                        )
                    }

                    Slider(
                        value = state.strikerX,
                        onValueChange = onStrikerXChange,
                        valueRange = CarromConstants.BASELINE_MIN_X..CarromConstants.BASELINE_MAX_X,
                        colors = SliderDefaults.colors(
                            thumbColor = ChampionshipGold,
                            activeTrackColor = ChampionshipGold,
                            inactiveTrackColor = ElevatedControl
                        )
                    )

                    // Quick Board Toggles & Coin Editor
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ToggleToolChip("360° Ring", state.show360Protractor, onToggle360Protractor)
                        ToggleToolChip("Rebound/Bank", state.showReboundPreview, onToggleRebound)
                        ToggleToolChip("+White", state.selectedCoinTool == CoinType.WHITE) {
                            onSelectPlacementTool(CoinType.WHITE)
                        }
                        ToggleToolChip("+Black", state.selectedCoinTool == CoinType.BLACK) {
                            onSelectPlacementTool(CoinType.BLACK)
                        }
                        ToggleToolChip("+Queen", state.selectedCoinTool == CoinType.QUEEN) {
                            onSelectPlacementTool(CoinType.QUEEN)
                        }
                        AssistChip(
                            onClick = onRemoveLastCoin,
                            label = { Text("Undo Coin", style = MaterialTheme.typography.labelMedium) },
                            leadingIcon = { Icon(Icons.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp)) }
                        )
                    }

                    if (state.selectedCoinTool != null) {
                        Text(
                            text = "Tap anywhere on the Carrom board to place a ${state.selectedCoinTool.label} coin.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ChampionshipGold
                        )
                    }
                }
            }
        }

        // 6. Queen Shot Prediction Card
        item {
            QueenPredictionCard(
                prediction = analysis.queenPrediction,
                onApplyQueenShot = { shot -> onApplySuggestion(shot) }
            )
        }

        // 7. Automatic Shot Suggestions Header & Target Color Filter
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "AUTOMATIC SHOT SUGGESTIONS",
                    style = MaterialTheme.typography.headlineSmall,
                    color = TextPrimary
                )
            }
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TargetColorFilter.entries.forEach { filter ->
                    val selected = targetFilter == filter
                    FilterChip(
                        selected = selected,
                        onClick = { onTargetFilterChange(filter) },
                        label = { Text(filter.label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = SlateSurface,
                            selectedContainerColor = ElevatedControl,
                            selectedLabelColor = ElectricCyan
                        )
                    )
                }
            }
        }

        if (analysis.suggestions.isEmpty()) {
            item {
                Surface(
                    color = TacticalCard,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, BorderHairline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Filled.Info, contentDescription = null, tint = TextSecondary)
                        Text(
                            text = "No clean pockets found for the selected filter. Slide striker or switch to All Coins.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(analysis.suggestions, key = { it.id }) { suggestion ->
                ShotSuggestionCard(
                    suggestion = suggestion,
                    onApply = { onApplySuggestion(suggestion) }
                )
            }
        }
    }
}

@Composable
private fun TelemetryHudStrip(
    aimAngleDeg: Float,
    cutAngleDeg: Float,
    powerPct: Int,
    bestPocket: PocketId?,
    bestScore: Int,
    willPocket: Boolean,
    pocketedCoinType: CoinType?
) {
    Surface(
        color = TacticalCard,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, BorderHairline)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricTile("AIM", "${aimAngleDeg.roundToInt()}°", ElectricCyan, Modifier.weight(1f))
                MetricTile("CUT", "${cutAngleDeg.roundToInt()}°", TextPrimary, Modifier.weight(1f))
                MetricTile("POWER", "$powerPct%", EmeraldLock, Modifier.weight(1f))
                MetricTile(
                    label = "BEST POCKET",
                    value = bestPocket?.shortLabel ?: "--",
                    accent = ChampionshipGold,
                    modifier = Modifier.weight(1f),
                    subtext = "${bestScore}%"
                )
            }

            // Automatic Power Suggestion Bar
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (willPocket) "POCKET LOCK (${pocketedCoinType?.label ?: "COIN"})" else "SUGGESTED STRIKE POWER",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (willPocket) EmeraldLock else TextSecondary
                    )
                    Text(
                        text = "$powerPct% FORCE",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
                LinearProgressIndicator(
                    progress = { (powerPct / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = when {
                        powerPct >= 82 -> QueenCrimson
                        powerPct >= 55 -> ChampionshipGold
                        else -> EmeraldLock
                    },
                    trackColor = ElevatedControl
                )
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
    subtext: String? = null
) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(text = value, style = MaterialTheme.typography.headlineSmall, color = accent)
            if (subtext != null) {
                Text(text = subtext, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun SmallStepButton(label: String, onClick: () -> Unit) {
    Surface(
        color = ElevatedControl,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, BorderHairline),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun ToggleToolChip(label: String, active: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = active,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = SlateSurface,
            labelColor = TextSecondary,
            selectedContainerColor = CyanMuted,
            selectedLabelColor = ElectricCyan
        )
    )
}

@Composable
private fun QueenPredictionCard(
    prediction: QueenPrediction,
    onApplyQueenShot: (ShotSuggestion) -> Unit
) {
    Surface(
        color = TacticalCard,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, QueenCrimson.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(QueenCrimson)
                    )
                    Text(
                        text = "QUEEN SHOT & COVER PREDICTION",
                        style = MaterialTheme.typography.labelLarge,
                        color = ChampionshipGold
                    )
                }
                if (prediction.coverConfidencePct > 0) {
                    Text(
                        text = "COVER ${prediction.coverConfidencePct}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = EmeraldLock
                    )
                }
            }

            Text(
                text = prediction.tacticalAdvice,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )

            prediction.bestQueenShot?.let { queenShot ->
                OutlinedButton(
                    onClick = { onApplyQueenShot(queenShot) },
                    border = BorderStroke(1.dp, QueenCrimson),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = QueenCrimson),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Filled.TrackChanges, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Preview Queen Shot (${queenShot.pocket.shortLabel} • ${queenShot.recommendedPowerPct}% Power)",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }
        }
    }
}

@Composable
private fun ShotSuggestionCard(
    suggestion: ShotSuggestion,
    onApply: () -> Unit
) {
    val badgeColor = when (suggestion.shotType) {
        ShotType.QUEEN_COMBO -> QueenCrimson
        ShotType.BANK_COIN, ShotType.REBOUND_STRIKER -> ChampionshipGold
        ShotType.MULTI_COIN_COMBO -> VioletCombo
        ShotType.DIRECT, ShotType.CUT -> EmeraldLock
    }

    Surface(
        color = TacticalCard,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, BorderHairline),
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onApply)
            .testTag("suggestion_card_${suggestion.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                color = badgeColor.copy(alpha = 0.16f),
                shape = CircleShape,
                border = BorderStroke(1.dp, badgeColor)
            ) {
                Text(
                    text = "${suggestion.confidenceScore}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = badgeColor,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                )
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = suggestion.shotType.label.uppercase(),
                        style = MaterialTheme.typography.labelLarge,
                        color = badgeColor
                    )
                    Text(
                        text = "• ${suggestion.pocket.shortLabel}",
                        style = MaterialTheme.typography.labelMedium,
                        color = ChampionshipGold
                    )
                }
                Text(
                    text = suggestion.summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Aim ${suggestion.aimAngleDeg.roundToInt()}°  •  Cut ${suggestion.cutAngleDeg.roundToInt()}°  •  Force ${suggestion.recommendedPowerPct}%",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }

            FilledTonalButton(
                onClick = onApply,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = ElevatedControl,
                    contentColor = ElectricCyan
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Text("Aim", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
