package com.ipfinder.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ipfinder.app.data.*
import com.ipfinder.app.ui.theme.GreenLatency
import com.ipfinder.app.ui.theme.MonoTextStyle
import com.ipfinder.app.ui.theme.RedLatency
import com.ipfinder.app.ui.theme.latencyColor
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

@Composable
fun LookupScreen(
    history: List<LookupHistoryItem>,
    onAddHistory: (LookupHistoryItem) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearHistory: () -> Unit = {},
    onCopy: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf(history.firstOrNull()) }
    val presets = listOf("8.8.8.8", "1.1.1.1", "cloudflare.com", "2606:4700:4700::1111")

    fun runSearch(target: String) {
        val trimmed = target.trim()
        if (trimmed.isBlank()) return
        scope.launch {
            loading = true
            error = null
            try {
                val res = NetworkRepository.lookupIpOrDomain(trimmed)
                result = res
                onAddHistory(res)
            } catch (e: Exception) {
                error = e.message ?: "Lookup failed"
            } finally {
                loading = false
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f))
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("IP & Domain Lookup", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Inspect any IPv4, IPv6 address, or hostname via DNS + Geolocation lookup.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        placeholder = {
                            Text(
                                "e.g. 8.8.8.8, 1.1.1.1, or github.com",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontSize = 13.sp
                            )
                        },
                        singleLine = true,
                        shape = CircleShape,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.background,
                            unfocusedContainerColor = MaterialTheme.colorScheme.background,
                            focusedBorderColor = MaterialTheme.colorScheme.primary,
                            unfocusedBorderColor = MaterialTheme.colorScheme.outline
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { runSearch(query) },
                        enabled = !loading && query.isNotBlank(),
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(46.dp)
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (loading) "Resolving..." else "Lookup", fontWeight = FontWeight.Medium)
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Try:", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        presets.forEach { preset ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        query = preset
                                        runSearch(preset)
                                    }
                            ) {
                                Text(
                                    text = preset,
                                    style = MonoTextStyle.copy(fontSize = 11.sp),
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }

                    if (error != null) {
                        Text(error!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            }
        }

        result?.let { item ->
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f))
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(item.queryType, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    item.resolvedIp,
                                    style = MonoTextStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    "${NetworkRepository.countryCodeToFlag(item.countryCode)} ${listOf(item.city, item.region, item.country).filter { it.isNotBlank() }.joinToString(", ")}",
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            Button(
                                onClick = { onCopy(item.resolvedIp, "Resolved IP") },
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp)
                            ) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy", fontSize = 12.sp)
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))

                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("ISP / Organization", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(item.isp, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("ASN", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(item.asn, style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium))
                            }
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Time zone", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(item.timezone, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Coordinates", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(item.coordinates, style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium))
                            }
                        }
                    }
                }
            }
        }

        if (history.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f))
                ) {
                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                                    Icons.Outlined.Schedule,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text("Recent Lookups", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Text(
                                "Clear all",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.clickable { onClearHistory() }
                            )
                        }

                        history.forEachIndexed { idx, entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        query = entry.query
                                        result = entry
                                    }
                                    .padding(vertical = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${NetworkRepository.countryCodeToFlag(entry.countryCode)} ${entry.query}",
                                        style = MonoTextStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                    )
                                    Text(
                                        "${entry.isp} · ${entry.country}",
                                        fontSize = 12.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteHistory(entry.id) }) {
                                    Icon(
                                        Icons.Outlined.Delete,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (idx < history.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PingScreen(
    targets: List<PingTarget>,
    globalRegions: List<GlobalRegionNode>,
    isPaused: Boolean,
    onTogglePause: () -> Unit,
    onPingNow: () -> Unit,
    onAddTarget: (String) -> Unit,
    onRemoveTarget: (String) -> Unit = {},
    onOpenGlobalAnalysis: (() -> Unit)? = null,
    onShareStats: ((String) -> Unit)? = null
) {
    var selectedId by remember { mutableStateOf(targets.firstOrNull()?.id ?: "") }
    var showEditTargets by remember { mutableStateOf(false) }
    var customHost by remember { mutableStateOf("") }

    val activeTarget = targets.firstOrNull { it.id == selectedId } ?: targets.firstOrNull()
    val otherTargets = targets.filter { it.id != activeTarget?.id }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Live ping", fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "Real-time RTT chart with unlocked Avg, Min, Max, Jitter & Loss.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPingNow, shape = CircleShape) { Text("Ping") }
                    Button(onClick = onTogglePause, shape = CircleShape) {
                        Text(if (isPaused) "Resume" else "Stop")
                    }
                }
            }
        }

        activeTarget?.let { target ->
            item(key = "featured_target") {
                val samples = target.samplesMs.takeLast(24)
                val valid = samples.filterNotNull()
                val lostCount = samples.size - valid.size
                val lossPct = if (samples.isNotEmpty()) (lostCount.toFloat() / samples.size) * 100f else 0f
                val min = valid.minOrNull()
                val avg = if (valid.isNotEmpty()) valid.average().toFloat() else null
                val max = valid.maxOrNull()
                val jitter = if (valid.size > 1) {
                    var sum = 0f
                    for (i in 1 until valid.size) sum += abs(valid[i] - valid[i - 1])
                    sum / (valid.size - 1)
                } else if (valid.size == 1) 0f else null

                val latestLost = samples.isNotEmpty() && samples.last() == null
                val activeColor = latencyColor(target.currentMs)

                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f))
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Status badges
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(if (isPaused) Color(0xFF94A3B8) else if (latestLost) RedLatency else GreenLatency)
                                )
                                Text(
                                    if (isPaused) "Paused" else "Pinging",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            if (latestLost) {
                                Box(
                                    modifier = Modifier
                                        .clip(CircleShape)
                                        .background(RedLatency.copy(alpha = 0.14f))
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        "Timed out",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = RedLatency
                                    )
                                }
                            }
                        }

                        // Target Title & Big Monospace RTT
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(target.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    target.host,
                                    style = MonoTextStyle.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = target.currentMs?.let { String.format("%.1f", it) } ?: "—",
                                    style = MonoTextStyle.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "ms",
                                    style = MonoTextStyle.copy(fontSize = 14.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }
                        }

                        // Real-time RTT Line Chart Canvas
                        val ceiling = remember(valid) {
                            val peak = max(200f, valid.maxOrNull() ?: 200f)
                            (ceil(peak / 100f) * 100f)
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Column {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("RTT trend", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Text("${ceiling.toInt()} ms", style = MonoTextStyle.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(4.dp))
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(104.dp)
                                ) {
                                    val gridColor = Color(0xFF64748B).copy(alpha = 0.22f)
                                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                                    listOf(0.25f, 0.5f, 0.75f).forEach { r ->
                                        val y = size.height * r
                                        drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.dp.toPx(), pathEffect = dash)
                                    }

                                    if (samples.isNotEmpty()) {
                                        val pts = samples.mapIndexed { idx, v ->
                                            val x = if (samples.size <= 1) size.width - 8f else (idx.toFloat() / (samples.size - 1)) * size.width
                                            val y = v?.let { size.height - (it / ceiling).coerceIn(0.05f, 1f) * size.height }
                                            Triple(x, y, v)
                                        }

                                        // Timeout highlight bars
                                        pts.forEach { (x, y, _) ->
                                            if (y == null) {
                                                drawRect(
                                                    color = RedLatency.copy(alpha = 0.16f),
                                                    topLeft = Offset((x - 4.dp.toPx()).coerceAtLeast(0f), 0f),
                                                    size = Size(8.dp.toPx(), size.height)
                                                )
                                            }
                                        }

                                        // Split area fill & stroke per contiguous valid segment (no diagonal wedge over timeouts)
                                        val currentSegment = mutableListOf<Pair<Float, Float>>()
                                        fun drawSegment() {
                                            if (currentSegment.size >= 2) {
                                                val fillPath = Path().apply {
                                                    moveTo(currentSegment.first().first, size.height)
                                                    currentSegment.forEach { (sx, sy) -> lineTo(sx, sy) }
                                                    lineTo(currentSegment.last().first, size.height)
                                                    close()
                                                }
                                                drawPath(
                                                    path = fillPath,
                                                    brush = Brush.verticalGradient(
                                                        listOf(activeColor.copy(alpha = 0.24f), activeColor.copy(alpha = 0.02f))
                                                    )
                                                )
                                                val linePath = Path().apply {
                                                    moveTo(currentSegment.first().first, currentSegment.first().second)
                                                    for (i in 1 until currentSegment.size) {
                                                        lineTo(currentSegment[i].first, currentSegment[i].second)
                                                    }
                                                }
                                                drawPath(
                                                    path = linePath,
                                                    color = activeColor,
                                                    style = Stroke(
                                                        width = 2.5.dp.toPx(),
                                                        cap = StrokeCap.Round,
                                                        join = StrokeJoin.Round
                                                    )
                                                )
                                            } else if (currentSegment.size == 1) {
                                                drawCircle(
                                                    color = activeColor,
                                                    radius = 3.dp.toPx(),
                                                    center = Offset(currentSegment.first().first, currentSegment.first().second)
                                                )
                                            }
                                            currentSegment.clear()
                                        }

                                        pts.forEach { (x, y, _) ->
                                            if (y != null) {
                                                currentSegment.add(x to y)
                                            } else {
                                                drawSegment()
                                            }
                                        }
                                        drawSegment()
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    Text("0 ms", style = MonoTextStyle.copy(fontSize = 10.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))

                        // 5 Unlocked Pro Stat Columns: Avg, Min, Max, Jitter, Loss
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            StatColumn("Avg", avg?.let { String.format("%.1f ms", it) } ?: "—", Modifier.weight(1f))
                            StatColumn("Min", min?.let { String.format("%.1f ms", it) } ?: "—", Modifier.weight(1f))
                            StatColumn("Max", max?.let { String.format("%.1f ms", it) } ?: "—", Modifier.weight(1f))
                            StatColumn("Jitter", jitter?.let { String.format("%.1f ms", it) } ?: "—", Modifier.weight(1f))
                            StatColumn("Loss", String.format("%.1f%%", lossPct), Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        if (otherTargets.isNotEmpty()) {
            item {
                Text(
                    "OTHER TARGETS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
            items(otherTargets, key = { it.id }) { itemTarget ->
                val isLost = itemTarget.samplesMs.isNotEmpty() && itemTarget.samplesMs.last() == null
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedId = itemTarget.id }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (isLost) RedLatency else latencyColor(itemTarget.currentMs))
                            )
                            Column {
                                Text(itemTarget.name, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                                Text(
                                    itemTarget.host,
                                    style = MonoTextStyle.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Text(
                            text = if (isLost) "Lost" else itemTarget.currentMs?.let { String.format("%.1f ms", it) } ?: "— ms",
                            style = MonoTextStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                            color = if (isLost) RedLatency else latencyColor(itemTarget.currentMs)
                        )
                    }
                }
            }
        }

        // Bottom Buttons: Edit Targets & Share
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = { showEditTargets = true },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Icon(Icons.Outlined.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Edit targets", maxLines = 1)
                }
                Button(
                    onClick = {
                        activeTarget?.let { t ->
                            val vals = t.samplesMs.filterNotNull()
                            val avgStr = if (vals.isNotEmpty()) String.format("%.1f ms", vals.average()) else "—"
                            val summary = "Live Ping — ${t.name} (${t.host})\nCurrent: ${t.currentMs?.let { String.format("%.1f ms", it) } ?: "Lost"} · Avg: $avgStr"
                            onShareStats?.invoke(summary)
                        }
                    },
                    shape = CircleShape,
                    modifier = Modifier.weight(1f).height(46.dp)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Share", maxLines = 1)
                }
            }
        }

        if (onOpenGlobalAnalysis != null) {
            item {
                OutlinedButton(
                    onClick = onOpenGlobalAnalysis,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.Public, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Open Global Ping Analysis (60-probe world map)")
                }
            }
        }
    }

    if (showEditTargets) {
        AlertDialog(
            onDismissRequest = { showEditTargets = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Edit Ping Targets") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = customHost,
                            onValueChange = { customHost = it },
                            placeholder = { Text("github.com") },
                            singleLine = true,
                            shape = CircleShape,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                if (customHost.isNotBlank()) {
                                    onAddTarget(customHost.trim())
                                    customHost = ""
                                }
                            },
                            shape = CircleShape
                        ) { Text("Add") }
                    }
                    targets.forEach { t ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(t.name, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                Text(t.host, style = MonoTextStyle.copy(fontSize = 11.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (t.isCustom) {
                                IconButton(onClick = { onRemoveTarget(t.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Remove")
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(onClick = { showEditTargets = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun StatColumn(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MonoTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1
        )
    }
}

@Composable
fun SubnetCalculatorCard(onCopy: (String, String) -> Unit) {
    var cidrInput by remember { mutableStateOf("192.168.1.0/24") }
    val subnet = remember(cidrInput) { NetworkRepository.calculateSubnet(cidrInput) }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f))
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("IPv4 CIDR Subnet Calculator", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = cidrInput,
                onValueChange = { cidrInput = it },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            )
            if (subnet != null) {
                ToolRow("Network", subnet.networkAddress, onCopy)
                ToolRow("Broadcast", subnet.broadcastAddress, onCopy)
                ToolRow("Usable Range", "${subnet.firstUsableHost} – ${subnet.lastUsableHost}", onCopy)
                ToolRow("Subnet Mask", subnet.subnetMask, onCopy)
                ToolRow("Usable Hosts", subnet.usableHosts.toString(), onCopy)
                ToolRow("Class", subnet.ipClass, onCopy)
            } else {
                Text("Enter a valid CIDR like 192.168.1.0/24", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
            }
        }
    }
}

@Composable
fun DnsLookupCard(onCopy: (String, String) -> Unit) {
    val scope = rememberCoroutineScope()
    var dnsDomain by remember { mutableStateOf("cloudflare.com") }
    var dnsType by remember { mutableStateOf("A") }
    var dnsResults by remember { mutableStateOf<List<DnsRecordResult>>(emptyList()) }
    var dnsLoading by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f))
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("DNS-over-HTTPS Lookup", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = dnsDomain,
                onValueChange = { dnsDomain = it },
                singleLine = true,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("A", "AAAA", "MX", "TXT", "NS").forEach { type ->
                    FilterChip(
                        selected = dnsType == type,
                        onClick = { dnsType = type },
                        label = { Text(type) }
                    )
                }
            }
            Button(
                onClick = {
                    scope.launch {
                        dnsLoading = true
                        dnsResults = NetworkRepository.performDnsLookup(dnsDomain, dnsType)
                        dnsLoading = false
                    }
                },
                enabled = !dnsLoading,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (dnsLoading) "Querying..." else "Query DNS")
            }

            dnsResults.forEach { rec ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCopy(rec.data, "DNS Record") }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("${rec.typeName} · TTL ${rec.ttl}s", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(12.dp))
                    Text(rec.data, style = MonoTextStyle.copy(fontSize = 12.sp))
                }
            }
        }
    }
}

@Composable
private fun ToolRow(label: String, value: String, onCopy: (String, String) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCopy(value, label) }
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium))
    }
}

@Composable
fun SettingsScreen(
    settings: AppSettings,
    onUpdate: (AppSettings) -> Unit,
    onPreviewOffline: () -> Unit = {}
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f))
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Appearance & Widget", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Dark Mode")
                        Switch(checked = settings.darkTheme, onCheckedChange = { onUpdate(settings.copy(darkTheme = it)) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Dark Glassmorphism Widget")
                        Switch(checked = settings.darkGlassWidget, onCheckedChange = { onUpdate(settings.copy(darkGlassWidget = it)) })
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Show Latency on Widget")
                        Switch(checked = settings.showWidgetLatency, onCheckedChange = { onUpdate(settings.copy(showWidgetLatency = it)) })
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f))
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Auto-Refresh Timer", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            text = if (settings.refreshIntervalSec == 0) "Manual" else "${settings.refreshIntervalSec}s",
                            style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(0 to "Off", 15 to "15s", 30 to "30s", 60 to "60s", 180 to "3m").forEach { (sec, label) ->
                            FilterChip(
                                selected = settings.refreshIntervalSec == sec,
                                onClick = { onUpdate(settings.copy(refreshIntervalSec = sec)) },
                                label = { Text(label, maxLines = 1) }
                            )
                        }
                    }
                    Slider(
                        value = settings.refreshIntervalSec.toFloat(),
                        onValueChange = { raw ->
                            val stepped = ((raw / 5f).toInt() * 5).coerceIn(0, 300)
                            val next = if (stepped in 1..4) 5 else stepped
                            onUpdate(settings.copy(refreshIntervalSec = next))
                        },
                        valueRange = 0f..300f
                    )
                    Text(
                        "Applies to both the app and background home screen widgets (5s–300s).",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f))
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("IP Data Source", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    listOf("auto" to "Auto (ipwho.is + ipapi.co)", "ipwho" to "ipwho.is", "ipapi" to "ipapi.co", "fallback" to "Offline Demo Snapshot").forEach { (id, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onUpdate(settings.copy(dataSource = id)) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = settings.dataSource == id, onClick = { onUpdate(settings.copy(dataSource = id)) })
                            Spacer(Modifier.width(8.dp))
                            Text(label, fontSize = 14.sp)
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Offline Page", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "Shown automatically when no internet is detected.",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(onClick = onPreviewOffline, shape = CircleShape) {
                        Text("Preview")
                    }
                }
            }
        }
    }
}
