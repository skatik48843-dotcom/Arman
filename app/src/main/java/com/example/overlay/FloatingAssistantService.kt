package com.example.overlay

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.SettingsRepository
import com.example.engine.CarromPhysicsEngine
import com.example.vision.BoardVisionAnalyzer
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.collectLatest
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Low-latency Floating Shot Assistant Service that remains visible over Carrom Pool by Miniclip.
 * Features:
 * - Draggable floating HUD pill with smooth WindowManager positioning
 * - Settings icon opening an inline quick-settings panel (opacity, 360° guide, bank lines, touch lock)
 * - Hardware-accelerated transparent aim/rebound guide canvas
 * - Optional user-approved MediaProjection one-tap screen snapshot analysis
 */
class FloatingAssistantService : Service() {

    companion object {
        const val ACTION_START = "com.example.overlay.START"
        const val ACTION_STOP = "com.example.overlay.STOP"
        const val ACTION_ENABLE_PROJECTION = "com.example.overlay.ENABLE_PROJECTION"
        private const val CHANNEL_ID = "carrom_overlay_channel"
        private const val NOTIF_ID = 4091
    }

    private lateinit var windowManager: WindowManager
    private lateinit var settingsRepository: SettingsRepository
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private var guideView: FloatingGuideCanvasView? = null
    private var guideLayoutParams: WindowManager.LayoutParams? = null

    private var hudRootView: FrameLayout? = null
    private var hudLayoutParams: WindowManager.LayoutParams? = null

    private var collapsedBubble: LinearLayout? = null
    private var expandedPanel: LinearLayout? = null
    private var settingsDrawer: LinearLayout? = null
    private var telemetryLabel: TextView? = null
    private var statusLabel: TextView? = null

    private var mediaProjection: MediaProjection? = null
    private var lastTouchPassThrough: Boolean? = null

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        settingsRepository = SettingsRepository(applicationContext)
        createNotificationChannel()
        startForegroundSafely(withMediaProjection = false)
        setupGuideLayer()
        setupFloatingHud()
        observeState()
        OverlayStateBridge.updateState { it.copy(isServiceRunning = true) }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_ENABLE_PROJECTION -> {
                attachMediaProjectionIfReady()
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        mediaProjection?.stop()
        mediaProjection = null
        guideView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        hudRootView?.let { runCatching { windowManager.removeViewImmediate(it) } }
        guideView = null
        hudRootView = null
        OverlayStateBridge.updateState {
            it.copy(isServiceRunning = false, hasMediaProjection = false)
        }
    }

    private fun startForegroundSafely(withMediaProjection: Boolean) {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val type = if (withMediaProjection) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            } else {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            }
            startForeground(NOTIF_ID, notification, type)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FloatingAssistantService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_overlay_crosshair)
            .setContentTitle(getString(R.string.overlay_notif_title))
            .setContentText(getString(R.string.overlay_notif_text))
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openAppIntent)
            .addAction(0, getString(R.string.overlay_notif_stop), stopIntent)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.overlay_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.overlay_channel_desc)
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun overlayWindowType(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
    }

    private fun setupGuideLayer() {
        val canvasView = FloatingGuideCanvasView(this) { newAngle ->
            OverlayStateBridge.updateState { it.copy(aimAngleDeg = newAngle) }
        }

        val flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            overlayWindowType(),
            flags,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }

        guideView = canvasView
        guideLayoutParams = params
        windowManager.addView(canvasView, params)
    }

    private fun setupFloatingHud() {
        val root = FrameLayout(this).apply {
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayWindowType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(16)
            y = dp(140)
        }

        // 1) Compact Draggable Bubble with Settings & Quick Expand
        val bubble = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#E6101624"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.parseColor("#CC00F0FF"))
            }
        }

        val crosshairIcon = ImageView(this).apply {
            setImageResource(R.drawable.ic_overlay_crosshair)
            contentDescription = getString(R.string.app_name)
            layoutParams = LinearLayout.LayoutParams(dp(22), dp(22)).apply {
                marginEnd = dp(6)
            }
        }

        val bubbleTitle = TextView(this).apply {
            text = "CP ASSIST"
            setTextColor(Color.parseColor("#F3F7FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
        }

        val bubbleSettingsBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_manage)
            setColorFilter(Color.parseColor("#00F0FF"))
            background = null
            contentDescription = getString(R.string.cd_overlay_settings)
            setPadding(dp(8), dp(4), dp(2), dp(4))
            setOnClickListener {
                OverlayStateBridge.updateState {
                    it.copy(isExpandedPanel = true, isSettingsDrawerOpen = true)
                }
            }
        }

        bubble.addView(crosshairIcon)
        bubble.addView(bubbleTitle)
        bubble.addView(bubbleSettingsBtn)

        // Attach smooth drag + tap handler to bubble
        attachDragTouchListener(bubble, params, root) {
            OverlayStateBridge.updateState { it.copy(isExpandedPanel = true) }
        }

        // 2) Expanded Floating Shot Assistant Panel
        val panel = buildExpandedPanel(params, root)

        root.addView(bubble)
        root.addView(panel)

        collapsedBubble = bubble
        expandedPanel = panel
        hudRootView = root
        hudLayoutParams = params

        windowManager.addView(root, params)
    }

    private fun buildExpandedPanel(
        params: WindowManager.LayoutParams,
        root: FrameLayout
    ): LinearLayout {
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(12), dp(10), dp(12), dp(12))
            layoutParams = FrameLayout.LayoutParams(dp(268), FrameLayout.LayoutParams.WRAP_CONTENT)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#F00C111E"))
                cornerRadius = dp(18).toFloat()
                setStroke(dp(1), Color.parseColor("#AA00F0FF"))
            }
        }

        // Header bar (Draggable + Settings Icon + Minimize + Close)
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(6))
        }

        val titleView = TextView(this).apply {
            text = "CARROM HUD"
            setTextColor(Color.parseColor("#00F0FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        val settingsIconBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_manage)
            setColorFilter(Color.parseColor("#FFB800"))
            background = null
            contentDescription = getString(R.string.cd_overlay_settings)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            setOnClickListener {
                OverlayStateBridge.updateState {
                    it.copy(isSettingsDrawerOpen = !it.isSettingsDrawerOpen)
                }
            }
        }

        val minimizeBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.arrow_up_float)
            setColorFilter(Color.parseColor("#9FB0CC"))
            background = null
            contentDescription = "Minimize overlay"
            setPadding(dp(8), dp(6), dp(8), dp(6))
            setOnClickListener {
                OverlayStateBridge.updateState {
                    it.copy(isExpandedPanel = false, isSettingsDrawerOpen = false)
                }
            }
        }

        val closeBtn = ImageButton(this).apply {
            setImageResource(android.R.drawable.ic_menu_close_clear_cancel)
            setColorFilter(Color.parseColor("#FF3366"))
            background = null
            contentDescription = "Close floating assistant"
            setPadding(dp(6), dp(6), dp(2), dp(6))
            setOnClickListener { stopSelf() }
        }

        header.addView(titleView)
        header.addView(settingsIconBtn)
        header.addView(minimizeBtn)
        header.addView(closeBtn)
        attachDragTouchListener(header, params, root) {}

        // Telemetry Summary
        val telemetry = TextView(this).apply {
            text = "AIM 342° • PWR 64% • POCKET TR"
            setTextColor(Color.parseColor("#F3F7FF"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, dp(2), 0, dp(6))
        }
        telemetryLabel = telemetry

        val status = TextView(this).apply {
            text = "Miniclip Carrom Pool Guide Active"
            setTextColor(Color.parseColor("#9FB0CC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, 0, 0, dp(8))
        }
        statusLabel = status

        // Primary Row: One-Tap Analyze + Fine 360° Step
        val actionRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }

        val analyzeBtn = createPillButton("ONE-TAP ANALYZE", "#00F0FF", "#080B12") {
            performOneTapOverlayAnalysis()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 1.4f).apply { marginEnd = dp(6) }
        }

        val angleMinusBtn = createPillButton("-2°", "#202C45", "#F3F7FF") {
            adjustAimAngle(-2f)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 0.6f).apply { marginEnd = dp(4) }
        }

        val anglePlusBtn = createPillButton("+2°", "#202C45", "#F3F7FF") {
            adjustAimAngle(+2f)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(36), 0.6f)
        }

        actionRow.addView(analyzeBtn)
        actionRow.addView(angleMinusBtn)
        actionRow.addView(anglePlusBtn)

        // Quick Toggles Row: Guide Visibility + Touch Lock
        val quickRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }

        val toggleGuideBtn = createPillButton("Guide ON/OFF", "#172033", "#22E58A") {
            OverlayStateBridge.updateState { it.copy(isGuideVisible = !it.isGuideVisible) }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f).apply { marginEnd = dp(6) }
        }

        val touchLockBtn = createPillButton("Pass-Through", "#172033", "#FFB800") {
            serviceScope.launch {
                settingsRepository.updatePreferences { it.copy(touchPassThrough = !it.touchPassThrough) }
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, dp(34), 1f)
        }

        quickRow.addView(toggleGuideBtn)
        quickRow.addView(touchLockBtn)

        // Inline Quick Settings Drawer (toggled by Settings gear icon)
        val drawer = buildSettingsDrawer()
        settingsDrawer = drawer

        panel.addView(header)
        panel.addView(telemetry)
        panel.addView(status)
        panel.addView(actionRow)
        panel.addView(quickRow)
        panel.addView(drawer)

        return panel
    }

    private fun buildSettingsDrawer(): LinearLayout {
        val drawer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(10), dp(10), dp(8))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#172033"))
                cornerRadius = dp(12).toFloat()
            }
        }

        val drawerHeader = TextView(this).apply {
            text = "OVERLAY SETTINGS"
            setTextColor(Color.parseColor("#FFB800"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, dp(6))
        }
        drawer.addView(drawerHeader)

        val opacityLabel = TextView(this).apply {
            text = "Line Opacity"
            setTextColor(Color.parseColor("#9FB0CC"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
        }
        val opacitySeek = SeekBar(this).apply {
            max = 80
            progress = 68
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (fromUser) {
                        val alpha = 0.2f + (progress / 100f)
                        serviceScope.launch {
                            settingsRepository.updatePreferences { it.copy(overlayAlpha = alpha) }
                        }
                    }
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        drawer.addView(opacityLabel)
        drawer.addView(opacitySeek)

        val bankSwitch = Switch(this).apply {
            text = "Rebound & Bank Lines"
            setTextColor(Color.parseColor("#F3F7FF"))
            isChecked = OverlayStateBridge.preferences.value.showBankLines
            setOnCheckedChangeListener { _, checked ->
                serviceScope.launch {
                    settingsRepository.updatePreferences { it.copy(showBankLines = checked) }
                }
            }
        }
        drawer.addView(bankSwitch)

        val ringSwitch = Switch(this).apply {
            text = "360° Protractor Ring"
            setTextColor(Color.parseColor("#F3F7FF"))
            isChecked = OverlayStateBridge.preferences.value.show360Guide
            setOnCheckedChangeListener { _, checked ->
                serviceScope.launch {
                    settingsRepository.updatePreferences { it.copy(show360Guide = checked) }
                }
            }
        }
        drawer.addView(ringSwitch)

        val openFullSettingsBtn = createPillButton("Open Full App Lab", "#202C45", "#00F0FF") {
            val intent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
            startActivity(intent)
        }.apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(34)
            ).apply { topMargin = dp(6) }
        }
        drawer.addView(openFullSettingsBtn)

        return drawer
    }

    private fun createPillButton(label: String, bgHex: String, fgHex: String, onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor(fgHex))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = GradientDrawable().apply {
                setColor(Color.parseColor(bgHex))
                cornerRadius = dp(10).toFloat()
            }
            setOnClickListener { onClick() }
        }
    }

    private fun attachDragTouchListener(
        target: View,
        params: WindowManager.LayoutParams,
        root: View,
        onTap: () -> Unit
    ) {
        var initialX = 0
        var initialY = 0
        var touchStartX = 0f
        var touchStartY = 0f
        var moved = false

        target.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchStartX = event.rawX
                    touchStartY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchStartX).roundToInt()
                    val dy = (event.rawY - touchStartY).roundToInt()
                    if (abs(dx) > 8 || abs(dy) > 8) moved = true
                    if (moved) {
                        params.x = initialX + dx
                        params.y = initialY + dy
                        runCatching { windowManager.updateViewLayout(root, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) onTap()
                    true
                }
                else -> false
            }
        }
    }

    private fun adjustAimAngle(delta: Float) {
        OverlayStateBridge.updateState { st ->
            var next = (st.aimAngleDeg + delta) % 360f
            if (next < 0f) next += 360f
            st.copy(aimAngleDeg = next)
        }
    }

    private fun attachMediaProjectionIfReady() {
        val code = OverlayStateBridge.mediaProjectionResultCode ?: return
        val data = OverlayStateBridge.mediaProjectionData ?: return
        if (code != Activity.RESULT_OK) return

        startForegroundSafely(withMediaProjection = true)
        val mpm = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjection?.stop()
        mediaProjection = mpm.getMediaProjection(code, data)?.apply {
            registerCallback(object : MediaProjection.Callback() {
                override fun onStop() {
                    mediaProjection = null
                    OverlayStateBridge.updateState {
                        it.copy(hasMediaProjection = false, lastOneTapStatus = "Screen capture stopped")
                    }
                }
            }, Handler(Looper.getMainLooper()))
        }
        OverlayStateBridge.updateState {
            it.copy(
                hasMediaProjection = mediaProjection != null,
                lastOneTapStatus = "Live screen snapshot ready"
            )
        }
    }

    private fun performOneTapOverlayAnalysis() {
        val projection = mediaProjection
        if (projection == null) {
            // Immediate geometry calculation for current guide angle when screen projection isn't active
            val angle = OverlayStateBridge.state.value.aimAngleDeg
            val presetCoins = CarromPhysicsEngine.createPresetCoins(com.example.model.BoardPreset.MIDGAME_TACTICAL)
            val result = CarromPhysicsEngine.analyzeBoard(presetCoins, angle)
            OverlayStateBridge.updateState {
                it.copy(
                    recommendedPowerPct = result.recommendedPowerPct,
                    cutAngleDeg = result.activeCutAngleDeg,
                    bestPocketLabel = result.bestPocket?.shortLabel ?: "TR",
                    lastOneTapStatus = "Geometry updated (${result.recommendedPowerPct}% pwr). Enable Screen Capture in app for live scan."
                )
            }
            return
        }

        OverlayStateBridge.updateState { it.copy(lastOneTapStatus = "Capturing frame...") }
        val dm = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
        val metrics = resources.displayMetrics
        val width = (metrics.widthPixels / 2).coerceAtLeast(360)
        val height = (metrics.heightPixels / 2).coerceAtLeast(640)
        val density = metrics.densityDpi

        val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        var virtualDisplay: VirtualDisplay? = null
        val handler = Handler(Looper.getMainLooper())

        reader.setOnImageAvailableListener({ imgReader ->
            val image = imgReader.acquireLatestImage() ?: return@setOnImageAvailableListener
            try {
                val plane = image.planes[0]
                val rowStride = plane.rowStride
                val pixelStride = plane.pixelStride
                val rowPadding = rowStride - pixelStride * width
                val rawBmp = Bitmap.createBitmap(
                    width + rowPadding / pixelStride,
                    height,
                    Bitmap.Config.ARGB_8888
                )
                rawBmp.copyPixelsFromBuffer(plane.buffer)
                val cropped = Bitmap.createBitmap(rawBmp, 0, 0, width, height)
                rawBmp.recycle()

                serviceScope.launch(Dispatchers.Default) {
                    val scan = BoardVisionAnalyzer.analyzeBitmap(cropped)
                    cropped.recycle()
                    val analysis = CarromPhysicsEngine.analyzeBoard(
                        coins = scan.coins,
                        aimAngleDeg = scan.detectedAimAngleDeg,
                        detectedAimAngleOverride = scan.detectedAimAngleDeg,
                        aimConfidencePct = scan.aimConfidencePct
                    )
                    withContext(Dispatchers.Main) {
                        OverlayStateBridge.updateState {
                            it.copy(
                                aimAngleDeg = scan.detectedAimAngleDeg,
                                recommendedPowerPct = analysis.recommendedPowerPct,
                                cutAngleDeg = analysis.activeCutAngleDeg,
                                bestPocketLabel = analysis.bestPocket?.shortLabel ?: "--",
                                queenAdvice = analysis.queenPrediction.tacticalAdvice,
                                lastOneTapStatus = "Scan OK: ${scan.coins.size - 1} coins • ${scan.aimConfidencePct}% aim lock"
                            )
                        }
                    }
                }
            } finally {
                image.close()
                virtualDisplay?.release()
                reader.close()
            }
        }, handler)

        virtualDisplay = projection.createVirtualDisplay(
            "CarromShotOneTap",
            width,
            height,
            density,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )
    }

    private fun observeState() {
        serviceScope.launch {
            settingsRepository.preferencesFlow.collectLatest { prefs ->
                OverlayStateBridge.updatePreferences(prefs)
                applyOverlayWindowFlags(prefs.touchPassThrough)
                val st = OverlayStateBridge.state.value
                guideView?.updateGuide(st.aimAngleDeg, prefs)
            }
        }
        serviceScope.launch {
            OverlayStateBridge.state.collectLatest { st ->
                val prefs = OverlayStateBridge.preferences.value
                guideView?.visibility = if (st.isGuideVisible) View.VISIBLE else View.GONE
                guideView?.updateGuide(st.aimAngleDeg, prefs)

                collapsedBubble?.visibility = if (st.isExpandedPanel) View.GONE else View.VISIBLE
                expandedPanel?.visibility = if (st.isExpandedPanel) View.VISIBLE else View.GONE
                settingsDrawer?.visibility = if (st.isSettingsDrawerOpen) View.VISIBLE else View.GONE

                telemetryLabel?.text =
                    "AIM ${st.aimAngleDeg.roundToInt()}° • PWR ${st.recommendedPowerPct}% • POCKET ${st.bestPocketLabel}"
                statusLabel?.text = st.lastOneTapStatus
            }
        }
    }

    private fun applyOverlayWindowFlags(touchPassThrough: Boolean) {
        if (lastTouchPassThrough == touchPassThrough) return
        lastTouchPassThrough = touchPassThrough
        val gv = guideView ?: return
        val params = guideLayoutParams ?: return
        params.flags = if (touchPassThrough) {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        } else {
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        }
        runCatching { windowManager.updateViewLayout(gv, params) }
    }

    private fun dp(value: Int): Int {
        return TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            resources.displayMetrics
        ).roundToInt()
    }
}
