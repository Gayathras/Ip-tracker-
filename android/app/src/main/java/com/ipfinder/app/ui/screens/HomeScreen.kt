package com.ipfinder.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ipfinder.app.data.*
import com.ipfinder.app.ui.theme.GreenLatency
import com.ipfinder.app.ui.theme.MonoTextStyle
import com.ipfinder.app.ui.theme.latencyColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.random.Random

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    ipv4: IpMetadata,
    ipv6: Ipv6Metadata,
    pingTargets: List<PingTarget>,
    globalRegions: List<GlobalRegionNode>,
    localNet: LocalNetworkInfo,
    connectionDetails: ConnectionDetails,
    visibleCards: List<CardId>,
    isRefreshing: Boolean,
    refreshIntervalSec: Int,
    countdownSec: Int,
    darkGlassWidget: Boolean,
    showWidgetLatency: Boolean,
    onRefresh: () -> Unit,
    onUpdateRefreshInterval: (Int) -> Unit,
    onCopy: (String, String) -> Unit,
    onShareSummary: () -> Unit,
    onOpenPingTab: () -> Unit,
    onOpenSignalTool: () -> Unit = {},
    onUpdateVisibleCards: (List<CardId>) -> Unit
) {
    var showCustomizeDialog by remember { mutableStateOf(false) }
    var showTimerDialog by remember { mutableStateOf(false) }
    var refreshCycle by remember { mutableIntStateOf(1) }
    var wasRefreshing by remember { mutableStateOf(false) }

    LaunchedEffect(isRefreshing) {
        if (isRefreshing) {
            wasRefreshing = true
        } else if (wasRefreshing) {
            wasRefreshing = false
            refreshCycle += 1
        }
    }

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize()
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            visibleCards.forEachIndexed { layerIdx, cardId ->
                when (cardId) {
                    CardId.HERO_IPV4 -> item(key = "hero") {
                        AnimatedLayerCard(
                            layerIndex = layerIdx,
                            refreshCycle = refreshCycle,
                            isRefreshing = isRefreshing
                        ) {
                            HeroIpv4Section(
                                ipv4 = ipv4,
                                localNet = localNet,
                                isRefreshing = isRefreshing,
                                refreshCycle = refreshCycle,
                                refreshIntervalSec = refreshIntervalSec,
                                countdownSec = countdownSec,
                                onRefresh = onRefresh,
                                onOpenTimerDialog = { showTimerDialog = true },
                                onOpenSignalTool = onOpenSignalTool,
                                onCopy = onCopy,
                                onShareSummary = onShareSummary
                            )
                        }
                    }

                    CardId.IPV6 -> item(key = "ipv6") {
                        AnimatedLayerCard(
                            layerIndex = layerIdx,
                            refreshCycle = refreshCycle,
                            isRefreshing = isRefreshing
                        ) {
                            Ipv6Section(ipv6 = ipv6, onCopy = onCopy)
                        }
                    }

                    CardId.LIVE_PING -> item(key = "ping") {
                        AnimatedLayerCard(
                            layerIndex = layerIdx,
                            refreshCycle = refreshCycle,
                            isRefreshing = isRefreshing
                        ) {
                            LivePingSection(
                                targets = pingTargets.take(2),
                                onOpenPingTab = onOpenPingTab
                            )
                        }
                    }

                    CardId.GLOBAL_LATENCY -> item(key = "global") {
                        AnimatedLayerCard(
                            layerIndex = layerIdx,
                            refreshCycle = refreshCycle,
                            isRefreshing = isRefreshing
                        ) {
                            GlobalLatencySection(regions = globalRegions)
                        }
                    }

                    CardId.LOCAL_NETWORK -> item(key = "local") {
                        AnimatedLayerCard(
                            layerIndex = layerIdx,
                            refreshCycle = refreshCycle,
                            isRefreshing = isRefreshing
                        ) {
                            LocalNetworkSection(localNet = localNet)
                        }
                    }

                    CardId.CONNECTION_DETAILS -> item(key = "conn") {
                        AnimatedLayerCard(
                            layerIndex = layerIdx,
                            refreshCycle = refreshCycle,
                            isRefreshing = isRefreshing
                        ) {
                            ConnectionDetailsSection(details = connectionDetails)
                        }
                    }
                }
            }

            // Live Home Screen Widget Preview
            item(key = "widget_preview") {
                AnimatedLayerCard(
                    layerIndex = visibleCards.size,
                    refreshCycle = refreshCycle,
                    isRefreshing = isRefreshing
                ) {
                    Spacer(modifier = Modifier.height(12.dp))
                    InAppWidgetPreviewCard(
                        ipv4 = ipv4,
                        localNet = localNet,
                        connectionDetails = connectionDetails,
                        livePingMs = pingTargets.firstOrNull()?.currentMs,
                        darkGlass = darkGlassWidget,
                        showLatency = showWidgetLatency,
                        onCopyIp = { onCopy(ipv4.ip, "Widget IP") },
                        onRefresh = onRefresh
                    )
                }
            }

            item(key = "customize_btn") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 20.dp),
                    contentAlignment = Alignment.Center
                ) {
                    TextButton(onClick = { showCustomizeDialog = true }) {
                        Icon(
                            imageVector = Icons.Outlined.DashboardCustomize,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Customize Home", fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }

    if (showCustomizeDialog) {
        CustomizeCardsDialog(
            activeCards = visibleCards,
            onDismiss = { showCustomizeDialog = false },
            onSave = {
                onUpdateVisibleCards(it)
                showCustomizeDialog = false
            }
        )
    }
    if (showTimerDialog) {
        AutoRefreshTimerDialog(
            currentSec = refreshIntervalSec,
            onDismiss = { showTimerDialog = false },
            onSave = { sec ->
                onUpdateRefreshInterval(sec)
                showTimerDialog = false
            }
        )
    }
}

@Composable
private fun AnimatedLayerCard(
    layerIndex: Int,
    refreshCycle: Int,
    isRefreshing: Boolean,
    content: @Composable () -> Unit
) {
    val offsetY = remember { Animatable(24f) }
    val layerAlpha = remember { Animatable(0f) }

    LaunchedEffect(refreshCycle) {
        offsetY.snapTo(22f)
        layerAlpha.snapTo(0.2f)
        delay(layerIndex * 55L)
        launch {
            offsetY.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.78f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        }
        layerAlpha.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 280, easing = FastOutSlowInEasing)
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "layerShimmer")
    val shimmerAlpha by infiniteTransition.animateFloat(
        initialValue = 0.58f,
        targetValue = 0.96f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmerPulse"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = 0.82f,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
            .graphicsLayer {
                translationY = offsetY.value
                alpha = if (isRefreshing) shimmerAlpha else layerAlpha.value
            }
    ) {
        if (isRefreshing) {
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .padding(bottom = 2.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                trackColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
            )
        }
        content()
    }
}

@Composable
private fun AnimatedIpv4Address(
    ip: String,
    isRefreshing: Boolean,
    refreshCycle: Int,
    onCopy: () -> Unit
) {
    val octets = remember(ip) { ip.split(".") }
    if (octets.size != 4) {
        Text(
            text = ip,
            style = MonoTextStyle.copy(fontSize = 29.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.clickable { onCopy() }
        )
        return
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCopy() },
        verticalAlignment = Alignment.CenterVertically
    ) {
        octets.forEachIndexed { index, targetOctet ->
            SpinningOctetSegment(
                targetOctet = targetOctet,
                index = index,
                isRefreshing = isRefreshing,
                refreshCycle = refreshCycle
            )
            if (index < 3) {
                Text(
                    text = ".",
                    style = MonoTextStyle.copy(fontSize = 29.sp, fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SpinningOctetSegment(
    targetOctet: String,
    index: Int,
    isRefreshing: Boolean,
    refreshCycle: Int
) {
    var displayed by remember { mutableStateOf(targetOctet) }
    var settled by remember { mutableStateOf(false) }
    var flashLocked by remember { mutableStateOf(false) }
    val spinOffsetY = remember { Animatable(0f) }
    val popScale = remember { Animatable(1f) }

    LaunchedEffect(targetOctet, isRefreshing, refreshCycle) {
        if (isRefreshing) {
            settled = false
            flashLocked = false
            while (true) {
                displayed = when (targetOctet.length) {
                    1 -> Random.nextInt(1, 9).toString()
                    2 -> Random.nextInt(10, 99).toString()
                    else -> Random.nextInt(100, 255).toString()
                }
                spinOffsetY.snapTo(-10f)
                spinOffsetY.animateTo(0f, tween(durationMillis = 42))
                delay(20L)
            }
        } else {
            settled = false
            flashLocked = false
            val steps = 4 + index * 3
            repeat(steps) {
                displayed = when (targetOctet.length) {
                    1 -> Random.nextInt(1, 9).toString()
                    2 -> Random.nextInt(10, 99).toString()
                    else -> Random.nextInt(100, 255).toString()
                }
                spinOffsetY.snapTo(12f)
                spinOffsetY.animateTo(0f, tween(durationMillis = 36))
                delay(12L)
            }
            displayed = targetOctet
            settled = true
            flashLocked = true
            spinOffsetY.snapTo(-18f)
            popScale.snapTo(1.14f)
            spinOffsetY.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = 0.56f,
                    stiffness = Spring.StiffnessMedium
                )
            )
            popScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = 0.62f,
                    stiffness = Spring.StiffnessMedium
                )
            )
            delay(260L)
            flashLocked = false
        }
    }

    val textColor by animateColorAsState(
        targetValue = when {
            !settled -> MaterialTheme.colorScheme.onSurfaceVariant
            flashLocked -> GreenLatency
            else -> MaterialTheme.colorScheme.onBackground
        },
        animationSpec = tween(durationMillis = 280),
        label = "octetColor"
    )

    Text(
        text = displayed,
        style = MonoTextStyle.copy(fontSize = 29.sp, fontWeight = FontWeight.Bold),
        color = textColor,
        maxLines = 1,
        modifier = Modifier.graphicsLayer {
            translationY = spinOffsetY.value
            scaleX = popScale.value
            scaleY = popScale.value
        }
    )
}

@Composable
private fun HeroIpv4Section(
    ipv4: IpMetadata,
    localNet: LocalNetworkInfo,
    isRefreshing: Boolean,
    refreshCycle: Int,
    refreshIntervalSec: Int,
    countdownSec: Int,
    onRefresh: () -> Unit,
    onOpenTimerDialog: () -> Unit,
    onOpenSignalTool: () -> Unit = {},
    onCopy: (String, String) -> Unit,
    onShareSummary: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 20.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                StatusPill(label = "IPv4", dotColor = GreenLatency)
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { onOpenSignalTool() }
                ) {
                    StatusPill(label = localNet.connectionType, icon = Icons.Outlined.SignalCellularAlt)
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .clickable { onOpenTimerDialog() }
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Timer,
                        contentDescription = "Auto refresh timer",
                        modifier = Modifier.size(13.dp),
                        tint = if (refreshIntervalSec > 0) GreenLatency else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = if (refreshIntervalSec > 0) "${countdownSec}s" else "Manual",
                        style = MonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = "Refresh IP"
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        AnimatedIpv4Address(
            ip = ipv4.ip,
            isRefreshing = isRefreshing,
            refreshCycle = refreshCycle,
            onCopy = { onCopy(ipv4.ip, "IPv4 address") }
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            text = "${NetworkRepository.countryCodeToFlag(ipv4.countryCode)}  ${ipv4.country}",
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Text(
            text = ipv4.isp,
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { onCopy(ipv4.ip, "IPv4 address") },
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                ),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Copy IP", fontWeight = FontWeight.Medium)
            }

            OutlinedButton(
                onClick = onShareSummary,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 10.dp)
            ) {
                Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Share", fontWeight = FontWeight.Medium)
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Row(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Time zone", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(ipv4.timezone, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Updated", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    if (ipv4.isFallback) "Offline snapshot" else "Just now",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "ⓘ Location is approximate and based on the IP address.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
}

@Composable
private fun Ipv6Section(ipv6: Ipv6Metadata, onCopy: (String, String) -> Unit) {
    Column(modifier = Modifier.padding(vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Public, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text("IPv6 · Updated just now", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = ipv6.ip,
            style = MonoTextStyle.copy(fontSize = 17.sp, fontWeight = FontWeight.Bold),
            modifier = Modifier.clickable { onCopy(ipv6.ip, "IPv6 address") }
        )
        Spacer(Modifier.height(14.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Country", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("${NetworkRepository.countryCodeToFlag(ipv6.countryCode)} ${ipv6.country}", fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("ISP", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(ipv6.isp, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Area", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(ipv6.area, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text("Time zone", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(ipv6.timezone, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
}

@Composable
private fun LivePingSection(targets: List<PingTarget>, onOpenPingTab: () -> Unit) {
    Column(modifier = Modifier.padding(vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.ShowChart, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text("LIVE PING", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(10.dp))
        targets.forEach { target ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenPingTab() }
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(target.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text(target.host, style = MonoTextStyle.copy(fontSize = 12.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                SparklineBarsCanvas(samples = target.samplesMs, currentMs = target.currentMs)
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
}

@Composable
fun SparklineBarsCanvas(samples: List<Float?>, currentMs: Float?, maxBars: Int = 14) {
    val sliced = samples.takeLast(maxBars)
    val maxVal = (sliced.filterNotNull().maxOrNull() ?: 80f).coerceAtLeast(80f)

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Canvas(modifier = Modifier.width(56.dp).height(20.dp)) {
            val barWidth = 2.5.dp.toPx()
            val gap = (size.width - maxBars * barWidth) / (maxBars - 1).coerceAtLeast(1)
            val offset = (maxBars - sliced.size).coerceAtLeast(0)

            for (i in 0 until maxBars) {
                val sample = if (i >= offset) sliced[i - offset] else null
                val x = i * (barWidth + gap)
                val barHeight = if (sample != null) {
                    (sample / maxVal).coerceIn(0.2f, 1f) * size.height
                } else {
                    3.dp.toPx()
                }
                val color = if (sample != null) latencyColor(sample) else Color(0xFFCBD5E1)
                drawRoundRect(
                    color = color,
                    topLeft = Offset(x, size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2, barWidth / 2)
                )
            }
        }

        Text(
            text = currentMs?.let { String.format("%.1f ms", it) } ?: "— ms",
            style = MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
            color = latencyColor(currentMs)
        )
    }
}

@Composable
private fun GlobalLatencySection(regions: List<GlobalRegionNode>) {
    Column(modifier = Modifier.padding(vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Public, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(8.dp))
            Text("GLOBAL LATENCY", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            regions.take(5).forEach { node ->
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "${NetworkRepository.countryCodeToFlag(node.countryCode)} ${node.code}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "${node.latencyMs} ms",
                        style = MonoTextStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                        color = latencyColor(node.latencyMs.toFloat())
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "ⓘ Latency from your device to the lookup servers.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
}

@Composable
private fun LocalNetworkSection(localNet: LocalNetworkInfo) {
    Column(modifier = Modifier.padding(vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.Router, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("LOCAL NETWORK", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            StatusPill(label = localNet.connectionType, icon = Icons.Outlined.SignalCellularAlt)
        }
        Spacer(Modifier.height(12.dp))
        KeyValueRow("Local IPv4", localNet.localIpv4, mono = true)
        KeyValueRow("Subnet mask", localNet.subnetMask, mono = true)
        KeyValueRow("Local IPv6", localNet.localIpv6, mono = true)
        KeyValueRow("DNS servers", localNet.dnsServers.joinToString("\n"), mono = true)
        KeyValueRow("Private DNS", localNet.privateDns, mono = false)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
}

@Composable
private fun ConnectionDetailsSection(details: ConnectionDetails) {
    Column(modifier = Modifier.padding(vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Outlined.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("CONNECTION TO IP FINDER", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        KeyValueRow(
            "Data center",
            "${NetworkRepository.countryCodeToFlag(details.dataCenterCountryCode)} ${details.dataCenterCountry} (${details.dataCenterCode})",
            mono = false
        )
        KeyValueRow("Latency", "${details.latencyMs} ms", mono = true)
        KeyValueRow("Connected over", details.connectedOver, mono = false)
        KeyValueRow("Protocol", details.protocol, mono = false)
        KeyValueRow("Encryption", details.encryption, mono = false)
        KeyValueRow("Cipher", details.cipher, mono = true)
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
}

@Composable
private fun KeyValueRow(label: String, value: String, mono: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(16.dp))
        Text(
            text = value,
            style = if (mono) MonoTextStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium)
            else LocalTextStyle.current.copy(fontSize = 13.sp, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
private fun StatusPill(
    label: String,
    dotColor: Color? = null,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        if (dotColor != null) {
            Box(modifier = Modifier.size(6.dp).clip(CircleShape).background(dotColor))
        }
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun InAppWidgetPreviewCard(
    ipv4: IpMetadata,
    localNet: LocalNetworkInfo,
    connectionDetails: ConnectionDetails,
    livePingMs: Float?,
    darkGlass: Boolean,
    showLatency: Boolean,
    onCopyIp: () -> Unit,
    onRefresh: () -> Unit
) {
    val latency = (livePingMs?.toInt() ?: connectionDetails.latencyMs)
    val flag = NetworkRepository.countryCodeToFlag(ipv4.countryCode)
    val shortIsp = ipv4.isp.substringBefore(",").take(16)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFFE2E8F5), Color(0xFFD2DCEB))
                )
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Home Screen Widget Styles (2×1 & 4×1)",
            fontSize = 12.sp,
            color = Color(0xFF334155),
            fontWeight = FontWeight.Medium
        )

        // 1. Dark Glassmorphism 2x1 Card
        Text(
            "1. DARK GLASSMORPHISM",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF475569)
        )
        Compact2x1PreviewTile(
            ip = ipv4.ip,
            country = ipv4.country,
            flag = flag,
            isp = shortIsp,
            connectionType = localNet.connectionType,
            latency = latency,
            showLatency = showLatency,
            isDarkGlass = true,
            onCopyIp = onCopyIp,
            onRefresh = onRefresh
        )

        // 2. Material You Light 2x1 Card
        Text(
            "2. MATERIAL YOU LIGHT",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF475569)
        )
        Compact2x1PreviewTile(
            ip = ipv4.ip,
            country = ipv4.country,
            flag = flag,
            isp = shortIsp,
            connectionType = localNet.connectionType,
            latency = latency,
            showLatency = showLatency,
            isDarkGlass = false,
            onCopyIp = onCopyIp,
            onRefresh = onRefresh
        )

        // 4x1 Wide Pill Bar
        val pillBg = if (darkGlass) Color(0xD91A2230) else Color(0xFFF8FAFC)
        val pillInk = if (darkGlass) Color.White else Color(0xFF0F172A)
        val pillMuted = if (darkGlass) Color(0xB8CBD5E1) else Color(0xFF475569)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(pillBg)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.clickable { onCopyIp() }) {
                Text(ipv4.ip, style = MonoTextStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold), color = pillInk)
                Text("IPv4 · Updated just now", fontSize = 11.sp, color = pillMuted)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(localNet.connectionType, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = pillInk)
                Text(
                    "$flag ${connectionDetails.dataCenterCode}" + if (showLatency) " · $latency ms" else "",
                    style = MonoTextStyle.copy(fontSize = 11.sp),
                    color = pillMuted
                )
            }
        }
    }
}

@Composable
private fun Compact2x1PreviewTile(
    ip: String,
    country: String,
    flag: String,
    isp: String,
    connectionType: String,
    latency: Int,
    showLatency: Boolean,
    isDarkGlass: Boolean,
    onCopyIp: () -> Unit,
    onRefresh: () -> Unit
) {
    val bgBrush = if (isDarkGlass) {
        Brush.linearGradient(listOf(Color(0xFF283447), Color(0xFF1A2230)))
    } else {
        Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF8FAFC)))
    }
    val primaryInk = if (isDarkGlass) Color.White else Color(0xFF0F172A)
    val mutedInk = if (isDarkGlass) Color(0xB8CBD5E1) else Color(0xFF475569)
    val badgeBg = if (isDarkGlass) Color(0xFF173D36) else Color(0xFFE6F7EE)
    val badgeInk = if (isDarkGlass) Color(0xFF34D399) else Color(0xFF15803D)

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(bgBrush)
            .border(
                1.dp,
                if (isDarkGlass) Color.White.copy(alpha = 0.16f) else Color(0xFFE2E8F0),
                RoundedCornerShape(22.dp)
            )
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isDarkGlass) {
                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(GreenLatency))
                    } else {
                        Icon(
                            Icons.Outlined.Public,
                            contentDescription = null,
                            tint = mutedInk,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Text(
                        "IPv4 • $connectionType",
                        fontSize = 11.sp,
                        color = if (isDarkGlass) Color(0xFFE2E8F0) else mutedInk,
                        fontWeight = FontWeight.Medium
                    )
                }
                Icon(
                    Icons.Outlined.Refresh,
                    contentDescription = "Refresh widget",
                    tint = mutedInk,
                    modifier = Modifier
                        .size(18.dp)
                        .clickable { onRefresh() }
                )
            }

            Text(
                text = ip,
                style = MonoTextStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold),
                color = primaryInk,
                modifier = Modifier.clickable { onCopyIp() }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$flag $country • $isp",
                    fontSize = 11.sp,
                    color = mutedInk
                )
                if (showLatency) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(badgeBg)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = "$latency ms",
                            style = MonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                            color = badgeInk
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoRefreshTimerDialog(
    currentSec: Int,
    onDismiss: () -> Unit,
    onSave: (Int) -> Unit
) {
    var selectedSec by remember { mutableIntStateOf(currentSec) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Auto-Refresh Timer") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    text = if (selectedSec == 0) "Manual refresh only"
                    else "Refresh IP & widgets every $selectedSec seconds",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(0 to "Off", 15 to "15s", 30 to "30s", 60 to "60s", 180 to "3m").forEach { (sec, label) ->
                        FilterChip(
                            selected = selectedSec == sec,
                            onClick = { selectedSec = sec },
                            label = { Text(label, fontSize = 11.sp, maxLines = 1) }
                        )
                    }
                }

                Text("Custom interval: ${if (selectedSec == 0) "Off" else "${selectedSec}s"}", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                Slider(
                    value = selectedSec.toFloat(),
                    onValueChange = { raw ->
                        val stepped = ((raw / 5f).toInt() * 5).coerceIn(0, 300)
                        selectedSec = if (stepped in 1..4) 5 else stepped
                    },
                    valueRange = 0f..300f
                )
            }
        },
        confirmButton = {
            Button(onClick = { onSave(selectedSec) }) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun CustomizeCardsDialog(
    activeCards: List<CardId>,
    onDismiss: () -> Unit,
    onSave: (List<CardId>) -> Unit
) {
    var selected by remember { mutableStateOf(activeCards.toSet()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Customize Home") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CardId.entries.forEach { card ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                selected = if (selected.contains(card)) selected - card else selected + card
                            }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(card.label, fontSize = 14.sp)
                        Checkbox(
                            checked = selected.contains(card),
                            onCheckedChange = { checked ->
                                selected = if (checked) selected + card else selected - card
                            }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(CardId.entries.filter { selected.contains(it) }) }) {
                Text("Done")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
