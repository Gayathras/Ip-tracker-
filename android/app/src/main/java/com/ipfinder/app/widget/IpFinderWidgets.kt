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
        latencyMs: Int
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
            latencyMs = p.getInt("latencyMs", 36)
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
    val latencyMs: Int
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
        WidgetStateStore.save(
            context = context,
            ip = v4.ip,
            country = v4.country,
            countryCode = v4.countryCode,
            isp = v4.isp,
            connectionType = local.connectionType,
            radio = local.radioLabel,
            colo = trace?.first ?: "NRT",
            latencyMs = ping?.toInt() ?: trace?.second ?: 36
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
            CompactGlassWidgetContent(snap)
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
private fun CompactGlassWidgetContent(snap: WidgetSnapshot) {
    val flag = NetworkRepository.countryCodeToFlag(snap.countryCode)
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(Color(0xCC1C1E2E)))
            .cornerRadius(26.dp)
            .padding(14.dp)
            .clickable(actionStartActivity<MainActivity>())
    ) {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            Row(
                modifier = GlanceModifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = GlanceModifier
                        .background(ColorProvider(Color(0x26FFFFFF)))
                        .cornerRadius(99.dp)
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "● IPv4 • ${snap.connectionType}",
                        style = TextStyle(color = ColorProvider(Color.White), fontSize = 11.sp)
                    )
                }
                Spacer(GlanceModifier.defaultWeight())
                Box(
                    modifier = GlanceModifier
                        .size(28.dp)
                        .cornerRadius(14.dp)
                        .background(ColorProvider(Color(0x1FFFFFFF)))
                        .clickable(actionRunCallback<RefreshWidgetAction>()),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "↻",
                        style = TextStyle(
                            color = ColorProvider(Color.White),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }

            Spacer(GlanceModifier.defaultWeight())

            Text(
                text = snap.ip,
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                ),
                modifier = GlanceModifier.clickable(actionRunCallback<CopyWidgetIpAction>())
            )

            Spacer(GlanceModifier.defaultWeight())

            Text(
                text = "$flag ${snap.radio} • ${snap.country} • ${snap.latencyMs} ms",
                style = TextStyle(color = ColorProvider(Color(0xB8FFFFFF)), fontSize = 11.sp)
            )
        }
    }
}

@Composable
private fun WidePillWidgetContent(snap: WidgetSnapshot) {
    val flag = NetworkRepository.countryCodeToFlag(snap.countryCode)
    Row(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(Color(0xCC1C1E2E)))
            .cornerRadius(99.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .clickable(actionStartActivity<MainActivity>()),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = GlanceModifier.clickable(actionRunCallback<CopyWidgetIpAction>())) {
            Text(
                text = snap.ip,
                style = TextStyle(
                    color = ColorProvider(Color.White),
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace
                )
            )
            Text(
                text = "IPv4 • Updated just now",
                style = TextStyle(color = ColorProvider(Color(0xA6FFFFFF)), fontSize = 10.sp)
            )
        }

        Spacer(GlanceModifier.defaultWeight())

        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = "${snap.isp.substringBefore(" ")} • ${snap.connectionType}",
                style = TextStyle(color = ColorProvider(Color.White), fontSize = 11.sp)
            )
            Text(
                text = "$flag ${snap.colo} • ${snap.latencyMs} ms",
                style = TextStyle(
                    color = ColorProvider(Color(0xB8FFFFFF)),
                    fontSize = 10.sp,
                    fontFamily = FontFamily.Monospace
                )
            )
        }

        Spacer(GlanceModifier.width(10.dp))

        Box(
            modifier = GlanceModifier
                .size(28.dp)
                .cornerRadius(14.dp)
                .background(ColorProvider(Color(0x26FFFFFF)))
                .clickable(actionRunCallback<RefreshWidgetAction>()),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "↻",
                style = TextStyle(color = ColorProvider(Color.White), fontSize = 14.sp, fontWeight = FontWeight.Bold)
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
