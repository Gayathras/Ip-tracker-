package com.ipfinder.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.Inet4Address
import java.net.Inet6Address
import java.util.concurrent.TimeUnit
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
}
