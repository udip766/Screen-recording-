package com.example

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.data.SettingsRepository
import com.example.model.AudioSourceOption
import com.example.service.RecorderStateHolder
import com.example.service.ScreenRecordService
import kotlinx.coroutines.launch

/**
 * Translucent trampoline Activity so the Notification Shortcut, Quick Settings Tile,
 * and Floating Control Widget can launch Android's MediaProjection consent dialog
 * cleanly from outside MainActivity.
 */
class ProjectionRequestActivity : ComponentActivity() {

    private lateinit var settingsRepository: SettingsRepository

    private val projectionLauncher = registerForActivityResult(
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
        } else {
            RecorderStateHolder.setError("Screen capture permission cancelled.")
        }
        finish()
        overridePendingTransition(0, 0)
    }

    private val micPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        launchScreenCaptureDialog()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsRepository = SettingsRepository(applicationContext)

        lifecycleScope.launch {
            val settings = settingsRepository.getCurrentSettings()
            val needsMic = settings.audioSource != AudioSourceOption.NO_SOUND &&
                ContextCompat.checkSelfPermission(
                    this@ProjectionRequestActivity,
                    Manifest.permission.RECORD_AUDIO
                ) != PackageManager.PERMISSION_GRANTED

            if (needsMic) {
                micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            } else {
                launchScreenCaptureDialog()
            }
        }
    }

    private fun launchScreenCaptureDialog() {
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(manager.createScreenCaptureIntent())
    }
}
