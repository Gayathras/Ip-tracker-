package com.ipfinder.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.*
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.ipfinder.app.MainActivity
import com.ipfinder.app.data.NetworkRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object WidgetStateStore {
    private const val PREFS = "ipfinder_widget_prefs"

    fun save(
        context: Context,
        ip: String,
        country: String,
        countryCode: String,
        isp: String,
        connectionType: String,
        radio: String,
        colo: String,
        latencyMs: Int,
        darkGlass: Boolean = true,
        isRefreshing: Boolean = false
    ) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("ip", ip)
            .putString("country", country)
            .putString("countryCode", countryCode)
            .putString("isp", isp)
            .putString("connectionType", connectionType)
            .putString("radio", radio)
            .putString("colo", colo)
            .putInt("latencyMs", latencyMs)
            .putBoolean("darkGlass", darkGlass)
            .putBoolean("isRefreshing", isRefreshing)
            .putLong("updatedAt", System.currentTimeMillis())
            .apply()
    }

    fun setRefreshing(context: Context, refreshing: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("isRefreshing", refreshing)
            .apply()
    }

    fun read(context: Context): WidgetSnapshot {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return WidgetSnapshot(
            ip = p.getString("ip", "133.106.193.202") ?: "133.106.193.202",
            country = p.getString("country", "Japan") ?: "Japan",
            countryCode = p.getString("countryCode", "JP") ?: "JP",
            isp = p.getString("isp", "Rakuten Mobile") ?: "Rakuten Mobile",
            connectionType = p.getString("connectionType", "Cellular") ?: "Cellular",
            radio = p.getString("radio", "5G") ?: "5G",
            colo = p.getString("colo", "NRT") ?: "NRT",
            latencyMs = p.getInt("latencyMs", 36),
            darkGlass = p.getBoolean("darkGlass", true),
            isRefreshing = p.getBoolean("isRefreshing", false)
        )
    }

    suspend fun performRefreshAndUpdateAll(context: Context, showToast: Boolean = false) {
        setRefreshing(context, true)
        updateAllWidgets(context)
        try {
            val existing = read(context)
            val result = coroutineScope {
                val v4Def = async { NetworkRepository.fetchPublicIpv4() }
                val traceDef = async { NetworkRepository.fetchCloudflareTrace() }
                val pingDef = async {
                    NetworkRepository.measureHttpPing("https://dns.google/resolve?name=example.com&type=A")
                }
                Triple(v4Def.await(), traceDef.await(), pingDef.await())
            }
            val v4 = result.first
            val trace = result.second
            val ping = result.third
            val local = NetworkRepository.readNativeLocalNetwork(context)

            save(
                context = context,
                ip = v4.ip,
                country = v4.country,
                countryCode = v4.countryCode,
                isp = v4.isp,
                connectionType = local.connectionType,
                radio = local.radioLabel,
                colo = trace?.first ?: "NRT",
                latencyMs = ping?.toInt() ?: trace?.second ?: 36,
                darkGlass = existing.darkGlass,
                isRefreshing = false
            )
            updateAllWidgets(context)
            if (showToast) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "IP refreshed: ${v4.ip}", Toast.LENGTH_SHORT).show()
                }
            }
        } catch (_: Exception) {
            setRefreshing(context, false)
            updateAllWidgets(context)
            if (showToast) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, "Refresh failed — check connection", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    suspend fun updateAllWidgets(context: Context) {
        IpWidget2x2().updateAll(context)
        IpWidgetLight().updateAll(context)
        IpWidget4x1().updateAll(context)
    }
}

data class WidgetSnapshot(
    val ip: String,
    val country: String,
    val countryCode: String,
    val isp: String,
    val connectionType: String,
    val radio: String,
    val colo: String,
    val latencyMs: Int,
    val darkGlass: Boolean = true,
    val isRefreshing: Boolean = false
)

object WidgetAutoRefreshScheduler {
    private const val REQUEST_CODE = 4091

    fun schedule(context: Context, intervalSec: Int) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val intent = Intent(context, WidgetRefreshReceiver::class.java)
        val pending = PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        alarmManager.cancel(pending)
        if (intervalSec <= 0) return

        val intervalMs = intervalSec.coerceAtLeast(15) * 1000L
        alarmManager.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME,
            SystemClock.elapsedRealtime() + intervalMs,
            intervalMs,
            pending
        )
    }
}

class WidgetRefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                WidgetStateStore.performRefreshAndUpdateAll(context, showToast = false)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        WidgetStateStore.performRefreshAndUpdateAll(context, showToast = true)
    }
}

class CopyWidgetIpAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val snap = WidgetStateStore.read(context)
        withContext(Dispatchers.Main) {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            cm?.setPrimaryClip(ClipData.newPlainText("Public IP", snap.ip))
            Toast.makeText(context, "IP copied: ${snap.ip}", Toast.LENGTH_SHORT).show()
        }
    }
}

// 1. Dark Glassmorphism 2x1 Widget
class IpWidget2x2 : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetStateStore.read(context)
        provideContent {
            Compact2x1ThemedWidget(snap = snap, isDarkGlass = true)
        }
    }
}

// 2. Material You Light 2x1 Widget
class IpWidgetLight : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetStateStore.read(context)
        provideContent {
            Compact2x1ThemedWidget(snap = snap, isDarkGlass = false)
        }
    }
}

// 3. 4x1 Wide Pill Bar Widget
class IpWidget4x1 : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetStateStore.read(context)
        provideContent {
            WidePillWidgetContent(snap)
        }
    }
}

@Composable
private fun Compact2x1ThemedWidget(snap: WidgetSnapshot, isDarkGlass: Boolean) {
    val bgColor = if (isDarkGlass) Color(0xD91A2230) else Color(0xFFF8FAFC)
    val primaryInk = if (isDarkGlass) Color.White else Color(0xFF0F172A)
    val mutedInk = if (isDarkGlass) Color(0xB8CBD5E1) else Color(0xFF475569)
    val pillBg = if (isDarkGlass) Color(0xFF173D36) else Color(0xFFE6F7EE)
    val pillInk = if (isDarkGlass) Color(0xFF34D399) else Color(0xFF15803D)
    val refreshBg = if (isDarkGlass) Color(0x1FFFFFFF) else Color(0x0D0F172A)
    val flag = NetworkRepository.countryCodeToFlag(snap.countryCode)
    val shortIsp = snap.isp.substringBefore(",").take(16)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(bgColor))
            .cornerRadius(22.dp)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Column(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Top Row: Indicator + IPv4 • Connection + Generous Refresh Hitbox
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isDarkGlass) {
                        Box(
                            modifier = GlanceModifier
                                .size(7.dp)
                                .cornerRadius(4.dp)
                                .background(ColorProvider(Color(0xFF34D399)))
                        ) {}
                        Spacer(GlanceModifier.width(6.dp))
                    }
                    Text(
                        text = if (isDarkGlass) "IPv4 • ${snap.connectionType}" else "🌐 IPv4 • ${snap.connectionType}",
                        style = TextStyle(
                            color = ColorProvider(if (isDarkGlass) Color(0xFFE2E8F0) else mutedInk),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        ),
                        maxLines = 1
                    )
                }
                Spacer(GlanceModifier.defaultWeight())
                Box(
                    modifier = GlanceModifier
                        .size(34.dp)
                        .cornerRadius(17.dp)
                        .background(ColorProvider(refreshBg))
                        .clickable(actionRunCallback<RefreshWidgetAction>()),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (snap.isRefreshing) "…" else "↻",
                        style = TextStyle(
                            color = ColorProvider(primaryInk),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            Spacer(GlanceModifier.defaultWeight())

            // Center: Bold Monospace IPv4 Address (Tap to copy)
            Text(
                text = snap.ip,
                style = TextStyle(
                    color = ColorProvider(primaryInk),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                ),
                maxLines = 1,
                modifier = GlanceModifier.clickable(actionRunCallback<CopyWidgetIpAction>())
            )

            Spacer(GlanceModifier.defaultWeight())

            // Bottom Row: Flag + Country • ISP + Latency Pill
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$flag ${snap.country} • $shortIsp",
                    style = TextStyle(
                        color = ColorProvider(mutedInk),
                        fontSize = 10.sp
                    ),
                    maxLines = 1,
                    modifier = GlanceModifier.defaultWeight()
                )
                Spacer(GlanceModifier.width(6.dp))
                Box(
                    modifier = GlanceModifier
                        .background(ColorProvider(pillBg))
                        .cornerRadius(99.dp)
                        .padding(horizontal = 7.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = if (snap.isRefreshing) "..." else "${snap.latencyMs} ms",
                        style = TextStyle(
                            color = ColorProvider(pillInk),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace
                        ),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun WidePillWidgetContent(snap: WidgetSnapshot) {
    val bgColor = if (snap.darkGlass) Color(0xD91A2230) else Color(0xFFF8FAFC)
    val primaryInk = if (snap.darkGlass) Color.White else Color(0xFF0F172A)
    val mutedInk = if (snap.darkGlass) Color(0xB8CBD5E1) else Color(0xFF475569)
    val flag = NetworkRepository.countryCodeToFlag(snap.countryCode)

    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(bgColor))
            .cornerRadius(99.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = GlanceModifier.clickable(actionRunCallback<CopyWidgetIpAction>())) {
            Text(
                text = snap.ip,
                style = TextStyle(
                    color = ColorProvider(primaryInk),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                ),
                maxLines = 1
            )
            Text(
                text = if (snap.isRefreshing) "Refreshing..." else "IPv4 • Tap IP to copy",
                style = TextStyle(color = ColorProvider(mutedInk), fontSize = 10.sp),
                maxLines = 1
            )
        }

        Spacer(GlanceModifier.defaultWeight())

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${snap.isp.substringBefore(" ")} • ${snap.connectionType}",
                style = TextStyle(color = ColorProvider(primaryInk), fontSize = 11.sp),
                maxLines = 1
            )
            Text(
                text = "$flag ${snap.colo} • ${snap.latencyMs} ms",
                style = TextStyle(
                    color = ColorProvider(mutedInk),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                ),
                maxLines = 1
            )
        }

        Spacer(GlanceModifier.width(10.dp))

        Box(
            modifier = GlanceModifier
                .size(34.dp)
                .cornerRadius(17.dp)
                .background(ColorProvider(if (snap.darkGlass) Color(0x26FFFFFF) else Color(0x14000000)))
                .clickable(actionRunCallback<RefreshWidgetAction>()),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = if (snap.isRefreshing) "…" else "↻",
                style = TextStyle(color = ColorProvider(primaryInk), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            )
        }
    }
}

class IpWidget2x2Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = IpWidget2x2()
}

class IpWidgetLightReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = IpWidgetLight()
}

class IpWidget4x1Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = IpWidget4x1()
}
