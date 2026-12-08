package com.example.model

import kotlin.math.hypot

enum class CoinType(val label: String) {
    WHITE("White"),
    BLACK("Black"),
    QUEEN("Queen"),
    STRIKER("Striker")
}

enum class TargetColorFilter(val label: String) {
    ALL("All Coins"),
    WHITE("White"),
    BLACK("Black"),
    QUEEN("Queen Focus")
}

enum class PocketId(val label: String, val shortLabel: String, val x: Float, val y: Float) {
    TOP_LEFT("Top-Left Pocket", "TL", 0.056f, 0.056f),
    TOP_RIGHT("Top-Right Pocket", "TR", 0.944f, 0.056f),
    BOTTOM_LEFT("Bottom-Left Pocket", "BL", 0.056f, 0.944f),
    BOTTOM_RIGHT("Bottom-Right Pocket", "BR", 0.944f, 0.944f)
}

enum class ShotType(val label: String) {
    DIRECT("Direct Shot"),
    CUT("Cut Shot"),
    REBOUND_STRIKER("Striker Rebound"),
    BANK_COIN("Coin Bank"),
    QUEEN_COMBO("Queen + Cover"),
    MULTI_COIN_COMBO("Multi-Coin Combo")
}

enum class TrajectoryKind {
    STRIKER_PRIMARY,
    STRIKER_DEFLECT,
    COIN_PRIMARY,
    COIN_SECONDARY,
    REBOUND_PATH,
    OBSTRUCTION
}

data class Vec2(val x: Float, val y: Float) {
    fun distanceTo(other: Vec2): Float = hypot(x - other.x, y - other.y)
    operator fun plus(other: Vec2) = Vec2(x + other.x, y + other.y)
    operator fun minus(other: Vec2) = Vec2(x - other.x, y - other.y)
    operator fun times(scalar: Float) = Vec2(x * scalar, y * scalar)
    fun length(): Float = hypot(x, y)
    fun normalized(): Vec2 {
        val len = length()
        return if (len > 1e-6f) Vec2(x / len, y / len) else Vec2(0f, -1f)
    }
    fun dot(other: Vec2): Float = x * other.x + y * other.y
}

data class CarromCoin(
    val id: String,
    val type: CoinType,
    val x: Float,
    val y: Float
) {
    val pos: Vec2 get() = Vec2(x, y)
}

data class TrajectorySegment(
    val start: Vec2,
    val end: Vec2,
    val kind: TrajectoryKind,
    val bounceIndex: Int = 0
)

data class CollisionEvent(
    val point: Vec2,
    val movingCoinId: String,
    val hitCoinId: String,
    val cutAngleDeg: Float,
    val isObstruction: Boolean
)

data class ShotSuggestion(
    val id: String,
    val targetCoinId: String,
    val targetCoinType: CoinType,
    val pocket: PocketId,
    val shotType: ShotType,
    val aimAngleDeg: Float,
    val strikerX: Float,
    val cutAngleDeg: Float,
    val recommendedPowerPct: Int,
    val confidenceScore: Int,
    val strikerPath: List<TrajectorySegment>,
    val coinPath: List<TrajectorySegment>,
    val secondaryPaths: List<TrajectorySegment>,
    val ghostBall: Vec2,
    val coverCoinId: String? = null,
    val summary: String
)

data class QueenPrediction(
    val isQueenAvailable: Boolean,
    val bestQueenShot: ShotSuggestion?,
    val coverCoin: CarromCoin?,
    val coverConfidencePct: Int,
    val tacticalAdvice: String
)

data class BoardAnalysisResult(
    val detectedAimAngleDeg: Float,
    val aimLineConfidencePct: Int,
    val bestPocket: PocketId?,
    val bestPocketScore: Int,
    val activeCutAngleDeg: Float,
    val recommendedPowerPct: Int,
    val activeGhostBall: Vec2?,
    val activeSegments: List<TrajectorySegment>,
    val collisions: List<CollisionEvent>,
    val willPocketCoin: Boolean,
    val pocketedCoinType: CoinType?,
    val pocketedTargetPocket: PocketId?,
    val obstructionWarning: String?,
    val suggestions: List<ShotSuggestion>,
    val queenPrediction: QueenPrediction
)

data class SimulationFrame(
    val coins: List<CarromCoin>,
    val pocketedIds: Set<String>
)

data class OverlayPreferences(
    val overlayAlpha: Float = 0.88f,
    val show360Guide: Boolean = true,
    val showBankLines: Boolean = true,
    val showPowerGauge: Boolean = true,
    val touchPassThrough: Boolean = false,
    val targetFilter: TargetColorFilter = TargetColorFilter.ALL,
    val guideScale: Float = 1.0f,
    val lowLatencyHud: Boolean = true
)

enum class BoardPreset(val title: String, val subtitle: String) {
    MIDGAME_TACTICAL("Tactical Midgame", "Mixed cut, Queen & bank lanes"),
    QUEEN_COVER("Queen + Cover", "Red Queen pocket with easy follow-up"),
    REBOUND_BANK("Rebound & Bank", "Back-pocket cushion reflection setup"),
    CLUSTER_COMBO("Multi-Coin Combo", "Chain collision & cluster break")
}

object CarromConstants {
    // Proportions calibrated for Carrom Pool by Miniclip inner playfield [0..1]
    const val COIN_RADIUS = 0.0285f
    const val STRIKER_RADIUS = 0.0375f
    const val POCKET_RADIUS = 0.056f
    const val POCKET_CAPTURE_RADIUS = 0.050f

    const val BASELINE_Y = 0.825f
    const val BASELINE_MIN_X = 0.175f
    const val BASELINE_MAX_X = 0.825f
    const val CENTER_CIRCLE_RADIUS = 0.145f

    const val RAIL_RESTITUTION = 0.84f
    const val COIN_RESTITUTION = 0.92f
}
