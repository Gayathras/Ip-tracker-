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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ipfinder.app.data.*
import com.ipfinder.app.ui.theme.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.min

private fun formatDataAmount(bytes: Long): Pair<String, String> =
    if (bytes >= 1_000_000_000L) {
        String.format("%.2f", bytes / 1_000_000_000.0) to "GB"
    } else {
        String.format("%.1f", bytes / 1_000_000.0) to "MB"
    }

private fun formatElapsed(sec: Float): String {
    val total = sec.toInt().coerceAtLeast(0)
    val m = total / 60
    val s = total % 60
    return "$m:${s.toString().padStart(2, '0')}"
}

@Composable
fun DataWasterScreen(connectionType: String) {
    val scope = rememberCoroutineScope()
    var targetMb by remember { mutableStateOf<Int?>(100) }
    var threads by remember { mutableIntStateOf(2) }
    var activeRunId by remember { mutableIntStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }
    var progress by remember {
        mutableStateOf(DataWasterProgress(targetBytes = 100L * 1_000_000L))
    }

    val isRunning = progress.status == ToolRunStatus.RUNNING

    DisposableEffect(Unit) {
        onDispose {
            activeRunId += 1
            job?.cancel()
        }
    }

    fun startWaster() {
        job?.cancel()
        val myRunId = activeRunId + 1
        activeRunId = myRunId
        val capBytes = targetMb?.let { it.toLong() * 1_000_000L }
        progress = DataWasterProgress(
            status = ToolRunStatus.RUNNING,
            targetBytes = capBytes,
            activeThreads = threads
        )
        job = scope.launch {
            NetworkRepository.runDataWaster(capBytes, threads) { update ->
                scope.launch {
                    if (activeRunId != myRunId) return@launch
                    progress = update
                }
            }
        }
    }

    fun stopWaster() {
        activeRunId += 1
        job?.cancel()
        job = null
        progress = progress.copy(status = ToolRunStatus.CANCELLED, activeThreads = 0, currentMbps = 0f)
    }

    fun resetWaster() {
        activeRunId += 1
        job?.cancel()
        job = null
        progress = DataWasterProgress(targetBytes = targetMb?.let { it.toLong() * 1_000_000L })
    }

    val (amtValue, amtUnit) = formatDataAmount(progress.bytesDownloaded)
    val capPct = targetMb?.let { cap ->
        if (cap > 0) (progress.bytesDownloaded.toFloat() / (cap.toFloat() * 1_000_000f)).coerceIn(0f, 1f) else 0f
    } ?: 0f
    val capLabel = when (val m = targetMb) {
        null -> "Unlimited"
        else -> if (m >= 1024) "${String.format("%.1f", m / 1024f)} GB" else "$m MB"
    }
    val caps = listOf("50 MB" to 50, "100 MB" to 100, "250 MB" to 250, "500 MB" to 500, "1 GB" to 1024, "No limit" to null)
    val peakCurve = max(10f, progress.curve.maxOrNull() ?: 0f)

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
                                imageVector = Icons.Outlined.LocalFireDepartment,
                                contentDescription = null,
                                modifier = Modifier.size(17.dp),
                                tint = AmberLatency
                            )
                            Text(
                                text = "Controlled bandwidth burn · $connectionType",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = if (isRunning) "${progress.activeThreads} streams" else "Idle",
                            style = MonoTextStyle.copy(fontSize = 11.sp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (connectionType == "Cellular") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(AmberLatency.copy(alpha = 0.12f))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.WarningAmber,
                                contentDescription = null,
                                tint = AmberLatency,
                                modifier = Modifier.size(17.dp)
                            )
                            Text(
                                text = "You are on cellular data. Set a safety cap below to avoid unexpected mobile data charges.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }

                    // Consumed hero readout
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = amtValue,
                                style = MonoTextStyle.copy(fontSize = 44.sp, fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onBackground
                            )
                            Text(
                                text = amtUnit,
                                style = MonoTextStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Medium),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp)
                            )
                        }
                        Text(
                            text = when (progress.status) {
                                ToolRunStatus.COMPLETE -> "Target cap reached"
                                ToolRunStatus.CANCELLED -> "Stopped by user"
                                ToolRunStatus.ERROR -> "Interrupted"
                                else -> if (targetMb != null) "Target cap: $capLabel" else "Unlimited (manual stop)"
                            },
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (targetMb != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { capPct },
                                modifier = Modifier
                                    .fillMaxWidth(0.85f)
                                    .height(7.dp)
                                    .clip(CircleShape),
                                color = AmberLatency,
                                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
                            )
                        }
                    }

                    // 3 Stat Tiles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WasterMiniTile(
                            label = "Live rate",
                            value = String.format("%.1f", progress.currentMbps),
                            sub = "${String.format("%.1f", progress.currentMbps / 8f)} MB/s",
                            modifier = Modifier.weight(1f)
                        )
                        WasterMiniTile(
                            label = "Average",
                            value = String.format("%.1f", progress.avgMbps),
                            sub = "Mbps",
                            modifier = Modifier.weight(1f)
                        )
                        WasterMiniTile(
                            label = "Elapsed",
                            value = formatElapsed(progress.elapsedSec),
                            sub = "mm:ss",
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (progress.curve.size >= 2) {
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
                                Text("Throughput load", style = MonoTextStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("Peak ${peakCurve.toInt()} Mbps", style = MonoTextStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Canvas(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(70.dp)
                            ) {
                                val w = size.width
                                val h = size.height
                                val p = Path()
                                progress.curve.forEachIndexed { idx, v ->
                                    val x = (idx.toFloat() / (progress.curve.size - 1).coerceAtLeast(1)) * w
                                    val y = h - 6f - (v / peakCurve).coerceIn(0f, 1f) * (h - 12f)
                                    if (idx == 0) p.moveTo(x, y) else p.lineTo(x, y)
                                }
                                drawPath(
                                    path = p,
                                    color = AmberLatency,
                                    style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }
                    }

                    // Safety Cap Presets (2 rows of 3)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Data cap", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onBackground)
                            Text(capLabel, style = MonoTextStyle.copy(fontSize = 12.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        for (rowItems in listOf(caps.subList(0, 3), caps.subList(3, 6))) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                rowItems.forEach { (label, mb) ->
                                    val selected = targetMb == mb
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                                        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)),
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable(enabled = !isRunning) { targetMb = mb }
                                    ) {
                                        Box(modifier = Modifier.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                            Text(
                                                label,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        if (targetMb != null) {
                            Slider(
                                value = (targetMb ?: 100).toFloat(),
                                onValueChange = { if (!isRunning) targetMb = it.toInt().coerceIn(10, 2048) },
                                valueRange = 10f..2048f,
                                enabled = !isRunning
                            )
                        }
                    }

                    // Parallel Streams Selector
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Parallel streams", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onBackground)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1, 2, 4).forEach { count ->
                                val selected = threads == count
                                Surface(
                                    shape = CircleShape,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.background,
                                    border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.75f)),
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .clickable(enabled = !isRunning) { threads = count }
                                ) {
                                    Text(
                                        text = "${count}×",
                                        style = MonoTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
                                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground,
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                                    )
                                }
                            }
                        }
                    }

                    if (progress.status == ToolRunStatus.ERROR && progress.errorMessage != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(RedLatency.copy(alpha = 0.1f))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = RedLatency, modifier = Modifier.size(18.dp))
                            Text(progress.errorMessage ?: "Stream error", fontSize = 12.sp, color = RedLatency)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isRunning) {
                            Button(
                                onClick = { stopWaster() },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = RedLatency, contentColor = Color.White),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.Outlined.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Stop wasting", fontWeight = FontWeight.SemiBold)
                            }
                        } else {
                            Button(
                                onClick = { startWaster() },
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
                                    if (progress.bytesDownloaded > 0L) "Run again" else "Start data waster",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (!isRunning && progress.bytesDownloaded > 0L) {
                            OutlinedButton(
                                onClick = { resetWaster() },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                modifier = Modifier
                                    .size(48.dp),
                                contentPadding = PaddingValues(0.dp)
                            ) {
                                Icon(Icons.Outlined.Refresh, contentDescription = "Reset counter", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WasterMiniTile(label: String, value: String, sub: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.background)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MonoTextStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onBackground)
        Text(sub, style = MonoTextStyle.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun VideoStreamTestScreen(
    connectionType: String,
    onShareText: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf(VideoStreamProgress()) }
    var targetTier by remember { mutableStateOf("4k") }
    var activeRunId by remember { mutableIntStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }

    val isRunning = state.status == ToolRunStatus.RUNNING

    DisposableEffect(Unit) {
        onDispose {
            activeRunId += 1
            job?.cancel()
        }
    }

    fun startTest() {
        job?.cancel()
        val myRunId = activeRunId + 1
        activeRunId = myRunId
        state = VideoStreamProgress(status = ToolRunStatus.RUNNING, phaseLabel = "Starting stream test...")
        job = scope.launch {
            NetworkRepository.runVideoStreamTest { update ->
                scope.launch {
                    if (activeRunId != myRunId) return@launch
                    state = update
                }
            }
        }
    }

    fun stopTest() {
        activeRunId += 1
        job?.cancel()
        job = null
        state = state.copy(status = ToolRunStatus.CANCELLED, phaseLabel = "Test stopped")
    }

    val targetOptions = listOf(
        Triple("4k", "4K", 25f),
        Triple("1440p", "1440p", 12f),
        Triple("1080p", "1080p", 6f),
        Triple("720p", "720p", 3f)
    )
    val selectedTarget = targetOptions.firstOrNull { it.first == targetTier } ?: targetOptions.first()
    val barMax = max(selectedTarget.third * 1.25f, max(10f, state.segmentMbps.maxOrNull() ?: 0f))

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
                                imageVector = Icons.Outlined.Tv,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "Adaptive video stream probe · $connectionType",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text("6 segments", style = MonoTextStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    // Verdict Hero Box
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                            .padding(16.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (state.status == ToolRunStatus.COMPLETE) "MAX SMOOTH PLAYBACK" else state.phaseLabel.uppercase(),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = state.maxQualityLabel
                                ?: state.sustainedMbps?.let { "${String.format("%.1f", it)} Mbps" }
                                ?: "Run test to check",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        state.rebufferRisk?.let { risk ->
                            val riskColor = when (risk) {
                                "None", "Low" -> GreenLatency
                                "Moderate" -> AmberLatency
                                else -> RedLatency
                            }
                            Text(
                                text = "Rebuffer risk: $risk",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = riskColor
                            )
                        }
                        if (isRunning) {
                            LinearProgressIndicator(
                                progress = { state.progress.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth(0.75f)
                                    .height(5.dp)
                                    .clip(CircleShape),
                                color = GreenLatency,
                                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)
                            )
                        }
                    }

                    // 4 Metrics (2x2)
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SpeedMetricTile(
                                label = "Startup delay",
                                value = state.startupMs?.toString() ?: "—",
                                unit = "ms",
                                accent = AmberLatency,
                                icon = null,
                                modifier = Modifier.weight(1f)
                            )
                            SpeedMetricTile(
                                label = "Sustained",
                                value = state.sustainedMbps?.let { String.format("%.1f", it) } ?: "—",
                                unit = "Mbps",
                                accent = GreenLatency,
                                icon = null,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            SpeedMetricTile(
                                label = "Lowest dip",
                                value = state.minSegmentMbps?.let { String.format("%.1f", it) } ?: "—",
                                unit = "Mbps",
                                accent = MaterialTheme.colorScheme.onSurfaceVariant,
                                icon = null,
                                modifier = Modifier.weight(1f)
                            )
                            SpeedMetricTile(
                                label = "Stability",
                                value = state.stabilityPct?.toString() ?: "—",
                                unit = "%",
                                accent = GreenLatency,
                                icon = null,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    // Segment Bar Chart with Threshold Line
                    if (state.segmentMbps.isNotEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), RoundedCornerShape(18.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Segment speed", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    targetOptions.forEach { (id, lbl, _) ->
                                        val selected = targetTier == id
                                        Surface(
                                            shape = CircleShape,
                                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                            modifier = Modifier
                                                .clip(CircleShape)
                                                .clickable { targetTier = id }
                                        ) {
                                            Text(
                                                text = lbl,
                                                style = MonoTextStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(106.dp)
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val w = size.width
                                    val h = size.height
                                    val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                    val threshY = h - (selectedTarget.third / barMax).coerceIn(0.05f, 0.95f) * h
                                    drawLine(
                                        color = AmberLatency,
                                        start = Offset(0f, threshY),
                                        end = Offset(w, threshY),
                                        strokeWidth = 2f,
                                        pathEffect = dash
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Bottom
                                ) {
                                    for (i in 0 until 6) {
                                        val valMbps = state.segmentMbps.getOrNull(i)
                                        val hFrac = valMbps?.let { min(1f, max(0.08f, it / barMax)) } ?: 0.04f
                                        val ok = valMbps != null && valMbps >= selectedTarget.third
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight(),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Bottom
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth(0.75f)
                                                    .fillMaxHeight(hFrac)
                                                    .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                                    .background(
                                                        when {
                                                            valMbps == null -> MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                                                            ok -> GreenLatency
                                                            else -> AmberLatency
                                                        }
                                                    )
                                            )
                                        }
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                for (i in 0 until 6) {
                                    val valMbps = state.segmentMbps.getOrNull(i)
                                    Text(
                                        text = valMbps?.let { "${it.toInt()}" } ?: "#${i + 1}",
                                        style = MonoTextStyle.copy(fontSize = 10.sp),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.weight(1f),
                                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                    )
                                }
                            }
                        }
                    }

                    // Quality Readiness Checklist
                    if (state.checks.isNotEmpty()) {
                        Column {
                            state.checks.forEachIndexed { idx, c ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                                }
                                val (vColor, vIcon, vText) = when (c.verdict) {
                                    "smooth" -> Triple(GreenLatency, Icons.Outlined.CheckCircle, "Smooth")
                                    "borderline" -> Triple(AmberLatency, Icons.Outlined.WarningAmber, "Borderline")
                                    else -> Triple(RedLatency, Icons.Outlined.Cancel, "Buffering")
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "${c.label} · ${c.resolution}",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onBackground
                                        )
                                        Text(
                                            text = "Recommended ≥ ${c.requiredMbps} Mbps",
                                            style = MonoTextStyle.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(vIcon, contentDescription = null, tint = vColor, modifier = Modifier.size(16.dp))
                                        Text(vText, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = vColor)
                                    }
                                }
                            }
                        }
                    }

                    if (state.status == ToolRunStatus.ERROR && state.errorMessage != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(RedLatency.copy(alpha = 0.1f))
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = RedLatency, modifier = Modifier.size(18.dp))
                            Text(state.errorMessage ?: "Stream test failed", fontSize = 12.sp, color = RedLatency)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isRunning) {
                            Button(
                                onClick = { stopTest() },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = RedLatency, contentColor = Color.White),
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
                                    if (state.status == ToolRunStatus.COMPLETE) "Test again" else "Start video test",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        if (state.status == ToolRunStatus.COMPLETE) {
                            OutlinedButton(
                                onClick = {
                                    val report = buildString {
                                        appendLine("IP Finder Video Streaming Test ($connectionType)")
                                        appendLine("Max smooth quality: ${state.maxQualityLabel ?: "—"}")
                                        appendLine("Sustained: ${state.sustainedMbps ?: 0f} Mbps (min ${state.minSegmentMbps ?: 0f} Mbps)")
                                        appendLine("Startup delay: ${state.startupMs ?: 0} ms")
                                        append("Stability: ${state.stabilityPct ?: 0}% · Rebuffer risk: ${state.rebufferRisk ?: "—"}")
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
    }
}
