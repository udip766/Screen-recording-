package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.ProjectionRequestActivity
import com.example.R
import com.example.model.formatDuration

object ScreenRecordNotificationHelper {

    const val CHANNEL_RECORDING = "channel_recording_controls"
    const val CHANNEL_SHORTCUT = "channel_quick_shortcut"
    const val CHANNEL_SAVED = "channel_saved_recordings"

    const val NOTIF_ID_RECORDING = 1001
    const val NOTIF_ID_SHORTCUT = 1002
    const val NOTIF_ID_SAVED = 1003

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val recordingChannel = NotificationChannel(
            CHANNEL_RECORDING,
            context.getString(R.string.channel_recording_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = context.getString(R.string.channel_recording_desc)
            setShowBadge(false)
        }

        val shortcutChannel = NotificationChannel(
            CHANNEL_SHORTCUT,
            context.getString(R.string.channel_shortcut_name),
            NotificationManager.IMPORTANCE_MIN
        ).apply {
            description = context.getString(R.string.channel_shortcut_desc)
            setShowBadge(false)
        }

        val savedChannel = NotificationChannel(
            CHANNEL_SAVED,
            context.getString(R.string.channel_saved_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = context.getString(R.string.channel_saved_desc)
        }

        nm.createNotificationChannels(listOf(recordingChannel, shortcutChannel, savedChannel))
    }

    fun buildRecordingNotification(
        context: Context,
        isPaused: Boolean,
        elapsedMillis: Long,
    ): Notification {
        ensureChannels(context)
        val openAppIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val pauseOrResumeIntent = PendingIntent.getService(
            context,
            10,
            Intent(context, ScreenRecordService::class.java).apply {
                action = if (isPaused) {
                    ScreenRecordService.ACTION_RESUME
                } else {
                    ScreenRecordService.ACTION_PAUSE
                }
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            context,
            11,
            Intent(context, ScreenRecordService::class.java).apply {
                action = ScreenRecordService.ACTION_STOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isPaused) {
            context.getString(R.string.notif_paused_title)
        } else {
            context.getString(R.string.notif_recording_title)
        }
        val contentText = "${formatDuration(elapsedMillis)}  •  ${
            context.getString(R.string.notif_recording_tap_to_open)
        }"

        return NotificationCompat.Builder(context, CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_notif_record)
            .setColor(
                ContextCompat.getColor(
                    context,
                    if (isPaused) R.color.oneui_pause_amber else R.color.oneui_record_red
                )
            )
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                if (isPaused) R.drawable.ic_overlay_resume else R.drawable.ic_overlay_pause,
                context.getString(if (isPaused) R.string.notif_action_resume else R.string.notif_action_pause),
                pauseOrResumeIntent
            )
            .addAction(
                R.drawable.ic_overlay_stop,
                context.getString(R.string.notif_action_stop),
                stopIntent
            )
            .build()
    }

    fun showShortcutNotification(context: Context) {
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val openAppIntent = PendingIntent.getActivity(
            context,
            20,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val recordIntent = PendingIntent.getActivity(
            context,
            21,
            Intent(context, ProjectionRequestActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val floatingBarIntent = PendingIntent.getService(
            context,
            22,
            Intent(context, ScreenRecordService::class.java).apply {
                action = ScreenRecordService.ACTION_SHOW_FLOATING_READY
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SHORTCUT)
            .setSmallIcon(R.drawable.ic_notif_record)
            .setColor(ContextCompat.getColor(context, R.color.oneui_blue))
            .setContentTitle(context.getString(R.string.notif_shortcut_title))
            .setContentText(context.getString(R.string.notif_shortcut_text))
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .addAction(
                R.drawable.ic_overlay_record,
                context.getString(R.string.notif_action_record),
                recordIntent
            )
            .addAction(
                R.drawable.ic_overlay_expand,
                context.getString(R.string.notif_action_floating_bar),
                floatingBarIntent
            )
            .build()

        try {
            nm.notify(NOTIF_ID_SHORTCUT, notification)
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS not granted yet
        }
    }

    fun hideShortcutNotification(context: Context) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(NOTIF_ID_SHORTCUT)
    }

    fun showSavedNotification(context: Context, uri: Uri, displayName: String) {
        ensureChannels(context)
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val playIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/mp4")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val playPending = PendingIntent.getActivity(
            context,
            30,
            playIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val shareIntent = Intent.createChooser(
            Intent(Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            },
            context.getString(R.string.notif_action_share)
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val sharePending = PendingIntent.getActivity(
            context,
            31,
            shareIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SAVED)
            .setSmallIcon(R.drawable.ic_notif_record)
            .setColor(ContextCompat.getColor(context, R.color.oneui_blue))
            .setContentTitle(context.getString(R.string.notif_saved_title))
            .setContentText(displayName)
            .setContentIntent(playPending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addAction(
                R.drawable.ic_overlay_resume,
                context.getString(R.string.notif_action_play),
                playPending
            )
            .addAction(
                R.drawable.ic_overlay_expand,
                context.getString(R.string.notif_action_share),
                sharePending
            )
            .build()

        try {
            nm.notify(NOTIF_ID_SAVED, notification)
        } catch (_: SecurityException) {
        }
    }
}
