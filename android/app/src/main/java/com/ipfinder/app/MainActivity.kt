package com.ipfinder.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.ipfinder.app.data.*
import com.ipfinder.app.ui.screens.*
import com.ipfinder.app.ui.theme.GreenLatency
import com.ipfinder.app.ui.theme.IPFinderTheme
import com.ipfinder.app.widget.WidgetAutoRefreshScheduler
import com.ipfinder.app.widget.WidgetStateStore
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        requestMaxRefreshRate()
        setContent {
            IPFinderApp()
        }
    }

    @Suppress("DEPRECATION")
    private fun requestMaxRefreshRate() {
        try {
            val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                windowManager.defaultDisplay
            } ?: return
            val currentMode = currentDisplay.mode
            val bestMode = currentDisplay.supportedModes
                .filter {
                    it.physicalWidth == currentMode.physicalWidth &&
                        it.physicalHeight == currentMode.physicalHeight
                }
                .maxByOrNull { it.refreshRate }
            if (bestMode != null && bestMode.modeId != currentMode.modeId) {
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = bestMode.modeId
                }
            }
        } catch (_: Exception) {
        }
    }
}

private object SettingsStore {
    private const val PREFS = "ipfinder_app_prefs"

    fun load(context: Context): AppSettings {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return AppSettings(
            darkTheme = p.getBoolean("darkTheme", false),
            darkGlassWidget = p.getBoolean("darkGlassWidget", true),
            showWidgetLatency = p.getBoolean("showWidgetLatency", true),
            refreshIntervalSec = p.getInt("refreshIntervalSec", 30),
            dataSource = p.getString("dataSource", "auto") ?: "auto"
        )
    }

    fun save(context: Context, settings: AppSettings) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean("darkTheme", settings.darkTheme)
            .putBoolean("darkGlassWidget", settings.darkGlassWidget)
            .putBoolean("showWidgetLatency", settings.showWidgetLatency)
            .putInt("refreshIntervalSec", settings.refreshIntervalSec)
            .putString("dataSource", settings.dataSource)
            .apply()
    }
}

private object IpLogStore {
    private const val PREFS = "ipfinder_iplog_prefs"

    fun load(context: Context): List<IpLogEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("entries", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val o = arr.getJSONObject(idx)
                IpLogEntry(
                    id = o.optString("id"),
                    ip = o.optString("ip"),
                    ipv6 = o.optString("ipv6").ifBlank { null },
                    country = o.optString("country"),
                    countryCode = o.optString("countryCode"),
                    isp = o.optString("isp"),
                    connectionType = o.optString("connectionType"),
                    timestampMillis = o.optLong("timestampMillis")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(context: Context, items: List<IpLogEntry>) {
        val arr = JSONArray()
        items.take(100).forEach { entry ->
            arr.put(
                JSONObject().apply {
                    put("id", entry.id)
                    put("ip", entry.ip)
                    put("ipv6", entry.ipv6 ?: "")
                    put("country", entry.country)
                    put("countryCode", entry.countryCode)
                    put("isp", entry.isp)
                    put("connectionType", entry.connectionType)
                    put("timestampMillis", entry.timestampMillis)
                }
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("entries", arr.toString())
            .apply()
    }
}

@Composable
fun IpFinderBrandLogo(size: Dp = 32.dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.28f))
            .background(Color(0xFF111318)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.68f)) {
            val radius = this.size.minDimension / 2f
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            drawCircle(
                color = Color.White,
                radius = radius * 0.84f,
                center = center,
                style = Stroke(width = this.size.minDimension * 0.11f)
            )
            drawLine(
                color = Color.White.copy(alpha = 0.55f),
                start = Offset(center.x - radius * 0.84f, center.y),
                end = Offset(center.x + radius * 0.84f, center.y),
                strokeWidth = this.size.minDimension * 0.07f
            )
            drawCircle(
                color = Color.White,
                radius = radius * 0.20f,
                center = center
            )
            drawCircle(
                color = GreenLatency,
                radius = radius * 0.20f,
                center = Offset(center.x + radius * 0.62f, center.y - radius * 0.62f)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IPFinderApp() {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeTab by remember { mutableStateOf(NavTab.HOME) }
    var settings by remember { mutableStateOf(SettingsStore.load(context)) }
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
    var ipLog by remember { mutableStateOf(IpLogStore.load(context)) }
    var initialToolView by remember { mutableStateOf(ToolView.HUB) }
    var isInitialLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isPingPaused by remember { mutableStateOf(false) }
    var countdownSec by remember { mutableIntStateOf(settings.refreshIntervalSec) }

    // Keep system status bar clock/icons legible in both Light and Dark mode
    SideEffect {
        val window = (view.context as? Activity)?.window
        if (window != null) {
            @Suppress("DEPRECATION")
            window.statusBarColor = if (settings.darkTheme) 0xFF0E1015.toInt() else 0xFFF7F8FA.toInt()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !settings.darkTheme
        }
    }

    fun updateSettings(next: AppSettings) {
        settings = next
        SettingsStore.save(context, next)
    }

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

    suspend fun syncWidgets(
        v4: IpMetadata,
        local: LocalNetworkInfo,
        colo: String,
        rtt: Int,
        darkGlass: Boolean
    ) {
        WidgetStateStore.save(
            context = context,
            ip = v4.ip,
            country = v4.country,
            countryCode = v4.countryCode,
            isp = v4.isp,
            connectionType = local.connectionType,
            radio = local.radioLabel,
            colo = colo,
            latencyMs = pingTargets.firstOrNull()?.currentMs?.toInt() ?: rtt,
            darkGlass = darkGlass,
            isRefreshing = false
        )
        WidgetStateStore.updateAllWidgets(context)
    }

    suspend fun refreshAll() = coroutineScope {
        isRefreshing = true
        val startedAt = System.currentTimeMillis()
        val v4Deferred = async { NetworkRepository.fetchPublicIpv4(settings.dataSource) }
        val traceDeferred = async { NetworkRepository.fetchCloudflareTrace() }

        val fetchedV4 = v4Deferred.await()
        val trace = traceDeferred.await()
        ipv4 = fetchedV4

        val fetchedV6 = NetworkRepository.fetchPublicIpv6(fetchedV4)
        ipv6 = fetchedV6

        val nativeLocal = NetworkRepository.readNativeLocalNetwork(context)
        localNet = nativeLocal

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

        if (!fetchedV4.isFallback) {
            val latest = ipLog.firstOrNull()
            if (latest == null || latest.ip != fetchedV4.ip || latest.isp != fetchedV4.isp) {
                val nextEntry = IpLogEntry(
                    id = System.currentTimeMillis().toString(),
                    ip = fetchedV4.ip,
                    ipv6 = if (fetchedV6.available) fetchedV6.ip else null,
                    country = fetchedV4.country,
                    countryCode = fetchedV4.countryCode,
                    isp = fetchedV4.isp,
                    connectionType = nativeLocal.connectionType,
                    timestampMillis = System.currentTimeMillis()
                )
                val nextLog = (listOf(nextEntry) + ipLog).take(100)
                ipLog = nextLog
                IpLogStore.save(context, nextLog)
            }
        }

        val elapsed = System.currentTimeMillis() - startedAt
        if (elapsed < 320L) {
            delay(320L - elapsed)
        }

        isRefreshing = false
        isInitialLoading = false
        if (settings.refreshIntervalSec > 0) {
            countdownSec = settings.refreshIntervalSec
        }

        launch {
            syncWidgets(fetchedV4, nativeLocal, colo, rtt, settings.darkGlassWidget)
        }
    }

    suspend fun runPingCycle() = coroutineScope {
        val updated = pingTargets.map { target ->
            async {
                val ms = NetworkRepository.measureHttpPing(target.url)
                target.copy(
                    currentMs = ms,
                    samplesMs = (target.samplesMs + ms).takeLast(24)
                )
            }
        }.awaitAll()
        pingTargets = updated
    }

    LaunchedEffect(settings.dataSource) {
        refreshAll()
    }

    LaunchedEffect(settings.darkGlassWidget) {
        if (!isInitialLoading) {
            syncWidgets(ipv4, localNet, connectionDetails.dataCenterCode, connectionDetails.latencyMs, settings.darkGlassWidget)
        }
    }

    // Live 1-second countdown timer + background AlarmManager schedule
    LaunchedEffect(settings.refreshIntervalSec) {
        WidgetAutoRefreshScheduler.schedule(context, settings.refreshIntervalSec)
        if (settings.refreshIntervalSec <= 0) {
            countdownSec = 0
            return@LaunchedEffect
        }
        countdownSec = settings.refreshIntervalSec
        while (true) {
            delay(1000L)
            if (countdownSec <= 1) {
                refreshAll()
                countdownSec = settings.refreshIntervalSec
            } else {
                countdownSec -= 1
            }
        }
    }

    LaunchedEffect(isPingPaused) {
        while (!isPingPaused) {
            runPingCycle()
            delay(3500L)
        }
    }

    IPFinderTheme(darkTheme = settings.darkTheme) {
        if (isInitialLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                    modifier = Modifier.padding(24.dp)
                ) {
                    IpFinderBrandLogo(size = 64.dp)
                    Text(
                        text = "IP Finder",
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    CircularProgressIndicator(
                        modifier = Modifier.size(26.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Resolving public IPv4 & network route...",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        title = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                IpFinderBrandLogo(size = 28.dp)
                                Text("IP Finder", fontWeight = FontWeight.SemiBold)
                            }
                        },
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
                            refreshIntervalSec = settings.refreshIntervalSec,
                            countdownSec = countdownSec,
                            darkGlassWidget = settings.darkGlassWidget,
                            showWidgetLatency = settings.showWidgetLatency,
                            onRefresh = { scope.launch { refreshAll() } },
                            onUpdateRefreshInterval = { sec ->
                                updateSettings(settings.copy(refreshIntervalSec = sec))
                            },
                            onCopy = ::copyToClipboard,
                            onShareSummary = ::shareSummary,
                            onOpenPingTab = { activeTab = NavTab.PING },
                            onUpdateVisibleCards = { updateSettings(settings.copy(visibleCards = it)) }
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
                                    url = "https://$clean/",
                                    isCustom = true
                                )
                            },
                            onRemoveTarget = { id ->
                                pingTargets = pingTargets.filterNot { it.id == id }
                            },
                            onOpenGlobalAnalysis = {
                                initialToolView = ToolView.GLOBAL_PING
                                activeTab = NavTab.TOOLS
                            },
                            onShareStats = { text ->
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Ping Statistics"))
                            }
                        )

                        NavTab.TOOLS -> ToolsHubScreen(
                            ipv4 = ipv4,
                            localNet = localNet,
                            pingTargets = pingTargets,
                            globalRegions = globalRegions,
                            ipLog = ipLog,
                            isPingPaused = isPingPaused,
                            initialToolView = initialToolView,
                            onToolViewHandled = { initialToolView = ToolView.HUB },
                            onTogglePingPause = { isPingPaused = !isPingPaused },
                            onPingNow = { scope.launch { runPingCycle() } },
                            onAddPingTarget = { host ->
                                val clean = host.removePrefix("https://").removePrefix("http://").substringBefore("/")
                                pingTargets = pingTargets + PingTarget(
                                    id = System.currentTimeMillis().toString(),
                                    name = clean,
                                    host = clean,
                                    url = "https://$clean/",
                                    isCustom = true
                                )
                            },
                            onRemovePingTarget = { id ->
                                pingTargets = pingTargets.filterNot { it.id == id }
                            },
                            onClearIpLog = {
                                ipLog = emptyList()
                                IpLogStore.save(context, emptyList())
                            },
                            onCopy = ::copyToClipboard,
                            onShareText = { text ->
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_TEXT, text)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Ping Statistics"))
                            }
                        )

                        NavTab.SETTINGS -> SettingsScreen(
                            settings = settings,
                            onUpdate = ::updateSettings
                        )
                    }
                }
            }
        }
    }
}
