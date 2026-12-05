package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.python.IntegrityGuard
import com.example.python.PythonRuntimeManager
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

class PythonRunnerService : Service() {

  companion object {
    const val ACTION_START = "com.example.action.START_PYTHON"
    const val ACTION_STOP = "com.example.action.STOP_PYTHON"
    const val ACTION_STOP_SCRIPT_ONLY = "com.example.action.STOP_SCRIPT_ONLY"
    const val ACTION_RESTART = "com.example.action.RESTART_PYTHON"
    const val ACTION_SHOW_OVERLAY = "com.example.action.SHOW_OVERLAY"
    const val ACTION_HIDE_OVERLAY = "com.example.action.HIDE_OVERLAY"
    const val EXTRA_ARGS = "extra_args"

    private const val CHANNEL_ID = "pyrunner_background_channel"
    private const val NOTIFICATION_ID = 4041
  }

  private var wakeLock: PowerManager.WakeLock? = null
  private var wifiLock: WifiManager.WifiLock? = null
  private var overlayController: FloatingOverlayController? = null
  private val controlExecutor = Executors.newSingleThreadExecutor()
  private val mainHandler = Handler(Looper.getMainLooper())
  private val controlSeq = AtomicLong(0L)

  override fun onCreate() {
    super.onCreate()
    if (!IntegrityGuard.verifyOrExit(applicationContext)) {
      stopSelf()
      return
    }
    createNotificationChannel()
    overlayController = FloatingOverlayController(applicationContext)
  }

  override fun onBind(intent: Intent?): IBinder? = null

  override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
    if (!IntegrityGuard.verifyOrExit(applicationContext)) {
      shutdownService()
      return START_NOT_STICKY
    }
    val action = intent?.action ?: ACTION_START
    val extraArgs = intent?.getStringArrayListExtra(EXTRA_ARGS)?.toList() ?: emptyList()

    when (action) {
      ACTION_SHOW_OVERLAY -> {
        startForegroundWithNotification("ARIYAN GLORY PRO · Floating", "Floating terminal active")
        PythonRuntimeManager.setBackgroundServiceActive(true)
        overlayController?.show()
        return START_STICKY
      }
      ACTION_HIDE_OVERLAY -> {
        overlayController?.hide()
        if (!PythonRuntimeManager.isSessionActive()) {
          shutdownService()
        }
        return START_NOT_STICKY
      }
      ACTION_STOP_SCRIPT_ONLY -> {
        val seq = controlSeq.incrementAndGet()
        controlExecutor.execute {
          PythonRuntimeManager.stopAndWaitWithWatchdog(applicationContext, 850L)
          if (controlSeq.get() == seq) {
            mainHandler.post {
              if (controlSeq.get() == seq) {
                releaseWakeLock()
                updateNotification("ARIYAN GLORY PRO · Stopped", "Floating terminal ready")
              }
            }
          }
        }
        return START_STICKY
      }
      ACTION_STOP -> {
        val seq = controlSeq.incrementAndGet()
        overlayController?.hide()
        controlExecutor.execute {
          PythonRuntimeManager.stopAndWaitWithWatchdog(applicationContext, 850L)
          if (controlSeq.get() == seq) {
            mainHandler.post {
              if (controlSeq.get() == seq && !PythonRuntimeManager.isSessionActive()) {
                shutdownService()
              }
            }
          }
        }
        return START_NOT_STICKY
      }
      ACTION_RESTART -> {
        val seq = controlSeq.incrementAndGet()
        startForegroundWithNotification("ARIYAN GLORY PRO · Restarting", "Preparing session…")
        controlExecutor.execute {
          PythonRuntimeManager.stopAndWaitWithWatchdog(applicationContext, 850L)
          if (controlSeq.get() == seq) {
            launchWorker(extraArgs, seq)
          }
        }
        return START_STICKY
      }
      else -> {
        val seq = controlSeq.incrementAndGet()
        startForegroundWithNotification("ARIYAN GLORY PRO · Starting", "Connecting…")
        if (!PythonRuntimeManager.isSessionActive()) {
          launchWorker(extraArgs, seq)
        }
        return START_STICKY
      }
    }
  }

  private fun launchWorker(extraArgs: List<String>, launchSeq: Long) {
    acquireWakeLock()
    PythonRuntimeManager.setBackgroundServiceActive(true)
    val t = Thread({
      val tokenBefore = PythonRuntimeManager.currentSessionToken()
      try {
        PythonRuntimeManager.executeInsideService(
          context = applicationContext,
          extraArgs = extraArgs,
          onNotificationUpdate = { title, text ->
            updateNotification(title, text)
          },
        )
      } finally {
        val tokenAfter = PythonRuntimeManager.currentSessionToken()
        val isLatestOwner = controlSeq.get() == launchSeq &&
          !PythonRuntimeManager.isSessionActive() &&
          (tokenAfter == tokenBefore || tokenAfter > 0L)
        if (isLatestOwner) {
          mainHandler.post {
            if (controlSeq.get() == launchSeq && !PythonRuntimeManager.isSessionActive()) {
              if (overlayController?.isOverlayShowing() == true) {
                releaseWakeLock()
                updateNotification("ARIYAN GLORY PRO · Idle", "Floating terminal active")
              } else {
                shutdownService()
              }
            }
          }
        }
      }
    }, "PyRunner-Engine")
    t.start()
  }

  private fun shutdownService() {
    overlayController?.hide()
    PythonRuntimeManager.setBackgroundServiceActive(false)
    releaseWakeLock()
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
      stopForeground(STOP_FOREGROUND_REMOVE)
    } else {
      @Suppress("DEPRECATION")
      stopForeground(true)
    }
    stopSelf()
  }

  private fun startForegroundWithNotification(title: String, text: String) {
    val notification = buildNotification(title, text)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      startForeground(
        NOTIFICATION_ID,
        notification,
        ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
      )
    } else {
      startForeground(NOTIFICATION_ID, notification)
    }
  }

  private fun updateNotification(title: String, text: String) {
    val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    nm.notify(NOTIFICATION_ID, buildNotification(title, text))
  }

  private fun buildNotification(title: String, text: String): Notification {
    val openIntent = Intent(this, MainActivity::class.java).apply {
      flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    val openPendingIntent = PendingIntent.getActivity(
      this,
      1,
      openIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val floatIntent = Intent(this, PythonRunnerService::class.java).apply {
      action = ACTION_SHOW_OVERLAY
    }
    val floatPendingIntent = PendingIntent.getService(
      this,
      3,
      floatIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    val stopIntent = Intent(this, PythonRunnerService::class.java).apply {
      action = ACTION_STOP
    }
    val stopPendingIntent = PendingIntent.getService(
      this,
      2,
      stopIntent,
      PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    return NotificationCompat.Builder(this, CHANNEL_ID)
      .setSmallIcon(R.mipmap.ic_launcher)
      .setContentTitle(title)
      .setContentText(text)
      .setContentIntent(openPendingIntent)
      .setOngoing(true)
      .setOnlyAlertOnce(true)
      .setCategory(NotificationCompat.CATEGORY_SERVICE)
      .addAction(0, getString(R.string.notification_action_float), floatPendingIntent)
      .addAction(0, getString(R.string.notification_action_stop), stopPendingIntent)
      .build()
  }

  private fun createNotificationChannel() {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
      val channel = NotificationChannel(
        CHANNEL_ID,
        getString(R.string.notification_channel_name),
        NotificationManager.IMPORTANCE_LOW,
      ).apply {
        description = getString(R.string.notification_channel_desc)
      }
      nm.createNotificationChannel(channel)
    }
  }

  @Suppress("DEPRECATION")
  private fun acquireWakeLock() {
    try {
      if (wakeLock?.isHeld != true) {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "PyRunner::ScriptWakeLock").apply {
          setReferenceCounted(false)
          acquire(12 * 60 * 60 * 1000L)
        }
      }
    } catch (_: Exception) {
    }
    try {
      if (wifiLock?.isHeld != true) {
        val wm = applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
          WifiManager.WIFI_MODE_FULL_LOW_LATENCY
        } else {
          WifiManager.WIFI_MODE_FULL_HIGH_PERF
        }
        wifiLock = wm?.createWifiLock(mode, "PyRunner::WifiLock")?.apply {
          setReferenceCounted(false)
          acquire()
        }
      }
    } catch (_: Exception) {
    }
  }

  private fun releaseWakeLock() {
    try {
      if (wakeLock?.isHeld == true) {
        wakeLock?.release()
      }
    } catch (_: Exception) {
    }
    wakeLock = null
    try {
      if (wifiLock?.isHeld == true) {
        wifiLock?.release()
      }
    } catch (_: Exception) {
    }
    wifiLock = null
  }

  override fun onDestroy() {
    controlSeq.incrementAndGet()
    overlayController?.hide()
    PythonRuntimeManager.requestStopNonBlocking()
    PythonRuntimeManager.setBackgroundServiceActive(false)
    releaseWakeLock()
    controlExecutor.shutdownNow()
    super.onDestroy()
  }
}
