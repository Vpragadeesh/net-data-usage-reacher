package com.example.netdatausage.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import com.example.netdatausage.MainActivity
import com.example.netdatausage.data.Preferences
import com.example.netdatausage.engine.Formatters
import com.example.netdatausage.engine.RunState
import com.example.netdatausage.engine.SessionSnapshot

import java.util.Locale

object Notifications {
    const val CHANNEL_ID = "data_burn_session"
    const val NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Data burn session",
            NotificationManager.IMPORTANCE_LOW,
        )
        channel.description = "Shows progress of data usage sessions"
        manager.createNotificationChannel(channel)
    }

    fun build(
        context: Context,
        snapshot: SessionSnapshot,
        historyBytes: Long = 0L,
    ): Notification {
        val title = when (snapshot.state) {
            RunState.CHECKING -> "Checking sources"
            RunState.RUNNING -> "Burning mobile data"
            RunState.PAUSED -> "Session paused"
            RunState.STOPPED -> "Session stopped"
            RunState.ERROR -> "Session error"
            RunState.IDLE -> "Net Data Reacher"
        }
        val totalTransferred = historyBytes + snapshot.transferredBytes
        val percentDouble = if (snapshot.targetBytes > 0) {
            ((totalTransferred.toDouble() / snapshot.targetBytes.toDouble()) * 100.0).coerceIn(0.0, 100.0)
        } else 0.0
        val progressSteps = (percentDouble * 100.0).toInt().coerceIn(0, 10000)
        val percentText = String.format(Locale.US, "%05.2f%%", percentDouble)
        val text = "${Formatters.formatBytes(totalTransferred)} / " +
            "${Formatters.formatBytes(snapshot.targetBytes)}  ·  " +
            Formatters.formatSpeed(snapshot.speedBps) + "  ·  $percentText"

        val openApp = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(if (snapshot.message.isBlank()) text else snapshot.message)
            .setContentIntent(openApp)
            .setOngoing(snapshot.state == RunState.CHECKING || snapshot.state == RunState.RUNNING || snapshot.state == RunState.PAUSED)
            .setProgress(10000, progressSteps, false)
            .setOnlyAlertOnce(true)

        if (snapshot.state == RunState.RUNNING || snapshot.state == RunState.PAUSED) {
            val toggleAction = if (snapshot.state == RunState.PAUSED) {
                Notification.Action.Builder(
                    Icon.createWithResource(context, android.R.drawable.ic_media_play),
                    "Resume",
                    serviceIntent(context, DownloadService.ACTION_RESUME),
                ).build()
            } else {
                Notification.Action.Builder(
                    Icon.createWithResource(context, android.R.drawable.ic_media_pause),
                    "Pause",
                    serviceIntent(context, DownloadService.ACTION_PAUSE),
                ).build()
            }
            val stopAction = Notification.Action.Builder(
                Icon.createWithResource(context, android.R.drawable.ic_menu_close_clear_cancel),
                "Stop",
                serviceIntent(context, DownloadService.ACTION_STOP),
            ).build()
            builder.addAction(toggleAction)
            builder.addAction(stopAction)
        }
        val silent = (snapshot.state == RunState.STOPPED && !Preferences.current().notifyStopped) ||
            (snapshot.stopReason == com.example.netdatausage.engine.StopReason.TARGET &&
                !Preferences.current().notifyTarget)
        if (silent) {
            @Suppress("DEPRECATION")
            builder.setSound(null).setVibrate(LongArray(0))
        }
        return builder.build()
    }

    private fun serviceIntent(context: Context, action: String): PendingIntent =
        PendingIntent.getService(
            context,
            action.hashCode(),
            Intent(context, DownloadService::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
}
