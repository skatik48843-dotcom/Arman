package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.overlay.FloatingAssistantService
import com.example.overlay.OverlayStateBridge
import com.example.ui.components.ApkBuildGuideDialog
import com.example.ui.screens.FloatingHudScreen
import com.example.ui.screens.ScreenScanScreen
import com.example.ui.screens.ShotLabScreen
import com.example.ui.theme.*
import com.example.viewmodel.CarromViewModel
import com.example.viewmodel.MainTab

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            CarromShotAssistantTheme {
                CarromAssistantApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CarromAssistantApp(viewModel: CarromViewModel = viewModel()) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    val overlayRuntime by viewModel.overlayRuntime.collectAsStateWithLifecycle()

    var canDrawOverlays by remember { mutableStateOf(Settings.canDrawOverlays(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                canDrawOverlays = Settings.canDrawOverlays(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {
            startOrStopOverlayService(context, currentlyRunning = false)
        }
    )

    val overlaySettingsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = {
            canDrawOverlays = Settings.canDrawOverlays(context)
        }
    )

    val mediaProjectionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult(),
        onResult = { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                OverlayStateBridge.mediaProjectionResultCode = result.resultCode
                OverlayStateBridge.mediaProjectionData = result.data
                if (Settings.canDrawOverlays(context)) {
                    val svcIntent = Intent(context, FloatingAssistantService::class.java).apply {
                        action = FloatingAssistantService.ACTION_ENABLE_PROJECTION
                    }
                    ContextCompat.startForegroundService(context, svcIntent)
                }
            }
        }
    )

    fun launchProjectionRequest() {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(mpm.createScreenCaptureIntent())
    }

    fun launchOverlayPermission() {
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:${context.packageName}")
        )
        overlaySettingsLauncher.launch(intent)
    }

    fun toggleOverlayService() {
        if (!Settings.canDrawOverlays(context)) {
            launchOverlayPermission()
            return
        }
        if (overlayRuntime.isServiceRunning) {
            startOrStopOverlayService(context, currentlyRunning = true)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            startOrStopOverlayService(context, currentlyRunning = false)
        }
    }

    if (uiState.activeTab != MainTab.BOARD_LAB) {
        BackHandler {
            viewModel.selectTab(MainTab.BOARD_LAB)
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        containerColor = ObsidianBg,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SlateSurface,
                    titleContentColor = TextPrimary
                ),
                title = {
                    Column {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.headlineSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = stringResource(R.string.target_game_badge),
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.toggleBuildGuideSheet(true) },
                        modifier = Modifier.testTag("build_guide_icon_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.HelpOutline,
                            contentDescription = "APK Build Guide",
                            tint = TextSecondary
                        )
                    }
                    IconButton(
                        onClick = { viewModel.selectTab(MainTab.OVERLAY_HUB) },
                        modifier = Modifier.testTag("topbar_hud_settings_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Settings,
                            contentDescription = stringResource(R.string.cd_overlay_settings),
                            tint = if (overlayRuntime.isServiceRunning) EmeraldLock else ChampionshipGold
                        )
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = SlateSurface,
                contentColor = TextPrimary,
                windowInsets = WindowInsets.navigationBars
            ) {
                MainTab.entries.forEach { tab ->
                    val selected = uiState.activeTab == tab
                    val icon = when (tab) {
                        MainTab.BOARD_LAB -> if (selected) Icons.Filled.TrackChanges else Icons.Outlined.TrackChanges
                        MainTab.SCREEN_SCAN -> if (selected) Icons.Filled.DocumentScanner else Icons.Outlined.DocumentScanner
                        MainTab.OVERLAY_HUB -> if (selected) Icons.Filled.PictureInPictureAlt else Icons.Outlined.PictureInPictureAlt
                    }
                    NavigationBarItem(
                        selected = selected,
                        onClick = { viewModel.selectTab(tab) },
                        icon = { Icon(icon, contentDescription = tab.title) },
                        label = {
                            Text(
                                text = tab.title,
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = ElectricCyan,
                            selectedTextColor = ElectricCyan,
                            indicatorColor = CyanMuted,
                            unselectedIconColor = TextMuted,
                            unselectedTextColor = TextMuted
                        ),
                        modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                    )
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 640.dp)
            ) {
                when (uiState.activeTab) {
                    MainTab.BOARD_LAB -> ShotLabScreen(
                        state = uiState,
                        targetFilter = preferences.targetFilter,
                        onSelectPreset = viewModel::selectPreset,
                        onAimAngleChange = viewModel::setAimAngle,
                        onStrikerXChange = viewModel::setStrikerX,
                        onCoinMoved = viewModel::moveCoin,
                        onPlaceCoin = viewModel::addCoinAt,
                        onSelectPlacementTool = viewModel::setCoinPlacementTool,
                        onRemoveLastCoin = viewModel::removeLastAddedCoin,
                        onToggleRebound = viewModel::toggleReboundPreview,
                        onToggle360Protractor = viewModel::toggle360Protractor,
                        onOneTapAnalyze = viewModel::runOneTapAnalysis,
                        onSimulateShot = viewModel::simulateActiveShot,
                        onApplySuggestion = viewModel::applySuggestion,
                        onTargetFilterChange = viewModel::setTargetFilter
                    )

                    MainTab.SCREEN_SCAN -> ScreenScanScreen(
                        state = uiState,
                        hasMediaProjection = overlayRuntime.hasMediaProjection,
                        onAnalyzeScreenshot = viewModel::analyzeScreenshotUri,
                        onRequestMediaProjection = { launchProjectionRequest() },
                        onJumpToShotLab = { viewModel.selectTab(MainTab.BOARD_LAB) }
                    )

                    MainTab.OVERLAY_HUB -> FloatingHudScreen(
                        canDrawOverlays = canDrawOverlays,
                        overlayRuntime = overlayRuntime,
                        preferences = preferences,
                        onRequestOverlayPermission = { launchOverlayPermission() },
                        onToggleOverlayService = { toggleOverlayService() },
                        onRequestMediaProjection = { launchProjectionRequest() },
                        onUpdatePreferences = viewModel::updateOverlayPreferences,
                        onOpenBuildGuide = { viewModel.toggleBuildGuideSheet(true) }
                    )
                }
            }
        }

        if (uiState.showBuildGuideSheet) {
            ApkBuildGuideDialog(onDismiss = { viewModel.toggleBuildGuideSheet(false) })
        }
    }
}

private fun startOrStopOverlayService(context: Context, currentlyRunning: Boolean) {
    val intent = Intent(context, FloatingAssistantService::class.java).apply {
        action = if (currentlyRunning) {
            FloatingAssistantService.ACTION_STOP
        } else {
            FloatingAssistantService.ACTION_START
        }
    }
    if (currentlyRunning) {
        context.startService(intent)
    } else {
        ContextCompat.startForegroundService(context, intent)
    }
}
