package com.ipfinder.app.ui.screens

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ipfinder.app.data.*
import com.ipfinder.app.ui.theme.GreenLatency
import com.ipfinder.app.ui.theme.MonoTextStyle
import com.ipfinder.app.ui.theme.latencyColor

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
    darkGlassWidget: Boolean,
    showWidgetLatency: Boolean,
    onRefresh: () -> Unit,
    onCopy: (String, String) -> Unit,
    onShareSummary: () -> Unit,
    onOpenPingTab: () -> Unit,
    onUpdateVisibleCards: (List<CardId>) -> Unit
) {
    var showCustomizeDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        visibleCards.forEach { cardId ->
            when (cardId) {
                CardId.HERO_IPV4 -> item(key = "hero") {
                    HeroIpv4Section(
                        ipv4 = ipv4,
                        localNet = localNet,
                        isRefreshing = isRefreshing,
                        onRefresh = onRefresh,
                        onCopy = onCopy,
                        onShareSummary = onShareSummary
                    )
                }

                CardId.IPV6 -> item(key = "ipv6") {
                    Ipv6Section(ipv6 = ipv6, onCopy = onCopy)
                }

                CardId.LIVE_PING -> item(key = "ping") {
                    LivePingSection(
                        targets = pingTargets.take(2),
                        onOpenPingTab = onOpenPingTab
                    )
                }

                CardId.GLOBAL_LATENCY -> item(key = "global") {
                    GlobalLatencySection(regions = globalRegions)
                }

                CardId.LOCAL_NETWORK -> item(key = "local") {
                    LocalNetworkSection(localNet = localNet)
                }

                CardId.CONNECTION_DETAILS -> item(key = "conn") {
                    ConnectionDetailsSection(details = connectionDetails)
                }
            }
        }

        // Live Home Screen Widget Preview
        item(key = "widget_preview") {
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
}

@Composable
private fun HeroIpv4Section(
    ipv4: IpMetadata,
    localNet: LocalNetworkInfo,
    isRefreshing: Boolean,
    onRefresh: () -> Unit,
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatusPill(label = "IPv4", dotColor = GreenLatency)
                StatusPill(label = localNet.connectionType, icon = Icons.Outlined.SignalCellularAlt)
            }

            IconButton(onClick = onRefresh, enabled = !isRefreshing) {
                Icon(
                    imageVector = Icons.Outlined.Refresh,
                    contentDescription = "Refresh IP"
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = ipv4.ip,
            style = MonoTextStyle.copy(fontSize = 30.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onBackground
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(
                Brush.linearGradient(
                    listOf(Color(0xFFDBE4F7), Color(0xFFC9D6EE))
                )
            )
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "Home Screen Widget Preview (2×1 & 4×1)",
            fontSize = 12.sp,
            color = Color(0xFF334155),
            fontWeight = FontWeight.Medium
        )

        // 2x1 Compact Card matching Pixel Launcher aesthetic
        val cardBg = if (darkGlass) Color(0xCC1C1E2E) else Color.White
        val primaryInk = if (darkGlass) Color.White else Color(0xFF111318)
        val mutedInk = if (darkGlass) Color.White.copy(alpha = 0.72f) else Color(0xFF64748B)

        Box(
            modifier = Modifier
                .width(210.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(cardBg)
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Icon(
                            Icons.Outlined.Public,
                            contentDescription = null,
                            tint = mutedInk,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            ipv4.country,
                            fontSize = 11.sp,
                            color = mutedInk,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    Icon(
                        Icons.Outlined.Refresh,
                        contentDescription = "Refresh widget",
                        tint = mutedInk,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { onRefresh() }
                    )
                }

                Text(
                    text = ipv4.ip,
                    style = MonoTextStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    color = primaryInk,
                    modifier = Modifier.clickable { onCopyIp() }
                )

                Text(
                    text = "$flag ${localNet.connectionType}" + if (showLatency) " · $latency ms" else "",
                    fontSize = 11.sp,
                    color = mutedInk
                )
            }
        }

        // 4x1 Wide Pill Bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .background(cardBg)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.clickable { onCopyIp() }) {
                Text(ipv4.ip, style = MonoTextStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold), color = primaryInk)
                Text("IPv4 · Updated just now", fontSize = 11.sp, color = mutedInk)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(localNet.connectionType, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = primaryInk)
                Text(
                    "$flag ${connectionDetails.dataCenterCode}" + if (showLatency) " · $latency ms" else "",
                    style = MonoTextStyle.copy(fontSize = 11.sp),
                    color = mutedInk
                )
            }
        }
    }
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
