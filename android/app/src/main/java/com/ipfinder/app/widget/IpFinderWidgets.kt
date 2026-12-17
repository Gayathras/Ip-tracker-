package com.ipfinder.app.widget

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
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
        darkGlass: Boolean = false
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
            darkGlass = p.getBoolean("darkGlass", false)
        )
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
    val darkGlass: Boolean = false
)

class RefreshWidgetAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val v4 = NetworkRepository.fetchPublicIpv4()
        val local = NetworkRepository.readNativeLocalNetwork(context)
        val trace = NetworkRepository.fetchCloudflareTrace()
        val ping = NetworkRepository.measureHttpPing("https://dns.google/resolve?name=example.com&type=A")
        val existing = WidgetStateStore.read(context)
        WidgetStateStore.save(
            context = context,
            ip = v4.ip,
            country = v4.country,
            countryCode = v4.countryCode,
            isp = v4.isp,
            connectionType = local.connectionType,
            radio = local.radioLabel,
            colo = trace?.first ?: "NRT",
            latencyMs = ping?.toInt() ?: trace?.second ?: 36,
            darkGlass = existing.darkGlass
        )
        IpWidget2x2().updateAll(context)
        IpWidget4x1().updateAll(context)
    }
}

class CopyWidgetIpAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters
    ) {
        val snap = WidgetStateStore.read(context)
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("Public IP", snap.ip))
        Toast.makeText(context, "IP copied: ${snap.ip}", Toast.LENGTH_SHORT).show()
    }
}

class IpWidget2x2 : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetStateStore.read(context)
        provideContent {
            Compact2x1WidgetContent(snap)
        }
    }
}

class IpWidget4x1 : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snap = WidgetStateStore.read(context)
        provideContent {
            WidePillWidgetContent(snap)
        }
    }
}

@Composable
private fun Compact2x1WidgetContent(snap: WidgetSnapshot) {
    val bgColor = if (snap.darkGlass) Color(0xCC1C1E2E) else Color(0xFFFFFFFF)
    val primaryInk = if (snap.darkGlass) Color.White else Color(0xFF111318)
    val mutedInk = if (snap.darkGlass) Color(0xB3FFFFFF) else Color(0xFF64748B)
    val flag = NetworkRepository.countryCodeToFlag(snap.countryCode)

    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(bgColor))
            .cornerRadius(24.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Column(
            modifier = GlanceModifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Top Row: Globe + Country/Network + Compact Refresh
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "🌐 ${snap.country}",
                    style = TextStyle(
                        color = ColorProvider(mutedInk),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    ),
                    maxLines = 1
                )
                Spacer(GlanceModifier.defaultWeight())
                Text(
                    text = "↻",
                    style = TextStyle(
                        color = ColorProvider(mutedInk),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    ),
                    modifier = GlanceModifier.clickable(actionRunCallback<RefreshWidgetAction>())
                )
            }

            Spacer(GlanceModifier.height(4.dp))

            // Center: Bold Monospace IPv4 Address (Tap to copy)
            Text(
                text = snap.ip,
                style = TextStyle(
                    color = ColorProvider(primaryInk),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                ),
                maxLines = 1,
                modifier = GlanceModifier.clickable(actionRunCallback<CopyWidgetIpAction>())
            )

            Spacer(GlanceModifier.height(4.dp))

            // Bottom: Compact radio, flag, latency
            Text(
                text = "$flag ${snap.connectionType} · ${snap.latencyMs} ms",
                style = TextStyle(
                    color = ColorProvider(mutedInk),
                    fontSize = 11.sp
                ),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun WidePillWidgetContent(snap: WidgetSnapshot) {
    val bgColor = if (snap.darkGlass) Color(0xCC1C1E2E) else Color(0xFFFFFFFF)
    val primaryInk = if (snap.darkGlass) Color.White else Color(0xFF111318)
    val mutedInk = if (snap.darkGlass) Color(0xB3FFFFFF) else Color(0xFF64748B)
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
                text = "IPv4 • Updated just now",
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
                .size(28.dp)
                .cornerRadius(14.dp)
                .background(ColorProvider(if (snap.darkGlass) Color(0x26FFFFFF) else Color(0x14000000)))
                .clickable(actionRunCallback<RefreshWidgetAction>()),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "↻",
                style = TextStyle(color = ColorProvider(primaryInk), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            )
        }
    }
}

class IpWidget2x2Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = IpWidget2x2()
}

class IpWidget4x1Receiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = IpWidget4x1()
}
