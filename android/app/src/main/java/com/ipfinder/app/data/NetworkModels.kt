package com.ipfinder.app.data

enum class NavTab(val label: String) {
    HOME("Home"),
    LOOKUP("Lookup"),
    PING("Ping"),
    TOOLS("Tools"),
    SETTINGS("Settings")
}

enum class CardId(val label: String) {
    HERO_IPV4("Public IPv4 Summary"),
    IPV6("IPv6 Address & Region"),
    LIVE_PING("Live Ping Sparklines"),
    GLOBAL_LATENCY("Global Edge Latency"),
    LOCAL_NETWORK("Local Network Interface"),
    CONNECTION_DETAILS("Connection & TLS Details")
}

data class IpMetadata(
    val ip: String = "133.106.193.202",
    val country: String = "Japan",
    val countryCode: String = "JP",
    val region: String = "Hyōgo",
    val city: String = "Kobe",
    val isp: String = "Rakuten Mobile Network, Inc.",
    val asn: String = "AS139990",
    val timezone: String = "Asia/Tokyo",
    val latitude: Double = 34.6901,
    val longitude: Double = 135.1955,
    val isFallback: Boolean = false,
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class Ipv6Metadata(
    val ip: String = "240b:c020:4a44:217f::b973:f601",
    val available: Boolean = false,
    val country: String = "Japan",
    val countryCode: String = "JP",
    val isp: String = "Rakuten Mobile Network, Inc.",
    val area: String = "Hyōgo",
    val timezone: String = "Asia/Tokyo",
    val updatedAtMillis: Long = System.currentTimeMillis()
)

data class PingTarget(
    val id: String,
    val name: String,
    val host: String,
    val url: String,
    val samplesMs: List<Float?> = emptyList(),
    val currentMs: Float? = null,
    val isCustom: Boolean = false
)

enum class ToolView(val title: String) {
    HUB("Tools"),
    SPEED_TEST("Speed test"),
    SIGNAL_STRENGTH("Signal strength"),
    VIDEO_TEST("Video streaming test"),
    DATA_WASTER("Data waster"),
    DATA_USAGE("Data usage & meter"),
    LIVE_PING("Live ping"),
    GLOBAL_PING("Global ping analysis"),
    DNS_LEAK("DNS leak test"),
    IP_LOG("IP address log"),
    SUBNET("Subnet calculator"),
    DNS_LOOKUP("DNS lookup")
}

data class IpLogEntry(
    val id: String,
    val ip: String,
    val ipv6: String? = null,
    val country: String,
    val countryCode: String,
    val isp: String,
    val connectionType: String,
    val timestampMillis: Long
)

data class DnsLeakResult(
    val resolverIp: String,
    val resolverProvider: String,
    val country: String,
    val countryCode: String,
    val deviceDns: List<String>,
    val isPrivateDns: Boolean,
    val privateDnsMode: String,
    val statusLabel: String,
    val detail: String,
    val checkedAtMillis: Long
)

data class GlobalRegionNode(
    val code: String,
    val city: String,
    val country: String,
    val countryCode: String,
    val latencyMs: Int,
    val lat: Double = 0.0,
    val lon: Double = 0.0,
    val distanceKm: Int = 5000,
    val lightSpeedMinMs: Int = 50
)

data class LocalNetworkInfo(
    val connectionType: String = "Cellular",
    val radioLabel: String = "5G",
    val localIpv4: String = "10.164.145.166/32",
    val subnetMask: String = "255.255.255.255",
    val localIpv6: String = "240b:c020:4a44:217f::b973:f601/64",
    val dnsServers: List<String> = listOf("172.16.206.49", "172.16.206.50"),
    val privateDns: String = "Off"
)

data class ConnectionDetails(
    val dataCenterCountry: String = "Japan",
    val dataCenterCountryCode: String = "JP",
    val dataCenterCode: String = "NRT",
    val latencyMs: Int = 11,
    val connectedOver: String = "IPv4",
    val protocol: String = "HTTPS (HTTP/2)",
    val encryption: String = "TLS 1.3",
    val cipher: String = "AEAD-AES128-GCM-SHA256"
)

data class LookupHistoryItem(
    val id: String,
    val query: String,
    val resolvedIp: String,
    val queryType: String,
    val country: String,
    val countryCode: String,
    val region: String,
    val city: String,
    val isp: String,
    val asn: String,
    val timezone: String,
    val coordinates: String,
    val lookedUpAtMillis: Long
)

data class DnsRecordResult(
    val typeName: String,
    val ttl: Int,
    val data: String
)

data class SubnetCalculation(
    val networkAddress: String,
    val broadcastAddress: String,
    val firstUsableHost: String,
    val lastUsableHost: String,
    val subnetMask: String,
    val wildcardMask: String,
    val usableHosts: Long,
    val ipClass: String,
    val binaryMask: String
)

data class AppSettings(
    val darkTheme: Boolean = false,
    val darkGlassWidget: Boolean = true,
    val showWidgetLatency: Boolean = true,
    val refreshIntervalSec: Int = 30,
    val dataSource: String = "auto",
    val visibleCards: List<CardId> = CardId.entries.toList()
)

data class SignalStrengthInfo(
    val connectionType: String = "Unknown",
    val radioLabel: String = "Unknown",
    val qualityLabel: String = "Unknown",
    val qualityScore: Int = 0, // 0..100
    val bars: Int = 0, // 0..4
    val dbm: Int? = null,
    val linkSpeedMbps: Int? = null,
    val txLinkSpeedMbps: Int? = null,
    val rxLinkSpeedMbps: Int? = null,
    val frequencyMhz: Int? = null,
    val bandLabel: String? = null,
    val downstreamBandwidthKbps: Int? = null,
    val upstreamBandwidthKbps: Int? = null,
    val sourceLabel: String = "System API",
    val isEstimated: Boolean = false,
    val sampledAtMillis: Long = System.currentTimeMillis()
)

enum class SpeedTestPhase {
    IDLE,
    PING,
    DOWNLOAD,
    UPLOAD,
    COMPLETE,
    ERROR,
    CANCELLED
}

data class SpeedTestProgress(
    val phase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val progress: Float = 0f,
    val currentMbps: Float = 0f,
    val pingMs: Float? = null,
    val jitterMs: Float? = null,
    val downloadMbps: Float? = null,
    val uploadMbps: Float? = null,
    val downloadCurve: List<Float> = emptyList(),
    val uploadCurve: List<Float> = emptyList(),
    val serverLabel: String = "Cloudflare Edge",
    val errorMessage: String? = null
)

data class SpeedTestResult(
    val id: String,
    val downloadMbps: Float,
    val uploadMbps: Float,
    val pingMs: Float,
    val jitterMs: Float,
    val serverLabel: String,
    val connectionType: String,
    val timestampMillis: Long
)

enum class ToolRunStatus {
    IDLE,
    RUNNING,
    COMPLETE,
    CANCELLED,
    ERROR
}

data class DataWasterProgress(
    val status: ToolRunStatus = ToolRunStatus.IDLE,
    val bytesDownloaded: Long = 0L,
    val targetBytes: Long? = null,
    val currentMbps: Float = 0f,
    val avgMbps: Float = 0f,
    val elapsedSec: Float = 0f,
    val activeThreads: Int = 0,
    val curve: List<Float> = emptyList(),
    val errorMessage: String? = null
)

data class VideoQualityCheck(
    val tier: String,
    val label: String,
    val resolution: String,
    val requiredMbps: Float,
    val verdict: String // "smooth", "borderline", "buffering"
)

data class VideoStreamProgress(
    val status: ToolRunStatus = ToolRunStatus.IDLE,
    val phaseLabel: String = "Ready to test streaming",
    val progress: Float = 0f,
    val startupMs: Int? = null,
    val sustainedMbps: Float? = null,
    val minSegmentMbps: Float? = null,
    val stabilityPct: Int? = null,
    val rebufferRisk: String? = null,
    val maxQualityLabel: String? = null,
    val segmentMbps: List<Float> = emptyList(),
    val checks: List<VideoQualityCheck> = emptyList(),
    val errorMessage: String? = null
)


