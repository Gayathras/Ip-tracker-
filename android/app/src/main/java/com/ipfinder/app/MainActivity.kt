package com.ipfinder.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.glance.appwidget.updateAll
import com.ipfinder.app.data.*
import com.ipfinder.app.ui.screens.*
import com.ipfinder.app.ui.theme.IPFinderTheme
import com.ipfinder.app.widget.IpWidget2x2
import com.ipfinder.app.widget.IpWidget4x1
import com.ipfinder.app.widget.WidgetStateStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            IPFinderApp()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IPFinderApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableStateOf(NavTab.HOME) }
    var settings by remember { mutableStateOf(AppSettings()) }
    var ipv4 by remember { mutableStateOf(IpMetadata()) }
    var ipv6 by remember { mutableStateOf(Ipv6Metadata()) }
    var localNet by remember { mutableStateOf(NetworkRepository.readNativeLocalNetwork(context)) }
    var connectionDetails by remember { mutableStateOf(ConnectionDetails()) }
    var globalRegions by remember {
        mutableStateOf(NetworkRepository.computeGlobalRegions(34.6901, 135.1955, 28))
    }
    var pingTargets by remember {
        mutableStateOf(
            listOf(
                PingTarget("google", "Google DNS", "dns.google", "https://dns.google/resolve?name=example.com&type=A"),
                PingTarget("cloudflare", "Cloudflare DNS", "one.one.one.one", "https://cloudflare-dns.com/dns-query?name=example.com&type=A")
            )
        )
    }
    var lookupHistory by remember { mutableStateOf<List<LookupHistoryItem>>(emptyList()) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isPingPaused by remember { mutableStateOf(false) }

    fun copyToClipboard(text: String, label: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        scope.launch {
            snackbarHostState.showSnackbar("$label copied to clipboard")
        }
    }

    fun shareSummary() {
        val text = buildString {
            appendLine("Public IPv4: ${ipv4.ip}")
            appendLine("IPv6: ${ipv6.ip}")
            appendLine("Location: ${ipv4.country} (${ipv4.timezone})")
            appendLine("ISP: ${ipv4.isp}")
            append("Edge: ${connectionDetails.dataCenterCountry} (${connectionDetails.dataCenterCode})")
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(intent, "Share Network Summary"))
    }

    suspend fun refreshAll() {
        isRefreshing = true
        val fetchedV4 = NetworkRepository.fetchPublicIpv4(settings.dataSource)
        ipv4 = fetchedV4
        val fetchedV6 = NetworkRepository.fetchPublicIpv6(fetchedV4)
        ipv6 = fetchedV6
        val nativeLocal = NetworkRepository.readNativeLocalNetwork(context)
        localNet = nativeLocal
        val trace = NetworkRepository.fetchCloudflareTrace()
        val colo = trace?.first ?: "NRT"
        val rtt = trace?.second ?: 11
        connectionDetails = ConnectionDetails(
            dataCenterCountry = fetchedV4.country,
            dataCenterCountryCode = fetchedV4.countryCode,
            dataCenterCode = colo,
            latencyMs = rtt,
            connectedOver = if (fetchedV6.available) "IPv6" else "IPv4"
        )
        globalRegions = NetworkRepository.computeGlobalRegions(fetchedV4.latitude, fetchedV4.longitude, rtt)

        WidgetStateStore.save(
            context = context,
            ip = fetchedV4.ip,
            country = fetchedV4.country,
            countryCode = fetchedV4.countryCode,
            isp = fetchedV4.isp,
            connectionType = nativeLocal.connectionType,
            radio = nativeLocal.radioLabel,
            colo = colo,
            latencyMs = pingTargets.firstOrNull()?.currentMs?.toInt() ?: rtt
        )
        IpWidget2x2().updateAll(context)
        IpWidget4x1().updateAll(context)
        isRefreshing = false
    }

    suspend fun runPingCycle() {
        val updated = pingTargets.map { target ->
            val ms = NetworkRepository.measureHttpPing(target.url)
            target.copy(
                currentMs = ms,
                samplesMs = (target.samplesMs + ms).takeLast(24)
            )
        }
        pingTargets = updated
    }

    LaunchedEffect(settings.dataSource) {
        refreshAll()
    }

    LaunchedEffect(settings.refreshIntervalSec) {
        if (settings.refreshIntervalSec > 0) {
            while (true) {
                delay(settings.refreshIntervalSec * 1000L)
                refreshAll()
            }
        }
    }

    LaunchedEffect(isPingPaused) {
        while (!isPingPaused) {
            runPingCycle()
            delay(3000L)
        }
    }

    IPFinderTheme(darkTheme = settings.darkTheme) {
        Scaffold(
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = { Text("IP Finder", fontWeight = FontWeight.SemiBold) },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                    val items = listOf(
                        NavTab.HOME to Icons.Outlined.Home,
                        NavTab.LOOKUP to Icons.Outlined.Search,
                        NavTab.PING to Icons.Outlined.ShowChart,
                        NavTab.TOOLS to Icons.Outlined.Build,
                        NavTab.SETTINGS to Icons.Outlined.Settings
                    )
                    items.forEach { (tab, icon) ->
                        NavigationBarItem(
                            selected = activeTab == tab,
                            onClick = { activeTab = tab },
                            icon = { Icon(icon, contentDescription = tab.label) },
                            label = { Text(tab.label) }
                        )
                    }
                }
            }
        ) { padding ->
            Box(modifier = Modifier.padding(padding)) {
                when (activeTab) {
                    NavTab.HOME -> HomeScreen(
                        ipv4 = ipv4,
                        ipv6 = ipv6,
                        pingTargets = pingTargets,
                        globalRegions = globalRegions,
                        localNet = localNet,
                        connectionDetails = connectionDetails,
                        visibleCards = settings.visibleCards,
                        isRefreshing = isRefreshing,
                        darkGlassWidget = settings.darkGlassWidget,
                        showWidgetLatency = settings.showWidgetLatency,
                        onRefresh = { scope.launch { refreshAll() } },
                        onCopy = ::copyToClipboard,
                        onShareSummary = ::shareSummary,
                        onOpenPingTab = { activeTab = NavTab.PING },
                        onUpdateVisibleCards = { settings = settings.copy(visibleCards = it) }
                    )

                    NavTab.LOOKUP -> LookupScreen(
                        history = lookupHistory,
                        onAddHistory = { item ->
                            lookupHistory = listOf(item) + lookupHistory.filterNot { it.query == item.query }
                        },
                        onDeleteHistory = { id ->
                            lookupHistory = lookupHistory.filterNot { it.id == id }
                        },
                        onCopy = ::copyToClipboard
                    )

                    NavTab.PING -> PingScreen(
                        targets = pingTargets,
                        globalRegions = globalRegions,
                        isPaused = isPingPaused,
                        onTogglePause = { isPingPaused = !isPingPaused },
                        onPingNow = { scope.launch { runPingCycle() } },
                        onAddTarget = { host ->
                            val clean = host.removePrefix("https://").removePrefix("http://").substringBefore("/")
                            pingTargets = pingTargets + PingTarget(
                                id = System.currentTimeMillis().toString(),
                                name = clean,
                                host = clean,
                                url = "https://$clean/"
                            )
                        }
                    )

                    NavTab.TOOLS -> ToolsScreen(onCopy = ::copyToClipboard)

                    NavTab.SETTINGS -> SettingsScreen(
                        settings = settings,
                        onUpdate = { settings = it }
                    )
                }
            }
        }
    }
}
