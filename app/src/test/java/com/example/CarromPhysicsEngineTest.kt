package com.example

import com.example.engine.CarromPhysicsEngine
import com.example.model.*
import org.junit.Assert.*
import org.junit.Test

class CarromPhysicsEngineTest {

    @Test
    fun directShot_calculatesBestPocketAndRecommendedPower() {
        val coins = listOf(
            CarromCoin("striker", CoinType.STRIKER, 0.50f, CarromConstants.BASELINE_Y),
            CarromCoin("w1", CoinType.WHITE, 0.72f, 0.44f)
        )
        val analysis = CarromPhysicsEngine.analyzeBoard(coins, aimAngleDeg = 28f)
        assertTrue("Should produce at least one shot suggestion", analysis.suggestions.isNotEmpty())
        val top = analysis.suggestions.first()
        assertEquals(PocketId.TOP_RIGHT, top.pocket)
        assertTrue("Recommended power should be within valid 20..100 range", top.recommendedPowerPct in 20..100)
    }

    @Test
    fun queenPrediction_identifiesQueenAndCoverCoin() {
        val coins = CarromPhysicsEngine.createPresetCoins(BoardPreset.QUEEN_COVER)
        val analysis = CarromPhysicsEngine.analyzeBoard(coins, aimAngleDeg = 24f)
        assertTrue(analysis.queenPrediction.isQueenAvailable)
        assertNotNull(analysis.queenPrediction.bestQueenShot)
        assertNotNull(analysis.queenPrediction.coverCoin)
        assertTrue(analysis.queenPrediction.coverConfidencePct > 50)
    }

    @Test
    fun reboundAndBankPresets_generateReboundOrBankSuggestions() {
        val coins = CarromPhysicsEngine.createPresetCoins(BoardPreset.REBOUND_BANK)
        val analysis = CarromPhysicsEngine.analyzeBoard(coins, aimAngleDeg = 326f)
        assertTrue(
            "Should find rebound, bank, or cut options",
            analysis.suggestions.isNotEmpty()
        )
    }

    @Test
    fun simulateShot_producesValidFrames() {
        val coins = CarromPhysicsEngine.createPresetCoins(BoardPreset.MIDGAME_TACTICAL)
        val frames = CarromPhysicsEngine.simulateShot(coins, aimAngleDeg = 338f, powerPct = 70)
        assertTrue("Simulation should produce frames", frames.isNotEmpty())
        assertTrue(frames.first().coins.any { it.type == CoinType.STRIKER })
    }
}
