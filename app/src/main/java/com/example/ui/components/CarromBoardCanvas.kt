package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.engine.CarromPhysicsEngine
import com.example.model.*
import com.example.ui.theme.*
import kotlin.math.*

@Composable
fun CarromBoardCanvas(
    coins: List<CarromCoin>,
    analysis: BoardAnalysisResult,
    aimAngleDeg: Float,
    show360Protractor: Boolean,
    isSimulating: Boolean,
    selectedPlacementTool: CoinType?,
    onAimAngleChange: (Float) -> Unit,
    onCoinMoved: (String, Float, Float) -> Unit,
    onPlaceCoin: (Float, Float, CoinType) -> Unit,
    modifier: Modifier = Modifier
) {
    val currentCoins by rememberUpdatedState(coins)
    val currentTool by rememberUpdatedState(selectedPlacementTool)
    var draggingCoinId by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(RoundedCornerShape(20.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(BoardFrameDark, BoardRailTrim, BoardFrameDark)
                )
            )
            .border(1.5.dp, BorderHairline, RoundedCornerShape(20.dp))
            .padding(10.dp)
            .semantics { contentDescription = "Interactive Carrom Pool analysis board" }
            .testTag("carrom_board_canvas")
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clip(RoundedCornerShape(14.dp))
                .pointerInput(isSimulating) {
                    if (isSimulating) return@pointerInput
                    detectTapGestures { offset ->
                        val nx = (offset.x / size.width).coerceIn(0f, 1f)
                        val ny = (offset.y / size.height).coerceIn(0f, 1f)
                        val tool = currentTool
                        if (tool != null) {
                            onPlaceCoin(nx, ny, tool)
                        } else {
                            val striker = currentCoins.firstOrNull { it.type == CoinType.STRIKER }
                            if (striker != null) {
                                val dir = Vec2(nx - striker.x, ny - striker.y)
                                if (dir.length() > 0.02f) {
                                    onAimAngleChange(CarromPhysicsEngine.dirToAngleDeg(dir))
                                }
                            }
                        }
                    }
                }
                .pointerInput(isSimulating) {
                    if (isSimulating) return@pointerInput
                    detectDragGestures(
                        onDragStart = { start ->
                            val nx = start.x / size.width
                            val ny = start.y / size.height
                            val hit = currentCoins.minByOrNull { hypot(it.x - nx, it.y - ny) }
                            val hitDist = hit?.let { hypot(it.x - nx, it.y - ny) } ?: Float.MAX_VALUE
                            draggingCoinId = if (hit != null && hitDist < 0.068f) hit.id else null
                        },
                        onDragEnd = { draggingCoinId = null },
                        onDragCancel = { draggingCoinId = null },
                        onDrag = { change, _ ->
                            change.consume()
                            val nx = (change.position.x / size.width).coerceIn(0.04f, 0.96f)
                            val ny = (change.position.y / size.height).coerceIn(0.04f, 0.96f)
                            val dragId = draggingCoinId
                            if (dragId != null) {
                                onCoinMoved(dragId, nx, ny)
                            } else {
                                val striker = currentCoins.firstOrNull { it.type == CoinType.STRIKER }
                                if (striker != null) {
                                    val dir = Vec2(nx - striker.x, ny - striker.y)
                                    if (dir.length() > 0.02f) {
                                        onAimAngleChange(CarromPhysicsEngine.dirToAngleDeg(dir))
                                    }
                                }
                            }
                        }
                    )
                }
        ) {
            drawCarromPlayfield(analysis.bestPocket)

            val striker = coins.firstOrNull { it.type == CoinType.STRIKER }
            if (show360Protractor && striker != null && !isSimulating) {
                draw360ProtractorRing(striker, aimAngleDeg)
            }

            if (!isSimulating) {
                drawTrajectoriesAndCollisions(analysis)
            }

            // Draw coins & striker
            for (coin in coins) {
                drawCoin(coin)
            }
        }
    }
}

private fun DrawScope.drawCarromPlayfield(bestPocket: PocketId?) {
    // Dark tactical gaming board surface
    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF1D273B), BoardWoodDark, Color(0xFF101624)),
            center = Offset(size.width / 2f, size.height / 2f),
            radius = size.width * 0.72f
        )
    )

    val w = size.width
    val h = size.height

    // Inner foul/ornamental border
    drawRoundRect(
        color = BoardGridLine.copy(alpha = 0.75f),
        topLeft = Offset(w * 0.03f, h * 0.03f),
        size = Size(w * 0.94f, h * 0.94f),
        cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
        style = Stroke(width = 1.5.dp.toPx())
    )

    // Center Queen ring & compass star motif
    val center = Offset(w * 0.5f, h * 0.5f)
    drawCircle(
        color = QueenCrimson.copy(alpha = 0.25f),
        radius = w * CarromConstants.COIN_RADIUS * 1.1f,
        center = center
    )
    drawCircle(
        color = ChampionshipGold.copy(alpha = 0.30f),
        radius = w * CarromConstants.CENTER_CIRCLE_RADIUS,
        center = center,
        style = Stroke(width = 1.6.dp.toPx())
    )

    // 4 Corner diagonal arrow lines toward pockets (classic Carrom Pool markings)
    val arrowPairs = listOf(
        Offset(w * 0.22f, h * 0.22f) to Offset(w * 0.115f, h * 0.115f),
        Offset(w * 0.78f, h * 0.22f) to Offset(w * 0.885f, h * 0.115f),
        Offset(w * 0.22f, h * 0.78f) to Offset(w * 0.115f, h * 0.885f),
        Offset(w * 0.78f, h * 0.78f) to Offset(w * 0.885f, h * 0.885f)
    )
    for ((a, b) in arrowPairs) {
        drawLine(
            color = BoardGridLine,
            start = a,
            end = b,
            strokeWidth = 1.5.dp.toPx()
        )
    }

    // 4 Baselines (bottom active baseline highlighted)
    val bMin = w * CarromConstants.BASELINE_MIN_X
    val bMax = w * CarromConstants.BASELINE_MAX_X
    val bY = h * CarromConstants.BASELINE_Y
    val topBY = h * (1f - CarromConstants.BASELINE_Y)

    // Top, left, right subtle baselines
    drawLine(BoardGridLine, Offset(bMin, topBY), Offset(bMax, topBY), strokeWidth = 1.5.dp.toPx())
    drawLine(BoardGridLine, Offset(w * 0.175f, h * 0.175f), Offset(w * 0.175f, h * 0.825f), strokeWidth = 1.2.dp.toPx())
    drawLine(BoardGridLine, Offset(w * 0.825f, h * 0.175f), Offset(w * 0.825f, h * 0.825f), strokeWidth = 1.2.dp.toPx())

    // Active bottom striker baseline
    drawLine(
        color = ElectricCyan.copy(alpha = 0.55f),
        start = Offset(bMin, bY),
        end = Offset(bMax, bY),
        strokeWidth = 2.5.dp.toPx(),
        cap = StrokeCap.Round
    )
    val endCircleR = w * 0.022f
    for (pt in listOf(Offset(bMin, bY), Offset(bMax, bY), Offset(bMin, topBY), Offset(bMax, topBY))) {
        drawCircle(color = QueenCrimson.copy(alpha = 0.65f), radius = endCircleR, center = pt)
        drawCircle(color = ChampionshipGold.copy(alpha = 0.75f), radius = endCircleR, center = pt, style = Stroke(1.3.dp.toPx()))
    }

    // 4 Corner Pockets + Best Pocket Highlight
    for (pocket in PocketId.entries) {
        val pCenter = Offset(w * pocket.x, h * pocket.y)
        val pRadius = w * CarromConstants.POCKET_RADIUS
        if (pocket == bestPocket) {
            drawCircle(
                color = ChampionshipGold.copy(alpha = 0.25f),
                radius = pRadius * 1.38f,
                center = pCenter
            )
            drawCircle(
                color = ChampionshipGold,
                radius = pRadius * 1.18f,
                center = pCenter,
                style = Stroke(width = 2.5.dp.toPx())
            )
        }
        drawCircle(color = PocketVoid, radius = pRadius, center = pCenter)
        drawCircle(
            color = if (pocket == bestPocket) ChampionshipGold else BorderHairline,
            radius = pRadius,
            center = pCenter,
            style = Stroke(width = 1.8.dp.toPx())
        )
    }
}

private fun DrawScope.draw360ProtractorRing(striker: CarromCoin, aimAngleDeg: Float) {
    val cx = striker.x * size.width
    val cy = striker.y * size.height
    val center = Offset(cx, cy)
    val ringRadius = size.width * 0.135f

    drawCircle(
        color = ElectricCyan.copy(alpha = 0.22f),
        radius = ringRadius,
        center = center,
        style = Stroke(width = 1.4.dp.toPx())
    )

    for (deg in 0 until 360 step 15) {
        val rad = Math.toRadians(deg.toDouble())
        val isMajor = deg % 45 == 0
        val inner = ringRadius * if (isMajor) 0.84f else 0.91f
        val outer = ringRadius * if (isMajor) 1.07f else 1.02f
        val sinA = sin(rad).toFloat()
        val cosA = -cos(rad).toFloat()
        drawLine(
            color = ElectricCyan.copy(alpha = if (isMajor) 0.60f else 0.28f),
            start = Offset(cx + sinA * inner, cy + cosA * inner),
            end = Offset(cx + sinA * outer, cy + cosA * outer),
            strokeWidth = if (isMajor) 1.8.dp.toPx() else 1.dp.toPx()
        )
    }

    // Active angle indicator dot on 360° ring
    val dir = CarromPhysicsEngine.angleDegToDir(aimAngleDeg)
    val markerPos = Offset(cx + dir.x * ringRadius, cy + dir.y * ringRadius)
    drawCircle(color = ElectricCyan, radius = 4.5.dp.toPx(), center = markerPos)
}

private fun DrawScope.drawTrajectoriesAndCollisions(analysis: BoardAnalysisResult) {
    val w = size.width
    val h = size.height
    val dashPrimary = PathEffect.dashPathEffect(floatArrayOf(14f, 8f), 0f)
    val dashSecondary = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

    for (seg in analysis.activeSegments) {
        val p1 = Offset(seg.start.x * w, seg.start.y * h)
        val p2 = Offset(seg.end.x * w, seg.end.y * h)
        when (seg.kind) {
            TrajectoryKind.STRIKER_PRIMARY -> {
                drawLine(
                    color = ElectricCyan.copy(alpha = 0.25f),
                    start = p1,
                    end = p2,
                    strokeWidth = 7.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = ElectricCyan,
                    start = p1,
                    end = p2,
                    strokeWidth = 2.6.dp.toPx(),
                    pathEffect = dashPrimary,
                    cap = StrokeCap.Round
                )
            }
            TrajectoryKind.STRIKER_DEFLECT -> {
                drawLine(
                    color = ElectricCyan.copy(alpha = 0.50f),
                    start = p1,
                    end = p2,
                    strokeWidth = 1.8.dp.toPx(),
                    pathEffect = dashSecondary,
                    cap = StrokeCap.Round
                )
            }
            TrajectoryKind.COIN_PRIMARY -> {
                drawLine(
                    color = EmeraldLock.copy(alpha = 0.26f),
                    start = p1,
                    end = p2,
                    strokeWidth = 7.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = EmeraldLock,
                    start = p1,
                    end = p2,
                    strokeWidth = 2.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            TrajectoryKind.COIN_SECONDARY -> {
                drawLine(
                    color = VioletCombo,
                    start = p1,
                    end = p2,
                    strokeWidth = 2.4.dp.toPx(),
                    pathEffect = dashSecondary,
                    cap = StrokeCap.Round
                )
            }
            TrajectoryKind.REBOUND_PATH -> {
                drawLine(
                    color = ChampionshipGold,
                    start = p1,
                    end = p2,
                    strokeWidth = 2.4.dp.toPx(),
                    pathEffect = dashPrimary,
                    cap = StrokeCap.Round
                )
                drawCircle(color = ChampionshipGold, radius = 4.dp.toPx(), center = p1)
            }
            TrajectoryKind.OBSTRUCTION -> {
                drawLine(
                    color = QueenCrimson,
                    start = p1,
                    end = p2,
                    strokeWidth = 2.6.dp.toPx(),
                    pathEffect = dashPrimary,
                    cap = StrokeCap.Round
                )
            }
        }
    }

    // Ghost ball at primary impact
    analysis.activeGhostBall?.let { ghost ->
        val gp = Offset(ghost.x * w, ghost.y * h)
        val sr = w * CarromConstants.STRIKER_RADIUS
        drawCircle(
            color = ElectricCyan.copy(alpha = 0.14f),
            radius = sr,
            center = gp
        )
        drawCircle(
            color = ElectricCyan.copy(alpha = 0.85f),
            radius = sr,
            center = gp,
            style = Stroke(width = 1.6.dp.toPx(), pathEffect = dashSecondary)
        )
    }

    // Collision markers
    for (col in analysis.collisions) {
        val cp = Offset(col.point.x * w, col.point.y * h)
        val colColor = if (col.isObstruction) QueenCrimson else ChampionshipGold
        drawCircle(color = colColor.copy(alpha = 0.28f), radius = 10.dp.toPx(), center = cp)
        drawCircle(color = colColor, radius = 4.dp.toPx(), center = cp)
    }
}

private fun DrawScope.drawCoin(coin: CarromCoin) {
    val w = size.width
    val h = size.height
    val center = Offset(coin.x * w, coin.y * h)
    val radius = w * if (coin.type == CoinType.STRIKER) {
        CarromConstants.STRIKER_RADIUS
    } else {
        CarromConstants.COIN_RADIUS
    }

    // Subtle drop shadow
    drawCircle(
        color = Color.Black.copy(alpha = 0.45f),
        radius = radius * 1.04f,
        center = Offset(center.x + 2f, center.y + 3f)
    )

    when (coin.type) {
        CoinType.WHITE -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFFBF0), Color(0xFFDAD2BE)),
                    center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f),
                    radius = radius * 1.2f
                ),
                radius = radius,
                center = center
            )
            drawCircle(
                color = Color(0xFF9C9178),
                radius = radius * 0.64f,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
        CoinType.BLACK -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFF3E4656), Color(0xFF151922)),
                    center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f),
                    radius = radius * 1.2f
                ),
                radius = radius,
                center = center
            )
            drawCircle(
                color = Color(0xFF5D6A82),
                radius = radius * 0.62f,
                center = center,
                style = Stroke(width = 1.2.dp.toPx())
            )
        }
        CoinType.QUEEN -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFF5983), QueenCrimson, Color(0xFF9E1136)),
                    center = Offset(center.x - radius * 0.25f, center.y - radius * 0.25f),
                    radius = radius * 1.2f
                ),
                radius = radius,
                center = center
            )
            drawCircle(
                color = ChampionshipGold.copy(alpha = 0.85f),
                radius = radius * 0.56f,
                center = center,
                style = Stroke(width = 1.4.dp.toPx())
            )
        }
        CoinType.STRIKER -> {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFFFFF), Color(0xFFBDF7FF), ElectricCyan),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
            drawCircle(
                color = ChampionshipGold,
                radius = radius * 0.58f,
                center = center,
                style = Stroke(width = 2.dp.toPx())
            )
            drawCircle(
                color = ObsidianBg,
                radius = radius * 0.24f,
                center = center
            )
        }
    }
}
