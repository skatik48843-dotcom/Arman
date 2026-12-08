package com.example.overlay

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.View
import com.example.engine.CarromPhysicsEngine
import com.example.model.OverlayPreferences
import kotlin.math.*

/**
 * Ultra-lightweight, zero-allocation-per-frame Canvas View for the floating 360° Aim & Rebound Guide.
 * Optimized for low-latency performance during active Carrom Pool by Miniclip gaming sessions.
 */
class FloatingGuideCanvasView(
    context: Context,
    private val onAngleChanged: (Float) -> Unit
) : View(context) {

    private var aimAngleDeg: Float = 342f
    private var prefs: OverlayPreferences = OverlayPreferences()
    private var strikerNormX: Float = 0.50f
    private var strikerNormY: Float = 0.80f

    // Pre-allocated Paints (zero GC churn in onDraw)
    private val framePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3f
        color = Color.argb(145, 0, 240, 255)
    }

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f
        color = Color.argb(65, 255, 255, 255)
    }

    private val aimRayPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(235, 0, 240, 255)
        pathEffect = DashPathEffect(floatArrayOf(18f, 10f), 0f)
    }

    private val reboundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 3.5f
        strokeCap = Paint.Cap.ROUND
        color = Color.argb(220, 255, 184, 0)
        pathEffect = DashPathEffect(floatArrayOf(12f, 10f), 0f)
    }

    private val protractorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2.2f
        color = Color.argb(130, 0, 240, 255)
    }

    private val strikerRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 4f
        color = Color.argb(230, 34, 229, 138)
    }

    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(245, 0, 240, 255)
        textSize = 30f
        typeface = Typeface.MONOSPACE
        isFakeBoldText = true
    }

    private val boardRect = RectF()

    init {
        setLayerType(LAYER_TYPE_HARDWARE, null)
    }

    fun updateGuide(angleDeg: Float, preferences: OverlayPreferences) {
        aimAngleDeg = angleDeg
        prefs = preferences
        val alphaInt = (preferences.overlayAlpha.coerceIn(0.2f, 1f) * 255).toInt()
        aimRayPaint.alpha = alphaInt
        reboundPaint.alpha = (alphaInt * 0.9f).toInt()
        framePaint.alpha = (alphaInt * 0.65f).toInt()
        protractorPaint.alpha = (alphaInt * 0.6f).toInt()
        invalidate()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (prefs.touchPassThrough) return false
        computeBoardRect()
        val bx = event.x
        val by = event.y

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                val sx = boardRect.left + strikerNormX * boardRect.width()
                val sy = boardRect.top + strikerNormY * boardRect.height()

                // If touching near baseline, slide striker horizontally; otherwise rotate 360° aim angle
                if (abs(by - sy) < boardRect.height() * 0.11f &&
                    bx in boardRect.left..boardRect.right &&
                    event.actionMasked == MotionEvent.ACTION_MOVE &&
                    hypot(bx - sx, by - sy) < boardRect.width() * 0.16f
                ) {
                    strikerNormX = ((bx - boardRect.left) / boardRect.width()).coerceIn(0.18f, 0.82f)
                } else {
                    val dx = bx - sx
                    val dy = by - sy
                    if (hypot(dx, dy) > 12f) {
                        var deg = Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())).toFloat()
                        if (deg < 0f) deg += 360f
                        aimAngleDeg = deg
                        onAngleChanged(deg)
                    }
                }
                invalidate()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun computeBoardRect() {
        val side = min(width, height) * 0.86f * prefs.guideScale.coerceIn(0.75f, 1.12f)
        val left = (width - side) / 2f
        val top = (height - side) * 0.48f
        boardRect.set(left, top, left + side, top + side)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width == 0 || height == 0) return
        computeBoardRect()

        // Outer calibrated board alignment frame
        canvas.drawRoundRect(boardRect, 24f, 24f, framePaint)

        // Corner pocket target markers
        val pocketInset = boardRect.width() * 0.056f
        val pRadius = boardRect.width() * 0.052f
        canvas.drawCircle(boardRect.left + pocketInset, boardRect.top + pocketInset, pRadius, gridPaint)
        canvas.drawCircle(boardRect.right - pocketInset, boardRect.top + pocketInset, pRadius, gridPaint)
        canvas.drawCircle(boardRect.left + pocketInset, boardRect.bottom - pocketInset, pRadius, gridPaint)
        canvas.drawCircle(boardRect.right - pocketInset, boardRect.bottom - pocketInset, pRadius, gridPaint)

        // Striker center in screen space
        val sx = boardRect.left + strikerNormX * boardRect.width()
        val sy = boardRect.top + strikerNormY * boardRect.height()
        val strikerR = boardRect.width() * 0.038f
        canvas.drawCircle(sx, sy, strikerR, strikerRingPaint)

        // 360° Aim Guide Protractor ring + cardinal ticks
        if (prefs.show360Guide) {
            val ringR = boardRect.width() * 0.14f
            canvas.drawCircle(sx, sy, ringR, protractorPaint)
            for (deg in 0 until 360 step 30) {
                val rad = Math.toRadians(deg.toDouble())
                val sinA = sin(rad).toFloat()
                val cosA = -cos(rad).toFloat()
                val inner = ringR * 0.86f
                val outer = ringR * 1.06f
                canvas.drawLine(
                    sx + sinA * inner,
                    sy + cosA * inner,
                    sx + sinA * outer,
                    sy + cosA * outer,
                    protractorPaint
                )
            }
        }

        // Primary Aim Ray + Rebound Cushion Reflections (up to 2 rebounds)
        var curX = strikerNormX
        var curY = strikerNormY
        var dir = CarromPhysicsEngine.angleDegToDir(aimAngleDeg)
        val maxBounces = if (prefs.showBankLines) 2 else 0

        for (bounce in 0..maxBounces) {
            val margin = 0.036f
            var tMin = Float.MAX_VALUE
            var hitVertical = true

            if (dir.x > 1e-5f) {
                val t = (1f - margin - curX) / dir.x
                if (t > 0f && t < tMin) { tMin = t; hitVertical = true }
            } else if (dir.x < -1e-5f) {
                val t = (margin - curX) / dir.x
                if (t > 0f && t < tMin) { tMin = t; hitVertical = true }
            }
            if (dir.y > 1e-5f) {
                val t = (1f - margin - curY) / dir.y
                if (t > 0f && t < tMin) { tMin = t; hitVertical = false }
            } else if (dir.y < -1e-5f) {
                val t = (margin - curY) / dir.y
                if (t > 0f && t < tMin) { tMin = t; hitVertical = false }
            }

            val nextX = (curX + dir.x * tMin).coerceIn(margin, 1f - margin)
            val nextY = (curY + dir.y * tMin).coerceIn(margin, 1f - margin)

            val p1x = boardRect.left + curX * boardRect.width()
            val p1y = boardRect.top + curY * boardRect.height()
            val p2x = boardRect.left + nextX * boardRect.width()
            val p2y = boardRect.top + nextY * boardRect.height()

            canvas.drawLine(p1x, p1y, p2x, p2y, if (bounce == 0) aimRayPaint else reboundPaint)

            if (bounce < maxBounces) {
                canvas.drawCircle(p2x, p2y, 7f, reboundPaint)
            }

            curX = nextX
            curY = nextY
            dir = if (hitVertical) dir.copy(x = -dir.x) else dir.copy(y = -dir.y)
        }

        // Angle telemetry readout near striker
        canvas.drawText("${aimAngleDeg.roundToInt()}°", sx + 48f, sy - 44f, labelPaint)
    }
}
