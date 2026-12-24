package com.ipfinder.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.ipfinder.app.MainActivity
import com.ipfinder.app.data.DataUsageStore
import com.ipfinder.app.data.LiveTrafficState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SpeedMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var monitorJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        DataUsageStore.init(this)
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            DataUsageStore.setMeterEnabled(this, false)
            stopSelf()
            return START_NOT_STICKY
        }

        val initial = DataUsageStore.sampleSystemTraffic(this)
        val notification = buildNotification(initial)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }

        DataUsageStore.setMeterEnabled(this, true)
        startLoop()
        return START_STICKY
    }

    private fun startLoop() {
        if (monitorJob?.isActive == true) return
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        monitorJob = serviceScope.launch {
            while (isActive) {
                delay(1000L)
                val snap = DataUsageStore.sampleSystemTraffic(this@SpeedMonitorService)
                nm.notify(NOTIFICATION_ID, buildNotification(snap))
            }
        }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            // Remove legacy IMPORTANCE_LOW channel so Android does not hide the status bar icon
            try {
                nm?.deleteNotificationChannel(LEGACY_CHANNEL_ID)
            } catch (_: Exception) {
            }
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Live Network Speed Meter",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Shows live download speed directly in the status bar and daily data usage."
                setShowBadge(false)
                enableVibration(false)
                enableLights(false)
                setSound(null, null)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            nm?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(state: LiveTrafficState): Notification {
        val (topLine, unitLine) = DataUsageStore.formatIconLines(state.rxBytesPerSec)
        val iconBitmap = renderSpeedIconBitmap(topLine, unitLine)

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_TOOL, "DATA_USAGE")
        }
        val openPending = PendingIntent.getActivity(
            this,
            100,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, SpeedMonitorService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dlStr = DataUsageStore.formatRate(state.rxBytesPerSec)
        val ulStr = DataUsageStore.formatRate(state.txBytesPerSec)
        val today = state.todayRecord
        val todayTotal = DataUsageStore.formatDataBytes(today.total)
        val wifiStr = DataUsageStore.formatDataBytes(today.wifiTotal)
        val mobStr = DataUsageStore.formatDataBytes(today.mobileTotal)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(IconCompat.createWithBitmap(iconBitmap))
            .setContentTitle("↓ $dlStr   ↑ $ulStr")
            .setContentText("Today: $todayTotal (Wi-Fi $wifiStr · Mobile $mobStr)")
            .setContentIntent(openPending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    private fun renderSpeedIconBitmap(valueLine: String, unitLine: String): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val condensedBold = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        val valueTextSize = when {
            valueLine.length >= 4 -> 46f
            valueLine.length == 3 -> 56f
            valueLine.length == 2 -> 64f
            else -> 68f
        }

        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = valueTextSize
            typeface = condensedBold
        }
        val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textAlign = Paint.Align.CENTER
            textSize = 30f
            typeface = condensedBold
        }

        canvas.drawText(valueLine, size / 2f, 56f, valuePaint)
        canvas.drawText(unitLine, size / 2f, 89f, unitPaint)
        return bmp
    }

    override fun onDestroy() {
        monitorJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val LEGACY_CHANNEL_ID = "ipfinder_speed_meter_channel"
        const val CHANNEL_ID = "ipfinder_speed_meter_channel_v2"
        const val NOTIFICATION_ID = 4207
        const val ACTION_STOP = "com.ipfinder.app.ACTION_STOP_SPEED_METER"
        const val EXTRA_OPEN_TOOL = "extra_open_tool"

        fun start(context: Context) {
            val intent = Intent(context, SpeedMonitorService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, SpeedMonitorService::class.java)
            context.stopService(intent)
        }
    }
}
