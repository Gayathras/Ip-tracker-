package com.ipfinder.app

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import com.ipfinder.app.data.*
import com.ipfinder.app.service.SpeedMonitorService
import com.ipfinder.app.ui.screens.*
import com.ipfinder.app.ui.theme.GreenLatency
import com.ipfinder.app.ui.theme.IPFinderTheme
import com.ipfinder.app.ui.theme.MonoTextStyle
import com.ipfinder.app.ui.theme.RedLatency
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
    private var openToolTrigger by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DataUsageStore.init(this)
        openToolTrigger = intent?.getStringExtra(SpeedMonitorService.EXTRA_OPEN_TOOL)
        requestMaxRefreshRate()
        setContent {
            IPFinderApp(
                pendingOpenTool = openToolTrigger,
                onOpenToolConsumed = { openToolTrigger = null }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(SpeedMonitorService.EXTRA_OPEN_TOOL)?.let {
            openToolTrigger = it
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

private fun checkSystemInternet(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    val hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    val isValidated = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    val hasTransport = caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
        caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    return hasInternet && isValidated && hasTransport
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

private object SpeedHistoryStore {
    private const val PREFS = "ipfinder_speed_prefs"

    fun load(context: Context): List<SpeedTestResult> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("results", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val o = arr.getJSONObject(idx)
                SpeedTestResult(
                    id = o.optString("id"),
                    downloadMbps = o.optDouble("downloadMbps", 0.0).toFloat(),
                    uploadMbps = o.optDouble("uploadMbps", 0.0).toFloat(),
                    pingMs = o.optDouble("pingMs", 0.0).toFloat(),
                    jitterMs = o.optDouble("jitterMs", 0.0).toFloat(),
                    serverLabel = o.optString("serverLabel", "Cloudflare Edge"),
                    connectionType = o.optString("connectionType", "Unknown"),
                    timestampMillis = o.optLong("timestampMillis")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun save(context: Context, items: List<SpeedTestResult>) {
        val arr = JSONArray()
        items.take(25).forEach { res ->
            arr.put(
                JSONObject().apply {
                    put("id", res.id)
                    put("downloadMbps", res.downloadMbps.toDouble())
                    put("uploadMbps", res.uploadMbps.toDouble())
                    put("pingMs", res.pingMs.toDouble())
                    put("jitterMs", res.jitterMs.toDouble())
                    put("serverLabel", res.serverLabel)
                    put("connectionType", res.connectionType)
                    put("timestampMillis", res.timestampMillis)
                }
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("results", arr.toString())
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
fun IPFinderApp(
    pendingOpenTool: String? = null,
    onOpenToolConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val liveTraffic by DataUsageStore.state.collectAsState()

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
    var speedHistory by remember { mutableStateOf(SpeedHistoryStore.load(context)) }
    var initialToolView by remember { mutableStateOf(ToolView.HUB) }
    var isInitialLoading by remember { mutableStateOf(true) }
    var isRefreshing by remember { mutableStateOf(false) }
    var isPingPaused by remember { mutableStateOf(false) }
    var countdownSec by remember { mutableIntStateOf(settings.refreshIntervalSec) }

    var isSystemOnline by remember { mutableStateOf(checkSystemInternet(context)) }
    var isReachabilityFailed by remember { mutableStateOf(false) }
    var offlineToolsBypass by remember { mutableStateOf(false) }
    var previewOffline by remember { mutableStateOf(false) }

    LaunchedEffect(pendingOpenTool) {
        if (pendingOpenTool == "DATA_USAGE") {
            previewOffline = false
            initialToolView = ToolView.DATA_USAGE
            activeTab = NavTab.TOOLS
            onOpenToolConsumed()
        }
    }

    LaunchedEffect(Unit) {
        DataUsageStore.init(context)
        while (true) {
            DataUsageStore.sampleSystemTraffic(context)
            delay(1000L)
        }
    }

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
        val hasSysNet = checkSystemInternet(context)
        isSystemOnline = hasSysNet
        if (!hasSysNet && settings.dataSource != "fallback") {
            isReachabilityFailed = true
            isRefreshing = false
            isInitialLoading = false
            return@coroutineScope
        }

        isRefreshing = true
        val startedAt = System.currentTimeMillis()
        val v4Deferred = async { NetworkRepository.fetchPublicIpv4(settings.dataSource) }
        val traceDeferred = async { NetworkRepository.fetchCloudflareTrace() }

        val fetchedV4 = v4Deferred.await()
        val trace = traceDeferred.await()

        val reachedInternet = !fetchedV4.isFallback || trace != null || settings.dataSource == "fallback"
        isReachabilityFailed = !reachedInternet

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

    // Real-time Android network connectivity listener (Wi-Fi / Cellular / Airplane mode / No internet)
    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val online = checkSystemInternet(context)
                isSystemOnline = online
                if (online) {
                    isReachabilityFailed = false
                    offlineToolsBypass = false
                    scope.launch { refreshAll() }
                }
            }

            override fun onLost(network: Network) {
                val online = checkSystemInternet(context)
                isSystemOnline = online
                if (!online) {
                    offlineToolsBypass = false
                }
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                val online = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                    networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                val wasOffline = !isSystemOnline
                isSystemOnline = online
                if (online && wasOffline) {
                    isReachabilityFailed = false
                    offlineToolsBypass = false
                    scope.launch { refreshAll() }
                }
            }
        }
        try {
            cm?.registerDefaultNetworkCallback(callback)
        } catch (_: Exception) {
        }
        onDispose {
            try {
                cm?.unregisterNetworkCallback(callback)
            } catch (_: Exception) {
            }
        }
    }

    suspend fun runPingCycle() = coroutineScope {
        if (!isSystemOnline || isReachabilityFailed) return@coroutineScope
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

    LaunchedEffect(isPingPaused, isSystemOnline) {
        while (!isPingPaused && isSystemOnline) {
            runPingCycle()
            delay(3500L)
        }
    }

    val isCurrentlyOffline = (!isSystemOnline || isReachabilityFailed) && settings.dataSource != "fallback"
    val showOfflinePage = (previewOffline || isCurrentlyOffline) && !offlineToolsBypass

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
                containerColor = MaterialTheme.colorScheme.background,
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
                        actions = {
                            if (liveTraffic.showInTopBar) {
                                Surface(
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.85f)),
                                    modifier = Modifier
                                        .padding(end = 2.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            previewOffline = false
                                            initialToolView = ToolView.DATA_USAGE
                                            activeTab = NavTab.TOOLS
                                        }
                                ) {
                                    Text(
                                        text = "↓ ${DataUsageStore.formatRate(liveTraffic.rxBytesPerSec)}",
                                        style = MonoTextStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                                        color = GreenLatency,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    val snap = LookupHistoryItem(
                                        id = System.currentTimeMillis().toString(),
                                        query = ipv4.ip,
                                        resolvedIp = ipv4.ip,
                                        queryType = "IPv4",
                                        country = ipv4.country,
                                        countryCode = ipv4.countryCode,
                                        region = ipv4.region,
                                        city = ipv4.city,
                                        isp = ipv4.isp,
                                        asn = ipv4.asn,
                                        timezone = ipv4.timezone,
                                        coordinates = "${String.format("%.2f", ipv4.latitude)}, ${String.format("%.2f", ipv4.longitude)}",
                                        lookedUpAtMillis = System.currentTimeMillis()
                                    )
                                    lookupHistory = listOf(snap) + lookupHistory.filterNot { it.query == snap.query }
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Saved current IP snapshot to Lookup history")
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.BookmarkBorder,
                                    contentDescription = "Save current IP snapshot"
                                )
                            }
                        },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.background,
                            scrolledContainerColor = MaterialTheme.colorScheme.background
                        )
                    )
                },
                bottomBar = {
                    Column {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.7f))
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 0.dp
                        ) {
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
                                    onClick = {
                                        previewOffline = false
                                        activeTab = tab
                                    },
                                    icon = { Icon(icon, contentDescription = tab.label) },
                                    label = { Text(tab.label, fontSize = 11.sp) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = MaterialTheme.colorScheme.onBackground,
                                        selectedTextColor = MaterialTheme.colorScheme.onBackground,
                                        indicatorColor = MaterialTheme.colorScheme.secondaryContainer,
                                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                )
                            }
                        }
                    }
                }
            ) { padding ->
                Box(modifier = Modifier.padding(padding)) {
                    if (showOfflinePage) {
                        OfflinePageScreen(
                            isChecking = isRefreshing,
                            lastKnownIp = if (!ipv4.isFallback) ipv4.ip else ipLog.firstOrNull()?.ip,
                            onRetry = {
                                previewOffline = false
                                isSystemOnline = checkSystemInternet(context)
                                scope.launch { refreshAll() }
                            },
                            onUseOfflineTools = {
                                previewOffline = false
                                offlineToolsBypass = true
                                initialToolView = ToolView.SUBNET
                                activeTab = NavTab.TOOLS
                            }
                        )
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (isCurrentlyOffline && offlineToolsBypass) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 6.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(RedLatency.copy(alpha = 0.1f))
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Offline mode · Local tools",
                                        fontSize = 12.sp,
                                        color = RedLatency,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        "Retry",
                                        fontSize = 12.sp,
                                        color = RedLatency,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.clickable {
                                            offlineToolsBypass = false
                                            scope.launch { refreshAll() }
                                        }
                                    )
                                }
                            }

                            Box(modifier = Modifier.weight(1f)) {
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
                                        onOpenSignalTool = {
                                            initialToolView = ToolView.SIGNAL_STRENGTH
                                            activeTab = NavTab.TOOLS
                                        },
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
                                        onClearHistory = { lookupHistory = emptyList() },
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
                                        speedHistory = speedHistory,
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
                                        onSaveSpeedResult = { res ->
                                            val next = (listOf(res) + speedHistory).take(25)
                                            speedHistory = next
                                            SpeedHistoryStore.save(context, next)
                                        },
                                        onClearSpeedHistory = {
                                            speedHistory = emptyList()
                                            SpeedHistoryStore.save(context, emptyList())
                                        },
                                        onCopy = ::copyToClipboard,
                                        onShareText = { text ->
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_TEXT, text)
                                            }
                                            context.startActivity(Intent.createChooser(intent, "Share Report"))
                                        }
                                    )

                                    NavTab.SETTINGS -> SettingsScreen(
                                        settings = settings,
                                        onUpdate = ::updateSettings,
                                        onPreviewOffline = { previewOffline = true }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
