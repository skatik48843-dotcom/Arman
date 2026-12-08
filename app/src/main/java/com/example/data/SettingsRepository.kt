package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.OverlayPreferences
import com.example.model.TargetColorFilter
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "carrom_assistant_prefs")

class SettingsRepository(private val context: Context) {

    private object Keys {
        val OVERLAY_ALPHA = floatPreferencesKey("overlay_alpha")
        val SHOW_360_GUIDE = booleanPreferencesKey("show_360_guide")
        val SHOW_BANK_LINES = booleanPreferencesKey("show_bank_lines")
        val SHOW_POWER_GAUGE = booleanPreferencesKey("show_power_gauge")
        val TOUCH_PASSTHROUGH = booleanPreferencesKey("touch_passthrough")
        val TARGET_FILTER = stringPreferencesKey("target_filter")
        val GUIDE_SCALE = floatPreferencesKey("guide_scale")
        val LOW_LATENCY_HUD = booleanPreferencesKey("low_latency_hud")
    }

    val preferencesFlow: Flow<OverlayPreferences> = context.dataStore.data.map { prefs ->
        val filterName = prefs[Keys.TARGET_FILTER] ?: TargetColorFilter.ALL.name
        val filter = runCatching { TargetColorFilter.valueOf(filterName) }.getOrDefault(TargetColorFilter.ALL)
        OverlayPreferences(
            overlayAlpha = prefs[Keys.OVERLAY_ALPHA] ?: 0.88f,
            show360Guide = prefs[Keys.SHOW_360_GUIDE] ?: true,
            showBankLines = prefs[Keys.SHOW_BANK_LINES] ?: true,
            showPowerGauge = prefs[Keys.SHOW_POWER_GAUGE] ?: true,
            touchPassThrough = prefs[Keys.TOUCH_PASSTHROUGH] ?: false,
            targetFilter = filter,
            guideScale = prefs[Keys.GUIDE_SCALE] ?: 1.0f,
            lowLatencyHud = prefs[Keys.LOW_LATENCY_HUD] ?: true
        )
    }

    suspend fun updatePreferences(transform: (OverlayPreferences) -> OverlayPreferences) {
        context.dataStore.edit { prefs ->
            val current = OverlayPreferences(
                overlayAlpha = prefs[Keys.OVERLAY_ALPHA] ?: 0.88f,
                show360Guide = prefs[Keys.SHOW_360_GUIDE] ?: true,
                showBankLines = prefs[Keys.SHOW_BANK_LINES] ?: true,
                showPowerGauge = prefs[Keys.SHOW_POWER_GAUGE] ?: true,
                touchPassThrough = prefs[Keys.TOUCH_PASSTHROUGH] ?: false,
                targetFilter = runCatching {
                    TargetColorFilter.valueOf(prefs[Keys.TARGET_FILTER] ?: TargetColorFilter.ALL.name)
                }.getOrDefault(TargetColorFilter.ALL),
                guideScale = prefs[Keys.GUIDE_SCALE] ?: 1.0f,
                lowLatencyHud = prefs[Keys.LOW_LATENCY_HUD] ?: true
            )
            val updated = transform(current)
            prefs[Keys.OVERLAY_ALPHA] = updated.overlayAlpha
            prefs[Keys.SHOW_360_GUIDE] = updated.show360Guide
            prefs[Keys.SHOW_BANK_LINES] = updated.showBankLines
            prefs[Keys.SHOW_POWER_GAUGE] = updated.showPowerGauge
            prefs[Keys.TOUCH_PASSTHROUGH] = updated.touchPassThrough
            prefs[Keys.TARGET_FILTER] = updated.targetFilter.name
            prefs[Keys.GUIDE_SCALE] = updated.guideScale
            prefs[Keys.LOW_LATENCY_HUD] = updated.lowLatencyHud
        }
    }
}
