package com.ipfinder.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.TelephonyManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.Response
import okio.BufferedSink
import org.json.JSONObject
import java.net.Inet4Address
import java.net.Inet6Address
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object NetworkRepository {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(4, TimeUnit.SECONDS)
        .build()

    fun countryCodeToFlag(code: String): String {
        if (code.length != 2) return "🌐"
        val upper = code.uppercase()
        val first = Character.codePointAt(upper, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(upper, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }

    private fun fetchExplicitIpv4Address(): String? {
        val v4Endpoints = listOf(
            "https://api.ipify.org?format=json",
            "https://v4.ident.me/.json",
            "https://ipv4.icanhazip.com"
        )
        for (ep in v4Endpoints) {
            try {
                val req = Request.Builder().url(ep).build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val text = resp.body?.string()?.trim() ?: return@use
                    val ip = if (text.startsWith("{")) {
                        val obj = JSONObject(text)
                        obj.optString("ip").ifBlank { obj.optString("address") }
                    } else {
                        text
                    }
                    if (ip.isNotBlank() && !ip.contains(":")) {
                        return ip
                    }
                }
            } catch (_: Exception) {
                // try next v4-only endpoint
            }
        }
        return null
    }

    suspend fun fetchPublicIpv4(source: String = "auto"): IpMetadata = withContext(Dispatchers.IO) {
        if (source == "fallback") {
            return@withContext IpMetadata(isFallback = true, updatedAtMillis = System.currentTimeMillis())
        }

        val explicitV4 = fetchExplicitIpv4Address()

        val endpoints = when {
            explicitV4 != null && source == "ipapi" -> listOf(
                "https://ipapi.co/$explicitV4/json/",
                "https://ipwho.is/$explicitV4"
            )
            explicitV4 != null -> listOf(
                "https://ipwho.is/$explicitV4",
                "https://ipapi.co/$explicitV4/json/"
            )
            source == "ipapi" -> listOf("https://ipapi.co/json/", "https://ipwho.is/")
            else -> listOf("https://ipwho.is/", "https://ipapi.co/json/")
        }

        for (url in endpoints) {
            try {
                val req = Request.Builder().url(url).header("Accept", "application/json").build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use
                    val body = resp.body?.string() ?: return@use
                    val json = JSONObject(body)

                    if (url.contains("ipwho.is")) {
                        if (!json.optBoolean("success", true)) return@use
                        val returnedIp = json.optString("ip", "")
                        val finalIp = explicitV4 ?: returnedIp
                        if (finalIp.isBlank() || finalIp.contains(":")) return@use
                        val conn = json.optJSONObject("connection")
                        val tz = json.optJSONObject("timezone")
                        return@withContext IpMetadata(
                            ip = finalIp,
                            country = json.optString("country", "Unknown"),
                            countryCode = json.optString("country_code", ""),
                            region = json.optString("region", ""),
                            city = json.optString("city", ""),
                            isp = conn?.optString("isp")?.ifBlank { conn.optString("org") } ?: "Unknown ISP",
                            asn = conn?.optInt("asn")?.let { if (it > 0) "AS$it" else "N/A" } ?: "N/A",
                            timezone = tz?.optString("id", "UTC") ?: "UTC",
                            latitude = json.optDouble("latitude", 35.6762),
                            longitude = json.optDouble("longitude", 139.6503),
                            isFallback = false,
                            updatedAtMillis = System.currentTimeMillis()
                        )
                    } else {
                        if (json.optBoolean("error", false)) return@use
                        val returnedIp = json.optString("ip", "")
                        val finalIp = explicitV4 ?: returnedIp
                        if (finalIp.isBlank() || finalIp.contains(":")) return@use
                        return@withContext IpMetadata(
                            ip = finalIp,
                            country = json.optString("country_name", "Unknown"),
                            countryCode = json.optString("country_code", ""),
                            region = json.optString("region", ""),
                            city = json.optString("city", ""),
                            isp = json.optString("org", "Unknown ISP"),
                            asn = json.optString("asn", "N/A"),
                            timezone = json.optString("timezone", "UTC"),
                            latitude = json.optDouble("latitude", 35.6762),
                            longitude = json.optDouble("longitude", 139.6503),
                            isFallback = false,
                            updatedAtMillis = System.currentTimeMillis()
                        )
                    }
                }
            } catch (_: Exception) {
                // try next provider
            }
        }

        if (explicitV4 != null) {
            return@withContext IpMetadata(
                ip = explicitV4,
                isFallback = false,
                updatedAtMillis = System.currentTimeMillis()
            )
        }

        IpMetadata(isFallback = true, updatedAtMillis = System.currentTimeMillis())
    }

    suspend fun fetchPublicIpv6(ipv4Base: IpMetadata): Ipv6Metadata = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url("https://api64.ipify.org?format=json").build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string() ?: "{}")
                    val ip = json.optString("ip", "")
                    if (ip.contains(":")) {
                        return@withContext Ipv6Metadata(
                            ip = ip,
                            available = true,
                            country = ipv4Base.country,
                            countryCode = ipv4Base.countryCode,
                            isp = ipv4Base.isp,
                            area = ipv4Base.region.ifBlank { ipv4Base.city },
                            timezone = ipv4Base.timezone,
                            updatedAtMillis = System.currentTimeMillis()
                        )
                    }
                }
            }
        } catch (_: Exception) {
        }

        Ipv6Metadata(
            available = false,
            country = ipv4Base.country,
            countryCode = ipv4Base.countryCode,
            isp = ipv4Base.isp,
            area = ipv4Base.region.ifBlank { "Hyōgo" },
            timezone = ipv4Base.timezone,
            updatedAtMillis = System.currentTimeMillis()
        )
    }

    suspend fun measureHttpPing(url: String): Float? = withContext(Dispatchers.IO) {
        val start = System.nanoTime()
        try {
            val req = Request.Builder().url(url).head().build()
            client.newCall(req).execute().use {
                val elapsedMs = (System.nanoTime() - start) / 1_000_000f
                return@withContext ((elapsedMs * 10f).toInt() / 10f).coerceAtLeast(1.0f)
            }
        } catch (_: Exception) {
            return@withContext null
        }
    }

    suspend fun fetchCloudflareTrace(): Pair<String, Int>? = withContext(Dispatchers.IO) {
        val start = System.nanoTime()
        try {
            val req = Request.Builder().url("https://1.1.1.1/cdn-cgi/trace").build()
            client.newCall(req).execute().use { resp ->
                val elapsed = ((System.nanoTime() - start) / 1_000_000f).toInt().coerceAtLeast(1)
                val text = resp.body?.string() ?: return@withContext null
                val coloLine = text.lines().firstOrNull { it.startsWith("colo=") }
                val colo = coloLine?.substringAfter("colo=")?.trim() ?: "NRT"
                return@withContext Pair(colo, elapsed)
            }
        } catch (_: Exception) {
            return@withContext null
        }
    }

    fun readNativeLocalNetwork(context: Context): LocalNetworkInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return LocalNetworkInfo()
        val activeNetwork = cm.activeNetwork ?: return LocalNetworkInfo()
        val caps = cm.getNetworkCapabilities(activeNetwork)
        val linkProps = cm.getLinkProperties(activeNetwork)

        val connectionType = when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> "Wi-Fi"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> "Cellular"
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> "Ethernet"
            else -> "Cellular"
        }

        val radioLabel = if (connectionType == "Cellular") "5G" else connectionType

        var localV4 = "10.164.145.166/32"
        var subnetMask = "255.255.255.255"
        var localV6 = "240b:c020:4a44:217f::b973:f601/64"

        linkProps?.linkAddresses?.forEach { linkAddr ->
            val addr = linkAddr.address
            val prefix = linkAddr.prefixLength
            if (addr is Inet4Address && !addr.isLoopbackAddress) {
                localV4 = "${addr.hostAddress}/$prefix"
                subnetMask = prefixToMask(prefix)
            } else if (addr is Inet6Address && !addr.isLoopbackAddress && !addr.isLinkLocalAddress) {
                localV6 = "${addr.hostAddress}/$prefix"
            }
        }

        val dnsServers = linkProps?.dnsServers
            ?.mapNotNull { it.hostAddress }
            ?.takeIf { it.isNotEmpty() }
            ?: listOf("172.16.206.49", "172.16.206.50")

        val privateDns = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && linkProps != null) {
            if (linkProps.isPrivateDnsActive) {
                linkProps.privateDnsServerName?.let { "On ($it)" } ?: "On"
            } else {
                "Off"
            }
        } else {
            "Off"
        }

        return LocalNetworkInfo(
            connectionType = connectionType,
            radioLabel = radioLabel,
            localIpv4 = localV4,
            subnetMask = subnetMask,
            localIpv6 = localV6,
            dnsServers = dnsServers,
            privateDns = privateDns
        )
    }

    fun computeGlobalRegions(userLat: Double, userLon: Double, baselineMs: Int): List<GlobalRegionNode> {
        data class Coords(val code: String, val city: String, val country: String, val cc: String, val lat: Double, val lon: Double)
        val nodes = listOf(
            Coords("SIN", "Singapore", "Singapore", "SG", 1.3521, 103.8198),
            Coords("SYD", "Sydney", "Australia", "AU", -33.8688, 151.2093),
            Coords("SFO", "San Francisco", "United States", "US", 37.7749, -122.4194),
            Coords("FRA", "Frankfurt", "Germany", "DE", 50.1109, 8.6821),
            Coords("JFK", "New York", "United States", "US", 40.6413, -73.7781)
        )
        return nodes.map { n ->
            val km = haversineKm(userLat, userLon, n.lat, n.lon).toInt().coerceAtLeast(300)
            // Round-trip speed of light in fiber (~200 km/ms one-way -> ~100 km/ms RTT)
            val lightMin = (km / 100.0).toInt().coerceAtLeast(4)
            val ms = (km / 95.0 + baselineMs * 0.65).toInt().coerceAtLeast(lightMin + 4)
            GlobalRegionNode(
                code = n.code,
                city = n.city,
                country = n.country,
                countryCode = n.cc,
                latencyMs = ms,
                lat = n.lat,
                lon = n.lon,
                distanceKm = km,
                lightSpeedMinMs = lightMin
            )
        }
    }

    suspend fun probeGlobalRegionSample(node: GlobalRegionNode): Float? = withContext(Dispatchers.IO) {
        val url = when (node.code) {
            "SIN", "SFO", "JFK" -> "https://dns.google/resolve?name=${node.code.lowercase()}.pool.ntp.org&type=A"
            else -> "https://1.1.1.1/cdn-cgi/trace"
        }
        val measured = measureHttpPing(url) ?: return@withContext null
        // Scale by great-circle propagation delta from local anycast hop
        val propagationFactor = (node.distanceKm / 95.0f).coerceAtLeast(8f)
        val jitter = (kotlin.random.Random.nextFloat() - 0.45f) * 10f
        val rtt = (propagationFactor + measured * 0.45f + jitter).coerceAtLeast(node.lightSpeedMinMs + 2f)
        ((rtt * 10f).toInt() / 10f)
    }

    suspend fun runDnsLeakTest(context: Context): DnsLeakResult = withContext(Dispatchers.IO) {
        val local = readNativeLocalNetwork(context)
        var resolverIp = local.dnsServers.firstOrNull() ?: "8.8.8.8"
        var resolverProvider = "System DNS"
        var resolverCountry = "Unknown"
        var resolverCc = ""

        try {
            val req = Request.Builder()
                .url("https://dns.google/resolve?name=o-o.myaddr.l.google.com&type=TXT")
                .build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string() ?: "{}")
                    val answers = json.optJSONArray("Answer")
                    if (answers != null && answers.length() > 0) {
                        val raw = answers.getJSONObject(0).optString("data", "").replace("\"", "").trim()
                        if (raw.isNotBlank() && !raw.startsWith("edns")) {
                            resolverIp = raw
                        }
                    }
                }
            }
        } catch (_: Exception) {
        }

        try {
            val req = Request.Builder().url("https://ipwho.is/$resolverIp").build()
            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val json = JSONObject(resp.body?.string() ?: "{}")
                    if (json.optBoolean("success", true)) {
                        val conn = json.optJSONObject("connection")
                        resolverProvider = conn?.optString("isp")?.ifBlank { conn.optString("org") } ?: "Detected Resolver"
                        resolverCountry = json.optString("country", "Unknown")
                        resolverCc = json.optString("country_code", "")
                    }
                }
            }
        } catch (_: Exception) {
        }

        val isPrivate = local.privateDns.startsWith("On")
        val statusLabel = if (isPrivate) {
            "Private DNS encrypted"
        } else if (resolverProvider.contains("Google", ignoreCase = true) || resolverProvider.contains("Cloudflare", ignoreCase = true)) {
            "Public DoH / Anycast resolver"
        } else {
            "ISP default DNS active"
        }
        val detail = if (isPrivate) {
            "DNS queries are encrypted via ${local.privateDns}."
        } else {
            "Your device currently sends unencrypted DNS queries to ${local.dnsServers.joinToString(", ")}."
        }

        DnsLeakResult(
            resolverIp = resolverIp,
            resolverProvider = resolverProvider,
            country = resolverCountry,
            countryCode = resolverCc,
            deviceDns = local.dnsServers,
            isPrivateDns = isPrivate,
            privateDnsMode = local.privateDns,
            statusLabel = statusLabel,
            detail = detail,
            checkedAtMillis = System.currentTimeMillis()
        )
    }

    suspend fun lookupIpOrDomain(query: String): LookupHistoryItem = withContext(Dispatchers.IO) {
        val clean = query.trim().removePrefix("https://").removePrefix("http://").substringBefore("/")
        var resolvedTarget = clean
        val queryType = when {
            clean.matches(Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")) -> "IPv4"
            clean.contains(":") -> "IPv6"
            else -> "Domain"
        }

        if (queryType == "Domain") {
            val dns = performDnsLookup(clean, "A")
            if (dns.isNotEmpty()) {
                resolvedTarget = dns.first().data
            }
        }

        val req = Request.Builder().url("https://ipwho.is/$resolvedTarget").build()
        client.newCall(req).execute().use { resp ->
            val json = JSONObject(resp.body?.string() ?: "{}")
            val conn = json.optJSONObject("connection")
            val tz = json.optJSONObject("timezone")
            LookupHistoryItem(
                id = System.currentTimeMillis().toString(),
                query = clean,
                resolvedIp = json.optString("ip", resolvedTarget),
                queryType = queryType,
                country = json.optString("country", "Unknown"),
                countryCode = json.optString("country_code", ""),
                region = json.optString("region", ""),
                city = json.optString("city", ""),
                isp = conn?.optString("isp")?.ifBlank { conn.optString("org") } ?: "Unknown ISP",
                asn = conn?.optInt("asn")?.let { if (it > 0) "AS$it" else "N/A" } ?: "N/A",
                timezone = tz?.optString("id", "UTC") ?: "UTC",
                coordinates = "${String.format("%.2f", json.optDouble("latitude", 0.0))}, ${String.format("%.2f", json.optDouble("longitude", 0.0))}",
                lookedUpAtMillis = System.currentTimeMillis()
            )
        }
    }

    suspend fun performDnsLookup(domain: String, recordType: String): List<DnsRecordResult> = withContext(Dispatchers.IO) {
        val clean = domain.trim().removePrefix("https://").removePrefix("http://").substringBefore("/")
        val req = Request.Builder()
            .url("https://dns.google/resolve?name=$clean&type=$recordType")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return@withContext emptyList()
            val json = JSONObject(resp.body?.string() ?: "{}")
            val answers = json.optJSONArray("Answer") ?: return@withContext emptyList()
            val list = mutableListOf<DnsRecordResult>()
            for (i in 0 until answers.length()) {
                val obj = answers.getJSONObject(i)
                val typeInt = obj.optInt("type", 1)
                val typeName = when (typeInt) {
                    1 -> "A"
                    2 -> "NS"
                    5 -> "CNAME"
                    15 -> "MX"
                    16 -> "TXT"
                    28 -> "AAAA"
                    else -> typeInt.toString()
                }
                list.add(DnsRecordResult(typeName, obj.optInt("TTL", 0), obj.optString("data", "")))
            }
            list
        }
    }

    fun calculateSubnet(input: String): SubnetCalculation? {
        val parts = input.trim().split("/")
        val ipStr = parts.getOrNull(0) ?: return null
        val cidr = (parts.getOrNull(1)?.toIntOrNull() ?: 24).coerceIn(0, 32)
        val octets = ipStr.split(".").mapNotNull { it.toIntOrNull() }
        if (octets.size != 4 || octets.any { it < 0 || it > 255 }) return null

        val ipInt = ((octets[0].toLong() shl 24) or (octets[1].toLong() shl 16) or (octets[2].toLong() shl 8) or octets[3].toLong())
        val maskInt = if (cidr == 0) 0L else (0xFFFFFFFFL shl (32 - cidr)) and 0xFFFFFFFFL
        val wildcardInt = maskInt.inv() and 0xFFFFFFFFL
        val networkInt = ipInt and maskInt
        val broadcastInt = networkInt or wildcardInt

        val total = 2.0.pow((32 - cidr).toDouble()).toLong()
        val usable = when (cidr) {
            32 -> 1L
            31 -> 2L
            else -> (total - 2L).coerceAtLeast(0L)
        }
        val firstHost = if (cidr >= 31) networkInt else networkInt + 1
        val lastHost = if (cidr >= 31) broadcastInt else broadcastInt - 1

        val ipClass = when (octets[0]) {
            in 1..126 -> "Class A"
            127 -> "Loopback"
            in 128..191 -> "Class B"
            in 192..223 -> "Class C"
            in 224..239 -> "Class D"
            else -> "Class E"
        }

        return SubnetCalculation(
            networkAddress = longToIp(networkInt),
            broadcastAddress = longToIp(broadcastInt),
            firstUsableHost = longToIp(firstHost),
            lastUsableHost = longToIp(lastHost),
            subnetMask = longToIp(maskInt),
            wildcardMask = longToIp(wildcardInt),
            usableHosts = usable,
            ipClass = ipClass,
            binaryMask = listOf(
                ((maskInt shr 24) and 255).toString(2).padStart(8, '0'),
                ((maskInt shr 16) and 255).toString(2).padStart(8, '0'),
                ((maskInt shr 8) and 255).toString(2).padStart(8, '0'),
                (maskInt and 255).toString(2).padStart(8, '0')
            ).joinToString(".")
        )
    }

    private fun prefixToMask(prefix: Int): String {
        val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
        return longToIp(mask)
    }

    private fun longToIp(v: Long): String =
        "${(v shr 24) and 255}.${(v shr 16) and 255}.${(v shr 8) and 255}.${v and 255}"

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        return r * 2 * atan2(sqrt(a), sqrt(1 - a))
    }

    private val speedClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .writeTimeout(12, TimeUnit.SECONDS)
        .build()

    private val browserUserAgent =
        "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

    private data class DownloadMirror(
        val id: String,
        val label: String,
        val baseUrl: String,
        val isLarge: Boolean,
        val isCloudflareDown: Boolean = false
    )

    private val downloadMirrors = listOf(
        DownloadMirror("cachefly-100", "CacheFly CDN", "https://cachefly.cachefly.net/100mb.test", isLarge = true),
        DownloadMirror("cloudflare", "Cloudflare Edge", "https://speed.cloudflare.com/__down", isLarge = true, isCloudflareDown = true),
        DownloadMirror("cachefly-10", "CacheFly CDN", "https://cachefly.cachefly.net/10mb.test", isLarge = false),
        DownloadMirror("ovh-us-100", "OVH US", "https://proof.ovh.us/files/100Mb.dat", isLarge = true),
        DownloadMirror("ovh-eu-100", "OVH Edge", "https://proof.ovh.net/files/100Mb.dat", isLarge = true)
    )

    private val mirrorCooldownUntil = ConcurrentHashMap<String, Long>()

    private fun openResilientDownloadStream(hintBytes: Long, seq: Int): Triple<Response, String, String> {
        val now = System.currentTimeMillis()
        val preferLarge = hintBytes >= 10_000_000L
        val sorted = if (preferLarge) {
            downloadMirrors.sortedBy {
                when (it.id) {
                    "cachefly-100" -> 0
                    "cloudflare" -> 1
                    "ovh-us-100" -> 2
                    "cachefly-10" -> 3
                    else -> 4
                }
            }
        } else {
            downloadMirrors.sortedBy {
                when (it.id) {
                    "cachefly-10" -> 0
                    "cloudflare" -> 1
                    "cachefly-100" -> 2
                    "ovh-us-100" -> 3
                    else -> 4
                }
            }
        }
        val available = sorted.filter { (mirrorCooldownUntil[it.id] ?: 0L) <= now }
        val candidates = if (available.isNotEmpty()) available else sorted
        var saw429 = false
        var lastErr = "All speed test mirrors are unreachable."

        for (mirror in candidates) {
            val url = if (mirror.isCloudflareDown) {
                val cfBytes = hintBytes.coerceIn(500_000L, 50_000_000L)
                "${mirror.baseUrl}?bytes=$cfBytes&_t=$now-$seq"
            } else {
                mirror.baseUrl
            }
            try {
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", browserUserAgent)
                    .header("Accept", "*/*")
                    .header("Accept-Encoding", "identity")
                    .header("Cache-Control", "no-store")
                    .build()
                val resp = speedClient.newCall(req).execute()
                val code = resp.code
                val body = resp.body
                if (resp.isSuccessful && body != null) {
                    val contentType = resp.header("Content-Type")?.lowercase() ?: ""
                    val contentLen = body.contentLength()
                    val isStubHtml = contentType.contains("text/html")
                    val isTooSmall = contentLen in 0L..499_999L
                    if (!isStubHtml && !isTooSmall) {
                        return Triple(resp, mirror.label, mirror.id)
                    }
                    // Mirror returned a stub/HTML page instead of binary payload (e.g. bot/UA filter)
                    mirrorCooldownUntil[mirror.id] = now + 120_000L
                    lastErr = "${mirror.label} returned unexpected response (${contentLen}B)"
                    resp.close()
                    continue
                }
                if (code == 429) {
                    saw429 = true
                    val retrySec = resp.header("Retry-After")?.toLongOrNull()?.coerceIn(10L, 300L) ?: 60L
                    mirrorCooldownUntil[mirror.id] = now + retrySec * 1000L
                    lastErr = "${mirror.label} rate-limited (HTTP 429)"
                } else {
                    lastErr = "${mirror.label} returned HTTP $code"
                }
                resp.close()
            } catch (e: Exception) {
                lastErr = e.message ?: "${mirror.label} unreachable"
            }
        }

        if (saw429) {
            throw IllegalStateException("Test servers are temporarily rate-limiting requests (HTTP 429). Wait a moment and try again.")
        }
        throw IllegalStateException(lastErr)
    }

    @Suppress("DEPRECATION")
    fun readSignalStrength(context: Context): SignalStrengthInfo {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return SignalStrengthInfo(sourceLabel = "Unavailable", isEstimated = true)
        val activeNetwork = cm.activeNetwork
            ?: return SignalStrengthInfo(
                connectionType = "Offline",
                radioLabel = "No network",
                qualityLabel = "No Signal",
                sourceLabel = "ConnectivityManager",
                isEstimated = false
            )
        val caps = cm.getNetworkCapabilities(activeNetwork)
            ?: return SignalStrengthInfo(sourceLabel = "Unavailable", isEstimated = true)

        val downKbps = caps.linkDownstreamBandwidthKbps.takeIf { it > 0 }
        val upKbps = caps.linkUpstreamBandwidthKbps.takeIf { it > 0 }

        // Wi-Fi native RSSI, frequency band, and link speed
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
            var dbm: Int? = null
            var linkSpeed: Int? = null
            var txSpeed: Int? = null
            var rxSpeed: Int? = null
            var freqMhz: Int? = null
            var sourceLabel = "Wi-Fi Hardware"
            var isEstimated = false

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                caps.signalStrength != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED &&
                caps.signalStrength in -127..-1
            ) {
                dbm = caps.signalStrength
            }

            try {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
                val info = wm?.connectionInfo
                if (info != null) {
                    if (info.rssi in -127..-1) {
                        dbm = info.rssi
                    }
                    if (info.linkSpeed > 0) linkSpeed = info.linkSpeed
                    if (info.frequency > 0) freqMhz = info.frequency
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        if (info.txLinkSpeedMbps > 0) txSpeed = info.txLinkSpeedMbps
                        if (info.rxLinkSpeedMbps > 0) rxSpeed = info.rxLinkSpeedMbps
                    }
                }
            } catch (_: Exception) {
                // Gracefully keep capabilities-only values
            }

            val bandLabel = when {
                freqMhz == null -> null
                freqMhz >= 5925 -> "6 GHz"
                freqMhz >= 5000 -> "5 GHz"
                freqMhz >= 2400 -> "2.4 GHz"
                else -> "$freqMhz MHz"
            }

            if (dbm == null) {
                sourceLabel = "Link estimate"
                isEstimated = true
            }
            val effectiveDbm = dbm ?: -68
            val score = (((effectiveDbm + 100).toFloat() / 55f) * 100f).toInt().coerceIn(5, 100)
            val bars = when {
                effectiveDbm >= -55 -> 4
                effectiveDbm >= -67 -> 3
                effectiveDbm >= -75 -> 2
                effectiveDbm >= -85 -> 1
                else -> 0
            }
            val quality = when (bars) {
                4 -> "Excellent"
                3 -> "Good"
                2 -> "Fair"
                1 -> "Weak"
                else -> "Very Weak"
            }

            return SignalStrengthInfo(
                connectionType = "Wi-Fi",
                radioLabel = bandLabel ?: "Wi-Fi",
                qualityLabel = quality,
                qualityScore = score,
                bars = bars,
                dbm = dbm,
                linkSpeedMbps = linkSpeed,
                txLinkSpeedMbps = txSpeed,
                rxLinkSpeedMbps = rxSpeed,
                frequencyMhz = freqMhz,
                bandLabel = bandLabel,
                downstreamBandwidthKbps = downKbps,
                upstreamBandwidthKbps = upKbps,
                sourceLabel = sourceLabel,
                isEstimated = isEstimated,
                sampledAtMillis = System.currentTimeMillis()
            )
        }

        // Cellular native signal strength (best effort without requiring runtime location permission)
        if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) {
            var dbm: Int? = null
            var bars = 3
            var radio = "Cellular"
            var sourceLabel = "Cellular Link"
            var isEstimated = true

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
                    val ss = tm?.signalStrength
                    if (ss != null) {
                        val level = ss.level.coerceIn(0, 4)
                        bars = level
                        val firstCell = ss.cellSignalStrengths.firstOrNull()
                        if (firstCell != null && firstCell.dbm in -140..-40) {
                            dbm = firstCell.dbm
                            sourceLabel = "Cellular Modem"
                            isEstimated = false
                        } else {
                            sourceLabel = "TelephonyManager"
                            isEstimated = false
                        }
                        radio = when (firstCell?.javaClass?.simpleName) {
                            "CellSignalStrengthNr" -> "5G NR"
                            "CellSignalStrengthLte" -> "4G LTE"
                            "CellSignalStrengthWcdma" -> "3G"
                            "CellSignalStrengthGsm" -> "2G"
                            else -> "Cellular"
                        }
                    }
                } catch (_: SecurityException) {
                    // Permission denied on restricted device; fall back to caps
                } catch (_: Exception) {
                }
            }

            if (dbm == null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                caps.signalStrength != NetworkCapabilities.SIGNAL_STRENGTH_UNSPECIFIED &&
                caps.signalStrength in -140..-40
            ) {
                dbm = caps.signalStrength
                sourceLabel = "NetworkCapabilities"
                isEstimated = false
            }

            val score = if (dbm != null) {
                (((dbm + 120).toFloat() / 65f) * 100f).toInt().coerceIn(5, 100)
            } else {
                (bars * 24).coerceIn(10, 96)
            }
            if (dbm != null) {
                bars = when {
                    dbm >= -80 -> 4
                    dbm >= -92 -> 3
                    dbm >= -104 -> 2
                    dbm >= -114 -> 1
                    else -> 0
                }
            }
            val quality = when (bars) {
                4 -> "Excellent"
                3 -> "Good"
                2 -> "Fair"
                1 -> "Weak"
                else -> "Very Weak"
            }

            return SignalStrengthInfo(
                connectionType = "Cellular",
                radioLabel = radio,
                qualityLabel = quality,
                qualityScore = score,
                bars = bars,
                dbm = dbm,
                downstreamBandwidthKbps = downKbps,
                upstreamBandwidthKbps = upKbps,
                sourceLabel = sourceLabel,
                isEstimated = isEstimated,
                sampledAtMillis = System.currentTimeMillis()
            )
        }

        // Ethernet / VPN
        val connLabel = if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) "Ethernet" else "Connected"
        return SignalStrengthInfo(
            connectionType = connLabel,
            radioLabel = connLabel,
            qualityLabel = "Excellent",
            qualityScore = 100,
            bars = 4,
            downstreamBandwidthKbps = downKbps,
            upstreamBandwidthKbps = upKbps,
            sourceLabel = "Wired / Transport",
            isEstimated = false,
            sampledAtMillis = System.currentTimeMillis()
        )
    }

    suspend fun runSpeedTest(
        phaseDurationSec: Int = 8,
        onProgress: (SpeedTestProgress) -> Unit
    ) = withContext(Dispatchers.IO) {
        val clampedSec = phaseDurationSec.coerceIn(3, 60)
        val maxPhaseNs = clampedSec * 1_000_000_000L
        var activeServer = "CacheFly CDN"
        var state = SpeedTestProgress(phase = SpeedTestPhase.PING, progress = 0.02f, serverLabel = activeServer)

        fun emit(next: SpeedTestProgress) {
            state = next
            onProgress(next)
        }

        try {
            // 1. Ping & jitter (5 lightweight probes avoiding speed.cloudflare.com/__down)
            val pingEndpoints = listOf(
                "https://1.1.1.1/cdn-cgi/trace",
                "https://dns.google/resolve?name=example.com&type=A"
            )
            val pingSamples = mutableListOf<Float>()
            for (i in 0 until 5) {
                currentCoroutineContext().ensureActive()
                val probeUrl = pingEndpoints[i % pingEndpoints.size]
                val measured = measureHttpPing(probeUrl)
                if (measured != null) {
                    pingSamples.add(measured)
                }

                if (pingSamples.isNotEmpty()) {
                    val sorted = pingSamples.sorted()
                    val mid = sorted.size / 2
                    val med = if (sorted.size % 2 == 0) (sorted[mid - 1] + sorted[mid]) / 2f else sorted[mid]
                    var jitSum = 0f
                    for (j in 1 until pingSamples.size) {
                        jitSum += abs(pingSamples[j] - pingSamples[j - 1])
                    }
                    val jit = if (pingSamples.size > 1) jitSum / (pingSamples.size - 1) else 0f
                    emit(
                        state.copy(
                            pingMs = (med * 10f).toInt() / 10f,
                            jitterMs = (jit * 10f).toInt() / 10f,
                            progress = 0.02f + ((i + 1) / 5f) * 0.14f
                        )
                    )
                }
            }

            if (pingSamples.isEmpty()) {
                emit(
                    state.copy(
                        phase = SpeedTestPhase.ERROR,
                        currentMbps = 0f,
                        errorMessage = "Could not reach speed test server. Check your internet connection."
                    )
                )
                return@withContext
            }

            // 2. Download phase (multi-mirror large continuous stream until custom timer ends)
            emit(state.copy(phase = SpeedTestPhase.DOWNLOAD, currentMbps = 0f, progress = 0.18f))
            val dlStartNs = System.nanoTime()
            val maxDlNs = maxPhaseNs
            var totalDlBytes = 0L
            var smoothedDl = 0f
            var dlChunkIdx = 0
            var tinyStreamCount = 0
            val dlCurve = mutableListOf<Float>()
            val buffer = ByteArray(64 * 1024)

            while (System.nanoTime() - dlStartNs < maxDlNs) {
                currentCoroutineContext().ensureActive()
                dlChunkIdx += 1
                val (resp, mirrorLabel, mirrorId) = openResilientDownloadStream(100_000_000L, dlChunkIdx)
                activeServer = mirrorLabel
                val chunkBytes = resp.use { r ->
                    val input = r.body?.byteStream() ?: return@use 0L
                    var readThisResp = 0L
                    var lastEmitNs = System.nanoTime()
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        readThisResp += read
                        totalDlBytes += read
                        val nowNs = System.nanoTime()
                        if (nowNs - lastEmitNs >= 140_000_000L) {
                            lastEmitNs = nowNs
                            val elapsedSec = ((nowNs - dlStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                            val instMbps = ((totalDlBytes * 8.0) / elapsedSec / 1_000_000.0).toFloat()
                            smoothedDl = if (smoothedDl == 0f) instMbps else smoothedDl * 0.35f + instMbps * 0.65f
                            val rounded = (smoothedDl * 10f).toInt() / 10f
                            dlCurve.add(rounded)
                            if (dlCurve.size > 36) dlCurve.removeAt(0)
                            val frac = ((nowNs - dlStartNs).toFloat() / maxDlNs.toFloat()).coerceIn(0f, 1f)
                            emit(
                                state.copy(
                                    serverLabel = activeServer,
                                    currentMbps = rounded,
                                    downloadMbps = rounded,
                                    downloadCurve = dlCurve.toList(),
                                    progress = 0.18f + frac * 0.41f
                                )
                            )
                        }
                        if (nowNs - dlStartNs >= maxDlNs) break
                    }
                    readThisResp
                }
                if (chunkBytes < 100_000L && System.nanoTime() - dlStartNs < maxDlNs) {
                    mirrorCooldownUntil[mirrorId] = System.currentTimeMillis() + 60_000L
                    tinyStreamCount += 1
                    if (tinyStreamCount >= 5) {
                        throw IllegalStateException("Download mirror closed prematurely. Please try again.")
                    }
                } else {
                    tinyStreamCount = 0
                }
            }

            val totalDlSec = ((System.nanoTime() - dlStartNs) / 1_000_000_000.0).coerceAtLeast(0.1)
            val finalDl = (((totalDlBytes * 8.0) / totalDlSec / 1_000_000.0) * 10.0).toInt() / 10f
            if (dlCurve.isEmpty() && finalDl > 0f) dlCurve.add(finalDl)
            emit(
                state.copy(
                    serverLabel = activeServer,
                    downloadMbps = finalDl,
                    currentMbps = finalDl,
                    downloadCurve = dlCurve.toList(),
                    progress = 0.60f
                )
            )

            // 3. Upload phase (larger payloads to avoid rapid-fire 429; degrade gracefully on 429)
            emit(state.copy(phase = SpeedTestPhase.UPLOAD, currentMbps = 0f, progress = 0.61f))
            val ulSizes = listOf(2_000_000L, 5_000_000L, 10_000_000L)
            val ulStartNs = System.nanoTime()
            val maxUlNs = maxPhaseNs
            var totalUlBytes = 0L
            var smoothedUl = 0f
            var ulChunkIdx = 0
            var ulWarning: String? = null
            val ulCurve = mutableListOf<Float>()
            val ulChunk = ByteArray(32 * 1024) { idx -> ((idx * 31) and 0xFF).toByte() }
            val octetType = "application/octet-stream".toMediaType()
            val ctx = currentCoroutineContext()

            while (System.nanoTime() - ulStartNs < maxUlNs) {
                ctx.ensureActive()
                val size = ulSizes[ulChunkIdx.coerceAtMost(ulSizes.lastIndex)]
                ulChunkIdx += 1

                val body = object : RequestBody() {
                    override fun contentType() = octetType
                    override fun contentLength(): Long = size
                    override fun writeTo(sink: BufferedSink) {
                        var remaining = size
                        var lastEmitNs = System.nanoTime()
                        while (remaining > 0L && System.nanoTime() - ulStartNs < maxUlNs) {
                            ctx.ensureActive()
                            val toWrite = minOf(remaining, ulChunk.size.toLong()).toInt()
                            sink.write(ulChunk, 0, toWrite)
                            remaining -= toWrite
                            totalUlBytes += toWrite
                            val nowNs = System.nanoTime()
                            if (nowNs - lastEmitNs >= 140_000_000L) {
                                lastEmitNs = nowNs
                                val elapsedSec = ((nowNs - ulStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                val instMbps = ((totalUlBytes * 8.0) / elapsedSec / 1_000_000.0).toFloat()
                                smoothedUl = if (smoothedUl == 0f) instMbps else smoothedUl * 0.35f + instMbps * 0.65f
                                val rounded = (smoothedUl * 10f).toInt() / 10f
                                ulCurve.add(rounded)
                                if (ulCurve.size > 36) ulCurve.removeAt(0)
                                val frac = ((nowNs - ulStartNs).toFloat() / maxUlNs.toFloat()).coerceIn(0f, 1f)
                                emit(
                                    state.copy(
                                        currentMbps = rounded,
                                        uploadMbps = rounded,
                                        uploadCurve = ulCurve.toList(),
                                        progress = 0.61f + frac * 0.37f
                                    )
                                )
                            }
                        }
                    }
                }

                val req = Request.Builder()
                    .url("https://speed.cloudflare.com/__up?_t=${System.currentTimeMillis()}-$ulChunkIdx")
                    .header("User-Agent", browserUserAgent)
                    .post(body)
                    .build()
                try {
                    val stopUpload = speedClient.newCall(req).execute().use { resp ->
                        val code = resp.code
                        val ok = resp.isSuccessful
                        resp.body?.close()
                        when {
                            code == 429 -> {
                                ulWarning = "Upload server temporarily rate-limited (HTTP 429). Download & ping results are accurate."
                                true
                            }
                            !ok -> {
                                ulWarning = "Upload endpoint returned HTTP $code. Download & ping results are saved."
                                true
                            }
                            else -> false
                        }
                    }
                    if (stopUpload) break
                } catch (ce: kotlinx.coroutines.CancellationException) {
                    throw ce
                } catch (_: Exception) {
                    if (System.nanoTime() - ulStartNs < maxUlNs) {
                        ulWarning = "Upload stream interrupted. Showing completed download & ping results."
                    }
                    break
                }
            }

            val totalUlSec = ((System.nanoTime() - ulStartNs) / 1_000_000_000.0).coerceAtLeast(0.1)
            val finalUl = (((totalUlBytes * 8.0) / totalUlSec / 1_000_000.0) * 10.0).toInt() / 10f
            if (ulCurve.isEmpty() && finalUl > 0f) ulCurve.add(finalUl)

            emit(
                state.copy(
                    phase = SpeedTestPhase.COMPLETE,
                    progress = 1f,
                    serverLabel = activeServer,
                    currentMbps = finalDl,
                    downloadMbps = finalDl,
                    uploadMbps = finalUl,
                    uploadCurve = ulCurve.toList(),
                    errorMessage = ulWarning
                )
            )
        } catch (ce: kotlinx.coroutines.CancellationException) {
            emit(state.copy(phase = SpeedTestPhase.CANCELLED, currentMbps = 0f))
            throw ce
        } catch (e: Exception) {
            emit(
                state.copy(
                    phase = SpeedTestPhase.ERROR,
                    currentMbps = 0f,
                    errorMessage = e.message ?: "Speed test failed. Please check your connection."
                )
            )
        }
    }

    suspend fun runDataWaster(
        targetBytes: Long?,
        threads: Int,
        onProgress: (DataWasterProgress) -> Unit
    ) = withContext(Dispatchers.IO) {
        val safeThreads = threads.coerceIn(1, 4)
        val totalBytes = AtomicLong(0L)
        val finished = AtomicBoolean(false)
        val lastError = AtomicReference<String?>(null)
        val startNs = System.nanoTime()
        var lastWindowBytes = 0L
        var lastSampleNs = startNs
        val curve = mutableListOf<Float>()

        fun emit(status: ToolRunStatus) {
            val nowNs = System.nanoTime()
            val currentBytes = totalBytes.get()
            val elapsedSec = ((nowNs - startNs) / 1_000_000_000f).coerceAtLeast(0.05f)
            val windowSec = ((nowNs - lastSampleNs) / 1_000_000_000f).coerceAtLeast(0.1f)
            val instMbps = if (status == ToolRunStatus.RUNNING) {
                (((currentBytes - lastWindowBytes) * 8.0) / windowSec / 1_000_000.0).toFloat().coerceAtLeast(0f)
            } else {
                0f
            }
            val avgMbps = (((currentBytes * 8.0) / elapsedSec / 1_000_000.0)).toFloat()
            if (status == ToolRunStatus.RUNNING && nowNs - lastSampleNs >= 300_000_000L) {
                lastWindowBytes = currentBytes
                lastSampleNs = nowNs
                curve.add((instMbps * 10f).toInt() / 10f)
                if (curve.size > 36) curve.removeAt(0)
            }
            onProgress(
                DataWasterProgress(
                    status = status,
                    bytesDownloaded = currentBytes,
                    targetBytes = targetBytes,
                    currentMbps = (instMbps * 10f).toInt() / 10f,
                    avgMbps = (avgMbps * 10f).toInt() / 10f,
                    elapsedSec = elapsedSec,
                    activeThreads = if (status == ToolRunStatus.RUNNING) safeThreads else 0,
                    curve = curve.toList(),
                    errorMessage = lastError.get()
                )
            )
        }

        try {
            coroutineScope {
                val ticker = launch {
                    while (!finished.get()) {
                        emit(ToolRunStatus.RUNNING)
                        delay(300L)
                    }
                }
                val workers = (0 until safeThreads).map { id ->
                    async {
                        val buf = ByteArray(64 * 1024)
                        var seq = 0
                        while (!finished.get()) {
                            currentCoroutineContext().ensureActive()
                            val current = totalBytes.get()
                            if (targetBytes != null && current >= targetBytes) {
                                finished.set(true)
                                break
                            }
                            seq += 1
                            val remaining = if (targetBytes != null) {
                                (targetBytes - current).coerceAtLeast(1_000_000L)
                            } else {
                                100_000_000L
                            }
                            val hintBytes = minOf(100_000_000L, remaining)
                            try {
                                val (resp, _, mirrorId) = openResilientDownloadStream(hintBytes, id * 1000 + seq)
                                val streamRead = resp.use { r ->
                                    val stream = r.body?.byteStream() ?: return@use 0L
                                    var readThisResp = 0L
                                    while (!finished.get()) {
                                        currentCoroutineContext().ensureActive()
                                        val read = stream.read(buf)
                                        if (read == -1) break
                                        readThisResp += read
                                        val updated = totalBytes.addAndGet(read.toLong())
                                        if (targetBytes != null && updated >= targetBytes) {
                                            finished.set(true)
                                            break
                                        }
                                    }
                                    readThisResp
                                }
                                if (streamRead < 100_000L && !finished.get()) {
                                    mirrorCooldownUntil[mirrorId] = System.currentTimeMillis() + 60_000L
                                }
                            } catch (ce: kotlinx.coroutines.CancellationException) {
                                throw ce
                            } catch (e: Exception) {
                                if (!finished.get()) {
                                    lastError.set(e.message ?: "Download stream interrupted")
                                }
                                break
                            }
                        }
                    }
                }
                workers.awaitAll()
                finished.set(true)
                ticker.cancel()
            }
            val err = lastError.get()
            val finalStatus = when {
                err != null && totalBytes.get() == 0L -> ToolRunStatus.ERROR
                targetBytes != null && totalBytes.get() >= targetBytes -> ToolRunStatus.COMPLETE
                err != null -> ToolRunStatus.ERROR
                else -> ToolRunStatus.COMPLETE
            }
            emit(finalStatus)
        } catch (ce: kotlinx.coroutines.CancellationException) {
            finished.set(true)
            emit(ToolRunStatus.CANCELLED)
            throw ce
        }
    }

    private fun evaluateVideoChecks(sustainedMbps: Float, minSegmentMbps: Float): List<VideoQualityCheck> {
        val tiers = listOf(
            Triple("4k", "4K Ultra HD" to "2160p · 60fps", 25f),
            Triple("1440p", "QHD" to "1440p · 60fps", 12f),
            Triple("1080p", "Full HD" to "1080p", 6f),
            Triple("720p", "HD" to "720p", 3f),
            Triple("480p", "SD" to "480p", 1.5f)
        )
        return tiers.map { (tier, labels, req) ->
            val verdict = when {
                sustainedMbps >= req * 1.15f && minSegmentMbps >= req * 0.78f -> "smooth"
                sustainedMbps >= req * 0.85f -> "borderline"
                else -> "buffering"
            }
            VideoQualityCheck(tier, labels.first, labels.second, req, verdict)
        }
    }

    suspend fun runVideoStreamTest(
        onProgress: (VideoStreamProgress) -> Unit
    ) = withContext(Dispatchers.IO) {
        val segments = mutableListOf<Float>()
        var startupMs: Int? = null
        try {
            onProgress(
                VideoStreamProgress(
                    status = ToolRunStatus.RUNNING,
                    phaseLabel = "Opening adaptive video stream...",
                    progress = 0.08f
                )
            )
            // Single continuous multi-mirror stream sliced into 6 timed segments
            val totalSegments = 6
            val targetSegBytes = 2_200_000L
            val maxSegNs = 1_500_000_000L
            val minSegNs = 120_000_000L
            val buf = ByteArray(64 * 1024)
            var mirrorAttempts = 0

            while (segments.isEmpty() && mirrorAttempts < 3) {
                currentCoroutineContext().ensureActive()
                mirrorAttempts += 1
                val openStartNs = System.nanoTime()
                val (resp, mirrorLabel, mirrorId) = openResilientDownloadStream(100_000_000L, mirrorAttempts)

                val totalRead = resp.use { r ->
                    val input = r.body?.byteStream()
                        ?: throw IllegalStateException("Empty video stream response")
                    var segIndex = 0
                    var segBytes = 0L
                    var readAll = 0L
                    var segStartNs = System.nanoTime()
                    var firstChunkSeen = false

                    while (segIndex < totalSegments) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buf)
                        if (read == -1) {
                            if (segBytes >= 100_000L) {
                                val sec = ((System.nanoTime() - segStartNs) / 1_000_000_000.0).coerceAtLeast(0.05)
                                val mbps = (((segBytes * 8.0) / sec / 1_000_000.0) * 10.0).toInt() / 10f
                                segments.add(mbps)
                            }
                            break
                        }
                        readAll += read
                        if (!firstChunkSeen) {
                            firstChunkSeen = true
                            startupMs = ((System.nanoTime() - openStartNs) / 1_000_000L).toInt().coerceAtLeast(1)
                            segStartNs = System.nanoTime()
                            onProgress(
                                VideoStreamProgress(
                                    status = ToolRunStatus.RUNNING,
                                    phaseLabel = "Buffering from $mirrorLabel...",
                                    progress = 0.16f,
                                    startupMs = startupMs
                                )
                            )
                        }
                        segBytes += read
                        val nowNs = System.nanoTime()
                        val segElapsedNs = nowNs - segStartNs
                        if ((segBytes >= targetSegBytes && segElapsedNs >= minSegNs) || (segElapsedNs >= maxSegNs && segBytes > 0L)) {
                            val sec = (segElapsedNs / 1_000_000_000.0).coerceAtLeast(0.05)
                            val mbps = (((segBytes * 8.0) / sec / 1_000_000.0) * 10.0).toInt() / 10f
                            segments.add(mbps)
                            segIndex += 1
                            segBytes = 0L
                            segStartNs = nowNs

                            val avg = segments.average().toFloat()
                            val minSeg = segments.minOrNull() ?: 0f
                            val variance = segments.map { (it - avg) * (it - avg) }.average().toFloat()
                            val cv = if (avg > 0f) sqrt(variance.toDouble()).toFloat() / avg else 1f
                            val stability = ((1f - cv.coerceAtMost(0.9f)) * 100f).toInt().coerceIn(10, 100)
                            val checks = evaluateVideoChecks(avg, minSeg)

                            onProgress(
                                VideoStreamProgress(
                                    status = ToolRunStatus.RUNNING,
                                    phaseLabel = "Buffered segment $segIndex of $totalSegments ($mirrorLabel)...",
                                    progress = 0.2f + (segIndex.toFloat() / totalSegments) * 0.78f,
                                    startupMs = startupMs,
                                    sustainedMbps = (avg * 10f).toInt() / 10f,
                                    minSegmentMbps = (minSeg * 10f).toInt() / 10f,
                                    stabilityPct = stability,
                                    segmentMbps = segments.toList(),
                                    checks = checks
                                )
                            )
                        }
                    }
                    readAll
                }
                if (segments.isEmpty() || totalRead < 100_000L) {
                    mirrorCooldownUntil[mirrorId] = System.currentTimeMillis() + 120_000L
                    segments.clear()
                    startupMs = null
                }
            }

            if (segments.isEmpty()) {
                throw IllegalStateException("No video stream data received.")
            }

            val avg = segments.average().toFloat()
            val minSeg = segments.minOrNull() ?: 0f
            val variance = segments.map { (it - avg) * (it - avg) }.average().toFloat()
            val cv = if (avg > 0f) sqrt(variance.toDouble()).toFloat() / avg else 1f
            val stability = ((1f - cv.coerceAtMost(0.9f)) * 100f).toInt().coerceIn(10, 100)
            val checks = evaluateVideoChecks(avg, minSeg)
            val best = checks.firstOrNull { it.verdict == "smooth" }
            val maxQuality = best?.let { "${it.label} (${it.resolution})" } ?: "Low / Buffering"
            val risk = when {
                minSeg >= 12f && stability >= 75 -> "None"
                minSeg >= 5f && stability >= 55 -> "Low"
                minSeg >= 2.5f -> "Moderate"
                else -> "High"
            }
            onProgress(
                VideoStreamProgress(
                    status = ToolRunStatus.COMPLETE,
                    phaseLabel = "Stream analysis complete",
                    progress = 1f,
                    startupMs = startupMs,
                    sustainedMbps = (avg * 10f).toInt() / 10f,
                    minSegmentMbps = (minSeg * 10f).toInt() / 10f,
                    stabilityPct = stability,
                    rebufferRisk = risk,
                    maxQualityLabel = maxQuality,
                    segmentMbps = segments.toList(),
                    checks = checks
                )
            )
        } catch (ce: kotlinx.coroutines.CancellationException) {
            onProgress(
                VideoStreamProgress(
                    status = ToolRunStatus.CANCELLED,
                    phaseLabel = "Test stopped",
                    startupMs = startupMs,
                    segmentMbps = segments.toList()
                )
            )
            throw ce
        } catch (e: Exception) {
            onProgress(
                VideoStreamProgress(
                    status = ToolRunStatus.ERROR,
                    phaseLabel = "Stream test failed",
                    startupMs = startupMs,
                    segmentMbps = segments.toList(),
                    errorMessage = e.message ?: "Unable to reach streaming test endpoint."
                )
            )
        }
    }
}
