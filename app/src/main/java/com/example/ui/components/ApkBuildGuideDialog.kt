package com.example.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.theme.*

@Composable
fun ApkBuildGuideDialog(onDismiss: () -> Unit) {
    BackHandler(onBack = onDismiss)

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = TacticalCard,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "APK BUILD INSTRUCTIONS",
                    style = MaterialTheme.typography.headlineSmall,
                    color = ElectricCyan
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "Close build guide", tint = TextSecondary)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                StepBlock(
                    title = "1. Open in Android Studio",
                    body = "Open the project root folder in Android Studio (Meerkat or newer) with JDK 17+ and Android SDK 36 installed."
                )
                StepBlock(
                    title = "2. Gradle Sync",
                    body = "Allow Gradle to sync dependencies via gradle/libs.versions.toml. No local.properties edits are needed when ANDROID_SDK_ROOT is set."
                )
                StepBlock(
                    title = "3. Build Debug APK (CLI)",
                    body = "Run in terminal:\n./gradlew :app:assembleDebug\nOutput: app/build/outputs/apk/debug/app-debug.apk"
                )
                StepBlock(
                    title = "4. Build Signed Release APK",
                    body = "In Android Studio choose Build > Generate Signed App Bundle / APK, select APK, or run:\n./gradlew :app:assembleRelease"
                )
                Surface(
                    color = SlateSurface,
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(1.dp, BorderHairline)
                ) {
                    Text(
                        text = "Target Game Scope: Built specifically for Carrom Pool by Miniclip proportions using supported screen analysis and manual input only.",
                        style = MaterialTheme.typography.bodySmall,
                        color = ChampionshipGold,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = ObsidianBg)
            ) {
                Text("Done", style = MaterialTheme.typography.labelLarge)
            }
        }
    )
}

@Composable
private fun StepBlock(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(text = title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        Text(text = body, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
}
