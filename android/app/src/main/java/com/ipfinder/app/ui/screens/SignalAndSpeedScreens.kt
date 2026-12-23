package com.ipfinder.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ipfinder.app.data.*
import com.ipfinder.app.ui.theme.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

internal val UploadBlue = Color(0xFF3B82F6)

private fun signalScoreColor(score: Int): Color = when {
    score >= 78 -> GreenLatency
    score >= 52 -> AmberLatency
    else -> RedLatency
}

private fun formatSpeedRelativeTime(timestampMillis: Long): String {
    val deltaSec = ((System.currentTimeMillis() - timestampMillis) / 1000L).coerceAtLeast(0L)
    return when {
        deltaSec < 10L -> "Just now"
        deltaSec < 60L -> "${deltaSec}s ago"
        deltaSec < 3600L -> "${deltaSec / 60L}m ago"
        deltaSec < 86400L -> "${deltaSec / 3600L}h ago"
        else -> "${deltaSec / 86400L}d ago"
    }
}

private fun computeGaugeScaleMbps(mbps: Float): Int = when {
    mbps <= 10f -> 10
    mbps <= 25f -> 25
    mbps <= 50f -> 50
    mbps <= 100f -> 100
    mbps <= 250f -> 250
    mbps <= 500f -> 500
    else -> 1000
}

@Composable
fun SignalStrengthScreen() {
    val context = LocalContext.current
    var samples by remember { mutableStateOf<List<SignalStrengthInfo>>(emptyList()) }
    var isMonitoring by remember { mutableStateOf(true) }

    fun sampleNow() {
        val snap = NetworkRepository.readSignalStrength(context)
        samples = (samples + snap).takeLast(24)
    }

    LaunchedEffect(isMonitoring) {
        if (samples.isEmpty()) sampleNow()
        while (isMonitoring) {
            delay(1600L)
            sampleNow()
        }
    }

    val latest = samples.lastOrNull() ?: SignalStrengthInfo()
    val accent = signalScoreColor(latest.qualityScore)
    val dbmValues = samples.mapNotNull { it.dbm }
    val avgDbm = if (dbmValues.isNotEmpty()) dbmValues.average().toInt() else null
    val bestDbm = dbmValues.maxOrNull()
    val lowDbm = dbmValues.minOrNull()

    val isWifi = latest.connectionType == "Wi-Fi"
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.background)
                                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isWifi) Icons.Outlined.Wifi else Icons.Outlined.SignalCellularAlt,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Column {
                                Text(
                                    text = "${latest.connectionType} · ${latest.radioLabel}",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = "${if (isMonitoring) "Live sampling" else "Paused"} · ${latest.sourceLabel}",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = accent.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = latest.qualityLabel,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = accent,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Radial dBm Gauge + 4-bar meter
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(178.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(196.dp)) {
                            val strokeW = 12.dp.toPx()
                            val inset = strokeW / 2f + 4.dp.toPx()
                            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                            val topLeft = Offset(inset, inset)

                            drawArc(
                                color = trackColor,
                                startAngle = 150f,
                                sweepAngle = 240f,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )
                            val sweep = (240f * (latest.qualityScore.coerceIn(0, 100) / 100f)).coerceAtLeast(3f)
                            drawArc(
                                color = accent,
                                startAngle = 150f,
                                sweepAngle = sweep,
                                useCenter = false,
                                topLeft = topLeft,
                                size = arcSize,
                                style = Stroke(width = strokeW, cap = StrokeCap.Round)
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(top = 18.dp)
                        ) {
                            Text(
                                text = latest.dbm?.toString() ?: "${latest.qualityScore}",
                                style = MonoTextStyle.copy(fontSize = 38.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = if (latest.dbm != null) "dBm · ${latest.qualityScore}%" else "% quality",
                                style = MonoTextStyle.copy(fontSize = 12.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                verticalAlignment = Alignment.Bottom,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier.height(18.dp)
                            ) {
                                for (bar in 1..4) {
                                    val active = latest.bars >= bar
                                    Box(
                                        modifier = Modifier
                                            .width(6.dp)
                                            .height((bar * 4).dp)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(if (active) accent else trackColor)
                                    )
                                }
                            }
                        }
                    }

                    // Signal History Trend Card
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (dbmValues.isNotEmpty()) "RSSI history (dBm)" else "Signal quality trend",
                                style = MonoTextStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (dbmValues.isNotEmpty()) "-45 dBm" else "100%",
                                style = MonoTextStyle.copy(fontSize = 11.sp),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(86.dp)
                        ) {
                            val w = size.width
                            val h = size.height
                            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
                            for (frac in listOf(0.25f, 0.5f, 0.75f)) {
                                drawLine(
                                    color = gridColor,
                                    start = Offset(0f, h * frac),
                                    end = Offset(w, h * frac),
                                    strokeWidth = 1f,
                                    pathEffect = dash
                                )
                            }

                            if (samples.size >= 2) {
                                val useDbm = dbmValues.size >= 2
                                val minV = if (useDbm) -115f else 0f
                                val maxV = if (useDbm) -45f else 100f
                                val path = Path()
                                val area = Path()
                                samples.forEachIndexed { idx, s ->
                                    val x = (idx.toFloat() / (samples.size - 1).coerceAtLeast(1)) * w
                                    val raw = if (useDbm) (s.dbm?.toFloat() ?: -85f) else s.qualityScore.toFloat()
                                    val ratio = ((raw - minV) / (maxV - minV)).coerceIn(0f, 1f)
                                    val y = h - 8f - ratio * (h - 16f)
                                    if (idx == 0) {
                                        path.moveTo(x, y)
                                        area.moveTo(x, h)
                                        area.lineTo(x, y)
                                    } else {
                                        path.lineTo(x, y)
                                        area.lineTo(x, y)
                                    }
                                }
                                area.lineTo(w, h)
                                area.close()
                                drawPath(
                                    path = area,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(accent.copy(alpha = 0.24f), Color.Transparent)
                                    )
                                )
                                drawPath(
                                    path = path,
                                    color = accent,
                                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }

                        if (dbmValues.isNotEmpty()) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            Row(modifier = Modifier.fillMaxWidth()) {
                                SignalMiniStat("Avg", avgDbm?.let { "$it dBm" } ?: "—", Modifier.weight(1f))
                                SignalMiniStat("Best", bestDbm?.let { "$it dBm" } ?: "—", Modifier.weight(1f))
                                SignalMiniStat("Lowest", lowDbm?.let { "$it dBm" } ?: "—", Modifier.weight(1f))
                            }
                        }
                    }

                    // Hardware / Link Detail Rows
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SignalDetailRow("Connection type", latest.connectionType)
                        SignalDetailRow("Band / Radio", latest.bandLabel ?: latest.radioLabel)
                        latest.frequencyMhz?.let {
                            SignalDetailRow("Frequency", "$it MHz")
                        }
                        latest.linkSpeedMbps?.let {
                            SignalDetailRow("Link speed", "$it Mbps")
                        }
                        if (latest.txLinkSpeedMbps != null && latest.rxLinkSpeedMbps != null) {
                            SignalDetailRow("Tx / Rx rate", "${latest.txLinkSpeedMbps} / ${latest.rxLinkSpeedMbps} Mbps")
                        }
                        latest.downstreamBandwidthKbps?.let {
                            SignalDetailRow("OS downlink cap", "${it / 1000} Mbps")
                        }
                        latest.upstreamBandwidthKbps?.let {
                            SignalDetailRow("OS uplink cap", "${it / 1000} Mbps")
                        }
                    }

                    // Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { isMonitoring = !isMonitoring },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                        ) {
                            Icon(
                                imageVector = if (isMonitoring) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isMonitoring) "Pause monitor" else "Resume monitor")
                        }

                        OutlinedButton(
                            onClick = { sampleNow() },
                            shape = CircleShape,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.height(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Sample")
                        }
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = null,
                            modifier = Modifier
                                .size(15.dp)
                                .padding(top = 1.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (latest.isEstimated) {
                                "Hardware RSSI is restricted on this network; showing Android link estimates."
                            } else {
                                "Live readings from Android ConnectivityManager, WifiManager, and TelephonyManager."
                            },
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            lineHeight = 15.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SignalMiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MonoTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun SignalDetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun SpeedTestScreen(
    connectionType: String,
    history: List<SpeedTestResult>,
    onSaveResult: (SpeedTestResult) -> Unit,
    onClearHistory: () -> Unit,
    onShareText: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember(context) { context.getSharedPreferences("ipfinder_speed_prefs", android.content.Context.MODE_PRIVATE) }
    var durationSec by remember { mutableIntStateOf(prefs.getInt("durationSec", 8).coerceIn(3, 60)) }
    var state by remember { mutableStateOf(SpeedTestProgress()) }
    var testJob by remember { mutableStateOf<Job?>(null) }
    var activeRunId by remember { mutableIntStateOf(0) }

    fun updateDuration(next: Int) {
        val clamped = next.coerceIn(3, 60)
        durationSec = clamped
        prefs.edit().putInt("durationSec", clamped).apply()
    }

    val isRunning = state.phase == SpeedTestPhase.PING ||
        state.phase == SpeedTestPhase.DOWNLOAD ||
        state.phase == SpeedTestPhase.UPLOAD

    DisposableEffect(Unit) {
        onDispose {
            activeRunId += 1
            testJob?.cancel()
        }
    }

    fun startTest() {
        testJob?.cancel()
        val myRunId = activeRunId + 1
        activeRunId = myRunId
        state = SpeedTestProgress(phase = SpeedTestPhase.PING, progress = 0.02f)
        val runDuration = durationSec
        testJob = scope.launch {
            NetworkRepository.runSpeedTest(phaseDurationSec = runDuration) { update ->
                scope.launch {
                    if (activeRunId != myRunId) return@launch
                    state = update
                    if (update.phase == SpeedTestPhase.COMPLETE &&
                        update.downloadMbps != null &&
                        update.pingMs != null
                    ) {
                        onSaveResult(
                            SpeedTestResult(
                                id = System.currentTimeMillis().toString(),
                                downloadMbps = update.downloadMbps,
                                uploadMbps = update.uploadMbps ?: 0f,
                                pingMs = update.pingMs,
                                jitterMs = update.jitterMs ?: 0f,
                                serverLabel = update.serverLabel,
                                connectionType = connectionType,
                                timestampMillis = System.currentTimeMillis()
                            )
                        )
                    }
                }
            }
        }
    }

    fun stopTest() {
        activeRunId += 1
        testJob?.cancel()
        testJob = null
        state = state.copy(phase = SpeedTestPhase.CANCELLED, currentMbps = 0f)
    }

    val maxSeen = max(
        10f,
        max(
            state.currentMbps,
            max(
                state.downloadCurve.maxOrNull() ?: 0f,
                state.uploadCurve.maxOrNull() ?: 0f
            )
        )
    )
    val scaleMax = computeGaugeScaleMbps(maxSeen)
    val gaugeColor = when (state.phase) {
        SpeedTestPhase.UPLOAD -> UploadBlue
        SpeedTestPhase.PING -> AmberLatency
        SpeedTestPhase.ERROR -> RedLatency
        else -> GreenLatency
    }
    val phaseLabel = when (state.phase) {
        SpeedTestPhase.IDLE -> "Ready to test"
        SpeedTestPhase.PING -> "Measuring ping & jitter"
        SpeedTestPhase.DOWNLOAD -> "Testing download"
        SpeedTestPhase.UPLOAD -> "Testing upload"
        SpeedTestPhase.COMPLETE -> "Test complete"
        SpeedTestPhase.CANCELLED -> "Test stopped"
        SpeedTestPhase.ERROR -> "Test failed"
    }
    val displayMbps = if (state.phase == SpeedTestPhase.COMPLETE) {
        state.downloadMbps ?: 0f
    } else {
        state.currentMbps
    }
    val trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Header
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
                                imageVector = Icons.Outlined.Speed,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${state.serverLabel} · $connectionType",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "Scale $scaleMax Mbps",
                            style = MonoTextStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Speedometer Gauge
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(190.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.size(210.dp)) {
                                val strokeW = 13.dp.toPx()
                                val inset = strokeW / 2f + 4.dp.toPx()
                                val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                                val topLeft = Offset(inset, inset)

                                drawArc(
                                    color = trackColor,
                                    startAngle = 150f,
                                    sweepAngle = 240f,
                                    useCenter = false,
                                    topLeft = topLeft,
                                    size = arcSize,
                                    style = Stroke(width = strokeW, cap = StrokeCap.Round)
                                )

                                if ((isRunning || state.phase == SpeedTestPhase.COMPLETE) && displayMbps > 0f) {
                                    val frac = (displayMbps / scaleMax.toFloat()).coerceIn(0.01f, 1f)
                                    drawArc(
                                        color = gaugeColor,
                                        startAngle = 150f,
                                        sweepAngle = 240f * frac,
                                        useCenter = false,
                                        topLeft = topLeft,
                                        size = arcSize,
                                        style = Stroke(width = strokeW, cap = StrokeCap.Round)
                                    )
                                }
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(top = 18.dp)
                            ) {
                                Text(
                                    text = if (state.phase == SpeedTestPhase.PING && state.pingMs != null) {
                                        String.format("%.0f", state.pingMs)
                                    } else {
                                        String.format("%.1f", displayMbps)
                                    },
                                    style = MonoTextStyle.copy(fontSize = 40.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Text(
                                    text = if (state.phase == SpeedTestPhase.PING) "ms" else "Mbps",
                                    style = MonoTextStyle.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                val remainingLabel = when (state.phase) {
                                    SpeedTestPhase.DOWNLOAD -> {
                                        val frac = ((state.progress - 0.18f) / 0.41f).coerceIn(0f, 1f)
                                        " · ${kotlin.math.ceil(durationSec * (1f - frac)).toInt().coerceAtLeast(0)}s"
                                    }
                                    SpeedTestPhase.UPLOAD -> {
                                        val frac = ((state.progress - 0.61f) / 0.37f).coerceIn(0f, 1f)
                                        " · ${kotlin.math.ceil(durationSec * (1f - frac)).toInt().coerceAtLeast(0)}s"
                                    }
                                    else -> ""
                                }
                                Text(
                                    text = "$phaseLabel$remainingLabel",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (isRunning) {
                            LinearProgressIndicator(
                                progress = { state.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = gaugeColor,
                                trackColor = trackColor
                            )
                        }
                    }

                    // Error / Partial Warning notice
                    if (state.phase == SpeedTestPhase.ERROR && state.errorMessage != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(RedLatency.copy(alpha = 0.1f))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = RedLatency,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = state.errorMessage ?: "Test failed",
                                fontSize = 12.sp,
                                color = RedLatency
                            )
                        }
                    } else if (state.phase == SpeedTestPhase.COMPLETE && state.errorMessage != null) {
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
                                imageVector = Icons.Outlined.ErrorOutline,
                                contentDescription = null,
                                tint = AmberLatency,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = state.errorMessage ?: "",
                                fontSize = 12.sp,
                                color = AmberLatency
                            )
                        }
                    }

                    // Custom Test Duration Timer
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                    imageVector = Icons.Outlined.Timer,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "Custom test timer",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Text(
                                text = "${durationSec}s / phase",
                                style = MonoTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(5, 10, 15, 30).forEach { sec ->
                                val selected = durationSec == sec
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                    border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.8f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable(enabled = !isRunning) { updateDuration(sec) }
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = "${sec}s",
                                            style = MonoTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
                                        )
                                    }
                                }
                            }
                        }

                        Slider(
                            value = durationSec.toFloat(),
                            onValueChange = { if (!isRunning) updateDuration(it.toInt()) },
                            valueRange = 3f..60f,
                            enabled = !isRunning
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("3s", style = MonoTextStyle.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("Est. total ~${durationSec * 2 + 2}s", style = MonoTextStyle.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("60s", style = MonoTextStyle.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }

                    // 4 Metric Tiles (2x2)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SpeedMetricTile(
                                label = "Download",
                                value = state.downloadMbps?.let { String.format("%.1f", it) } ?: "—",
                                unit = "Mbps",
                                accent = GreenLatency,
                                icon = Icons.Outlined.ArrowDownward,
                                modifier = Modifier.weight(1f)
                            )
                            SpeedMetricTile(
                                label = "Upload",
                                value = state.uploadMbps?.let { String.format("%.1f", it) } ?: "—",
                                unit = "Mbps",
                                accent = UploadBlue,
                                icon = Icons.Outlined.ArrowUpward,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SpeedMetricTile(
                                label = "Ping",
                                value = state.pingMs?.let { String.format("%.1f", it) } ?: "—",
                                unit = "ms",
                                accent = AmberLatency,
                                icon = null,
                                modifier = Modifier.weight(1f)
                            )
                            SpeedMetricTile(
                                label = "Jitter",
                                value = state.jitterMs?.let { String.format("%.1f", it) } ?: "—",
                                unit = "ms",
                                accent = MaterialTheme.colorScheme.onSurfaceVariant,
                                icon = null,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Live Throughput Profile Curve
                    if (state.downloadCurve.size >= 2 || state.uploadCurve.size >= 2) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Throughput profile",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("— DL", style = MonoTextStyle.copy(fontSize = 11.sp), color = GreenLatency)
                                    Text("— UL", style = MonoTextStyle.copy(fontSize = 11.sp), color = UploadBlue)
                                }
                            }
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(72.dp)
                            ) {
                                val w = size.width
                                val h = size.height
                                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
                                for (frac in listOf(0.33f, 0.66f)) {
                                    drawLine(
                                        color = gridColor,
                                        start = Offset(0f, h * frac),
                                        end = Offset(w, h * frac),
                                        strokeWidth = 1f,
                                        pathEffect = dash
                                    )
                                }

                                fun drawCurve(points: List<Float>, color: Color) {
                                    if (points.size < 2) return
                                    val path = Path()
                                    points.forEachIndexed { idx, value ->
                                        val x = (idx.toFloat() / (points.size - 1).coerceAtLeast(1)) * w
                                        val y = h - 6f - min(1f, value / scaleMax.toFloat()) * (h - 12f)
                                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                                    }
                                    drawPath(
                                        path = path,
                                        color = color,
                                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                }

                                drawCurve(state.downloadCurve, GreenLatency)
                                drawCurve(state.uploadCurve, UploadBlue)
                            }
                        }
                    }

                    // Primary Controls
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isRunning) {
                            Button(
                                onClick = { stopTest() },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RedLatency,
                                    contentColor = Color.White
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop test", fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Button(
                                onClick = { startTest() },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Outlined.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    if (state.phase == SpeedTestPhase.COMPLETE) "Run again" else "Start speed test",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (state.phase == SpeedTestPhase.COMPLETE) {
                            OutlinedButton(
                                onClick = {
                                    val report = buildString {
                                        appendLine("IP Finder Speed Test ($connectionType)")
                                        appendLine("Download: ${String.format("%.1f", state.downloadMbps ?: 0f)} Mbps")
                                        appendLine("Upload: ${String.format("%.1f", state.uploadMbps ?: 0f)} Mbps")
                                        appendLine("Ping: ${String.format("%.1f", state.pingMs ?: 0f)} ms (Jitter ${String.format("%.1f", state.jitterMs ?: 0f)} ms)")
                                        append("Server: ${state.serverLabel}")
                                    }
                                    onShareText(report)
                                },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Share")
                            }
                        }
                    }
                }
            }
        }

        // Speed Test History
        if (history.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "RECENT TESTS (${history.size})",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onClearHistory() }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.DeleteOutline,
                                    contentDescription = "Clear speed test history",
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text("Clear", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        history.forEachIndexed { idx, item ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text(
                                            text = "↓ ${String.format("%.1f", item.downloadMbps)}",
                                            style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                            color = GreenLatency
                                        )
                                        Text(
                                            text = "↑ ${String.format("%.1f", item.uploadMbps)}",
                                            style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                                            color = UploadBlue
                                        )
                                        Text(
                                            text = "${String.format("%.0f", item.pingMs)} ms",
                                            style = MonoTextStyle.copy(fontSize = 13.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "${item.connectionType} · ${item.serverLabel}",
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = formatSpeedRelativeTime(item.timestampMillis),
                                    style = MonoTextStyle.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun SpeedMetricTile(
    label: String,
    value: String,
    unit: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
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
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = accent)
            }
            Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                text = value,
                style = MonoTextStyle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = unit,
                style = MonoTextStyle.copy(fontSize = 11.sp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 1.dp)
            )
        }
    }
}
