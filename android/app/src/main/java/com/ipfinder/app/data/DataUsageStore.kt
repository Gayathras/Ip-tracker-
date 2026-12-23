package com.ipfinder.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DailyUsageRecord(
    val dateKey: String,
    val wifiRx: Long = 0L,
    val wifiTx: Long = 0L,
    val mobileRx: Long = 0L,
    val mobileTx: Long = 0L
) {
    val wifiTotal: Long get() = wifiRx + wifiTx
    val mobileTotal: Long get() = mobileRx + mobileTx
    val total: Long get() = wifiTotal + mobileTotal
}

data class LiveTrafficState(
    val rxBytesPerSec: Long = 0L,
    val txBytesPerSec: Long = 0L,
    val sessionRx: Long = 0L,
    val sessionTx: Long = 0L,
    val activeConnection: String = "Unknown",
    val todayRecord: DailyUsageRecord = DailyUsageRecord(dateKey = ""),
    val history: List<DailyUsageRecord> = emptyList(),
    val statusBarMeterEnabled: Boolean = false,
    val showInTopBar: Boolean = true,
    val dailyLimitMb: Int = 500
)

object DataUsageStore {
    private const val PREFS_NAME = "ipfinder_data_usage_v1"
    private const val KEY_HISTORY = "history"
    private const val KEY_METER_ENABLED = "meter_enabled"
    private const val KEY_TOP_BAR = "show_top_bar"
    private const val KEY_DAILY_LIMIT_MB = "daily_limit_mb"

    private val dateFormatter = ThreadLocal.withInitial {
        SimpleDateFormat("yyyy-MM-dd", Locale.US)
    }

    private val _state = MutableStateFlow(LiveTrafficState())
    val state: StateFlow<LiveTrafficState> = _state.asStateFlow()

    @Volatile
    private var initialized = false
    private var prevRx: Long = -1L
    private var prevTx: Long = -1L
    private var prevSampleNs: Long = 0L
    private var sessionRx: Long = 0L
    private var sessionTx: Long = 0L
    private var lastPersistMs: Long = 0L
    private val historyMap = LinkedHashMap<String, DailyUsageRecord>()

    private fun todayKey(): String = dateFormatter.get()?.format(Date()) ?: "2026-01-01"

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_HISTORY, "[]") ?: "[]"
        historyMap.clear()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val key = obj.optString("dateKey")
                if (key.isNotBlank()) {
                    historyMap[key] = DailyUsageRecord(
                        dateKey = key,
                        wifiRx = obj.optLong("wifiRx", 0L).coerceAtLeast(0L),
                        wifiTx = obj.optLong("wifiTx", 0L).coerceAtLeast(0L),
                        mobileRx = obj.optLong("mobileRx", 0L).coerceAtLeast(0L),
                        mobileTx = obj.optLong("mobileTx", 0L).coerceAtLeast(0L)
                    )
                }
            }
        } catch (_: Exception) {
        }

        val rx = TrafficStats.getTotalRxBytes()
        val tx = TrafficStats.getTotalTxBytes()
        if (rx != TrafficStats.UNSUPPORTED.toLong() && tx != TrafficStats.UNSUPPORTED.toLong()) {
            prevRx = rx
            prevTx = tx
            prevSampleNs = System.nanoTime()
        }

        val meterEnabled = prefs.getBoolean(KEY_METER_ENABLED, false)
        val showTopBar = prefs.getBoolean(KEY_TOP_BAR, true)
        val dailyLimitMb = prefs.getInt(KEY_DAILY_LIMIT_MB, 500).coerceIn(50, 10240)
        initialized = true
        publishLocked(
            rxRate = 0L,
            txRate = 0L,
            conn = detectConnectionType(context),
            meterEnabled = meterEnabled,
            showTopBar = showTopBar,
            dailyLimitMb = dailyLimitMb
        )
    }

    @Synchronized
    fun sampleSystemTraffic(context: Context): LiveTrafficState {
        init(context)
        val nowNs = System.nanoTime()
        val nowMs = System.currentTimeMillis()
        val curRx = TrafficStats.getTotalRxBytes()
        val curTx = TrafficStats.getTotalTxBytes()
        val conn = detectConnectionType(context)

        var rxRate = 0L
        var txRate = 0L
        var addedAny = false

        if (curRx != TrafficStats.UNSUPPORTED.toLong() && curTx != TrafficStats.UNSUPPORTED.toLong()) {
            if (prevRx >= 0L && prevTx >= 0L && prevSampleNs > 0L) {
                val elapsedSec = ((nowNs - prevSampleNs) / 1_000_000_000.0).coerceAtLeast(0.25)
                // Reboot-safe: ignore negative deltas when device counters reset
                val dRx = if (curRx >= prevRx) curRx - prevRx else 0L
                val dTx = if (curTx >= prevTx) curTx - prevTx else 0L
                rxRate = (dRx / elapsedSec).toLong().coerceAtLeast(0L)
                txRate = (dTx / elapsedSec).toLong().coerceAtLeast(0L)

                if (dRx > 0L || dTx > 0L) {
                    sessionRx += dRx
                    sessionTx += dTx
                    val key = todayKey()
                    val curRec = historyMap[key] ?: DailyUsageRecord(dateKey = key)
                    val updated = if (conn == "Cellular") {
                        curRec.copy(
                            mobileRx = curRec.mobileRx + dRx,
                            mobileTx = curRec.mobileTx + dTx
                        )
                    } else {
                        curRec.copy(
                            wifiRx = curRec.wifiRx + dRx,
                            wifiTx = curRec.wifiTx + dTx
                        )
                    }
                    historyMap[key] = updated
                    addedAny = true
                }
            }
            prevRx = curRx
            prevTx = curTx
            prevSampleNs = nowNs
        }

        if (addedAny && nowMs - lastPersistMs >= 4000L) {
            persistHistoryLocked(context)
            lastPersistMs = nowMs
        }

        val current = _state.value
        return publishLocked(
            rxRate = rxRate,
            txRate = txRate,
            conn = conn,
            meterEnabled = current.statusBarMeterEnabled,
            showTopBar = current.showInTopBar,
            dailyLimitMb = current.dailyLimitMb
        )
    }

    @Synchronized
    fun setMeterEnabled(context: Context, enabled: Boolean) {
        init(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_METER_ENABLED, enabled)
            .apply()
        val cur = _state.value
        _state.value = cur.copy(statusBarMeterEnabled = enabled)
    }

    @Synchronized
    fun setShowInTopBar(context: Context, show: Boolean) {
        init(context)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_TOP_BAR, show)
            .apply()
        val cur = _state.value
        _state.value = cur.copy(showInTopBar = show)
    }

    @Synchronized
    fun setDailyLimitMb(context: Context, limitMb: Int) {
        init(context)
        val clamped = limitMb.coerceIn(50, 10240)
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_DAILY_LIMIT_MB, clamped)
            .apply()
        val cur = _state.value
        _state.value = cur.copy(dailyLimitMb = clamped)
    }

    @Synchronized
    fun resetAll(context: Context) {
        init(context)
        historyMap.clear()
        sessionRx = 0L
        sessionTx = 0L
        persistHistoryLocked(context)
        val cur = _state.value
        publishLocked(
            rxRate = cur.rxBytesPerSec,
            txRate = cur.txBytesPerSec,
            conn = cur.activeConnection,
            meterEnabled = cur.statusBarMeterEnabled,
            showTopBar = cur.showInTopBar,
            dailyLimitMb = cur.dailyLimitMb
        )
    }

    fun getLast7Days(history: List<DailyUsageRecord>): List<Pair<String, DailyUsageRecord>> {
        val byKey = history.associateBy { it.dateKey }
        val fmt = dateFormatter.get()
        val dayFmt = SimpleDateFormat("EEE", Locale.US)
        val cal = Calendar.getInstance()
        val result = mutableListOf<Pair<String, DailyUsageRecord>>()
        for (i in 6 downTo 0) {
            cal.timeInMillis = System.currentTimeMillis()
            cal.add(Calendar.DAY_OF_YEAR, -i)
            val key = fmt?.format(cal.time) ?: ""
            val label = if (i == 0) "Today" else dayFmt.format(cal.time).take(3)
            result.add(label to (byKey[key] ?: DailyUsageRecord(dateKey = key)))
        }
        return result
    }

    private fun persistHistoryLocked(context: Context) {
        val sortedKeys = historyMap.keys.sorted().takeLast(60)
        val arr = JSONArray()
        for (k in sortedKeys) {
            val r = historyMap[k] ?: continue
            arr.put(
                JSONObject().apply {
                    put("dateKey", r.dateKey)
                    put("wifiRx", r.wifiRx)
                    put("wifiTx", r.wifiTx)
                    put("mobileRx", r.mobileRx)
                    put("mobileTx", r.mobileTx)
                }
            )
        }
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_HISTORY, arr.toString())
            .apply()
    }

    private fun publishLocked(
        rxRate: Long,
        txRate: Long,
        conn: String,
        meterEnabled: Boolean,
        showTopBar: Boolean,
        dailyLimitMb: Int
    ): LiveTrafficState {
        val key = todayKey()
        val todayRec = historyMap[key] ?: DailyUsageRecord(dateKey = key)
        val next = LiveTrafficState(
            rxBytesPerSec = rxRate,
            txBytesPerSec = txRate,
            sessionRx = sessionRx,
            sessionTx = sessionTx,
            activeConnection = conn,
            todayRecord = todayRec,
            history = historyMap.values.sortedBy { it.dateKey },
            statusBarMeterEnabled = meterEnabled,
            showInTopBar = showTopBar,
            dailyLimitMb = dailyLimitMb
        )
        _state.value = next
        return next
    }

    private fun detectConnectionType(context: Context): String {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return "Unknown"
        val net = cm.activeNetwork ?: return "Offline"
        val caps = cm.getNetworkCapabilities(net) ?: return "Offline"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
    }

    fun formatRate(bytesPerSec: Long): String {
        if (bytesPerSec < 1024L) return "${bytesPerSec.coerceAtLeast(0L)} B/s"
        val kb = bytesPerSec / 1024.0
        if (kb < 1024.0) {
            return if (kb < 10.0) String.format(Locale.US, "%.1f KB/s", kb)
            else String.format(Locale.US, "%.0f KB/s", kb)
        }
        val mb = kb / 1024.0
        return if (mb < 10.0) String.format(Locale.US, "%.2f MB/s", mb)
        else String.format(Locale.US, "%.1f MB/s", mb)
    }

    fun formatDataBytes(bytes: Long): String {
        if (bytes < 1024L) return "${bytes.coerceAtLeast(0L)} B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) {
            return if (kb < 10.0) String.format(Locale.US, "%.1f KB", kb)
            else String.format(Locale.US, "%.0f KB", kb)
        }
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatIconLines(bytesPerSec: Long): Pair<String, String> {
        if (bytesPerSec < 1024L) {
            return bytesPerSec.coerceAtLeast(0L).toString() to "B/s"
        }
        val kb = bytesPerSec / 1024.0
        if (kb < 1000.0) {
            val top = if (kb < 10.0) String.format(Locale.US, "%.1f", kb) else String.format(Locale.US, "%.0f", kb)
            return top to "KB/s"
        }
        val mb = kb / 1024.0
        val top = if (mb < 10.0) String.format(Locale.US, "%.1f", mb) else String.format(Locale.US, "%.0f", mb)
        return top to "MB/s"
    }
}
