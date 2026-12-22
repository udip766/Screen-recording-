package com.example.service

import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaFormat
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.WindowManager
import androidx.core.content.ContextCompat
import com.example.data.RecordingsRepository
import com.example.data.SettingsRepository
import com.example.model.AudioSourceOption
import com.example.model.RecorderSettings
import com.example.model.RecordingPhase
import com.example.model.VideoQuality
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScreenRecordService : Service() {

    companion object {
        private const val TAG = "ScreenRecordService"

        const val ACTION_START = "com.example.action.START_RECORDING"
        const val ACTION_PAUSE = "com.example.action.PAUSE_RECORDING"
        const val ACTION_RESUME = "com.example.action.RESUME_RECORDING"
        const val ACTION_STOP = "com.example.action.STOP_RECORDING"
        const val ACTION_CANCEL_COUNTDOWN = "com.example.action.CANCEL_COUNTDOWN"
        const val ACTION_SHOW_FLOATING_READY = "com.example.action.SHOW_FLOATING_READY"
        const val ACTION_HIDE_FLOATING = "com.example.action.HIDE_FLOATING"
        const val ACTION_TOGGLE_DRAW = "com.example.action.TOGGLE_DRAW"
        const val ACTION_SYNC_SHORTCUT = "com.example.action.SYNC_SHORTCUT"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
    }

    private data class CaptureConfig(
        val width: Int,
        val height: Int,
        val fps: Int,
        val bitrateBps: Int,
        val densityDpi: Int,
    )

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var floatingOverlay: FloatingControlsOverlay
    private lateinit var annotationOverlay: ScreenAnnotationOverlay
    private lateinit var countdownOverlay: CountdownOverlay

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var mediaRecorder: MediaRecorder? = null
    private var outputPfd: ParcelFileDescriptor? = null
    private var outputUri: Uri? = null
    private var outputDisplayName: String? = null
    private var legacyOutputFile: File? = null

    private var timerJob: Job? = null
    private var countdownJob: Job? = null
    private var accumulatedElapsedMs: Long = 0L
    private var segmentStartRealtimeMs: Long = 0L
    private var currentSettings: RecorderSettings = RecorderSettings()
    private var isForegroundStarted = false
    private var isStarting = false
    private var isStopping = false
    private var isProjectionStopped = false
    private var displaySequence = 0
    private var activeDensityDpi = 320

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            isProjectionStopped = true
            mainHandler.post {
                val phase = RecorderStateHolder.state.value.phase
                if (phase == RecordingPhase.RECORDING || phase == RecordingPhase.PAUSED) {
                    stopRecordingAndSave(fromSystemStop = true)
                } else if (phase == RecordingPhase.COUNTDOWN) {
                    cancelCountdown()
                    RecorderStateHolder.setError("Screen capture session ended before recording started.")
                }
            }
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width > 0 && height > 0 && virtualDisplay != null && !isStopping) {
                val config = resolveCaptureConfig(
                    rawWidth = width,
                    rawHeight = height,
                    densityDpi = activeDensityDpi,
                    quality = currentSettings.videoQuality,
                    requestedFps = currentSettings.frameRate.fps,
                )
                try {
                    virtualDisplay?.resize(config.width, config.height, config.densityDpi)
                } catch (_: Exception) {
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
        ScreenRecordNotificationHelper.ensureChannels(this)

        floatingOverlay = FloatingControlsOverlay(
            context = this,
            onRecordClick = {
                val launch = Intent(this, com.example.ProjectionRequestActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                startActivity(launch)
            },
            onPauseClick = { pauseRecording() },
            onResumeClick = { resumeRecording() },
            onStopClick = { stopRecordingAndSave(fromSystemStop = false) },
            onDrawToggleClick = { toggleDrawingOverlay() },
            onCloseClick = {
                annotationOverlay.hide()
                RecorderStateHolder.updateDrawingActive(false)
                floatingOverlay.hide()
                RecorderStateHolder.updateFloatingBar(visible = false)
                stopSelfIfIdle()
            },
            onCompactChanged = { compact ->
                RecorderStateHolder.updateFloatingCompact(compact)
            }
        )

        annotationOverlay = ScreenAnnotationOverlay(
            context = this,
            onDone = {
                RecorderStateHolder.updateDrawingActive(false)
                floatingOverlay.updateDrawingActive(false)
            }
        )

        countdownOverlay = CountdownOverlay(
            context = this,
            onCancel = { cancelCountdown() }
        )

        serviceScope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                currentSettings = settings
                floatingOverlay.setHapticsEnabled(settings.hapticFeedback)
                RecorderStateHolder.updateAudioSource(settings.audioSource)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val data = extractResultData(intent)
                if (resultCode == Activity.RESULT_OK && data != null) {
                    prepareAndStartRecording(resultCode, data)
                } else {
                    RecorderStateHolder.setError("Screen capture permission was not granted.")
                    stopSelfIfIdle()
                }
            }
            ACTION_PAUSE -> pauseRecording()
            ACTION_RESUME -> resumeRecording()
            ACTION_STOP -> stopRecordingAndSave(fromSystemStop = false)
            ACTION_CANCEL_COUNTDOWN -> cancelCountdown()
            ACTION_SHOW_FLOATING_READY -> showFloatingBarReady()
            ACTION_HIDE_FLOATING -> hideFloatingBar()
            ACTION_TOGGLE_DRAW -> toggleDrawingOverlay()
            ACTION_SYNC_SHORTCUT -> syncShortcutNotification()
        }
        return START_NOT_STICKY
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        floatingOverlay.clampToCurrentScreen()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        countdownJob?.cancel()
        timerJob?.cancel()
        annotationOverlay.hide()
        countdownOverlay.hide()
        floatingOverlay.hide()
        releaseMediaResources()
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun prepareAndStartRecording(resultCode: Int, data: Intent) {
        if (isStarting || RecorderStateHolder.state.value.isActive) return
        isStarting = true
        isStopping = false
        isProjectionStopped = false

        serviceScope.launch {
            currentSettings = settingsRepository.getCurrentSettings()
            val hasMicPermission = ContextCompat.checkSelfPermission(
                this@ScreenRecordService,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val wantsMic = currentSettings.audioSource != AudioSourceOption.NO_SOUND && hasMicPermission

            // Android 14+ requires startForeground() with matching type BEFORE getMediaProjection()
            val micForegroundGranted = startRecordingForeground(includeMicrophone = wantsMic)
            val useMic = wantsMic && micForegroundGranted

            // Obtain MediaProjection immediately (before any countdown delay) so the consent token stays fresh
            val projection = try {
                val mpManager =
                    getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                mpManager.getMediaProjection(resultCode, data)
                    ?: throw IllegalStateException("MediaProjection returned null")
            } catch (e: Exception) {
                isStarting = false
                stopRecordingForeground()
                RecorderStateHolder.updatePhase(RecordingPhase.IDLE)
                RecorderStateHolder.setError(e.message ?: "Could not initialize screen capture.")
                ScreenRecordTileService.requestRefresh(this@ScreenRecordService)
                stopSelfIfIdle()
                return@launch
            }

            mediaProjection = projection
            // Mandatory on Android 14+ before createVirtualDisplay()
            projection.registerCallback(projectionCallback, mainHandler)

            val countdownSecs = currentSettings.countdownSeconds
            if (countdownSecs > 0 && Settings.canDrawOverlays(this@ScreenRecordService)) {
                countdownJob?.cancel()
                countdownJob = serviceScope.launch {
                    for (remaining in countdownSecs downTo 1) {
                        if (isProjectionStopped) {
                            cancelCountdown()
                            return@launch
                        }
                        RecorderStateHolder.updateCountdown(remaining)
                        countdownOverlay.showNumber(remaining)
                        delay(1000L)
                    }
                    countdownOverlay.hide()
                    if (!isProjectionStopped) {
                        beginMediaProjectionCapture(projection, useMic)
                    } else {
                        cancelCountdown()
                    }
                }
            } else {
                beginMediaProjectionCapture(projection, useMic)
            }
        }
    }

    private fun cancelCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        countdownOverlay.hide()
        isStarting = false
        releaseMediaResources()
        RecorderStateHolder.updatePhase(RecordingPhase.IDLE)
        stopRecordingForeground()
        ScreenRecordTileService.requestRefresh(this)
        stopSelfIfIdle()
    }

    private fun beginMediaProjectionCapture(
        projection: MediaProjection,
        includeMic: Boolean,
    ) {
        try {
            if (isProjectionStopped) {
                throw IllegalStateException("Screen capture session was stopped before starting.")
            }

            val (rawWidth, rawHeight, densityDpi) = getRealDisplayMetrics()
            activeDensityDpi = densityDpi

            // Build primary config plus a safer fallback (720p/480p 30fps) if the device or emulator
            // rejects creating a virtual display at the higher encoder surface size.
            val primaryConfig = resolveCaptureConfig(
                rawWidth = rawWidth,
                rawHeight = rawHeight,
                densityDpi = densityDpi,
                quality = currentSettings.videoQuality,
                requestedFps = currentSettings.frameRate.fps,
            )
            val fallbackConfig = resolveCaptureConfig(
                rawWidth = rawWidth,
                rawHeight = rawHeight,
                densityDpi = densityDpi,
                quality = VideoQuality.SD_480P,
                requestedFps = 30,
            )
            val attempts = buildList {
                add(primaryConfig to includeMic)
                if (fallbackConfig.width != primaryConfig.width ||
                    fallbackConfig.height != primaryConfig.height ||
                    fallbackConfig.fps != primaryConfig.fps
                ) {
                    add(fallbackConfig to includeMic)
                }
                if (includeMic) {
                    add(fallbackConfig to false)
                }
            }

            var started = false
            var lastError: Exception? = null

            for ((config, useAudio) in attempts) {
                if (isProjectionStopped) {
                    lastError = IllegalStateException("Screen capture session ended by system.")
                    break
                }
                try {
                    val recorder = createAndPrepareMediaRecorder(config, useAudio)
                    mediaRecorder = recorder

                    val surface = recorder.surface
                    if (surface == null || !surface.isValid) {
                        throw IllegalStateException("MediaRecorder surface is invalid")
                    }

                    displaySequence += 1
                    val vd = projection.createVirtualDisplay(
                        "OneUIScreenRecorder_$displaySequence",
                        config.width,
                        config.height,
                        config.densityDpi,
                        DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                        surface,
                        null,
                        mainHandler
                    )
                    if (vd == null) {
                        throw IllegalStateException(
                            "Could not create virtual display at ${config.width}x${config.height}"
                        )
                    }
                    virtualDisplay = vd

                    recorder.start()
                    started = true
                    break
                } catch (e: Exception) {
                    lastError = e
                    Log.w(TAG, "Capture attempt failed (${config.width}x${config.height}, audio=$useAudio)", e)
                    cleanupAttemptResources()
                }
            }

            if (!started) {
                throw lastError ?: IllegalStateException("Unable to create virtual display.")
            }

            isStarting = false
            accumulatedElapsedMs = 0L
            segmentStartRealtimeMs = SystemClock.elapsedRealtime()
            RecorderStateHolder.updatePhase(RecordingPhase.RECORDING)
            RecorderStateHolder.updateElapsed(0L)

            if (currentSettings.autoShowFloatingBar && Settings.canDrawOverlays(this)) {
                floatingOverlay.show(
                    startCompact = currentSettings.startFloatingBarCompact,
                    phase = RecordingPhase.RECORDING
                )
                RecorderStateHolder.updateFloatingBar(
                    visible = true,
                    compact = currentSettings.startFloatingBarCompact
                )
            }

            updateRecordingNotification(isPaused = false, elapsedMs = 0L)
            startTimerLoop()
            ScreenRecordTileService.requestRefresh(this)
        } catch (e: Exception) {
            isStarting = false
            cleanupFailedOutput()
            releaseMediaResources()
            stopRecordingForeground()
            RecorderStateHolder.updatePhase(RecordingPhase.IDLE)
            RecorderStateHolder.setError(e.message ?: "Unable to start screen capture.")
            ScreenRecordTileService.requestRefresh(this)
            stopSelfIfIdle()
        }
    }

    private fun createAndPrepareMediaRecorder(
        config: CaptureConfig,
        includeMic: Boolean,
    ): MediaRecorder {
        cleanupFailedOutput()

        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val fileName = "Screen_Recording_$timestamp.mp4"
        outputDisplayName = fileName

        val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        recorder.setOnErrorListener { _, what, extra ->
            Log.e(TAG, "MediaRecorder error: what=$what extra=$extra")
            mainHandler.post {
                if (!isStopping && RecorderStateHolder.state.value.isActive) {
                    stopRecordingAndSave(fromSystemStop = true)
                }
            }
        }

        if (includeMic) {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
        }
        recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE)
        recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264)
        recorder.setVideoSize(config.width, config.height)
        recorder.setVideoFrameRate(config.fps)
        recorder.setVideoEncodingBitRate(config.bitrateBps)

        if (includeMic) {
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setAudioEncodingBitRate(128_000)
            recorder.setAudioSamplingRate(44_100)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, RecordingsRepository.RELATIVE_MOVIE_FOLDER)
                put(MediaStore.Video.Media.IS_PENDING, 1)
                put(MediaStore.Video.Media.WIDTH, config.width)
                put(MediaStore.Video.Media.HEIGHT, config.height)
            }
            val uri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("Could not create MediaStore video entry")
            outputUri = uri
            val pfd = contentResolver.openFileDescriptor(uri, "rw")
                ?: throw IllegalStateException("Could not open video output descriptor")
            outputPfd = pfd
            recorder.setOutputFile(pfd.fileDescriptor)
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
                RecordingsRepository.FOLDER_NAME
            ).apply { mkdirs() }
            val file = File(dir, fileName)
            legacyOutputFile = file
            recorder.setOutputFile(file.absolutePath)
        }

        recorder.prepare()
        return recorder
    }

    private fun pauseRecording() {
        if (RecorderStateHolder.state.value.phase != RecordingPhase.RECORDING) return
        try {
            mediaRecorder?.pause()
            accumulatedElapsedMs += (SystemClock.elapsedRealtime() - segmentStartRealtimeMs)
            timerJob?.cancel()
            RecorderStateHolder.updatePhase(RecordingPhase.PAUSED)
            RecorderStateHolder.updateElapsed(accumulatedElapsedMs)
            floatingOverlay.updatePhase(RecordingPhase.PAUSED)
            floatingOverlay.updateElapsed(accumulatedElapsedMs)
            updateRecordingNotification(isPaused = true, elapsedMs = accumulatedElapsedMs)
            ScreenRecordTileService.requestRefresh(this)
        } catch (e: Exception) {
            RecorderStateHolder.setError(e.message ?: "Pause failed")
        }
    }

    private fun resumeRecording() {
        if (RecorderStateHolder.state.value.phase != RecordingPhase.PAUSED) return
        try {
            mediaRecorder?.resume()
            segmentStartRealtimeMs = SystemClock.elapsedRealtime()
            RecorderStateHolder.updatePhase(RecordingPhase.RECORDING)
            floatingOverlay.updatePhase(RecordingPhase.RECORDING)
            updateRecordingNotification(isPaused = false, elapsedMs = accumulatedElapsedMs)
            startTimerLoop()
            ScreenRecordTileService.requestRefresh(this)
        } catch (e: Exception) {
            RecorderStateHolder.setError(e.message ?: "Resume failed")
        }
    }

    private fun stopRecordingAndSave(fromSystemStop: Boolean) {
        if (isStopping) return
        isStopping = true
        isStarting = false

        countdownJob?.cancel()
        countdownOverlay.hide()
        timerJob?.cancel()

        val wasPaused = RecorderStateHolder.state.value.phase == RecordingPhase.PAUSED
        val finalElapsedMs = if (wasPaused) {
            accumulatedElapsedMs
        } else {
            accumulatedElapsedMs + (SystemClock.elapsedRealtime() - segmentStartRealtimeMs)
        }.coerceAtLeast(0L)

        var savedUri: Uri? = null
        val savedName = outputDisplayName ?: "Screen_Recording.mp4"
        var stopSucceeded = false

        val recorder = mediaRecorder
        if (recorder != null) {
            try {
                recorder.stop()
                stopSucceeded = true
            } catch (e: RuntimeException) {
                Log.w(TAG, "MediaRecorder stop failed; discarding incomplete clip", e)
                stopSucceeded = false
            }
        }

        // Capture pending outputs before releasing resources
        val pendingUri = outputUri
        val pendingFile = legacyOutputFile

        releaseMediaResources()

        if (stopSucceeded) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                pendingUri?.let { uri ->
                    try {
                        val sizeBytes = queryFileSize(uri)
                        if (sizeBytes > 0L) {
                            val values = ContentValues().apply {
                                put(MediaStore.Video.Media.IS_PENDING, 0)
                                put(MediaStore.Video.Media.DURATION, finalElapsedMs)
                            }
                            contentResolver.update(uri, values, null, null)
                            savedUri = uri
                        } else {
                            contentResolver.delete(uri, null, null)
                        }
                    } catch (_: Exception) {
                    }
                }
            } else {
                pendingFile?.let { file ->
                    if (file.exists() && file.length() > 0L) {
                        val values = ContentValues().apply {
                            put(MediaStore.Video.Media.DISPLAY_NAME, savedName)
                            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                            @Suppress("DEPRECATION")
                            put(MediaStore.Video.Media.DATA, file.absolutePath)
                            put(MediaStore.Video.Media.DURATION, finalElapsedMs)
                        }
                        savedUri = contentResolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
                    } else {
                        try {
                            if (file.exists()) file.delete()
                        } catch (_: Exception) {
                        }
                    }
                }
            }
        } else {
            // Discard empty/corrupted output so no broken 0-byte video appears in Recordings
            pendingUri?.let { uri ->
                try {
                    contentResolver.delete(uri, null, null)
                } catch (_: Exception) {
                }
            }
            pendingFile?.let { file ->
                try {
                    if (file.exists()) file.delete()
                } catch (_: Exception) {
                }
            }
        }

        outputUri = null
        legacyOutputFile = null
        outputDisplayName = null

        annotationOverlay.hide()
        floatingOverlay.updateDrawingActive(false)

        if (savedUri != null) {
            RecorderStateHolder.markSaved(savedUri, savedName)
        } else {
            RecorderStateHolder.updatePhase(RecordingPhase.IDLE)
            if (!fromSystemStop) {
                RecorderStateHolder.setError("Recording was too short or no frames were captured.")
            }
        }

        if (floatingOverlay.isShowing) {
            floatingOverlay.updatePhase(RecordingPhase.IDLE)
            if (!fromSystemStop && !Settings.canDrawOverlays(this)) {
                floatingOverlay.hide()
                RecorderStateHolder.updateFloatingBar(visible = false)
            }
        }

        stopRecordingForeground()
        if (savedUri != null) {
            ScreenRecordNotificationHelper.showSavedNotification(this, savedUri!!, savedName)
        }
        ScreenRecordTileService.requestRefresh(this)
        isStopping = false
        stopSelfIfIdle()
    }

    private fun queryFileSize(uri: Uri): Long {
        return try {
            contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    private fun showFloatingBarReady() {
        if (!Settings.canDrawOverlays(this)) {
            RecorderStateHolder.setError("Allow Draw over other apps to show floating controls.")
            return
        }
        val phase = RecorderStateHolder.state.value.phase
        floatingOverlay.show(startCompact = false, phase = phase)
        RecorderStateHolder.updateFloatingBar(visible = true, compact = false)
    }

    private fun hideFloatingBar() {
        annotationOverlay.hide()
        RecorderStateHolder.updateDrawingActive(false)
        floatingOverlay.hide()
        RecorderStateHolder.updateFloatingBar(visible = false)
        stopSelfIfIdle()
    }

    private fun toggleDrawingOverlay() {
        if (!Settings.canDrawOverlays(this)) return
        if (annotationOverlay.isShowing) {
            annotationOverlay.hide()
            floatingOverlay.updateDrawingActive(false)
            RecorderStateHolder.updateDrawingActive(false)
        } else {
            annotationOverlay.show()
            floatingOverlay.updateDrawingActive(true)
            RecorderStateHolder.updateDrawingActive(true)
        }
    }

    private fun syncShortcutNotification() {
        serviceScope.launch {
            val settings = settingsRepository.getCurrentSettings()
            if (settings.persistentNotificationShortcut) {
                ScreenRecordNotificationHelper.showShortcutNotification(this@ScreenRecordService)
            } else {
                ScreenRecordNotificationHelper.hideShortcutNotification(this@ScreenRecordService)
            }
            stopSelfIfIdle()
        }
    }

    private fun startTimerLoop() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            var lastNotifSec = -1L
            while (isActive) {
                val elapsed = accumulatedElapsedMs + (SystemClock.elapsedRealtime() - segmentStartRealtimeMs)
                RecorderStateHolder.updateElapsed(elapsed)
                floatingOverlay.updateElapsed(elapsed)
                val sec = elapsed / 1000L
                if (sec != lastNotifSec) {
                    lastNotifSec = sec
                    updateRecordingNotification(isPaused = false, elapsedMs = elapsed)
                }
                delay(250L)
            }
        }
    }

    private fun startRecordingForeground(includeMicrophone: Boolean): Boolean {
        val notification = ScreenRecordNotificationHelper.buildRecordingNotification(
            context = this,
            isPaused = false,
            elapsedMillis = 0L
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && includeMicrophone) {
                try {
                    startForeground(
                        ScreenRecordNotificationHelper.NOTIF_ID_RECORDING,
                        notification,
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION or
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    )
                    isForegroundStarted = true
                    return true
                } catch (e: SecurityException) {
                    Log.w(TAG, "Microphone FGS type rejected; falling back to video-only projection", e)
                }
            }
            startForeground(
                ScreenRecordNotificationHelper.NOTIF_ID_RECORDING,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
            isForegroundStarted = true
            return false
        } else {
            startForeground(ScreenRecordNotificationHelper.NOTIF_ID_RECORDING, notification)
            isForegroundStarted = true
            return includeMicrophone
        }
    }

    private fun updateRecordingNotification(isPaused: Boolean, elapsedMs: Long) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = ScreenRecordNotificationHelper.buildRecordingNotification(
            context = this,
            isPaused = isPaused,
            elapsedMillis = elapsedMs
        )
        try {
            nm.notify(ScreenRecordNotificationHelper.NOTIF_ID_RECORDING, notification)
        } catch (_: SecurityException) {
        }
    }

    private fun stopRecordingForeground() {
        if (isForegroundStarted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
            isForegroundStarted = false
        }
    }

    private fun cleanupAttemptResources() {
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        } finally {
            virtualDisplay = null
        }

        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (_: Exception) {
        } finally {
            mediaRecorder = null
        }

        try {
            outputPfd?.close()
        } catch (_: Exception) {
        } finally {
            outputPfd = null
        }
        cleanupFailedOutput()
    }

    private fun releaseMediaResources() {
        try {
            virtualDisplay?.release()
        } catch (_: Exception) {
        } finally {
            virtualDisplay = null
        }

        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (_: Exception) {
        } finally {
            mediaRecorder = null
        }

        try {
            outputPfd?.close()
        } catch (_: Exception) {
        } finally {
            outputPfd = null
        }

        try {
            mediaProjection?.unregisterCallback(projectionCallback)
            mediaProjection?.stop()
        } catch (_: Exception) {
        } finally {
            mediaProjection = null
        }
    }

    private fun cleanupFailedOutput() {
        outputUri?.let { uri ->
            try {
                contentResolver.delete(uri, null, null)
            } catch (_: Exception) {
            }
        }
        outputUri = null
        legacyOutputFile?.let { file ->
            try {
                if (file.exists()) file.delete()
            } catch (_: Exception) {
            }
        }
        legacyOutputFile = null
    }

    private fun stopSelfIfIdle() {
        val state = RecorderStateHolder.state.value
        if (!isStarting &&
            !state.isActive &&
            state.phase != RecordingPhase.COUNTDOWN &&
            !floatingOverlay.isShowing &&
            !isForegroundStarted
        ) {
            stopSelf()
        }
    }

    private fun getRealDisplayMetrics(): Triple<Int, Int, Int> {
        val dm = getSystemService(DisplayManager::class.java)
        val display = dm?.getDisplay(Display.DEFAULT_DISPLAY)
        if (display != null) {
            val displayContext = createDisplayContext(display)
            val metrics = displayContext.resources.displayMetrics
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val wm = displayContext.getSystemService(WindowManager::class.java)
                val bounds = wm?.maximumWindowMetrics?.bounds
                if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                    return Triple(
                        bounds.width(),
                        bounds.height(),
                        metrics.densityDpi.coerceAtLeast(DisplayMetrics.DENSITY_MEDIUM)
                    )
                }
            }
            @Suppress("DEPRECATION")
            val realMetrics = DisplayMetrics().also { display.getRealMetrics(it) }
            if (realMetrics.widthPixels > 0 && realMetrics.heightPixels > 0) {
                return Triple(
                    realMetrics.widthPixels,
                    realMetrics.heightPixels,
                    realMetrics.densityDpi.coerceAtLeast(DisplayMetrics.DENSITY_MEDIUM)
                )
            }
        }
        val fallback = resources.displayMetrics
        return Triple(
            fallback.widthPixels.coerceAtLeast(360),
            fallback.heightPixels.coerceAtLeast(640),
            fallback.densityDpi.coerceAtLeast(DisplayMetrics.DENSITY_MEDIUM)
        )
    }

    private fun resolveCaptureConfig(
        rawWidth: Int,
        rawHeight: Int,
        densityDpi: Int,
        quality: VideoQuality,
        requestedFps: Int,
    ): CaptureConfig {
        val caps = findAvcVideoCapabilities()
        val alignW = (caps?.widthAlignment ?: 16).coerceAtLeast(16)
        val alignH = (caps?.heightAlignment ?: 16).coerceAtLeast(16)

        val shortSide = minOf(rawWidth, rawHeight).coerceAtLeast(1)
        var scale = if (shortSide > quality.shortSidePx) {
            quality.shortSidePx.toFloat() / shortSide.toFloat()
        } else {
            1f
        }

        // Iteratively shrink if the H.264 encoder does not support the computed dimensions
        var width = alignDown(rawWidth * scale, alignW)
        var height = alignDown(rawHeight * scale, alignH)
        var tries = 0
        while (caps != null && !isSizeSupportedSafe(caps, width, height) && tries < 6) {
            scale *= 0.8f
            width = alignDown(rawWidth * scale, alignW)
            height = alignDown(rawHeight * scale, alignH)
            tries++
        }

        // Guarantee valid positive macroblock-aligned dimensions
        width = width.coerceAtLeast(320)
        height = height.coerceAtLeast(320)

        val bitrate = caps?.bitrateRange?.clamp(quality.bitrateBps.coerceAtMost(8_000_000))
            ?: quality.bitrateBps.coerceAtMost(8_000_000)

        val fps = if (caps != null && isSizeSupportedSafe(caps, width, height)) {
            val maxFps = try {
                caps.getSupportedFrameRatesFor(width, height).upper.toInt()
            } catch (_: Exception) {
                requestedFps
            }
            requestedFps.coerceAtMost(maxFps.coerceAtLeast(15))
        } else {
            requestedFps.coerceAtMost(30)
        }

        return CaptureConfig(
            width = width,
            height = height,
            fps = fps,
            bitrateBps = bitrate,
            densityDpi = densityDpi.coerceAtLeast(DisplayMetrics.DENSITY_MEDIUM),
        )
    }

    private fun alignDown(value: Float, alignment: Int): Int {
        val aligned = (value.toInt() / alignment) * alignment
        return aligned.coerceAtLeast(320)
    }

    private fun findAvcVideoCapabilities(): MediaCodecInfo.VideoCapabilities? {
        return try {
            val codecs = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
            codecs.firstOrNull { info ->
                info.isEncoder && info.supportedTypes.any { it.equals(MediaFormat.MIMETYPE_VIDEO_AVC, true) }
            }?.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC)?.videoCapabilities
        } catch (_: Exception) {
            null
        }
    }

    private fun isSizeSupportedSafe(
        caps: MediaCodecInfo.VideoCapabilities,
        width: Int,
        height: Int,
    ): Boolean {
        return try {
            caps.isSizeSupported(width, height)
        } catch (_: Exception) {
            false
        }
    }

    private fun extractResultData(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(EXTRA_RESULT_DATA)
        }
    }
}
