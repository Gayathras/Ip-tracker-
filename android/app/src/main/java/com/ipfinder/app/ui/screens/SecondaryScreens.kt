package com.ipfinder.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ipfinder.app.data.*
import com.ipfinder.app.ui.theme.MonoTextStyle
import com.ipfinder.app.ui.theme.latencyColor
import kotlinx.coroutines.launch

@Composable
fun LookupScreen(
    history: List<LookupHistoryItem>,
    onAddHistory: (LookupHistoryItem) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onCopy: (String, String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var result by remember { mutableStateOf(history.firstOrNull()) }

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
            Card(shape = RoundedCornerShape(24.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("IP & Domain Lookup", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("8.8.8.8, 2606:4700:4700::1111, or github.com") },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = { runSearch(query) },
                        enabled = !loading && query.isNotBlank(),
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(if (loading) "Resolving..." else "Lookup")
                    }
                    if (error != null) {
                        Text(error!!, color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            }
        }

        result?.let { item ->
            item {
                Card(shape = RoundedCornerShape(24.dp)) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(item.queryType, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(item.resolvedIp, style = MonoTextStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Bold))
                            }
                            IconButton(onClick = { onCopy(item.resolvedIp, "Resolved IP") }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy IP")
                            }
                        }
                        Text("${NetworkRepository.countryCodeToFlag(item.countryCode)} ${item.city}, ${item.region}, ${item.country}")
                        Text("ISP: ${item.isp} (${item.asn})", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Time zone: ${item.timezone} · Coords: ${item.coordinates}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        items(history, key = { it.id }) { entry ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        query = entry.query
                        result = entry
                    }
                    .padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("${NetworkRepository.countryCodeToFlag(entry.countryCode)} ${entry.query}", style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold))
                    Text("${entry.isp} · ${entry.country}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onDeleteHistory(entry.id) }) {
                    Icon(Icons.Outlined.Delete, contentDescription = "Delete")
                }
            }
            HorizontalDivider()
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
    onAddTarget: (String) -> Unit
) {
    var customHost by remember { mutableStateOf("") }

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
                Text("Live Latency Monitor", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onPingNow, shape = CircleShape) { Text("Ping") }
                    Button(onClick = onTogglePause, shape = CircleShape) {
                        Text(if (isPaused) "Resume" else "Pause")
                    }
                }
            }
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = customHost,
                    onValueChange = { customHost = it },
                    placeholder = { Text("Add host (e.g. github.com)") },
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
        }

        items(targets, key = { it.id }) { target ->
            val valid = target.samplesMs.filterNotNull()
            val min = valid.minOrNull()
            val avg = if (valid.isNotEmpty()) valid.average().toFloat() else null
            val max = valid.maxOrNull()

            Card(shape = RoundedCornerShape(24.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(target.name, fontWeight = FontWeight.SemiBold)
                            Text(target.host, style = MonoTextStyle.copy(fontSize = 12.sp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        SparklineBarsCanvas(samples = target.samplesMs, currentMs = target.currentMs, maxBars = 18)
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Min: ${min?.let { String.format("%.1f ms", it) } ?: "—"}", style = MonoTextStyle.copy(fontSize = 12.sp))
                        Text("Avg: ${avg?.let { String.format("%.1f ms", it) } ?: "—"}", style = MonoTextStyle.copy(fontSize = 12.sp))
                        Text("Max: ${max?.let { String.format("%.1f ms", it) } ?: "—"}", style = MonoTextStyle.copy(fontSize = 12.sp))
                    }
                }
            }
        }

        item {
            Card(shape = RoundedCornerShape(24.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Global Edge Nodes", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    globalRegions.forEach { node ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${NetworkRepository.countryCodeToFlag(node.countryCode)} ${node.city} (${node.code})")
                            Text(
                                "${node.latencyMs} ms",
                                style = MonoTextStyle.copy(fontWeight = FontWeight.SemiBold),
                                color = latencyColor(node.latencyMs.toFloat())
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ToolsScreen(onCopy: (String, String) -> Unit) {
    val scope = rememberCoroutineScope()
    var cidrInput by remember { mutableStateOf("192.168.1.0/24") }
    var dnsDomain by remember { mutableStateOf("cloudflare.com") }
    var dnsType by remember { mutableStateOf("A") }
    var dnsResults by remember { mutableStateOf<List<DnsRecordResult>>(emptyList()) }
    var dnsLoading by remember { mutableStateOf(false) }

    val subnet = remember(cidrInput) { NetworkRepository.calculateSubnet(cidrInput) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(24.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

        item {
            Card(shape = RoundedCornerShape(24.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("DNS-over-HTTPS Lookup", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    OutlinedTextField(
                        value = dnsDomain,
                        onValueChange = { dnsDomain = it },
                        singleLine = true,
                        shape = CircleShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
    onUpdate: (AppSettings) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(shape = RoundedCornerShape(24.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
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
            Card(shape = RoundedCornerShape(24.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            Card(shape = RoundedCornerShape(24.dp)) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
    }
}
