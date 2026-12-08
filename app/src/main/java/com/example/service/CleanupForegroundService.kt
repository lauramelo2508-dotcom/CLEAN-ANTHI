package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

class CleanupForegroundService : Service() {

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (intent?.action == ACTION_STOP) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        stopForeground(STOP_FOREGROUND_REMOVE)
      } else {
        @Suppress("DEPRECATION")
        stopForeground(true)
      }
      stopSelf()
      return START_NOT_STICKY
    }

    ensureChannel()
    val percent = intent?.getIntExtra(EXTRA_PERCENT, 0) ?: 0
    val processed = intent?.getIntExtra(EXTRA_PROCESSED, 0) ?: 0
    val total = intent?.getIntExtra(EXTRA_TOTAL, 0) ?: 0
    val notification = buildNotification(percent = percent, processed = processed, total = total)

    try {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        startForeground(
          NOTIFICATION_ID,
          notification,
          ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
      } else {
        startForeground(NOTIFICATION_ID, notification)
      }
    } catch (_: Throwable) {
      stopSelf()
    }
    return START_NOT_STICKY
  }

  private fun ensureChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
      val existing = manager.getNotificationChannel(CHANNEL_ID)
      if (existing == null) {
        val channel =
          NotificationChannel(
            CHANNEL_ID,
            "Limpieza en segundo plano",
            NotificationManager.IMPORTANCE_LOW,
          ).apply {
            description = "Muestra el progreso real mientras Clean ANTHI libera espacio"
            setShowBadge(false)
          }
        manager.createNotificationChannel(channel)
      }
    }
  }

  private fun buildNotification(percent: Int, processed: Int, total: Int): Notification {
    val openIntent =
      Intent(this, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
      }
    val pendingIntent =
      PendingIntent.getActivity(
        this,
        0,
        openIntent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )

    val subtitle =
      if (total > 0) {
        "$processed de $total archivo(s) • $percent%"
      } else {
        "Procesando limpieza… $percent%"
      }

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.drawable.ic_launcher_logo)
      .setContentTitle("Clean ANTHI liberando espacio")
      .setContentText(subtitle)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setProgress(100, percent.coerceIn(0, 100), total <= 0)
      .setContentIntent(pendingIntent)
      .build()
  }

  companion object {
    private const val CHANNEL_ID = "clean_anthi_cleanup_channel"
    private const val NOTIFICATION_ID = 4107
    private const val ACTION_UPDATE = "com.example.action.UPDATE_CLEANUP"
    private const val ACTION_STOP = "com.example.action.STOP_CLEANUP"
    private const val EXTRA_PERCENT = "extra_percent"
    private const val EXTRA_PROCESSED = "extra_processed"
    private const val EXTRA_TOTAL = "extra_total"

    fun startOrUpdate(context: Context, percent: Int, processed: Int, total: Int) {
      val appCtx = context.applicationContext
      val intent =
        Intent(appCtx, CleanupForegroundService::class.java).apply {
          action = ACTION_UPDATE
          putExtra(EXTRA_PERCENT, percent)
          putExtra(EXTRA_PROCESSED, processed)
          putExtra(EXTRA_TOTAL, total)
        }
      try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
          appCtx.startForegroundService(intent)
        } else {
          appCtx.startService(intent)
        }
      } catch (_: Throwable) {
        // Ignore if OS restricts FGS launch from background; CleanupEngine continues in-process
      }
    }

    fun stop(context: Context) {
      val appCtx = context.applicationContext
      val intent =
        Intent(appCtx, CleanupForegroundService::class.java).apply {
          action = ACTION_STOP
        }
      try {
        appCtx.startService(intent)
      } catch (_: Throwable) {
        try {
          appCtx.stopService(Intent(appCtx, CleanupForegroundService::class.java))
        } catch (_: Throwable) {
        }
      }
    }
  }
}
