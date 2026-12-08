package com.example.engine

import com.example.model.*
import kotlin.math.*

object CarromPhysicsEngine {

    fun createPresetCoins(preset: BoardPreset): List<CarromCoin> {
        return when (preset) {
            BoardPreset.MIDGAME_TACTICAL -> listOf(
                CarromCoin("striker", CoinType.STRIKER, 0.50f, CarromConstants.BASELINE_Y),
                CarromCoin("queen", CoinType.QUEEN, 0.48f, 0.44f),
                CarromCoin("w1", CoinType.WHITE, 0.34f, 0.31f),
                CarromCoin("w2", CoinType.WHITE, 0.67f, 0.36f),
                CarromCoin("w3", CoinType.WHITE, 0.24f, 0.61f),
                CarromCoin("b1", CoinType.BLACK, 0.58f, 0.27f),
                CarromCoin("b2", CoinType.BLACK, 0.41f, 0.55f),
                CarromCoin("b3", CoinType.BLACK, 0.76f, 0.62f)
            )

            BoardPreset.QUEEN_COVER -> listOf(
                CarromCoin("striker", CoinType.STRIKER, 0.44f, CarromConstants.BASELINE_Y),
                CarromCoin("queen", CoinType.QUEEN, 0.68f, 0.28f),
                CarromCoin("w1", CoinType.WHITE, 0.53f, 0.36f),
                CarromCoin("w2", CoinType.WHITE, 0.22f, 0.24f),
                CarromCoin("b1", CoinType.BLACK, 0.37f, 0.45f),
                CarromCoin("b2", CoinType.BLACK, 0.78f, 0.72f)
            )

            BoardPreset.REBOUND_BANK -> listOf(
                CarromCoin("striker", CoinType.STRIKER, 0.50f, CarromConstants.BASELINE_Y),
                CarromCoin("w1", CoinType.WHITE, 0.28f, 0.72f),
                CarromCoin("w2", CoinType.WHITE, 0.74f, 0.46f),
                CarromCoin("queen", CoinType.QUEEN, 0.62f, 0.69f),
                CarromCoin("b1", CoinType.BLACK, 0.44f, 0.56f),
                CarromCoin("b2", CoinType.BLACK, 0.55f, 0.57f)
            )

            BoardPreset.CLUSTER_COMBO -> listOf(
                CarromCoin("striker", CoinType.STRIKER, 0.52f, CarromConstants.BASELINE_Y),
                CarromCoin("w1", CoinType.WHITE, 0.45f, 0.43f),
                CarromCoin("w2", CoinType.WHITE, 0.31f, 0.25f),
                CarromCoin("queen", CoinType.QUEEN, 0.50f, 0.37f),
                CarromCoin("b1", CoinType.BLACK, 0.56f, 0.42f),
                CarromCoin("b2", CoinType.BLACK, 0.71f, 0.26f),
                CarromCoin("w3", CoinType.WHITE, 0.65f, 0.53f)
            )
        }
    }

    /**
     * Converts clockwise angle from straight-up (0° = Up, 90° = Right, 180° = Down, 270° = Left)
     * to a unit direction vector in normalized board coordinates.
     */
    fun angleDegToDir(angleDeg: Float): Vec2 {
        val rad = Math.toRadians(angleDeg.toDouble())
        return Vec2(sin(rad).toFloat(), -cos(rad).toFloat()).normalized()
    }

    fun dirToAngleDeg(dir: Vec2): Float {
        val n = dir.normalized()
        var deg = Math.toDegrees(atan2(n.x.toDouble(), -n.y.toDouble())).toFloat()
        if (deg < 0f) deg += 360f
        return deg
    }

    /**
     * Real-time trajectory calculation for a given striker placement, 360° aim angle,
     * and full board analysis including cut angles, power, rebound, multi-coin collisions,
     * Queen prediction, and automatic shot suggestions.
     */
    fun analyzeBoard(
        coins: List<CarromCoin>,
        aimAngleDeg: Float,
        targetFilter: TargetColorFilter = TargetColorFilter.ALL,
        maxRebounds: Int = 2,
        detectedAimAngleOverride: Float? = null,
        aimConfidencePct: Int = 94
    ): BoardAnalysisResult {
        val striker = coins.firstOrNull { it.type == CoinType.STRIKER }
            ?: CarromCoin("striker", CoinType.STRIKER, 0.5f, CarromConstants.BASELINE_Y)
        val objectCoins = coins.filter { it.type != CoinType.STRIKER }

        val dir = angleDegToDir(aimAngleDeg)
        val trace = traceLiveAim(striker, dir, objectCoins, maxRebounds)

        val suggestions = generateShotSuggestions(
            striker = striker,
            objectCoins = objectCoins,
            filter = targetFilter
        )

        val queenCoin = objectCoins.firstOrNull { it.type == CoinType.QUEEN }
        val queenPrediction = buildQueenPrediction(striker, queenCoin, objectCoins)

        val bestSuggestion = suggestions.firstOrNull()
        val bestPocket = trace.pocketedTargetPocket ?: bestSuggestion?.pocket
        val bestPocketScore = if (trace.willPocketCoin) {
            96
        } else {
            bestSuggestion?.confidenceScore ?: 0
        }

        val activePower = if (trace.recommendedPowerPct > 0) {
            trace.recommendedPowerPct
        } else {
            bestSuggestion?.recommendedPowerPct ?: 55
        }

        return BoardAnalysisResult(
            detectedAimAngleDeg = detectedAimAngleOverride ?: aimAngleDeg,
            aimLineConfidencePct = aimConfidencePct,
            bestPocket = bestPocket,
            bestPocketScore = bestPocketScore,
            activeCutAngleDeg = trace.cutAngleDeg,
            recommendedPowerPct = activePower,
            activeGhostBall = trace.ghostBall,
            activeSegments = trace.segments,
            collisions = trace.collisions,
            willPocketCoin = trace.willPocketCoin,
            pocketedCoinType = trace.pocketedCoinType,
            pocketedTargetPocket = trace.pocketedTargetPocket,
            obstructionWarning = trace.obstructionWarning,
            suggestions = suggestions,
            queenPrediction = queenPrediction
        )
    }

    private data class LiveTraceResult(
        val segments: List<TrajectorySegment>,
        val collisions: List<CollisionEvent>,
        val ghostBall: Vec2?,
        val cutAngleDeg: Float,
        val recommendedPowerPct: Int,
        val willPocketCoin: Boolean,
        val pocketedCoinType: CoinType?,
        val pocketedTargetPocket: PocketId?,
        val obstructionWarning: String?
    )

    private fun traceLiveAim(
        striker: CarromCoin,
        initialDir: Vec2,
        objectCoins: List<CarromCoin>,
        maxRebounds: Int
    ): LiveTraceResult {
        val segments = mutableListOf<TrajectorySegment>()
        val collisions = mutableListOf<CollisionEvent>()

        var curPos = striker.pos
        var curDir = initialDir.normalized()
        var bounces = 0
        var totalPathDist = 0f

        var hitCoin: CarromCoin? = null
        var hitCenter = curPos
        var cutAngleDeg = 0f
        var ghostBall: Vec2? = null

        val combinedR = CarromConstants.STRIKER_RADIUS + CarromConstants.COIN_RADIUS

        while (bounces <= maxRebounds) {
            // Check nearest coin intersection along ray
            var bestCoinT = Float.MAX_VALUE
            var bestCoin: CarromCoin? = null

            for (coin in objectCoins) {
                val t = rayCircleIntersect(curPos, curDir, coin.pos, combinedR)
                if (t != null && t > 1e-4f && t < bestCoinT) {
                    bestCoinT = t
                    bestCoin = coin
                }
            }

            // Check rail wall intersection for striker
            val wallHit = rayBoxExit(
                origin = curPos,
                dir = curDir,
                minBound = CarromConstants.STRIKER_RADIUS,
                maxBound = 1f - CarromConstants.STRIKER_RADIUS
            )

            // Check if striker falls into pocket directly before hitting anything
            val pocketDirect = findPocketAlongSegment(curPos, curPos + curDir * min(bestCoinT, wallHit.t))
            if (pocketDirect != null && (bestCoin == null || pocketDirect.second < bestCoinT)) {
                segments.add(
                    TrajectorySegment(
                        start = curPos,
                        end = Vec2(pocketDirect.first.x, pocketDirect.first.y),
                        kind = if (bounces == 0) TrajectoryKind.OBSTRUCTION else TrajectoryKind.REBOUND_PATH,
                        bounceIndex = bounces
                    )
                )
                return LiveTraceResult(
                    segments = segments,
                    collisions = collisions,
                    ghostBall = null,
                    cutAngleDeg = 0f,
                    recommendedPowerPct = 35,
                    willPocketCoin = false,
                    pocketedCoinType = null,
                    pocketedTargetPocket = null,
                    obstructionWarning = "Foul Warning: Striker enters ${pocketDirect.first.shortLabel} pocket!"
                )
            }

            if (bestCoin != null && bestCoinT <= wallHit.t) {
                hitCenter = curPos + curDir * bestCoinT
                totalPathDist += bestCoinT
                segments.add(
                    TrajectorySegment(
                        start = curPos,
                        end = hitCenter,
                        kind = if (bounces == 0) TrajectoryKind.STRIKER_PRIMARY else TrajectoryKind.REBOUND_PATH,
                        bounceIndex = bounces
                    )
                )
                hitCoin = bestCoin
                ghostBall = hitCenter
                break
            } else {
                val nextPos = wallHit.point
                totalPathDist += wallHit.t
                segments.add(
                    TrajectorySegment(
                        start = curPos,
                        end = nextPos,
                        kind = if (bounces == 0) TrajectoryKind.STRIKER_PRIMARY else TrajectoryKind.REBOUND_PATH,
                        bounceIndex = bounces
                    )
                )
                if (bounces >= maxRebounds) break
                curPos = nextPos
                curDir = wallHit.reflectedDir
                bounces++
            }
        }

        if (hitCoin == null) {
            val estPower = ((totalPathDist * 65f) + bounces * 14f).roundToInt().coerceIn(20, 95)
            return LiveTraceResult(
                segments = segments,
                collisions = collisions,
                ghostBall = null,
                cutAngleDeg = 0f,
                recommendedPowerPct = estPower,
                willPocketCoin = false,
                pocketedCoinType = null,
                pocketedTargetPocket = null,
                obstructionWarning = null
            )
        }

        // Compute impact normal & cut angle
        val impactNormal = (hitCoin.pos - hitCenter).normalized()
        val cosCut = curDir.dot(impactNormal).coerceIn(-1f, 1f)
        cutAngleDeg = Math.toDegrees(acos(cosCut.toDouble())).toFloat()

        collisions.add(
            CollisionEvent(
                point = hitCenter,
                movingCoinId = striker.id,
                hitCoinId = hitCoin.id,
                cutAngleDeg = cutAngleDeg,
                isObstruction = false
            )
        )

        // Striker post-impact deflection vector
        val tangent = Vec2(-impactNormal.y, impactNormal.x)
        val deflectSign = if (curDir.dot(tangent) >= 0f) 1f else -1f
        val strikerDeflectDir = (tangent * deflectSign).normalized()
        val deflectLen = (0.14f + 0.14f * sin(Math.toRadians(cutAngleDeg.toDouble())).toFloat())
        val deflectEnd = clampInsideBoard(hitCenter + strikerDeflectDir * deflectLen, CarromConstants.STRIKER_RADIUS)
        segments.add(
            TrajectorySegment(
                start = hitCenter,
                end = deflectEnd,
                kind = TrajectoryKind.STRIKER_DEFLECT
            )
        )

        // Trace primary hit coin + up to 2 rebounds + secondary coin collisions
        var coinPos = hitCoin.pos
        var coinDir = impactNormal
        var coinBounces = 0
        var coinTravelDist = 0f
        var willPocket = false
        var pocketedPocket: PocketId? = null
        var obstructionMsg: String? = null
        val otherCoins = objectCoins.filter { it.id != hitCoin.id }

        while (coinBounces <= 2) {
            var nearestOtherT = Float.MAX_VALUE
            var nearestOther: CarromCoin? = null
            for (other in otherCoins) {
                val t = rayCircleIntersect(coinPos, coinDir, other.pos, CarromConstants.COIN_RADIUS * 2f)
                if (t != null && t > 1e-4f && t < nearestOtherT) {
                    nearestOtherT = t
                    nearestOther = other
                }
            }

            val coinWall = rayBoxExit(
                origin = coinPos,
                dir = coinDir,
                minBound = CarromConstants.COIN_RADIUS,
                maxBound = 1f - CarromConstants.COIN_RADIUS
            )

            val pocketHit = findPocketAlongSegment(coinPos, coinPos + coinDir * min(nearestOtherT, coinWall.t))
            if (pocketHit != null && (nearestOther == null || pocketHit.second < nearestOtherT)) {
                val pVec = Vec2(pocketHit.first.x, pocketHit.first.y)
                coinTravelDist += pocketHit.second
                segments.add(
                    TrajectorySegment(
                        start = coinPos,
                        end = pVec,
                        kind = if (coinBounces == 0) TrajectoryKind.COIN_PRIMARY else TrajectoryKind.REBOUND_PATH,
                        bounceIndex = coinBounces
                    )
                )
                willPocket = true
                pocketedPocket = pocketHit.first
                break
            }

            if (nearestOther != null && nearestOtherT <= coinWall.t) {
                val secHitCenter = coinPos + coinDir * nearestOtherT
                coinTravelDist += nearestOtherT
                segments.add(
                    TrajectorySegment(
                        start = coinPos,
                        end = secHitCenter,
                        kind = TrajectoryKind.COIN_PRIMARY,
                        bounceIndex = coinBounces
                    )
                )
                val secNormal = (nearestOther.pos - secHitCenter).normalized()
                val secCut = Math.toDegrees(acos(coinDir.dot(secNormal).coerceIn(-1f, 1f).toDouble())).toFloat()
                collisions.add(
                    CollisionEvent(
                        point = secHitCenter,
                        movingCoinId = hitCoin.id,
                        hitCoinId = nearestOther.id,
                        cutAngleDeg = secCut,
                        isObstruction = true
                    )
                )

                // Trace secondary coin (Multiple Coin Shot Prediction)
                val secWall = rayBoxExit(
                    origin = nearestOther.pos,
                    dir = secNormal,
                    minBound = CarromConstants.COIN_RADIUS,
                    maxBound = 1f - CarromConstants.COIN_RADIUS
                )
                val secPocket = findPocketAlongSegment(nearestOther.pos, secWall.point)
                if (secPocket != null) {
                    segments.add(
                        TrajectorySegment(
                            start = nearestOther.pos,
                            end = Vec2(secPocket.first.x, secPocket.first.y),
                            kind = TrajectoryKind.COIN_SECONDARY
                        )
                    )
                    willPocket = true
                    pocketedPocket = secPocket.first
                } else {
                    val secEnd = nearestOther.pos + secNormal * min(secWall.t, 0.34f)
                    segments.add(
                        TrajectorySegment(
                            start = nearestOther.pos,
                            end = secEnd,
                            kind = TrajectoryKind.COIN_SECONDARY
                        )
                    )
                    obstructionMsg = "Blocked by ${nearestOther.type.label} coin — combo scatter predicted"
                }

                // Also show primary coin deflection slightly after kissing secondary coin
                val primTan = Vec2(-secNormal.y, secNormal.x)
                val primSign = if (coinDir.dot(primTan) >= 0f) 1f else -1f
                val primAfter = clampInsideBoard(secHitCenter + primTan * (primSign * 0.16f), CarromConstants.COIN_RADIUS)
                segments.add(
                    TrajectorySegment(
                        start = secHitCenter,
                        end = primAfter,
                        kind = TrajectoryKind.COIN_SECONDARY
                    )
                )
                break
            } else {
                val bouncePt = coinWall.point
                coinTravelDist += coinWall.t
                segments.add(
                    TrajectorySegment(
                        start = coinPos,
                        end = bouncePt,
                        kind = if (coinBounces == 0) TrajectoryKind.COIN_PRIMARY else TrajectoryKind.REBOUND_PATH,
                        bounceIndex = coinBounces
                    )
                )
                if (coinBounces >= 2 || coinTravelDist > 1.25f) break
                coinPos = bouncePt
                coinDir = coinWall.reflectedDir
                coinBounces++
            }
        }

        val cutFactor = 1f / max(0.30f, cos(Math.toRadians(cutAngleDeg.toDouble())).toFloat())
        val rawPower = (26f + (totalPathDist + coinTravelDist) * 44f * cutFactor + (bounces + coinBounces) * 12f)
        val recommendedPower = rawPower.roundToInt().coerceIn(22, 100)

        return LiveTraceResult(
            segments = segments,
            collisions = collisions,
            ghostBall = ghostBall,
            cutAngleDeg = cutAngleDeg,
            recommendedPowerPct = recommendedPower,
            willPocketCoin = willPocket,
            pocketedCoinType = if (willPocket) hitCoin.type else null,
            pocketedTargetPocket = pocketedPocket,
            obstructionWarning = obstructionMsg
        )
    }

    /**
     * Evaluates Direct, Cut, Bank (coin cushion), Striker Rebound, Queen, and Combo shots
     * across the board and returns ranked suggestions.
     */
    fun generateShotSuggestions(
        striker: CarromCoin,
        objectCoins: List<CarromCoin>,
        filter: TargetColorFilter
    ): List<ShotSuggestion> {
        val candidates = mutableListOf<ShotSuggestion>()
        val targetCoins = when (filter) {
            TargetColorFilter.ALL -> objectCoins
            TargetColorFilter.WHITE -> objectCoins.filter { it.type == CoinType.WHITE || it.type == CoinType.QUEEN }
            TargetColorFilter.BLACK -> objectCoins.filter { it.type == CoinType.BLACK || it.type == CoinType.QUEEN }
            TargetColorFilter.QUEEN -> objectCoins.filter { it.type == CoinType.QUEEN }
        }

        // Allow testing 3 optimal striker positions along baseline plus current striker X
        val candidateStrikerXs = listOf(
            striker.x,
            CarromConstants.BASELINE_MIN_X,
            0.34f,
            0.50f,
            0.66f,
            CarromConstants.BASELINE_MAX_X
        ).distinct()

        for (coin in targetCoins) {
            val others = objectCoins.filter { it.id != coin.id }

            // 1) Direct / Cut shots into each pocket
            for (pocket in PocketId.entries) {
                val pocketVec = Vec2(pocket.x, pocket.y)
                val coinToPocket = (pocketVec - coin.pos).normalized()
                val ghost = coin.pos - coinToPocket * (CarromConstants.STRIKER_RADIUS + CarromConstants.COIN_RADIUS)
                if (!isInsidePlayfield(ghost, CarromConstants.STRIKER_RADIUS)) continue

                // Pick best striker X (prefer current striker X if close in score)
                for (sx in candidateStrikerXs) {
                    val sPos = Vec2(sx, striker.y)
                    val sToGhost = ghost - sPos
                    val distS = sToGhost.length()
                    if (distS < 0.04f) continue
                    val aimDir = sToGhost.normalized()
                    val cosCut = aimDir.dot(coinToPocket).coerceIn(-1f, 1f)
                    val cutDeg = Math.toDegrees(acos(cosCut.toDouble())).toFloat()
                    if (cutDeg > 72f) continue

                    val strikerBlocked = isPathBlocked(sPos, ghost, others, CarromConstants.STRIKER_RADIUS + CarromConstants.COIN_RADIUS)
                    val coinBlocked = isPathBlocked(coin.pos, pocketVec, others, CarromConstants.COIN_RADIUS * 2f)
                    if (strikerBlocked || coinBlocked) continue

                    val distCoin = coin.pos.distanceTo(pocketVec)
                    val isDirect = cutDeg < 14f
                    val shotType = when {
                        coin.type == CoinType.QUEEN -> ShotType.QUEEN_COMBO
                        isDirect -> ShotType.DIRECT
                        else -> ShotType.CUT
                    }

                    val queenBonus = if (coin.type == CoinType.QUEEN) 7f else 0f
                    val currentPosBonus = if (abs(sx - striker.x) < 0.01f) 4f else 0f
                    val score = (97f - cutDeg * 0.62f - (distS + distCoin) * 14f + queenBonus + currentPosBonus)
                        .roundToInt().coerceIn(35, 99)

                    val power = (24f + (distS + distCoin) * 46f / max(0.34f, cosCut))
                        .roundToInt().coerceIn(22, 98)

                    candidates.add(
                        ShotSuggestion(
                            id = "${coin.id}_${pocket.name}_direct_${(sx * 100).roundToInt()}",
                            targetCoinId = coin.id,
                            targetCoinType = coin.type,
                            pocket = pocket,
                            shotType = shotType,
                            aimAngleDeg = dirToAngleDeg(aimDir),
                            strikerX = sx,
                            cutAngleDeg = cutDeg,
                            recommendedPowerPct = power,
                            confidenceScore = score,
                            strikerPath = listOf(TrajectorySegment(sPos, ghost, TrajectoryKind.STRIKER_PRIMARY)),
                            coinPath = listOf(TrajectorySegment(coin.pos, pocketVec, TrajectoryKind.COIN_PRIMARY)),
                            secondaryPaths = emptyList(),
                            ghostBall = ghost,
                            summary = "${coin.type.label} -> ${pocket.shortLabel} (${cutDeg.roundToInt()}° cut, $power% power)"
                        )
                    )
                }
            }

            // 2) Rebound / Bank Shot (1-Rail Coin Bank via Mirror Pocket)
            val wallNormals = listOf(
                Triple("Top", Vec2(0f, 1f), CarromConstants.COIN_RADIUS),
                Triple("Left", Vec2(1f, 0f), CarromConstants.COIN_RADIUS),
                Triple("Right", Vec2(-1f, 0f), 1f - CarromConstants.COIN_RADIUS)
            )
            for (pocket in PocketId.entries) {
                val pVec = Vec2(pocket.x, pocket.y)
                for ((wallName, _, wallCoord) in wallNormals) {
                    val mirroredPocket = when (wallName) {
                        "Top" -> Vec2(pVec.x, 2f * wallCoord - pVec.y)
                        "Left", "Right" -> Vec2(2f * wallCoord - pVec.x, pVec.y)
                        else -> pVec
                    }
                    val bankDir = (mirroredPocket - coin.pos).normalized()
                    val tWall = when (wallName) {
                        "Top" -> if (bankDir.y < -0.05f) (wallCoord - coin.pos.y) / bankDir.y else -1f
                        "Left" -> if (bankDir.x < -0.05f) (wallCoord - coin.pos.x) / bankDir.x else -1f
                        "Right" -> if (bankDir.x > 0.05f) (wallCoord - coin.pos.x) / bankDir.x else -1f
                        else -> -1f
                    }
                    if (tWall <= 0.05f || tWall > 1.2f) continue
                    val bouncePt = coin.pos + bankDir * tWall
                    if (!isInsidePlayfield(bouncePt, CarromConstants.COIN_RADIUS * 0.9f)) continue

                    val ghost = coin.pos - bankDir * (CarromConstants.STRIKER_RADIUS + CarromConstants.COIN_RADIUS)
                    if (!isInsidePlayfield(ghost, CarromConstants.STRIKER_RADIUS)) continue

                    val sPos = striker.pos
                    val aimDir = (ghost - sPos).normalized()
                    val cosCut = aimDir.dot(bankDir).coerceIn(-1f, 1f)
                    val cutDeg = Math.toDegrees(acos(cosCut.toDouble())).toFloat()
                    if (cutDeg > 58f) continue

                    if (isPathBlocked(sPos, ghost, others, CarromConstants.STRIKER_RADIUS + CarromConstants.COIN_RADIUS)) continue
                    if (isPathBlocked(coin.pos, bouncePt, others, CarromConstants.COIN_RADIUS * 2f)) continue
                    if (isPathBlocked(bouncePt, pVec, others, CarromConstants.COIN_RADIUS * 2f)) continue

                    val totalDist = sPos.distanceTo(ghost) + coin.pos.distanceTo(bouncePt) + bouncePt.distanceTo(pVec)
                    val score = (84f - cutDeg * 0.55f - totalDist * 11f).roundToInt().coerceIn(30, 89)
                    val power = (38f + totalDist * 42f / max(0.4f, cosCut)).roundToInt().coerceIn(45, 100)

                    candidates.add(
                        ShotSuggestion(
                            id = "${coin.id}_${pocket.name}_bank_$wallName",
                            targetCoinId = coin.id,
                            targetCoinType = coin.type,
                            pocket = pocket,
                            shotType = ShotType.BANK_COIN,
                            aimAngleDeg = dirToAngleDeg(aimDir),
                            strikerX = sPos.x,
                            cutAngleDeg = cutDeg,
                            recommendedPowerPct = power,
                            confidenceScore = score,
                            strikerPath = listOf(TrajectorySegment(sPos, ghost, TrajectoryKind.STRIKER_PRIMARY)),
                            coinPath = listOf(
                                TrajectorySegment(coin.pos, bouncePt, TrajectoryKind.COIN_PRIMARY),
                                TrajectorySegment(bouncePt, pVec, TrajectoryKind.REBOUND_PATH, bounceIndex = 1)
                            ),
                            secondaryPaths = emptyList(),
                            ghostBall = ghost,
                            summary = "$wallName Rail Bank -> ${pocket.shortLabel} ($power% power)"
                        )
                    )
                }
            }

            // 3) Striker Rebound off Top Cushion (classic Carrom Pool back-pocket rebound)
            for (pocket in listOf(PocketId.BOTTOM_LEFT, PocketId.BOTTOM_RIGHT)) {
                val pVec = Vec2(pocket.x, pocket.y)
                val coinToPocket = (pVec - coin.pos).normalized()
                val ghost = coin.pos - coinToPocket * (CarromConstants.STRIKER_RADIUS + CarromConstants.COIN_RADIUS)
                if (!isInsidePlayfield(ghost, CarromConstants.STRIKER_RADIUS)) continue

                val topWallY = CarromConstants.STRIKER_RADIUS
                val mirroredGhost = Vec2(ghost.x, 2f * topWallY - ghost.y)
                val sPos = striker.pos
                val aimDir = (mirroredGhost - sPos).normalized()
                if (aimDir.y >= -0.15f) continue
                val tTop = (topWallY - sPos.y) / aimDir.y
                if (tTop <= 0.05f) continue
                val bouncePt = sPos + aimDir * tTop
                if (bouncePt.x !in CarromConstants.STRIKER_RADIUS..(1f - CarromConstants.STRIKER_RADIUS)) continue

                val reboundDir = (ghost - bouncePt).normalized()
                val cosCut = reboundDir.dot(coinToPocket).coerceIn(-1f, 1f)
                val cutDeg = Math.toDegrees(acos(cosCut.toDouble())).toFloat()
                if (cutDeg > 52f) continue

                if (isPathBlocked(sPos, bouncePt, objectCoins, CarromConstants.STRIKER_RADIUS + CarromConstants.COIN_RADIUS)) continue
                if (isPathBlocked(bouncePt, ghost, others, CarromConstants.STRIKER_RADIUS + CarromConstants.COIN_RADIUS)) continue
                if (isPathBlocked(coin.pos, pVec, others, CarromConstants.COIN_RADIUS * 2f)) continue

                val totalDist = sPos.distanceTo(bouncePt) + bouncePt.distanceTo(ghost) + coin.pos.distanceTo(pVec)
                val score = (82f - cutDeg * 0.55f - totalDist * 10f).roundToInt().coerceIn(32, 88)
                val power = (44f + totalDist * 38f).roundToInt().coerceIn(50, 100)

                candidates.add(
                    ShotSuggestion(
                        id = "${coin.id}_${pocket.name}_rebound",
                        targetCoinId = coin.id,
                        targetCoinType = coin.type,
                        pocket = pocket,
                        shotType = ShotType.REBOUND_STRIKER,
                        aimAngleDeg = dirToAngleDeg(aimDir),
                        strikerX = sPos.x,
                        cutAngleDeg = cutDeg,
                        recommendedPowerPct = power,
                        confidenceScore = score,
                        strikerPath = listOf(
                            TrajectorySegment(sPos, bouncePt, TrajectoryKind.STRIKER_PRIMARY),
                            TrajectorySegment(bouncePt, ghost, TrajectoryKind.REBOUND_PATH, bounceIndex = 1)
                        ),
                        coinPath = listOf(TrajectorySegment(coin.pos, pVec, TrajectoryKind.COIN_PRIMARY)),
                        secondaryPaths = emptyList(),
                        ghostBall = ghost,
                        summary = "Striker Rebound -> ${coin.type.label} into ${pocket.shortLabel}"
                    )
                )
            }
        }

        // 4) Multiple Coin Combo Shot Prediction (Coin A -> Coin B -> Pocket)
        for (coinA in targetCoins) {
            for (coinB in objectCoins) {
                if (coinA.id == coinB.id) continue
                if (coinA.pos.distanceTo(coinB.pos) > 0.32f) continue
                val others = objectCoins.filter { it.id != coinA.id && it.id != coinB.id }

                for (pocket in PocketId.entries) {
                    val pVec = Vec2(pocket.x, pocket.y)
                    val bToP = (pVec - coinB.pos).normalized()
                    val ghostB = coinB.pos - bToP * (CarromConstants.COIN_RADIUS * 2f)
                    val aToGhostB = (ghostB - coinA.pos).normalized()
                    val cutB = Math.toDegrees(acos(aToGhostB.dot(bToP).coerceIn(-1f, 1f).toDouble())).toFloat()
                    if (cutB > 45f) continue

                    val ghostA = coinA.pos - aToGhostB * (CarromConstants.STRIKER_RADIUS + CarromConstants.COIN_RADIUS)
                    if (!isInsidePlayfield(ghostA, CarromConstants.STRIKER_RADIUS)) continue

                    val sPos = striker.pos
                    val aimDir = (ghostA - sPos).normalized()
                    val cutA = Math.toDegrees(acos(aimDir.dot(aToGhostB).coerceIn(-1f, 1f).toDouble())).toFloat()
                    if (cutA > 50f) continue

                    if (isPathBlocked(sPos, ghostA, objectCoins.filter { it.id != coinA.id }, CarromConstants.STRIKER_RADIUS + CarromConstants.COIN_RADIUS)) continue
                    if (isPathBlocked(coinA.pos, ghostB, others, CarromConstants.COIN_RADIUS * 2f)) continue
                    if (isPathBlocked(coinB.pos, pVec, others, CarromConstants.COIN_RADIUS * 2f)) continue

                    val score = (80f - (cutA + cutB) * 0.45f).roundToInt().coerceIn(30, 86)
                    val power = (52f + (sPos.distanceTo(ghostA) + coinB.pos.distanceTo(pVec)) * 34f)
                        .roundToInt().coerceIn(55, 100)

                    candidates.add(
                        ShotSuggestion(
                            id = "${coinA.id}_combo_${coinB.id}_${pocket.name}",
                            targetCoinId = coinB.id,
                            targetCoinType = coinB.type,
                            pocket = pocket,
                            shotType = ShotType.MULTI_COIN_COMBO,
                            aimAngleDeg = dirToAngleDeg(aimDir),
                            strikerX = sPos.x,
                            cutAngleDeg = cutA,
                            recommendedPowerPct = power,
                            confidenceScore = score,
                            strikerPath = listOf(TrajectorySegment(sPos, ghostA, TrajectoryKind.STRIKER_PRIMARY)),
                            coinPath = listOf(TrajectorySegment(coinA.pos, ghostB, TrajectoryKind.COIN_PRIMARY)),
                            secondaryPaths = listOf(TrajectorySegment(coinB.pos, pVec, TrajectoryKind.COIN_SECONDARY)),
                            ghostBall = ghostA,
                            summary = "Combo: ${coinA.type.label} -> ${coinB.type.label} into ${pocket.shortLabel}"
                        )
                    )
                }
            }
        }

        // Keep top unique target+pocket+type suggestions sorted by confidence
        return candidates
            .distinctBy { "${it.targetCoinId}_${it.pocket.name}_${it.shotType.name}" }
            .sortedByDescending { it.confidenceScore }
            .take(6)
    }

    private fun buildQueenPrediction(
        striker: CarromCoin,
        queen: CarromCoin?,
        allObjectCoins: List<CarromCoin>
    ): QueenPrediction {
        if (queen == null) {
            return QueenPrediction(
                isQueenAvailable = false,
                bestQueenShot = null,
                coverCoin = null,
                coverConfidencePct = 0,
                tacticalAdvice = "Queen already pocketed or cleared from board."
            )
        }

        val queenShots = generateShotSuggestions(striker, allObjectCoins, TargetColorFilter.QUEEN)
            .filter { it.targetCoinType == CoinType.QUEEN }
        val bestQueen = queenShots.firstOrNull()

        // Find easiest cover coin after Queen (excluding Queen itself)
        val remainingWithoutQueen = allObjectCoins.filter { it.id != queen.id }
        val coverShots = generateShotSuggestions(
            striker = CarromCoin("striker", CoinType.STRIKER, 0.5f, striker.y),
            objectCoins = remainingWithoutQueen,
            filter = TargetColorFilter.ALL
        ).filter { it.shotType == ShotType.DIRECT || it.shotType == ShotType.CUT }

        val bestCover = coverShots.firstOrNull()
        val coverCoin = bestCover?.let { cov -> remainingWithoutQueen.firstOrNull { it.id == cov.targetCoinId } }
        val coverPct = bestCover?.confidenceScore ?: 0

        val advice = when {
            bestQueen != null && coverCoin != null && coverPct >= 75 ->
                "High-value Queen window! Pocket Queen in ${bestQueen.pocket.shortLabel}, then cover with ${coverCoin.type.label} into ${bestCover.pocket.shortLabel} ($coverPct%)."
            bestQueen != null && coverCoin != null ->
                "Queen playable into ${bestQueen.pocket.shortLabel} (${bestQueen.confidenceScore}%), cover option available ($coverPct%)."
            bestQueen != null ->
                "Queen lane open to ${bestQueen.pocket.shortLabel}, but no clean cover coin — consider opening a cover first."
            else ->
                "Queen is currently blocked; clear an adjacent coin or open a rail lane first."
        }

        return QueenPrediction(
            isQueenAvailable = true,
            bestQueenShot = bestQueen,
            coverCoin = coverCoin,
            coverConfidencePct = coverPct,
            tacticalAdvice = advice
        )
    }

    /**
     * Runs a discrete 2D rigid-body simulation for the "Simulate Shot" preview animation.
     */
    fun simulateShot(
        initialCoins: List<CarromCoin>,
        aimAngleDeg: Float,
        powerPct: Int,
        maxFrames: Int = 110
    ): List<SimulationFrame> {
        data class Body(
            val id: String,
            val type: CoinType,
            var x: Float,
            var y: Float,
            var vx: Float,
            var vy: Float,
            val radius: Float,
            val mass: Float,
            var pocketed: Boolean = false
        )

        val dir = angleDegToDir(aimAngleDeg)
        val speedScale = 0.012f + (powerPct.coerceIn(10, 100) / 100f) * 0.030f
        val bodies = initialCoins.map { coin ->
            val isStriker = coin.type == CoinType.STRIKER
            Body(
                id = coin.id,
                type = coin.type,
                x = coin.x,
                y = coin.y,
                vx = if (isStriker) dir.x * speedScale else 0f,
                vy = if (isStriker) dir.y * speedScale else 0f,
                radius = if (isStriker) CarromConstants.STRIKER_RADIUS else CarromConstants.COIN_RADIUS,
                mass = if (isStriker) 1.55f else 1.0f
            )
        }

        val frames = mutableListOf<SimulationFrame>()
        val pocketedIds = mutableSetOf<String>()

        repeat(maxFrames) {
            // Sub-steps for accurate high-speed collisions
            repeat(3) {
                val subFriction = 0.988f
                for (b in bodies) {
                    if (b.pocketed) continue
                    b.x += b.vx / 3f
                    b.y += b.vy / 3f
                    b.vx *= subFriction
                    b.vy *= subFriction

                    // Pocket check
                    for (p in PocketId.entries) {
                        if (hypot(b.x - p.x, b.y - p.y) < CarromConstants.POCKET_CAPTURE_RADIUS) {
                            b.pocketed = true
                            b.vx = 0f
                            b.vy = 0f
                            pocketedIds.add(b.id)
                            break
                        }
                    }
                    if (b.pocketed) continue

                    // Wall bounces
                    if (b.x < b.radius) {
                        b.x = b.radius
                        b.vx = abs(b.vx) * CarromConstants.RAIL_RESTITUTION
                    } else if (b.x > 1f - b.radius) {
                        b.x = 1f - b.radius
                        b.vx = -abs(b.vx) * CarromConstants.RAIL_RESTITUTION
                    }
                    if (b.y < b.radius) {
                        b.y = b.radius
                        b.vy = abs(b.vy) * CarromConstants.RAIL_RESTITUTION
                    } else if (b.y > 1f - b.radius) {
                        b.y = 1f - b.radius
                        b.vy = -abs(b.vy) * CarromConstants.RAIL_RESTITUTION
                    }
                }

                // Pairwise elastic collisions
                for (i in bodies.indices) {
                    val a = bodies[i]
                    if (a.pocketed) continue
                    for (j in i + 1 until bodies.size) {
                        val b = bodies[j]
                        if (b.pocketed) continue
                        val dx = b.x - a.x
                        val dy = b.y - a.y
                        val dist = hypot(dx, dy)
                        val minDist = a.radius + b.radius
                        if (dist > 1e-6f && dist < minDist) {
                            val nx = dx / dist
                            val ny = dy / dist
                            val overlap = minDist - dist
                            val totalMass = a.mass + b.mass
                            a.x -= nx * overlap * (b.mass / totalMass)
                            a.y -= ny * overlap * (b.mass / totalMass)
                            b.x += nx * overlap * (a.mass / totalMass)
                            b.y += ny * overlap * (a.mass / totalMass)

                            val rvx = b.vx - a.vx
                            val rvy = b.vy - a.vy
                            val velAlongNormal = rvx * nx + rvy * ny
                            if (velAlongNormal < 0f) {
                                val impulse = -(1f + CarromConstants.COIN_RESTITUTION) * velAlongNormal /
                                    (1f / a.mass + 1f / b.mass)
                                a.vx -= (impulse / a.mass) * nx
                                a.vy -= (impulse / a.mass) * ny
                                b.vx += (impulse / b.mass) * nx
                                b.vy += (impulse / b.mass) * ny
                            }
                        }
                    }
                }
            }

            frames.add(
                SimulationFrame(
                    coins = bodies.filter { !it.pocketed }.map { CarromCoin(it.id, it.type, it.x, it.y) },
                    pocketedIds = pocketedIds.toSet()
                )
            )

            val anyMoving = bodies.any { !it.pocketed && hypot(it.vx, it.vy) > 0.0005f }
            if (!anyMoving) return frames
        }

        return frames
    }

    // --- Geometry Helpers ---

    private data class WallHit(val t: Float, val point: Vec2, val reflectedDir: Vec2)

    private fun rayBoxExit(origin: Vec2, dir: Vec2, minBound: Float, maxBound: Float): WallHit {
        var minT = Float.MAX_VALUE
        var hitVertical = true

        if (dir.x > 1e-6f) {
            val t = (maxBound - origin.x) / dir.x
            if (t >= 0f && t < minT) {
                minT = t
                hitVertical = true
            }
        } else if (dir.x < -1e-6f) {
            val t = (minBound - origin.x) / dir.x
            if (t >= 0f && t < minT) {
                minT = t
                hitVertical = true
            }
        }

        if (dir.y > 1e-6f) {
            val t = (maxBound - origin.y) / dir.y
            if (t >= 0f && t < minT) {
                minT = t
                hitVertical = false
            }
        } else if (dir.y < -1e-6f) {
            val t = (minBound - origin.y) / dir.y
            if (t >= 0f && t < minT) {
                minT = t
                hitVertical = false
            }
        }

        val hitPoint = Vec2(
            (origin.x + dir.x * minT).coerceIn(minBound, maxBound),
            (origin.y + dir.y * minT).coerceIn(minBound, maxBound)
        )
        val reflected = if (hitVertical) Vec2(-dir.x, dir.y) else Vec2(dir.x, -dir.y)
        return WallHit(minT, hitPoint, reflected.normalized())
    }

    fun rayCircleIntersect(origin: Vec2, dir: Vec2, center: Vec2, radius: Float): Float? {
        val oc = origin - center
        val b = oc.dot(dir)
        val c = oc.dot(oc) - radius * radius
        val disc = b * b - c
        if (disc < 0f) return null
        val t = -b - sqrt(disc)
        return if (t >= 0f) t else null
    }

    private fun findPocketAlongSegment(start: Vec2, end: Vec2): Pair<PocketId, Float>? {
        val seg = end - start
        val len = seg.length()
        if (len < 1e-5f) return null
        val dir = seg.normalized()

        var bestPocket: PocketId? = null
        var bestT = Float.MAX_VALUE
        for (p in PocketId.entries) {
            val t = rayCircleIntersect(start, dir, Vec2(p.x, p.y), CarromConstants.POCKET_CAPTURE_RADIUS)
            if (t != null && t <= len && t < bestT) {
                bestT = t
                bestPocket = p
            }
        }
        return bestPocket?.let { it to bestT }
    }

    private fun isPathBlocked(start: Vec2, end: Vec2, obstacles: List<CarromCoin>, clearanceR: Float): Boolean {
        val delta = end - start
        val len = delta.length()
        if (len < 1e-5f) return false
        val dir = delta.normalized()
        for (coin in obstacles) {
            val t = rayCircleIntersect(start, dir, coin.pos, clearanceR * 0.96f)
            if (t != null && t > 0.01f && t < len - 0.01f) {
                return true
            }
        }
        return false
    }

    private fun isInsidePlayfield(pt: Vec2, margin: Float): Boolean {
        return pt.x in margin..(1f - margin) && pt.y in margin..(1f - margin)
    }

    private fun clampInsideBoard(pt: Vec2, margin: Float): Vec2 {
        return Vec2(pt.x.coerceIn(margin, 1f - margin), pt.y.coerceIn(margin, 1f - margin))
    }
}
