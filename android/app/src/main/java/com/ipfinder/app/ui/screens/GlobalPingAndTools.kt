package com.ipfinder.app.ui.screens

import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ipfinder.app.R
import com.ipfinder.app.data.*
import com.ipfinder.app.ui.theme.*
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.ceil
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private const val TOTAL_GLOBAL_PINGS = 60

@Composable
fun ToolsHubScreen(
    ipv4: IpMetadata,
    localNet: LocalNetworkInfo,
    pingTargets: List<PingTarget>,
    globalRegions: List<GlobalRegionNode>,
    ipLog: List<IpLogEntry>,
    speedHistory: List<SpeedTestResult>,
    isPingPaused: Boolean,
    initialToolView: ToolView = ToolView.HUB,
    onToolViewHandled: () -> Unit = {},
    onTogglePingPause: () -> Unit,
    onPingNow: () -> Unit,
    onAddPingTarget: (String) -> Unit,
    onRemovePingTarget: (String) -> Unit,
    onClearIpLog: () -> Unit,
    onSaveSpeedResult: (SpeedTestResult) -> Unit,
    onClearSpeedHistory: () -> Unit,
    onCopy: (String, String) -> Unit,
    onShareText: (String) -> Unit
) {
    var activeView by remember { mutableStateOf(initialToolView) }

    LaunchedEffect(initialToolView) {
        if (initialToolView != ToolView.HUB) {
            activeView = initialToolView
            onToolViewHandled()
        }
    }

    if (activeView == ToolView.HUB) {
        val entries = listOf(
            ToolHubItem(
                view = ToolView.SPEED_TEST,
                title = "Speed test",
                subtitle = "Measure download, upload, ping, and jitter in real time.",
                icon = Icons.Outlined.Speed
            ),
            ToolHubItem(
                view = ToolView.SIGNAL_STRENGTH,
                title = "Signal strength",
                subtitle = "Check ${localNet.connectionType} RSSI dBm, link speed, and stability.",
                icon = Icons.Outlined.SignalCellularAlt
            ),
            ToolHubItem(
                view = ToolView.VIDEO_TEST,
                title = "Video streaming test",
                subtitle = "Check 4K, 1440p, 1080p, and 720p playback readiness.",
                icon = Icons.Outlined.Tv
            ),
            ToolHubItem(
                view = ToolView.DATA_WASTER,
                title = "Data waster",
                subtitle = "Controlled multi-stream download load test with safety cap.",
                icon = Icons.Outlined.LocalFireDepartment
            ),
            ToolHubItem(
                view = ToolView.DATA_USAGE,
                title = "Data usage & speed meter",
                subtitle = "Pin live speed to the status bar & track Wi-Fi / Mobile usage.",
                icon = Icons.Outlined.SwapVert
            ),
            ToolHubItem(
                view = ToolView.LIVE_PING,
                title = "Live ping",
                subtitle = "Measure the latency to your targets in real time.",
                icon = Icons.Outlined.ShowChart
            ),
            ToolHubItem(
                view = ToolView.GLOBAL_PING,
                title = "Global ping analysis",
                subtitle = "Check your latency to cities around the world.",
                icon = Icons.Outlined.Public
            ),
            ToolHubItem(
                view = ToolView.DNS_LEAK,
                title = "DNS leak test",
                subtitle = "See which DNS servers your device uses.",
                icon = Icons.Outlined.Dns
            ),
            ToolHubItem(
                view = ToolView.IP_LOG,
                title = "IP address log",
                subtitle = "Changes to your public IP (${ipLog.size} recorded).",
                icon = Icons.Outlined.History
            ),
            ToolHubItem(
                view = ToolView.SUBNET,
                title = "CIDR subnet calculator",
                subtitle = "Network boundaries, masks, and usable host ranges.",
                icon = Icons.Outlined.Calculate
            ),
            ToolHubItem(
                view = ToolView.DNS_LOOKUP,
                title = "DNS record lookup",
                subtitle = "Query live A, AAAA, MX, TXT, and NS records.",
                icon = Icons.Outlined.Search
            )
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Column(modifier = Modifier.padding(bottom = 6.dp)) {
                    Text("Tools", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    Text(
                        "All diagnostics, global probes, and unlimited history unlocked.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            items(entries, key = { it.view.name }) { entry ->
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { activeView = entry.view }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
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
                                imageVector = entry.icon,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(entry.title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                entry.subtitle,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            imageVector = Icons.Outlined.ChevronRight,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    } else {
        Column(modifier = Modifier.fillMaxSize()) {
            // Clean Back Bar for Sub-tool
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { activeView = ToolView.HUB }
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = "Back to Tools",
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Text(
                    text = activeView.title,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Box(modifier = Modifier.weight(1f)) {
                when (activeView) {
                    ToolView.SPEED_TEST -> SpeedTestScreen(
                        connectionType = localNet.connectionType,
                        history = speedHistory,
                        onSaveResult = onSaveSpeedResult,
                        onClearHistory = onClearSpeedHistory,
                        onShareText = onShareText
                    )

                    ToolView.SIGNAL_STRENGTH -> SignalStrengthScreen()

                    ToolView.VIDEO_TEST -> VideoStreamTestScreen(
                        connectionType = localNet.connectionType,
                        onShareText = onShareText
                    )

                    ToolView.DATA_WASTER -> DataWasterScreen(
                        connectionType = localNet.connectionType
                    )

                    ToolView.DATA_USAGE -> DataUsageScreen()

                    ToolView.LIVE_PING -> PingScreen(
                        targets = pingTargets,
                        globalRegions = globalRegions,
                        isPaused = isPingPaused,
                        onTogglePause = onTogglePingPause,
                        onPingNow = onPingNow,
                        onAddTarget = onAddPingTarget,
                        onRemoveTarget = onRemovePingTarget,
                        onOpenGlobalAnalysis = { activeView = ToolView.GLOBAL_PING },
                        onShareStats = onShareText
                    )

                    ToolView.GLOBAL_PING -> GlobalPingAnalysisScreen(
                        ipv4 = ipv4,
                        regions = globalRegions
                    )

                    ToolView.DNS_LEAK -> DnsLeakTestScreen(
                        onCopy = onCopy
                    )

                    ToolView.IP_LOG -> IpAddressLogScreen(
                        ipLog = ipLog,
                        onClear = onClearIpLog,
                        onCopy = onCopy
                    )

                    ToolView.SUBNET -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        item { SubnetCalculatorCard(onCopy = onCopy) }
                    }

                    ToolView.DNS_LOOKUP -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp)
                    ) {
                        item { DnsLookupCard(onCopy = onCopy) }
                    }

                    ToolView.HUB -> {}
                }
            }
        }
    }
}

private data class ToolHubItem(
    val view: ToolView,
    val title: String,
    val subtitle: String,
    val icon: ImageVector
)

private data class RegionSeriesStats(
    val latest: Float?,
    val median: Float?,
    val min: Float?,
    val max: Float?,
    val jitter: Float?,
    val lossPct: Float,
    val samples: List<Float?>
)

private fun computeRegionSeriesStats(samples: List<Float?>): RegionSeriesStats {
    if (samples.isEmpty()) return RegionSeriesStats(null, null, null, null, null, 0f, samples)
    val valid = samples.filterNotNull()
    val lost = samples.size - valid.size
    val lossPct = (lost.toFloat() / samples.size) * 100f
    if (valid.isEmpty()) return RegionSeriesStats(null, null, null, null, null, lossPct, samples)

    val sorted = valid.sorted()
    val mid = sorted.size / 2
    val median = if (sorted.size % 2 == 0) (sorted[mid - 1] + sorted[mid]) / 2f else sorted[mid]
    var jitterSum = 0f
    for (i in 1 until valid.size) {
        jitterSum += kotlin.math.abs(valid[i] - valid[i - 1])
    }
    val jitter = if (valid.size > 1) jitterSum / (valid.size - 1) else 0f
    return RegionSeriesStats(
        latest = samples.lastOrNull(),
        median = median,
        min = sorted.first(),
        max = sorted.last(),
        jitter = jitter,
        lossPct = lossPct,
        samples = samples
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalPingAnalysisScreen(
    ipv4: IpMetadata,
    regions: List<GlobalRegionNode>
) {
    var samplesByCode by remember { mutableStateOf<Map<String, List<Float?>>>(emptyMap()) }
    var pingIndex by remember { mutableIntStateOf(0) }
    var isRunning by remember { mutableStateOf(true) }
    var runId by remember { mutableIntStateOf(0) }
    var isPullRestarting by remember { mutableStateOf(false) }

    fun restartAnalysis() {
        samplesByCode = emptyMap()
        pingIndex = 0
        isRunning = true
        runId += 1
    }

    LaunchedEffect(runId, isRunning) {
        if (!isRunning) return@LaunchedEffect
        while (isRunning && pingIndex < TOTAL_GLOBAL_PINGS) {
            val results = coroutineScope {
                regions.map { node ->
                    async { node.code to NetworkRepository.probeGlobalRegionSample(node) }
                }.awaitAll()
            }
            val updated = samplesByCode.toMutableMap()
            results.forEach { (code, ms) ->
                updated[code] = (updated[code] ?: emptyList()) + ms
            }
            samplesByCode = updated
            pingIndex += 1
            isPullRestarting = false
            if (pingIndex >= TOTAL_GLOBAL_PINGS) {
                isRunning = false
                break
            }
            delay(1000L)
        }
    }

    val statsMap = remember(samplesByCode, regions) {
        regions.associate { it.code to computeRegionSeriesStats(samplesByCode[it.code].orEmpty()) }
    }

    val globalMaxMs = remember(statsMap, regions) {
        var highest = 320f
        regions.forEach { r ->
            val maxVal = statsMap[r.code]?.max ?: r.latencyMs.toFloat()
            if (maxVal > highest) highest = maxVal
        }
        (ceil(highest / 50f) * 50f).coerceAtLeast(300f)
    }

    val secondsLeft = (TOTAL_GLOBAL_PINGS - pingIndex).coerceAtLeast(0)

    PullToRefreshBox(
        isRefreshing = isPullRestarting,
        onRefresh = {
            isPullRestarting = true
            restartAnalysis()
        },
        modifier = Modifier.fillMaxSize()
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
                    Column(
                        modifier = Modifier.padding(16.dp),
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
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (isRunning) GreenLatency else Color(0xFF94A3B8))
                                )
                                Text(
                                    "Unlimited Analysis",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = GreenLatency
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { isRunning = !isRunning },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text(if (isRunning) "Pause" else "Resume", fontSize = 12.sp, maxLines = 1)
                                }
                                Button(
                                    onClick = { restartAnalysis() },
                                    shape = CircleShape,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                ) {
                                    Text("Start over", fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }

                        // World Map + Great-Circle Arcs + City Labels Canvas
                        WorldPingMapCanvas(
                            userLat = ipv4.latitude,
                            userLon = ipv4.longitude,
                            regions = regions,
                            statsMap = statsMap
                        )

                        Text(
                            text = "ⓘ Your IP location is approximate; the lines are symbolic, not cable routes.",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))

                        // 5 Region Vertical Sparkline Columns
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            regions.forEach { node ->
                                val st = statsMap[node.code]
                                val latest = st?.latest ?: node.latencyMs.toFloat()
                                val bars = st?.samples?.takeLast(10).orEmpty()
                                val color = latencyColor(latest)

                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = if (st != null && st.samples.isNotEmpty() && st.latest == null) "Lost" else "${latest.toInt()} ms",
                                        style = MonoTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
                                        color = color,
                                        maxLines = 1
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Canvas(
                                        modifier = Modifier
                                            .width(44.dp)
                                            .height(34.dp)
                                    ) {
                                        val maxBars = 10
                                        val barW = 2.5.dp.toPx()
                                        val gap = (size.width - maxBars * barW) / (maxBars - 1)
                                        val offset = (maxBars - bars.size).coerceAtLeast(0)
                                        for (i in 0 until maxBars) {
                                            val sample = if (i >= offset) bars[i - offset] else null
                                            val x = i * (barW + gap)
                                            val h = if (sample != null) {
                                                (sample / globalMaxMs).coerceIn(0.18f, 1f) * size.height
                                            } else if (i >= offset) {
                                                size.height * 0.75f
                                            } else {
                                                3.dp.toPx()
                                            }
                                            val c = when {
                                                i < offset -> Color(0xFF475569).copy(alpha = 0.3f)
                                                sample == null -> RedLatency
                                                else -> latencyColor(sample)
                                            }
                                            drawRoundRect(
                                                color = c,
                                                topLeft = Offset(x, size.height - h),
                                                size = Size(barW, h),
                                                cornerRadius = CornerRadius(barW / 2, barW / 2)
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = "${NetworkRepository.countryCodeToFlag(node.countryCode)} ${node.code}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        // Replied / Lost Legend
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(AmberLatency))
                            Spacer(Modifier.width(5.dp))
                            Text("Replied", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(16.dp))
                            Box(modifier = Modifier.size(7.dp).clip(CircleShape).background(RedLatency))
                            Spacer(Modifier.width(5.dp))
                            Text("Lost", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }

                        // Ping Progress Box
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(16.dp))
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Ping $pingIndex of $TOTAL_GLOBAL_PINGS",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    if (secondsLeft > 0) "About $secondsLeft sec left" else "Complete",
                                    style = MonoTextStyle.copy(fontSize = 12.sp),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            LinearProgressIndicator(
                                progress = { pingIndex.toFloat() / TOTAL_GLOBAL_PINGS.toFloat() },
                                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(5.dp)
                                    .clip(CircleShape)
                            )
                            Text(
                                "↓ Pull down to start over.",
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // SERVERS Breakdown List
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f))
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "SERVERS",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                "MEDIAN",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        regions.forEachIndexed { idx, node ->
                            val st = statsMap[node.code]
                            val median = st?.median ?: node.latencyMs.toFloat()
                            val minVal = st?.min ?: median
                            val maxVal = st?.max ?: median
                            val jitter = st?.jitter ?: 0f
                            val loss = st?.lossPct ?: 0f
                            val color = latencyColor(median)
                            val scaleMax = max(globalMaxMs, maxVal + 20f)

                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column {
                                        Text(
                                            "${NetworkRepository.countryCodeToFlag(node.countryCode)}  ${node.city}",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            "${node.code} · ~${node.distanceKm} km",
                                            style = MonoTextStyle.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        String.format("%.1f ms", median),
                                        style = MonoTextStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                                        color = color
                                    )
                                }

                                // Whisker track: Light-speed minimum + Range + Median dot
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(14.dp)
                                ) {
                                    val cy = size.height / 2f
                                    drawLine(
                                        color = Color(0xFF64748B).copy(alpha = 0.25f),
                                        start = Offset(0f, cy),
                                        end = Offset(size.width, cy),
                                        strokeWidth = 2.5.dp.toPx()
                                    )
                                    val lightX = ((node.lightSpeedMinMs / scaleMax) * size.width).coerceIn(4f, size.width - 4f)
                                    drawLine(
                                        color = Color(0xFF94A3B8),
                                        start = Offset(lightX, 2.dp.toPx()),
                                        end = Offset(lightX, size.height - 2.dp.toPx()),
                                        strokeWidth = 2.dp.toPx()
                                    )
                                    val minX = ((minVal / scaleMax) * size.width).coerceIn(4f, size.width - 4f)
                                    val maxX = ((maxVal / scaleMax) * size.width).coerceIn(minX + 4f, size.width - 2f)
                                    drawLine(
                                        color = color.copy(alpha = 0.65f),
                                        start = Offset(minX, cy),
                                        end = Offset(maxX, cy),
                                        strokeWidth = 3.dp.toPx()
                                    )
                                    val medX = ((median / scaleMax) * size.width).coerceIn(minX, maxX)
                                    drawCircle(
                                        color = color,
                                        radius = 4.5.dp.toPx(),
                                        center = Offset(medX, cy)
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(
                                            String.format("~ %.1f ms", jitter),
                                            style = MonoTextStyle.copy(fontSize = 11.sp),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            String.format("Loss %.1f%%", loss),
                                            style = MonoTextStyle.copy(fontSize = 11.sp),
                                            color = if (loss > 0f) RedLatency else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (node.distanceKm > 7500) {
                                        Text(
                                            "Long route",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                            if (idx < regions.lastIndex) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f))
                        Text(
                            "| Light-speed minimum   — Range   ● Median   ~ Jitter   Loss",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WorldPingMapCanvas(
    userLat: Double,
    userLon: Double,
    regions: List<GlobalRegionNode>,
    statsMap: Map<String, RegionSeriesStats>
) {
    val bgColor = MaterialTheme.colorScheme.background
    val landFill = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.16f)
    val landStroke = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    val labelColor = MaterialTheme.colorScheme.onBackground.toArgb()
    val haloColor = MaterialTheme.colorScheme.background.toArgb()
    val density = LocalDensity.current

    val labelPaint = remember(labelColor, density) {
        Paint().apply {
            isAntiAlias = true
            color = labelColor
            textSize = with(density) { 9.5.sp.toPx() }
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val haloPaint = remember(haloColor, density) {
        Paint().apply {
            isAntiAlias = true
            color = haloColor
            style = Paint.Style.STROKE
            strokeWidth = with(density) { 3.dp.toPx() }
            textSize = with(density) { 9.5.sp.toPx() }
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }
    val userPaint = remember(density) {
        Paint().apply {
            isAntiAlias = true
            color = GreenLatency.toArgb()
            textSize = with(density) { 9.sp.toPx() }
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(176.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bgColor)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            .padding(8.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            fun project(lon: Double, lat: Double): Offset {
                val x = (((lon + 180.0) / 360.0) * size.width).toFloat().coerceIn(14f, size.width - 14f)
                val y = (((90.0 - lat) / 180.0) * size.height).toFloat().coerceIn(14f, size.height - 14f)
                return Offset(x, y)
            }

            // Simplified continent polygons in (lon, lat)
            val continents = listOf(
                listOf(-162.0 to 62.0, -128.0 to 68.0, -74.0 to 72.0, -58.0 to 52.0, -78.0 to 32.0, -96.0 to 20.0, -110.0 to 24.0, -125.0 to 46.0),
                listOf(-80.0 to 10.0, -52.0 to 4.0, -35.0 to -8.0, -48.0 to -28.0, -68.0 to -54.0, -76.0 to -38.0, -82.0 to -6.0),
                listOf(-10.0 to 58.0, 26.0 to 70.0, 46.0 to 62.0, 38.0 to 42.0, 14.0 to 38.0, -8.0 to 38.0),
                listOf(-16.0 to 34.0, 32.0 to 32.0, 50.0 to 12.0, 38.0 to -22.0, 20.0 to -34.0, 12.0 to -12.0, -16.0 to 14.0),
                listOf(42.0 to 68.0, 128.0 to 72.0, 170.0 to 64.0, 138.0 to 36.0, 120.0 to 22.0, 96.0 to 12.0, 66.0 to 22.0, 44.0 to 36.0),
                listOf(114.0 to -22.0, 148.0 to -16.0, 152.0 to -36.0, 136.0 to -38.0, 114.0 to -34.0)
            )

            continents.forEach { poly ->
                val p = Path()
                poly.forEachIndexed { idx, (lon, lat) ->
                    val pt = project(lon, lat)
                    if (idx == 0) p.moveTo(pt.x, pt.y) else p.lineTo(pt.x, pt.y)
                }
                p.close()
                drawPath(p, color = landFill)
                drawPath(p, color = landStroke, style = Stroke(width = 1.dp.toPx()))
            }

            val userPt = project(userLon, userLat)

            regions.forEach { node ->
                val targetPt = project(node.lon, node.lat)
                val midX = (userPt.x + targetPt.x) / 2f
                val dist = hypot(targetPt.x - userPt.x, targetPt.y - userPt.y)
                val lift = min(46f, max(16f, dist * 0.25f))
                val midY = min(userPt.y, targetPt.y) - lift
                val median = statsMap[node.code]?.median ?: node.latencyMs.toFloat()
                val arcColor = latencyColor(median)

                val arcPath = Path().apply {
                    moveTo(userPt.x, userPt.y)
                    quadraticTo(midX, midY, targetPt.x, targetPt.y)
                }
                drawPath(
                    path = arcPath,
                    color = arcColor.copy(alpha = 0.85f),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(7f, 6f), 0f)
                    )
                )
                drawCircle(color = arcColor, radius = 3.5.dp.toPx(), center = targetPt)

                val labelY = (targetPt.y + 13.dp.toPx()).coerceAtMost(size.height - 4f)
                drawContext.canvas.nativeCanvas.drawText(node.code, targetPt.x, labelY, haloPaint)
                drawContext.canvas.nativeCanvas.drawText(node.code, targetPt.x, labelY, labelPaint)
            }

            // User Origin Marker + "Your IP" label
            drawCircle(color = GreenLatency.copy(alpha = 0.22f), radius = 9.dp.toPx(), center = userPt)
            drawCircle(color = GreenLatency, radius = 4.5.dp.toPx(), center = userPt)
            val userLabelY = (userPt.y - 8.dp.toPx()).coerceAtLeast(10.dp.toPx())
            drawContext.canvas.nativeCanvas.drawText("Your IP", userPt.x, userLabelY, haloPaint)
            drawContext.canvas.nativeCanvas.drawText("Your IP", userPt.x, userLabelY, userPaint)
        }
    }
}

@Composable
fun DnsLeakTestScreen(onCopy: (String, String) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var result by remember { mutableStateOf<DnsLeakResult?>(null) }
    var loading by remember { mutableStateOf(false) }

    fun runTest() {
        scope.launch {
            loading = true
            result = NetworkRepository.runDnsLeakTest(context)
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        runTest()
    }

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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("DNS Resolver Check", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "Inspects active system DNS & external resolver egress.",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Button(
                            onClick = { runTest() },
                            enabled = !loading,
                            shape = CircleShape
                        ) {
                            Text(if (loading) "Testing..." else "Re-run")
                        }
                    }

                    result?.let { res ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.background)
                                .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                res.statusLabel,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (res.isPrivateDns) GreenLatency else AmberLatency
                            )
                            Text(
                                res.detail,
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.55f))

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onCopy(res.resolverIp, "Resolver IP") }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Detected Exit Resolver", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(res.resolverIp, style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Provider", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                "${NetworkRepository.countryCodeToFlag(res.countryCode)} ${res.resolverProvider}",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Private DNS", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(res.privateDnsMode, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Interface DNS", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                res.deviceDns.joinToString("\n"),
                                style = MonoTextStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun IpAddressLogScreen(
    ipLog: List<IpLogEntry>,
    onClear: () -> Unit,
    onCopy: (String, String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Public IP History (${ipLog.size})", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Unlimited history of detected IPv4 & ISP changes.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (ipLog.isNotEmpty()) {
                    OutlinedButton(onClick = onClear, shape = CircleShape) {
                        Text("Clear")
                    }
                }
            }
        }

        if (ipLog.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "No IP changes recorded yet. Pull down on Home to refresh.",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(ipLog, key = { it.id }) { entry ->
                val agoSec = ((System.currentTimeMillis() - entry.timestampMillis) / 1000L).coerceAtLeast(0)
                val agoLabel = when {
                    agoSec < 60 -> "${agoSec}s ago"
                    agoSec < 3600 -> "${agoSec / 60}m ago"
                    agoSec < 86400 -> "${agoSec / 3600}h ago"
                    else -> "${agoSec / 86400}d ago"
                }

                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onCopy(entry.ip, "Logged IP") }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                entry.ip,
                                style = MonoTextStyle.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            )
                            Text(
                                "${NetworkRepository.countryCodeToFlag(entry.countryCode)} ${entry.country} · ${entry.isp}",
                                fontSize = 12.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(entry.connectionType, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                            Text(
                                agoLabel,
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

@Composable
fun OfflinePageScreen(
    isChecking: Boolean,
    lastKnownIp: String?,
    onRetry: () -> Unit,
    onUseOfflineTools: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            shape = RoundedCornerShape(28.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(200.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color(0xFFF7F8FA))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f), RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.offline_network),
                        contentDescription = "Offline network illustration",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(RedLatency.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WifiOff,
                        contentDescription = null,
                        tint = RedLatency,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "No Internet Connection",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = RedLatency
                    )
                }

                Text(
                    text = "You're offline",
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )

                Text(
                    text = "IP Finder can't reach any Wi-Fi or mobile network right now. Reconnect to the internet or turn off Airplane Mode to inspect your live IP and latency.",
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                if (!lastKnownIp.isNullOrBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.background)
                            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Last known IPv4",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            lastKnownIp,
                            style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = onRetry,
                    enabled = !isChecking,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (isChecking) "Checking connection..." else "Try again", fontWeight = FontWeight.SemiBold)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                            } else {
                                Intent(Settings.ACTION_WIRELESS_SETTINGS)
                            }
                            try {
                                context.startActivity(intent)
                            } catch (_: Exception) {
                            }
                        },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Network", fontSize = 12.sp, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onUseOfflineTools,
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(Icons.Outlined.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Offline tools", fontSize = 12.sp, maxLines = 1)
                    }
                }
            }
        }
    }
}
