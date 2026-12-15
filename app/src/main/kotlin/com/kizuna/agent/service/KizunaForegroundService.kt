package com.kizuna.agent.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.R
import com.kizuna.agent.nativebridge.KizunaNativeBridge
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * Persistent Foreground Service coordinating Snapdragon 888+ thermal guard,
 * telemetry notifications, and background worker thread scaling (4 -> 3 above 43°C).
 */
class KizunaForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watchdogJob: Job? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val initialNotif = buildNotification("KIZUNA Core Active", "Monitoring thermal guard & Cores 0–7")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, initialNotif)
        }

        startThermalWatchdog()
        return START_STICKY
    }

    private fun startThermalWatchdog() {
        watchdogJob?.cancel()
        watchdogJob = scope.launch {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            while (isActive) {
                runCatching {
                    val obj = JSONObject(KizunaNativeBridge.getTelemetryJson())
                    val temp = obj.optDouble("soc_temp_c", 34.0)
                    val bgThreads = obj.optInt("bg_threads", 4)
                    val archetype = obj.optString("archetype", "Cold Operator")
                    val rssMb = obj.optLong("rss_mb", 0L)
                    val guardNote = if (temp > 43.0) "THERMAL GUARD: 3 bg threads" else "Cores 0–3: $bgThreads threads"
                    nm.notify(
                        NOTIFICATION_ID,
                        buildNotification(
                            "KIZUNA · $archetype",
                            "${"%.1f".format(temp)}°C · ${rssMb}MB · $guardNote"
                        )
                    )
                }
                delay(15_000L)
            }
        }
    }

    private fun buildNotification(title: String, text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

    private fun ensureChannel() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.fgs_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.fgs_channel_description)
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    override fun onDestroy() {
        watchdogJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "kizuna_engine_watchdog"
        const val NOTIFICATION_ID = 5051
        const val ACTION_STOP = "com.kizuna.agent.action.STOP_SERVICE"
    }
}
