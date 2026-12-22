package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.display.DisplayManager
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Display
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.model.AudioSourceOption
import com.example.service.ScreenRecordService
import com.example.ui.RecorderViewModel
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.RecordingsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.ScreenRecorderTheme
import kotlin.math.abs
import kotlin.math.roundToInt

private object Routes {
    const val HOME = "home"
    const val RECORDINGS = "recordings"
    const val SETTINGS = "settings"
}

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val navItems = listOf(
    NavDestinationItem(
        route = Routes.HOME,
        labelRes = R.string.nav_record,
        selectedIcon = Icons.Rounded.FiberManualRecord,
        unselectedIcon = Icons.Outlined.FiberManualRecord,
        testTag = "nav_tab_record",
    ),
    NavDestinationItem(
        route = Routes.RECORDINGS,
        labelRes = R.string.nav_recordings,
        selectedIcon = Icons.Rounded.VideoLibrary,
        unselectedIcon = Icons.Outlined.VideoLibrary,
        testTag = "nav_tab_recordings",
    ),
    NavDestinationItem(
        route = Routes.SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Rounded.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings",
    ),
)

class MainActivity : ComponentActivity() {

    private val viewModel: RecorderViewModel by viewModels()

    private var hasNotifPermissionState by mutableStateOf(true)
    private var hasMicPermissionState by mutableStateOf(false)
    private var activeRefreshHz by mutableIntStateOf(90)
    private var startRecordingAfterMicGrant = false

    private val mediaProjectionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            val serviceIntent = Intent(this, ScreenRecordService::class.java).apply {
                action = ScreenRecordService.ACTION_START
                putExtra(ScreenRecordService.EXTRA_RESULT_CODE, result.resultCode)
                putExtra(ScreenRecordService.EXTRA_RESULT_DATA, data)
            }
            ContextCompat.startForegroundService(this, serviceIntent)
        }
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermissionState = granted
        if (startRecordingAfterMicGrant) {
            startRecordingAfterMicGrant = false
            launchProjectionConsent()
        }
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermissionState = granted
        if (granted) {
            viewModel.sendServiceAction(ScreenRecordService.ACTION_SYNC_SHORTCUT)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        activeRefreshHz = requestPreferredHighRefreshRate(targetHz = 90f)
        refreshRuntimePermissions()

        setContent {
            ScreenRecorderTheme {
                ScreenRecorderApp(
                    viewModel = viewModel,
                    activeRefreshHz = activeRefreshHz,
                    hasNotificationPermission = hasNotifPermissionState,
                    hasMicPermission = hasMicPermissionState,
                    onStartRecording = { beginCaptureFlow() },
                    onRequestOverlayPermission = { openOverlayPermissionSettings() },
                    onRequestNotificationPermission = { requestNotificationPermission() },
                    onRequestMicPermission = {
                        startRecordingAfterMicGrant = false
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        activeRefreshHz = requestPreferredHighRefreshRate(targetHz = 90f)
        refreshRuntimePermissions()
        viewModel.refreshPermissions()
        viewModel.refreshRecordings()
    }

    /**
     * Requests a 90 Hz display mode (or the best available >= 90 Hz / highest supported mode)
     * so scrolling, tab switches, and animations stay silky smooth on high-refresh screens.
     */
    private fun requestPreferredHighRefreshRate(targetHz: Float): Int {
        val displayManager = getSystemService(DisplayManager::class.java)
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY) ?: return 60
        val params = window.attributes
        params.preferredRefreshRate = targetHz

        val supportedModes = display.supportedModes
        var chosenMode = display.mode
        if (supportedModes.isNotEmpty()) {
            val currentPixels = display.mode.physicalWidth * display.mode.physicalHeight
            val sameResModes = supportedModes.filter {
                it.physicalWidth * it.physicalHeight == currentPixels
            }.ifEmpty { supportedModes.toList() }

            // Prefer closest mode at or above 90 Hz; otherwise pick the highest refresh rate available
            val exactOrHigher = sameResModes
                .filter { it.refreshRate >= targetHz - 1f }
                .minByOrNull { abs(it.refreshRate - targetHz) }
            chosenMode = exactOrHigher ?: sameResModes.maxByOrNull { it.refreshRate } ?: display.mode
            params.preferredDisplayModeId = chosenMode.modeId
        }
        window.attributes = params
        return chosenMode.refreshRate.roundToInt().coerceAtLeast(60)
    }

    private fun refreshRuntimePermissions() {
        hasNotifPermissionState = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        hasMicPermissionState = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun beginCaptureFlow() {
        val currentAudio = viewModel.settings.value.audioSource
        if (currentAudio != AudioSourceOption.NO_SOUND && !hasMicPermissionState) {
            startRecordingAfterMicGrant = true
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        launchProjectionConsent()
    }

    private fun launchProjectionConsent() {
        val projectionManager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        mediaProjectionLauncher.launch(projectionManager.createScreenCaptureIntent())
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun openOverlayPermissionSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            try {
                startActivity(intent)
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            }
        }
    }
}

@Composable
private fun ScreenRecorderApp(
    viewModel: RecorderViewModel,
    activeRefreshHz: Int,
    hasNotificationPermission: Boolean,
    hasMicPermission: Boolean,
    onStartRecording: () -> Unit,
    onRequestOverlayPermission: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestMicPermission: () -> Unit,
) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }

    val liveState by viewModel.liveState.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val recordings by viewModel.recordings.collectAsStateWithLifecycle()
    val thumbnails by viewModel.thumbnails.collectAsStateWithLifecycle()
    val isLoadingRecordings by viewModel.isLoadingRecordings.collectAsStateWithLifecycle()
    val canDrawOverlays by viewModel.canDrawOverlays.collectAsStateWithLifecycle()

    val savedMessage = stringResource(R.string.home_recording_saved)
    val playLabel = stringResource(R.string.recordings_play)

    LaunchedEffect(liveState.lastSavedUri) {
        val uri = liveState.lastSavedUri ?: return@LaunchedEffect
        val result = snackbarHostState.showSnackbar(
            message = savedMessage,
            actionLabel = playLabel,
            duration = SnackbarDuration.Long,
        )
        if (result == SnackbarResult.ActionPerformed) {
            viewModel.playRecording(uri)
        }
        viewModel.clearSavedBanner()
    }

    LaunchedEffect(liveState.errorMessage) {
        val err = liveState.errorMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message = err, duration = SnackbarDuration.Short)
        viewModel.clearError()
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination

    val onSelectTab: (String) -> Unit = { route ->
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp,
                            windowInsets = WindowInsets.navigationBars,
                        ) {
                            navItems.forEach { item ->
                                val selected = currentDestination?.hierarchy?.any {
                                    it.route == item.route
                                } == true
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { onSelectTab(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(item.labelRes)) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    ),
                                    modifier = Modifier.testTag(item.testTag),
                                )
                            }
                        }
                    }
                },
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    if (useRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ) {
                            Spacer(modifier = Modifier.weight(1f))
                            navItems.forEach { item ->
                                val selected = currentDestination?.hierarchy?.any {
                                    it.route == item.route
                                } == true
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { onSelectTab(item.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                            contentDescription = stringResource(item.labelRes),
                                        )
                                    },
                                    label = { Text(stringResource(item.labelRes)) },
                                    modifier = Modifier.testTag(item.testTag),
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        NavHost(
                            navController = navController,
                            startDestination = Routes.HOME,
                            enterTransition = {
                                fadeIn(animationSpec = tween(180, easing = FastOutSlowInEasing))
                            },
                            exitTransition = {
                                fadeOut(animationSpec = tween(140, easing = FastOutSlowInEasing))
                            },
                            modifier = Modifier.fillMaxSize(),
                        ) {
                            composable(Routes.HOME) {
                                HomeScreen(
                                    liveState = liveState,
                                    settings = settings,
                                    canDrawOverlays = canDrawOverlays,
                                    hasNotificationPermission = hasNotificationPermission,
                                    hasMicPermission = hasMicPermission,
                                    onStartRecording = onStartRecording,
                                    onPauseRecording = {
                                        viewModel.sendServiceAction(ScreenRecordService.ACTION_PAUSE)
                                    },
                                    onResumeRecording = {
                                        viewModel.sendServiceAction(ScreenRecordService.ACTION_RESUME)
                                    },
                                    onStopRecording = {
                                        viewModel.sendServiceAction(ScreenRecordService.ACTION_STOP)
                                    },
                                    onCancelCountdown = {
                                        viewModel.sendServiceAction(ScreenRecordService.ACTION_CANCEL_COUNTDOWN)
                                    },
                                    onToggleFloatingBar = {
                                        if (!canDrawOverlays) {
                                            onRequestOverlayPermission()
                                        } else if (liveState.isFloatingBarVisible) {
                                            viewModel.sendServiceAction(ScreenRecordService.ACTION_HIDE_FLOATING)
                                        } else {
                                            viewModel.sendServiceAction(ScreenRecordService.ACTION_SHOW_FLOATING_READY)
                                        }
                                    },
                                    onToggleDrawOverlay = {
                                        viewModel.sendServiceAction(ScreenRecordService.ACTION_TOGGLE_DRAW)
                                    },
                                    onAudioSourceSelected = viewModel::setAudioSource,
                                    onNotificationShortcutChanged = viewModel::setPersistentNotificationShortcut,
                                    onRequestOverlayPermission = onRequestOverlayPermission,
                                    onRequestNotificationPermission = onRequestNotificationPermission,
                                    onRequestMicPermission = onRequestMicPermission,
                                )
                            }

                            composable(Routes.RECORDINGS) {
                                RecordingsScreen(
                                    recordings = recordings,
                                    thumbnails = thumbnails,
                                    isLoading = isLoadingRecordings,
                                    onRefresh = viewModel::refreshRecordings,
                                    onPlay = { viewModel.playRecording(it.uri) },
                                    onShare = { viewModel.shareRecording(it.uri) },
                                    onDelete = viewModel::deleteRecording,
                                    onStartFirstRecording = {
                                        onSelectTab(Routes.HOME)
                                        onStartRecording()
                                    },
                                )
                            }

                            composable(Routes.SETTINGS) {
                                SettingsScreen(
                                    settings = settings,
                                    activeRefreshHz = activeRefreshHz,
                                    onQualitySelected = viewModel::setVideoQuality,
                                    onFrameRateSelected = viewModel::setFrameRate,
                                    onCountdownSelected = viewModel::setCountdownSeconds,
                                    onAutoFloatingChanged = viewModel::setAutoShowFloatingBar,
                                    onStartCompactChanged = viewModel::setStartCompact,
                                    onNotifShortcutChanged = viewModel::setPersistentNotificationShortcut,
                                    onHapticsChanged = viewModel::setHapticFeedback,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
