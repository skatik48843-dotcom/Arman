package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.*
import com.example.viewmodel.CarromUiState
import kotlin.math.roundToInt

@Composable
fun ScreenScanScreen(
    state: CarromUiState,
    hasMediaProjection: Boolean,
    onAnalyzeScreenshot: (Uri) -> Unit,
    onRequestMediaProjection: () -> Unit,
    onJumpToShotLab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri -> uri?.let { onAnalyzeScreenshot(it) } }
    )

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Hero Artwork Card
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(176.dp)
                    .clip(MaterialTheme.shapes.large)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_carrom_hero_1796745913576),
                    contentDescription = stringResource(R.string.cd_hero_banner),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Transparent, ObsidianBg.copy(alpha = 0.92f))
                            )
                        )
                )
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        color = ElectricCyan.copy(alpha = 0.18f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.6f))
                    ) {
                        Text(
                            text = "MINICLIP CARROM POOL EDITION",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = "Automatic Aim Line & Board Scanner",
                        style = MaterialTheme.typography.headlineSmall,
                        color = TextPrimary
                    )
                    Text(
                        text = "Supported Photo Picker & MediaProjection analysis — zero game file modification.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // 2. Screenshot Picker + Live Screen Capture Actions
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
                    Text(
                        text = "SUPPORTED SCREEN ANALYSIS",
                        style = MaterialTheme.typography.labelLarge,
                        color = ChampionshipGold
                    )
                    Text(
                        text = state.scanStatusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !state.isScanningBitmap,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pick_screenshot_button"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ElectricCyan,
                                contentColor = ObsidianBg
                            ),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(Icons.Filled.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (state.isScanningBitmap) "Scanning..." else "Analyze Screenshot",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        OutlinedButton(
                            onClick = onRequestMediaProjection,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("enable_projection_button"),
                            border = BorderStroke(
                                1.dp,
                                if (hasMediaProjection) EmeraldLock else ChampionshipGold
                            ),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = if (hasMediaProjection) EmeraldLock else ChampionshipGold
                            ),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(
                                imageVector = if (hasMediaProjection) Icons.Filled.CheckCircle else Icons.Filled.ScreenShare,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (hasMediaProjection) "Live Scan Ready" else "Live Capture",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                    }
                }
            }
        }

        // 3. Analyzed Screenshot Preview & Detected Telemetry
        if (state.scanBitmap != null) {
            item {
                Surface(
                    color = TacticalCard,
                    shape = MaterialTheme.shapes.medium,
                    border = BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "DETECTED BOARD STATE",
                                style = MaterialTheme.typography.labelLarge,
                                color = ElectricCyan
                            )
                            Text(
                                text = "AIM ${state.analysis.detectedAimAngleDeg.roundToInt()}° (${state.analysis.aimLineConfidencePct}%)",
                                style = MaterialTheme.typography.labelMedium,
                                color = EmeraldLock
                            )
                        }

                        Image(
                            bitmap = state.scanBitmap.asImageBitmap(),
                            contentDescription = "Analyzed Carrom Pool screenshot",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 260.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )

                        Button(
                            onClick = onJumpToShotLab,
                            modifier = Modifier.fillMaxWidth().height(48.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = ChampionshipGold,
                                contentColor = ObsidianBg
                            ),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Icon(Icons.Filled.AutoGraph, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Open Detected Board in Shot Lab", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }
        }

        // 4. How Aim Line Detection Works Card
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
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "SUPPORTED DETECTION PIPELINE",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextPrimary
                    )
                    BulletRow("1. Board Frame Calibration", "Locates the square Carrom Pool by Miniclip playfield and 4 corner pockets.")
                    BulletRow("2. Disc Classification", "Clusters White, Black, Red Queen, and Striker positions inside the playfield.")
                    BulletRow("3. Automatic Aim Line Scan", "Performs a 360° radial scan from the striker to lock onto the dotted aim guide.")
                    BulletRow("4. Manual Fine-Tuning", "Drag any coin or adjust the 360° reticle in Shot Lab if board skin contrast varies.")
                }
            }
        }
    }
}

@Composable
private fun BulletRow(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, color = ElectricCyan)
        Text(text = body, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
}
