package com.ipfinder.app.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.ipfinder.app.data.DataUsageStore
import com.ipfinder.app.service.SpeedMonitorService
import com.ipfinder.app.ui.theme.*
import kotlinx.coroutines.delay
import kotlin.math.max

@Composable
fun DataUsageScreen() {
    val context = LocalContext.current
    val traffic by DataUsageStore.state.collectAsState()

    var rxSamples by remember { mutableStateOf(List(24) { 0L }) }
    var txSamples by remember { mutableStateOf(List(24) { 0L }) }
    var confirmReset by remember { mutableStateOf(false) }
    var permissionNotice by remember { mutableStateOf<String?>(null) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionNotice = null
            SpeedMonitorService.start(context)
        } else {
            DataUsageStore.setMeterEnabled(context, false)
            permissionNotice = "Notification permission is required to show the live speed meter in the status bar."
        }
    }

    LaunchedEffect(traffic.rxBytesPerSec, traffic.txBytesPerSec) {
        rxSamples = (rxSamples.drop(1) + traffic.rxBytesPerSec)
        txSamples = (txSamples.drop(1) + traffic.txBytesPerSec)
    }

    LaunchedEffect(confirmReset) {
        if (confirmReset) {
            delay(3000L)
            confirmReset = false
        }
    }

    fun toggleStatusBarMeter(enable: Boolean) {
        if (enable) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) {
                    notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    return
                }
            }
            permissionNotice = null
            SpeedMonitorService.start(context)
        } else {
            DataUsageStore.setMeterEnabled(context, false)
            SpeedMonitorService.stop(context)
        }
    }

    val last7 = remember(traffic.history, traffic.todayRecord) {
        DataUsageStore.getLast7Days(traffic.history)
    }
    val weekWifi = last7.sumOf { it.second.wifiTotal }
    val weekMobile = last7.sumOf { it.second.mobileTotal }
    val weekTotal = weekWifi + weekMobile
    val allWifi = traffic.history.sumOf { it.wifiTotal }
    val allMobile = traffic.history.sumOf { it.mobileTotal }
    val allTotal = allWifi + allMobile
    val maxDayBytes = max(1024L * 1024L, last7.maxOfOrNull { it.second.total } ?: 0L)

    val limitBytes = traffic.dailyLimitMb.toLong().coerceAtLeast(1L) * 1024L * 1024L
    val limitFrac = (traffic.todayRecord.total.toFloat() / limitBytes.toFloat()).coerceIn(0f, 1f)
    val isNearLimit = limitFrac >= 0.8f
    val isOverLimit = traffic.todayRecord.total >= limitBytes

    val sparkMax = max(1024L, max(rxSamples.maxOrNull() ?: 0L, txSamples.maxOrNull() ?: 0L)).toFloat()
    val outlineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Card 1: Status bar meter toggle + live Rx/Tx cards + sparkline
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Status bar speed meter",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = "Pin live download speed in your Android status bar & track usage in the background.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = traffic.statusBarMeterEnabled,
                            onCheckedChange = ::toggleStatusBarMeter
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Show live meter pill in top bar",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Switch(
                            checked = traffic.showInTopBar,
                            onCheckedChange = { DataUsageStore.setShowInTopBar(context, it) }
                        )
                    }

                    if (traffic.statusBarMeterEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Hidden by phone UI?",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                        Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS).apply {
                                            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                            putExtra(Settings.EXTRA_CHANNEL_ID, SpeedMonitorService.CHANNEL_ID)
                                        }
                                    } else {
                                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = android.net.Uri.parse("package:${context.packageName}")
                                        }
                                    }
                                    try {
                                        context.startActivity(intent)
                                    } catch (_: Exception) {
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                            ) {
                                Text("Status bar settings", fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    if (permissionNotice != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(AmberLatency.copy(alpha = 0.12f))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = AmberLatency,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = permissionNotice ?: "",
                                fontSize = 12.sp,
                                color = AmberLatency
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ArrowDownward,
                                    contentDescription = null,
                                    tint = GreenLatency,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text("Download", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = DataUsageStore.formatRate(traffic.rxBytesPerSec),
                                style = MonoTextStyle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1
                            )
                            Text(
                                text = "Session ${DataUsageStore.formatDataBytes(traffic.sessionRx)}",
                                style = MonoTextStyle.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.ArrowUpward,
                                    contentDescription = null,
                                    tint = UploadBlue,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text("Upload", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(
                                text = DataUsageStore.formatRate(traffic.txBytesPerSec),
                                style = MonoTextStyle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1
                            )
                            Text(
                                text = "Session ${DataUsageStore.formatDataBytes(traffic.sessionTx)}",
                                style = MonoTextStyle.copy(fontSize = 10.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Live Sparkline
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Live throughput", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "Peak ${DataUsageStore.formatRate(sparkMax.toLong())}",
                                style = MonoTextStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(62.dp)
                        ) {
                            val baselineY = size.height - 6f
                            drawLine(
                                color = outlineColor,
                                start = Offset(0f, baselineY),
                                end = Offset(size.width, baselineY),
                                strokeWidth = 1.dp.toPx()
                            )
                            val count = rxSamples.size.coerceAtLeast(2)
                            val stepX = size.width / (count - 1).toFloat()
                            val usableH = size.height - 12f

                            val rxPath = Path()
                            rxSamples.forEachIndexed { idx, v ->
                                val x = idx * stepX
                                val y = baselineY - (v.toFloat() / sparkMax).coerceIn(0f, 1f) * usableH
                                if (idx == 0) rxPath.moveTo(x, y) else rxPath.lineTo(x, y)
                            }
                            drawPath(
                                path = rxPath,
                                color = GreenLatency,
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )

                            val txPath = Path()
                            txSamples.forEachIndexed { idx, v ->
                                val x = idx * stepX
                                val y = baselineY - (v.toFloat() / sparkMax).coerceIn(0f, 1f) * usableH
                                if (idx == 0) txPath.moveTo(x, y) else txPath.lineTo(x, y)
                            }
                            drawPath(
                                path = txPath,
                                color = UploadBlue,
                                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )
                        }
                    }
                }
            }
        }

        // Card 2: Usage Summary & 7-Day Stacked Bar Chart
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Data usage summary",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (traffic.activeConnection == "Wi-Fi") Icons.Outlined.Wifi else Icons.Outlined.Smartphone,
                                contentDescription = null,
                                tint = if (traffic.activeConnection == "Wi-Fi") GreenLatency else AmberLatency,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = traffic.activeConnection,
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        UsageSummaryTile(
                            label = "Today",
                            total = traffic.todayRecord.total,
                            wifi = traffic.todayRecord.wifiTotal,
                            mobile = traffic.todayRecord.mobileTotal,
                            modifier = Modifier.weight(1f)
                        )
                        UsageSummaryTile(
                            label = "7 days",
                            total = weekTotal,
                            wifi = weekWifi,
                            mobile = weekMobile,
                            modifier = Modifier.weight(1f)
                        )
                        UsageSummaryTile(
                            label = "All time",
                            total = allTotal,
                            wifi = allWifi,
                            mobile = allMobile,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Legend
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Last 7 days", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(GreenLatency))
                                Text("Wi-Fi", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Box(Modifier.size(8.dp).clip(RoundedCornerShape(2.dp)).background(AmberLatency))
                                Text("Mobile", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    // Stacked Bar Chart
                    val barTrackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        last7.forEach { (label, rec) ->
                            Column(
                                modifier = Modifier.weight(1f),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height(84.dp)
                                ) {
                                    drawRoundRect(
                                        color = barTrackColor,
                                        topLeft = Offset.Zero,
                                        size = size,
                                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                                    )
                                    val wifiH = ((rec.wifiTotal.toFloat() / maxDayBytes.toFloat()) * size.height)
                                    val mobH = ((rec.mobileTotal.toFloat() / maxDayBytes.toFloat()) * size.height)
                                    if (rec.wifiTotal > 0L) {
                                        val h = max(3.dp.toPx(), wifiH)
                                        drawRoundRect(
                                            color = GreenLatency,
                                            topLeft = Offset(0f, size.height - h),
                                            size = Size(size.width, h),
                                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                        )
                                    }
                                    if (rec.mobileTotal > 0L) {
                                        val h = max(3.dp.toPx(), mobH)
                                        val bottom = size.height - (if (rec.wifiTotal > 0L) max(3.dp.toPx(), wifiH) else 0f)
                                        val top = (bottom - h).coerceAtLeast(0f)
                                        drawRoundRect(
                                            color = AmberLatency,
                                            topLeft = Offset(0f, top),
                                            size = Size(size.width, (bottom - top).coerceAtLeast(0f)),
                                            cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                                        )
                                    }
                                }
                                Text(
                                    text = label,
                                    style = MonoTextStyle.copy(fontSize = 10.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }
        }

        // Card 3: Daily Limit Alert + Reset
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Notifications,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                            Text("Daily usage limit", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        Text(
                            text = if (traffic.dailyLimitMb >= 1024) {
                                String.format("%.1f GB", traffic.dailyLimitMb / 1024f)
                            } else {
                                "${traffic.dailyLimitMb} MB"
                            },
                            style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        )
                    }

                    LinearProgressIndicator(
                        progress = { limitFrac },
                        color = when {
                            isOverLimit -> RedLatency
                            isNearLimit -> AmberLatency
                            else -> GreenLatency
                        },
                        trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(7.dp)
                            .clip(CircleShape)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${DataUsageStore.formatDataBytes(traffic.todayRecord.total)} used today",
                            style = MonoTextStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${(limitFrac * 100f).toInt()}%",
                            style = MonoTextStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (isNearLimit) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background((if (isOverLimit) RedLatency else AmberLatency).copy(alpha = 0.12f))
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = if (isOverLimit) RedLatency else AmberLatency,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isOverLimit) "Daily data limit reached." else "Approaching your daily data limit.",
                                fontSize = 12.sp,
                                color = if (isOverLimit) RedLatency else AmberLatency
                            )
                        }
                    }

                    Slider(
                        value = traffic.dailyLimitMb.toFloat(),
                        onValueChange = { raw ->
                            val snapped = ((raw / 50f).toInt() * 50).coerceIn(50, 5120)
                            DataUsageStore.setDailyLimitMb(context, snapped)
                        },
                        valueRange = 50f..5120f
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("50 MB – 5 GB", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(
                            onClick = {
                                if (confirmReset) {
                                    DataUsageStore.resetAll(context)
                                    rxSamples = List(24) { 0L }
                                    txSamples = List(24) { 0L }
                                    confirmReset = false
                                } else {
                                    confirmReset = true
                                }
                            },
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                            colors = if (confirmReset) {
                                ButtonDefaults.outlinedButtonColors(
                                    containerColor = RedLatency,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            } else {
                                ButtonDefaults.outlinedButtonColors()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (confirmReset) "Tap again to reset" else "Reset stats",
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UsageSummaryTile(
    label: String,
    total: Long,
    wifi: Long,
    mobile: Long,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text = DataUsageStore.formatDataBytes(total),
            style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1
        )
        Text(
            text = "W ${DataUsageStore.formatDataBytes(wifi)}",
            style = MonoTextStyle.copy(fontSize = 9.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = "M ${DataUsageStore.formatDataBytes(mobile)}",
            style = MonoTextStyle.copy(fontSize = 9.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}
