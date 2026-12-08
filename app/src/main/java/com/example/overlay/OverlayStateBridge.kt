package com.example.overlay

import android.content.Intent
import com.example.model.OverlayPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class OverlayRuntimeState(
    val isServiceRunning: Boolean = false,
    val isGuideVisible: Boolean = true,
    val isExpandedPanel: Boolean = false,
    val isSettingsDrawerOpen: Boolean = false,
    val aimAngleDeg: Float = 342f,
    val recommendedPowerPct: Int = 64,
    val cutAngleDeg: Float = 14f,
    val bestPocketLabel: String = "TR",
    val queenAdvice: String = "Queen lane open",
    val hasMediaProjection: Boolean = false,
    val lastOneTapStatus: String = "Ready — tap Analyze or drag 360° guide",
    val fpsEstimate: Int = 60
)

/**
 * Shared in-process bridge synchronizing the Compose UI and the low-latency FloatingAssistantService.
 */
object OverlayStateBridge {
    private val _state = MutableStateFlow(OverlayRuntimeState())
    val state: StateFlow<OverlayRuntimeState> = _state.asStateFlow()

    private val _preferences = MutableStateFlow(OverlayPreferences())
    val preferences: StateFlow<OverlayPreferences> = _preferences.asStateFlow()

    // Held transiently in memory when user explicitly approves MediaProjection
    @Volatile
    var mediaProjectionResultCode: Int? = null
    @Volatile
    var mediaProjectionData: Intent? = null

    fun updateState(transform: (OverlayRuntimeState) -> OverlayRuntimeState) {
        _state.value = transform(_state.value)
    }

    fun updatePreferences(prefs: OverlayPreferences) {
        _preferences.value = prefs
    }
}
