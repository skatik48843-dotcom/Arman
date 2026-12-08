package com.example.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.SettingsRepository
import com.example.engine.CarromPhysicsEngine
import com.example.model.*
import com.example.overlay.OverlayStateBridge
import com.example.vision.BoardVisionAnalyzer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MainTab(val title: String) {
    BOARD_LAB("Shot Lab"),
    SCREEN_SCAN("Screen Scan"),
    OVERLAY_HUB("Floating HUD")
}

data class CarromUiState(
    val activeTab: MainTab = MainTab.BOARD_LAB,
    val selectedPreset: BoardPreset = BoardPreset.MIDGAME_TACTICAL,
    val coins: List<CarromCoin> = CarromPhysicsEngine.createPresetCoins(BoardPreset.MIDGAME_TACTICAL),
    val aimAngleDeg: Float = 338f,
    val strikerX: Float = 0.50f,
    val showReboundPreview: Boolean = true,
    val show360Protractor: Boolean = true,
    val isSimulating: Boolean = false,
    val simulatedCoins: List<CarromCoin>? = null,
    val analysis: BoardAnalysisResult = CarromPhysicsEngine.analyzeBoard(
        CarromPhysicsEngine.createPresetCoins(BoardPreset.MIDGAME_TACTICAL),
        338f
    ),
    val selectedCoinTool: CoinType? = null,
    val scanBitmap: Bitmap? = null,
    val isScanningBitmap: Boolean = false,
    val scanStatusMessage: String = "Import a Carrom Pool by Miniclip screenshot or tap One-Tap Analysis.",
    val showBuildGuideSheet: Boolean = false
)

class CarromViewModel(application: Application) : AndroidViewModel(application) {

    private val settingsRepository = SettingsRepository(application)

    private val _uiState = MutableStateFlow(CarromUiState())
    val uiState: StateFlow<CarromUiState> = _uiState.asStateFlow()

    val preferences: StateFlow<OverlayPreferences> = settingsRepository.preferencesFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, OverlayPreferences())

    val overlayRuntime = OverlayStateBridge.state

    private var simJob: Job? = null

    init {
        viewModelScope.launch {
            preferences.collect { prefs ->
                OverlayStateBridge.updatePreferences(prefs)
                recomputeAnalysis(prefs.targetFilter)
            }
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectPreset(preset: BoardPreset) {
        simJob?.cancel()
        val presetCoins = CarromPhysicsEngine.createPresetCoins(preset)
        val defaultAngle = when (preset) {
            BoardPreset.MIDGAME_TACTICAL -> 338f
            BoardPreset.QUEEN_COVER -> 24f
            BoardPreset.REBOUND_BANK -> 326f
            BoardPreset.CLUSTER_COMBO -> 351f
        }
        val striker = presetCoins.first { it.type == CoinType.STRIKER }
        _uiState.update {
            it.copy(
                selectedPreset = preset,
                coins = presetCoins,
                strikerX = striker.x,
                aimAngleDeg = defaultAngle,
                isSimulating = false,
                simulatedCoins = null
            )
        }
        recomputeAnalysis()
    }

    fun setAimAngle(angleDeg: Float) {
        var normalized = angleDeg % 360f
        if (normalized < 0f) normalized += 360f
        _uiState.update { it.copy(aimAngleDeg = normalized, simulatedCoins = null) }
        recomputeAnalysis()
    }

    fun setStrikerX(newX: Float) {
        val clamped = newX.coerceIn(CarromConstants.BASELINE_MIN_X, CarromConstants.BASELINE_MAX_X)
        _uiState.update { state ->
            val updatedCoins = state.coins.map { coin ->
                if (coin.type == CoinType.STRIKER) coin.copy(x = clamped, y = CarromConstants.BASELINE_Y) else coin
            }
            state.copy(strikerX = clamped, coins = updatedCoins, simulatedCoins = null)
        }
        recomputeAnalysis()
    }

    fun moveCoin(coinId: String, newX: Float, newY: Float) {
        _uiState.update { state ->
            val updated = state.coins.map { coin ->
                if (coin.id == coinId) {
                    if (coin.type == CoinType.STRIKER) {
                        val sx = newX.coerceIn(CarromConstants.BASELINE_MIN_X, CarromConstants.BASELINE_MAX_X)
                        coin.copy(x = sx, y = CarromConstants.BASELINE_Y)
                    } else {
                        coin.copy(
                            x = newX.coerceIn(CarromConstants.COIN_RADIUS * 1.2f, 1f - CarromConstants.COIN_RADIUS * 1.2f),
                            y = newY.coerceIn(CarromConstants.COIN_RADIUS * 1.2f, 1f - CarromConstants.COIN_RADIUS * 1.2f)
                        )
                    }
                } else coin
            }
            val sx = updated.firstOrNull { it.type == CoinType.STRIKER }?.x ?: state.strikerX
            state.copy(coins = updated, strikerX = sx, simulatedCoins = null)
        }
        recomputeAnalysis()
    }

    fun setCoinPlacementTool(type: CoinType?) {
        _uiState.update { it.copy(selectedCoinTool = if (it.selectedCoinTool == type) null else type) }
    }

    fun addCoinAt(x: Float, y: Float, type: CoinType) {
        if (type == CoinType.STRIKER) {
            setStrikerX(x)
            return
        }
        _uiState.update { state ->
            val baseList = if (type == CoinType.QUEEN) {
                state.coins.filterNot { it.type == CoinType.QUEEN }
            } else {
                state.coins
            }
            val newCoin = CarromCoin(
                id = "${type.name.lowercase()}_${System.currentTimeMillis() % 10000}",
                type = type,
                x = x.coerceIn(0.08f, 0.92f),
                y = y.coerceIn(0.08f, 0.92f)
            )
            state.copy(coins = baseList + newCoin, selectedCoinTool = null, simulatedCoins = null)
        }
        recomputeAnalysis()
    }

    fun removeLastAddedCoin() {
        _uiState.update { state ->
            val nonStriker = state.coins.filter { it.type != CoinType.STRIKER }
            if (nonStriker.isEmpty()) state
            else {
                val targetId = nonStriker.last().id
                state.copy(coins = state.coins.filterNot { it.id == targetId }, simulatedCoins = null)
            }
        }
        recomputeAnalysis()
    }

    fun toggleReboundPreview() {
        _uiState.update { it.copy(showReboundPreview = !it.showReboundPreview) }
        recomputeAnalysis()
    }

    fun toggle360Protractor() {
        _uiState.update { it.copy(show360Protractor = !it.show360Protractor) }
    }

    fun applySuggestion(suggestion: ShotSuggestion) {
        simJob?.cancel()
        setStrikerX(suggestion.strikerX)
        setAimAngle(suggestion.aimAngleDeg)
    }

    fun runOneTapAnalysis() {
        recomputeAnalysis()
        val best = _uiState.value.analysis.suggestions.firstOrNull()
        if (best != null) {
            applySuggestion(best)
        }
    }

    fun simulateActiveShot() {
        simJob?.cancel()
        val state = _uiState.value
        val frames = CarromPhysicsEngine.simulateShot(
            initialCoins = state.coins,
            aimAngleDeg = state.aimAngleDeg,
            powerPct = state.analysis.recommendedPowerPct
        )
        simJob = viewModelScope.launch {
            _uiState.update { it.copy(isSimulating = true) }
            for (frame in frames) {
                _uiState.update { it.copy(simulatedCoins = frame.coins) }
                delay(16L)
            }
            delay(450L)
            _uiState.update { it.copy(isSimulating = false, simulatedCoins = null) }
        }
    }

    fun analyzeScreenshotUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isScanningBitmap = true, scanStatusMessage = "Analyzing Carrom Pool board & aim line...") }
            val result = withContext(Dispatchers.Default) {
                val bmp = decodeBitmapFromUri(uri) ?: return@withContext null
                val scan = BoardVisionAnalyzer.analyzeBitmap(bmp)
                bmp to scan
            }
            if (result == null) {
                _uiState.update {
                    it.copy(isScanningBitmap = false, scanStatusMessage = "Could not decode image. Select a valid screenshot.")
                }
                return@launch
            }
            val (bmp, scan) = result
            val striker = scan.coins.firstOrNull { it.type == CoinType.STRIKER }
            _uiState.update {
                it.copy(
                    scanBitmap = bmp,
                    isScanningBitmap = false,
                    coins = scan.coins,
                    strikerX = striker?.x ?: 0.5f,
                    aimAngleDeg = scan.detectedAimAngleDeg,
                    scanStatusMessage = "${scan.notes} Aim lock: ${scan.detectedAimAngleDeg.toInt()}° (${scan.aimConfidencePct}%)."
                )
            }
            recomputeAnalysis(
                detectedAimOverride = scan.detectedAimAngleDeg,
                aimConfPct = scan.aimConfidencePct
            )
        }
    }

    fun setTargetFilter(filter: TargetColorFilter) {
        viewModelScope.launch {
            settingsRepository.updatePreferences { it.copy(targetFilter = filter) }
        }
    }

    fun updateOverlayPreferences(transform: (OverlayPreferences) -> OverlayPreferences) {
        viewModelScope.launch {
            settingsRepository.updatePreferences(transform)
        }
    }

    fun toggleBuildGuideSheet(show: Boolean) {
        _uiState.update { it.copy(showBuildGuideSheet = show) }
    }

    private fun recomputeAnalysis(
        filter: TargetColorFilter = preferences.value.targetFilter,
        detectedAimOverride: Float? = null,
        aimConfPct: Int = 94
    ) {
        val state = _uiState.value
        val maxRebounds = if (state.showReboundPreview) 2 else 0
        val analysis = CarromPhysicsEngine.analyzeBoard(
            coins = state.coins,
            aimAngleDeg = state.aimAngleDeg,
            targetFilter = filter,
            maxRebounds = maxRebounds,
            detectedAimAngleOverride = detectedAimOverride,
            aimConfidencePct = aimConfPct
        )
        _uiState.update { it.copy(analysis = analysis) }
        OverlayStateBridge.updateState {
            it.copy(
                aimAngleDeg = state.aimAngleDeg,
                recommendedPowerPct = analysis.recommendedPowerPct,
                cutAngleDeg = analysis.activeCutAngleDeg,
                bestPocketLabel = analysis.bestPocket?.shortLabel ?: "--",
                queenAdvice = analysis.queenPrediction.tacticalAdvice
            )
        }
    }

    private fun decodeBitmapFromUri(uri: Uri): Bitmap? {
        return runCatching {
            val resolver = getApplication<Application>().contentResolver
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val src = ImageDecoder.createSource(resolver, uri)
                ImageDecoder.decodeBitmap(src) { decoder, _, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } else {
                @Suppress("DEPRECATION")
                MediaStore.Images.Media.getBitmap(resolver, uri)
            }
        }.getOrNull()
    }
}
