package com.bitradar.app.core

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.TrafficStats
import android.os.Build
import android.telephony.TelephonyManager
import com.bitradar.app.data.AppUsageItem
import com.bitradar.app.data.CombinedTraffic
import com.bitradar.app.data.DisplayConfigManager
import com.bitradar.app.data.HourlyPoint
import com.bitradar.app.data.ManualPeriod
import com.bitradar.app.data.NetworkFilter
import com.bitradar.app.data.PrefsManager
import com.bitradar.app.data.TimeRange
import com.bitradar.app.data.TrafficBytes
import com.bitradar.app.data.TrafficDatabase
import com.bitradar.app.data.WidgetCoreScope
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class PhysicalCounterSample(
    val valid: Boolean,
    val fromProcNetDev: Boolean,
    val wifiRx: Long,
    val wifiTx: Long,
    val mobileRx: Long,
    val mobileTx: Long,
    val totalRx: Long,
    val totalTx: Long
)

data class KernelCumulativeSnapshot(
    val anchorStartMs: Long,
    val wifiRx: Long,
    val wifiTx: Long,
    val mobileRx: Long,
    val mobileTx: Long
)

private data class TimeSlotBucket(
    val startMs: Long,
    val endMs: Long,
    val rxBytes: Long,
    val txBytes: Long
)

/**
 * پل مشترک و یکپارچه بین سرویس پس زمینه و صفحه اصلی (رفع کامل دوگانگی آمار و افت تدریجی عدد هسته)
 */
object LiveTrafficBridge {
    private val lock = Any()

    private var previewWifiRx: Long = 0L
    private var previewWifiTx: Long = 0L
    private var previewMobRx: Long = 0L
    private var previewMobTx: Long = 0L
    private var lastActivityMs: Long = 0L

    // قفل صعودی برای آمار امروز تا هنگام بیکاری هرگز عدد به عقب برنگردد
    private var highWaterMidnightMs: Long = 0L
    private var hwWifiRx: Long = 0L
    private var hwWifiTx: Long = 0L
    private var hwMobRx: Long = 0L
    private var hwMobTx: Long = 0L

    fun addUnflushedPreview(deltas: CombinedTraffic, nowMs: Long = System.currentTimeMillis()) {
        if (deltas.grandTotal <= 0L) return
        synchronized(lock) {
            previewWifiRx += deltas.wifi.rxBytes.coerceAtLeast(0L)
            previewWifiTx += deltas.wifi.txBytes.coerceAtLeast(0L)
            previewMobRx += deltas.mobile.rxBytes.coerceAtLeast(0L)
            previewMobTx += deltas.mobile.txBytes.coerceAtLeast(0L)
            lastActivityMs = nowMs
        }
    }

    fun onKernelFlushed(flushed: CombinedTraffic) {
        synchronized(lock) {
            previewWifiRx = (previewWifiRx - flushed.wifi.rxBytes).coerceAtLeast(0L)
            previewWifiTx = (previewWifiTx - flushed.wifi.txBytes).coerceAtLeast(0L)
            previewMobRx = (previewMobRx - flushed.mobile.rxBytes).coerceAtLeast(0L)
            previewMobTx = (previewMobTx - flushed.mobile.txBytes).coerceAtLeast(0L)
        }
    }

    fun expireIdleNoise(nowMs: Long = System.currentTimeMillis()) {
        synchronized(lock) {
            // اگر بیش از 18 ثانیه هیچ ترافیکی در هسته ثبت نشده و گوشی بیکار بوده، نویزهای ناچیز محلی پاک می شوند
            if (lastActivityMs > 0L && nowMs - lastActivityMs > 18_000L) {
                previewWifiRx = 0L
                previewWifiTx = 0L
                previewMobRx = 0L
                previewMobTx = 0L
            }
        }
    }

    fun resetPreview(filter: NetworkFilter) {
        synchronized(lock) {
            when (filter) {
                NetworkFilter.ALL -> {
                    previewWifiRx = 0L
                    previewWifiTx = 0L
                    previewMobRx = 0L
                    previewMobTx = 0L
                }
                NetworkFilter.WIFI -> {
                    previewWifiRx = 0L
                    previewWifiTx = 0L
                }
                NetworkFilter.MOBILE -> {
                    previewMobRx = 0L
                    previewMobTx = 0L
                }
            }
        }
    }

    fun getPreview(): CombinedTraffic = synchronized(lock) {
        CombinedTraffic(
            wifi = TrafficBytes(previewWifiRx, previewWifiTx),
            mobile = TrafficBytes(previewMobRx, previewMobTx)
        )
    }

    fun stabilizeTodayMonotonic(midnightMs: Long, candidate: CombinedTraffic): CombinedTraffic {
        synchronized(lock) {
            if (highWaterMidnightMs != midnightMs) {
                highWaterMidnightMs = midnightMs
                hwWifiRx = candidate.wifi.rxBytes
                hwWifiTx = candidate.wifi.txBytes
                hwMobRx = candidate.mobile.rxBytes
                hwMobTx = candidate.mobile.txBytes
                return candidate
            }
            hwWifiRx = maxOf(hwWifiRx, candidate.wifi.rxBytes)
            hwWifiTx = maxOf(hwWifiTx, candidate.wifi.txBytes)
            hwMobRx = maxOf(hwMobRx, candidate.mobile.rxBytes)
            hwMobTx = maxOf(hwMobTx, candidate.mobile.txBytes)
            return CombinedTraffic(
                wifi = TrafficBytes(hwWifiRx, hwWifiTx),
                mobile = TrafficBytes(hwMobRx, hwMobTx)
            )
        }
    }
}

class CoreTrafficEngine(
    private val context: Context,
    private val db: TrafficDatabase,
    private val prefs: PrefsManager
) {

    private val displayConfig = DisplayConfigManager(context)
    private var cachedVpnUids: Set<Int> = emptySet()
    private var lastVpnScanTime: Long = 0L

    fun isVpnActive(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            cm.allNetworks.any { net ->
                val caps = cm.getNetworkCapabilities(net)
                caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        } else {
            @Suppress("DEPRECATION")
            cm.getNetworkInfo(ConnectivityManager.TYPE_VPN)?.isConnected == true
        }
    }

    fun getActivePhysicalNetwork(): NetworkFilter {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return NetworkFilter.ALL

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val active = cm.activeNetwork
            val activeCaps = if (active != null) cm.getNetworkCapabilities(active) else null
            if (activeCaps != null && !activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                if (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return NetworkFilter.WIFI
                if (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return NetworkFilter.MOBILE
            }
            for (net in cm.allNetworks) {
                val caps = cm.getNetworkCapabilities(net) ?: continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                ) return NetworkFilter.WIFI
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                    caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                ) return NetworkFilter.MOBILE
            }
            return NetworkFilter.ALL
        } else {
            @Suppress("DEPRECATION")
            val info = cm.activeNetworkInfo ?: return NetworkFilter.ALL
            @Suppress("DEPRECATION")
            return when (info.type) {
                ConnectivityManager.TYPE_WIFI -> NetworkFilter.WIFI
                ConnectivityManager.TYPE_MOBILE -> NetworkFilter.MOBILE
                else -> NetworkFilter.ALL
            }
        }
    }

    fun getVpnAppUids(): Set<Int> {
        val now = System.currentTimeMillis()
        if (cachedVpnUids.isNotEmpty() && now - lastVpnScanTime < 60_000L) {
            return cachedVpnUids
        }
        val uids = mutableSetOf<Int>()
        runCatching {
            val pm = context.packageManager
            val intent = Intent("android.net.VpnService")
            val services = pm.queryIntentServices(intent, 0)
            for (info in services) {
                val appInfo = info.serviceInfo?.applicationInfo
                if (appInfo != null) uids.add(appInfo.uid)
            }
        }
        cachedVpnUids = uids
        lastVpnScanTime = now
        return uids
    }

    /**
     * خواندن مستقیم شمارنده تجمعی کارت شبکه فیزیکی هسته (wlan و rmnet) از طریق NetworkStatsManager.
     * این شمارنده هرگز تونل مجازی فیلترشکن (tun0) را حساب نمی کند و مبنای دقیق حجم مصرفی است.
     */
    fun readKernelCumulativeSnapshot(nowMs: Long = System.currentTimeMillis()): KernelCumulativeSnapshot? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || !PermissionHelper.hasUsageStatsPermission(context)) {
            return null
        }
        val anchorStart = TrafficDatabase.alignToLocalMidnight(nowMs) - 2L * 24L * 3600L * 1000L
        val futureEnd = nowMs + 4L * 3600L * 1000L
        val stats = queryOsDeviceStats(anchorStart, futureEnd)
        return KernelCumulativeSnapshot(
            anchorStartMs = anchorStart,
            wifiRx = stats.wifi.rxBytes,
            wifiTx = stats.wifi.txBytes,
            mobileRx = stats.mobile.rxBytes,
            mobileTx = stats.mobile.txBytes
        )
    }

    fun readPhysicalCounterSample(): PhysicalCounterSample {
        val proc = readProcNetDev()
        if (proc != null) return proc

        val totalRx = TrafficStats.getTotalRxBytes()
        val totalTx = TrafficStats.getTotalTxBytes()
        if (totalRx < 0L || totalTx < 0L) {
            return PhysicalCounterSample(
                valid = false,
                fromProcNetDev = false,
                wifiRx = 0L,
                wifiTx = 0L,
                mobileRx = 0L,
                mobileTx = 0L,
                totalRx = 0L,
                totalTx = 0L
            )
        }

        val mobileRx = TrafficStats.getMobileRxBytes().let { if (it < 0L) 0L else it }
        val mobileTx = TrafficStats.getMobileTxBytes().let { if (it < 0L) 0L else it }

        return PhysicalCounterSample(
            valid = true,
            fromProcNetDev = false,
            wifiRx = 0L,
            wifiTx = 0L,
            mobileRx = mobileRx,
            mobileTx = mobileTx,
            totalRx = totalRx,
            totalTx = totalTx
        )
    }

    fun computeRawWifiDelta(prev: PhysicalCounterSample, curr: PhysicalCounterSample): Long {
        if (!prev.valid || !curr.valid || prev.fromProcNetDev || curr.fromProcNetDev) return 0L
        val maxSpike = 250L * 1024L * 1024L
        val dTotalRx = safeDelta(prev.totalRx, curr.totalRx, maxSpike)
        val dTotalTx = safeDelta(prev.totalTx, curr.totalTx, maxSpike)
        val dMobRx = safeDelta(prev.mobileRx, curr.mobileRx, maxSpike)
        val dMobTx = safeDelta(prev.mobileTx, curr.mobileTx, maxSpike)
        return (dTotalRx - dMobRx).coerceAtLeast(0L) + (dTotalTx - dMobTx).coerceAtLeast(0L)
    }

    fun computeCleanLiveDeltas(
        prev: PhysicalCounterSample,
        curr: PhysicalCounterSample,
        vpnActive: Boolean,
        smartFilter: Boolean
    ): CombinedTraffic {
        if (!prev.valid || !curr.valid || prev.fromProcNetDev != curr.fromProcNetDev) {
            return CombinedTraffic()
        }

        val maxSpike = 250L * 1024L * 1024L

        if (curr.fromProcNetDev) {
            return CombinedTraffic(
                wifi = TrafficBytes(
                    rxBytes = safeDelta(prev.wifiRx, curr.wifiRx, maxSpike),
                    txBytes = safeDelta(prev.wifiTx, curr.wifiTx, maxSpike)
                ),
                mobile = TrafficBytes(
                    rxBytes = safeDelta(prev.mobileRx, curr.mobileRx, maxSpike),
                    txBytes = safeDelta(prev.mobileTx, curr.mobileTx, maxSpike)
                )
            )
        }

        val dTotalRx = safeDelta(prev.totalRx, curr.totalRx, maxSpike)
        val dTotalTx = safeDelta(prev.totalTx, curr.totalTx, maxSpike)
        val dMobRx = safeDelta(prev.mobileRx, curr.mobileRx, maxSpike)
        val dMobTx = safeDelta(prev.mobileTx, curr.mobileTx, maxSpike)
        val activeNet = getActivePhysicalNetwork()

        if (activeNet == NetworkFilter.MOBILE) {
            return CombinedTraffic(
                wifi = TrafficBytes(0L, 0L),
                mobile = TrafficBytes(dMobRx, dMobTx)
            )
        }

        var dWifiRx = (dTotalRx - dMobRx).coerceAtLeast(0L)
        var dWifiTx = (dTotalTx - dMobTx).coerceAtLeast(0L)

        // حذف خودکار دوبارشماری فیلترشکن بر اساس ضریب کالیبره شده با هسته فیزیکی
        if (vpnActive && smartFilter) {
            val autoDiv = displayConfig.autoVpnWifiRatio.toDouble().coerceIn(1.0, 3.0)
            if (autoDiv > 1.05) {
                dWifiRx = (dWifiRx.toDouble() / autoDiv).toLong()
                dWifiTx = (dWifiTx.toDouble() / autoDiv).toLong()
            }
        }

        return CombinedTraffic(
            wifi = TrafficBytes(dWifiRx, dWifiTx),
            mobile = TrafficBytes(dMobRx, dMobTx)
        )
    }

    fun updateAutoVpnRatio(rawWifiSum: Long, kernelWifiDelta: Long) {
        if (kernelWifiDelta < 64L * 1024L || rawWifiSum < 64L * 1024L) return
        val measured = (rawWifiSum.toDouble() / kernelWifiDelta.toDouble()).coerceIn(1.0, 3.0)
        val old = displayConfig.autoVpnWifiRatio.toDouble()
        val smoothed = (old * 0.35 + measured * 0.65).coerceIn(1.0, 3.0)
        displayConfig.autoVpnWifiRatio = smoothed.toFloat()
    }

    private fun safeDelta(prev: Long, curr: Long, maxSpike: Long): Long {
        if (curr <= prev) return 0L
        val diff = curr - prev
        return if (diff > maxSpike) 0L else diff
    }

    private fun readProcNetDev(): PhysicalCounterSample? {
        return runCatching {
            val file = File("/proc/net/dev")
            if (!file.exists() || !file.canRead()) return null

            val wifiIfaces = mutableMapOf<String, Pair<Long, Long>>()
            val mobileDataIfaces = mutableMapOf<String, Pair<Long, Long>>()
            val mobileOtherIfaces = mutableMapOf<String, Pair<Long, Long>>()

            file.forEachLine { line ->
                val idx = line.indexOf(':')
                if (idx <= 0) return@forEachLine
                val iface = line.substring(0, idx).trim().lowercase()

                if (iface.startsWith("lo") ||
                    iface.startsWith("tun") ||
                    iface.startsWith("tap") ||
                    iface.startsWith("ppp") ||
                    iface.startsWith("dummy") ||
                    iface.startsWith("sit") ||
                    iface.startsWith("v4-") ||
                    iface.startsWith("ip6") ||
                    iface.startsWith("clat") ||
                    iface.startsWith("p2p") ||
                    iface.startsWith("ap") ||
                    iface.startsWith("rmnet_ipa") ||
                    iface.startsWith("r_rmnet") ||
                    iface.startsWith("bond") ||
                    iface.startsWith("bridge") ||
                    iface.startsWith("ifb")
                ) {
                    return@forEachLine
                }

                val cols = line.substring(idx + 1).trim().split(Regex("\\s+"))
                if (cols.size < 10) return@forEachLine
                val rx = cols[0].toLongOrNull() ?: return@forEachLine
                val tx = cols[8].toLongOrNull() ?: return@forEachLine

                when {
                    iface.startsWith("wlan") -> wifiIfaces[iface] = Pair(rx, tx)
                    iface.startsWith("rmnet_data") -> mobileDataIfaces[iface] = Pair(rx, tx)
                    iface.startsWith("rmnet") ||
                        iface.startsWith("ccmni") ||
                        iface.startsWith("pdp") ||
                        iface.startsWith("wwan") ||
                        iface.startsWith("seth_lte") -> mobileOtherIfaces[iface] = Pair(rx, tx)
                }
            }

            if (wifiIfaces.isEmpty() && mobileDataIfaces.isEmpty() && mobileOtherIfaces.isEmpty()) {
                return null
            }

            val mainWifi = wifiIfaces["wlan0"]
                ?: wifiIfaces.values.maxByOrNull { it.first + it.second }
                ?: Pair(0L, 0L)

            val mobilePool = if (mobileDataIfaces.isNotEmpty()) mobileDataIfaces else mobileOtherIfaces
            val mainMobile = mobilePool["rmnet_data0"]
                ?: mobilePool["ccmni0"]
                ?: mobilePool.values.maxByOrNull { it.first + it.second }
                ?: Pair(0L, 0L)

            PhysicalCounterSample(
                valid = true,
                fromProcNetDev = true,
                wifiRx = mainWifi.first,
                wifiTx = mainWifi.second,
                mobileRx = mainMobile.first,
                mobileTx = mainMobile.second,
                totalRx = mainWifi.first + mainMobile.first,
                totalTx = mainWifi.second + mainMobile.second
            )
        }.getOrNull()
    }

    fun getTimeWindow(range: TimeRange, now: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val futureEnd = now + 4L * 3600L * 1000L
        return when (range) {
            TimeRange.HOURLY -> Pair(TrafficDatabase.alignToHour(now), futureEnd)
            TimeRange.TODAY -> Pair(TrafficDatabase.alignToLocalMidnight(now), futureEnd)
            TimeRange.DAILY -> Pair(now - 24L * 3600L * 1000L, futureEnd)
            TimeRange.WEEKLY -> {
                val start = Calendar.getInstance().apply {
                    timeInMillis = TrafficDatabase.alignToLocalMidnight(now)
                    add(Calendar.DAY_OF_YEAR, -6)
                }.timeInMillis
                Pair(start, futureEnd)
            }
            TimeRange.MONTHLY -> {
                val start = Calendar.getInstance().apply {
                    timeInMillis = TrafficDatabase.alignToLocalMidnight(now)
                    add(Calendar.DAY_OF_YEAR, -29)
                }.timeInMillis
                Pair(start, futureEnd)
            }
        }
    }

    fun queryCoreForWidgetScope(scope: WidgetCoreScope): CombinedTraffic {
        val range = when (scope) {
            WidgetCoreScope.HOURLY -> TimeRange.HOURLY
            WidgetCoreScope.DAILY -> TimeRange.TODAY
            WidgetCoreScope.WEEKLY -> TimeRange.WEEKLY
            WidgetCoreScope.MONTHLY -> TimeRange.MONTHLY
        }
        return queryCoreUsage(range)
    }

    /**
     * استعلام دقیق مصرف از کارت شبکه فیزیکی هسته اندروید (بدون دخالت تونل فیلترشکن و بدون افت عدد)
     */
    fun queryCoreUsage(range: TimeRange): CombinedTraffic {
        val now = System.currentTimeMillis()
        val (start, futureEnd) = getTimeWindow(range, now)
        val preview = LiveTrafficBridge.getPreview()

        if (range == TimeRange.HOURLY) {
            val local = db.queryRange("core_hourly", start, now)
            return CombinedTraffic(
                wifi = TrafficBytes(local.wifi.rxBytes + preview.wifi.rxBytes, local.wifi.txBytes + preview.wifi.txBytes),
                mobile = TrafficBytes(local.mobile.rxBytes + preview.mobile.rxBytes, local.mobile.txBytes + preview.mobile.txBytes)
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && PermissionHelper.hasUsageStatsPermission(context)) {
            val osStats = queryOsDeviceStats(start, futureEnd)
            val combined = CombinedTraffic(
                wifi = TrafficBytes(osStats.wifi.rxBytes + preview.wifi.rxBytes, osStats.wifi.txBytes + preview.wifi.txBytes),
                mobile = TrafficBytes(osStats.mobile.rxBytes + preview.mobile.rxBytes, osStats.mobile.txBytes + preview.mobile.txBytes)
            )
            return if (range == TimeRange.TODAY) {
                LiveTrafficBridge.stabilizeTodayMonotonic(TrafficDatabase.alignToLocalMidnight(now), combined)
            } else {
                combined
            }
        }

        val local = db.queryRange("core_hourly", start, now)
        val combined = CombinedTraffic(
            wifi = TrafficBytes(local.wifi.rxBytes + preview.wifi.rxBytes, local.wifi.txBytes + preview.wifi.txBytes),
            mobile = TrafficBytes(local.mobile.rxBytes + preview.mobile.rxBytes, local.mobile.txBytes + preview.mobile.txBytes)
        )
        return if (range == TimeRange.TODAY) {
            LiveTrafficBridge.stabilizeTodayMonotonic(TrafficDatabase.alignToLocalMidnight(now), combined)
        } else {
            combined
        }
    }

    fun queryManualUsage(period: ManualPeriod): CombinedTraffic {
        val now = System.currentTimeMillis()
        val windowStart = when (period) {
            ManualPeriod.SINCE_RESET -> 0L
            ManualPeriod.ONE_HOUR -> now - 3600L * 1000L
            ManualPeriod.ONE_DAY -> now - 24L * 3600L * 1000L
            ManualPeriod.ONE_WEEK -> now - 7L * 24L * 3600L * 1000L
            ManualPeriod.ONE_MONTH -> now - 30L * 24L * 3600L * 1000L
        }
        val wifiStart = maxOf(windowStart, prefs.manualResetWifiAt)
        val mobileStart = maxOf(windowStart, prefs.manualResetMobileAt)
        val wifiPart = db.queryRange("manual_hourly", wifiStart, now).wifi
        val mobilePart = db.queryRange("manual_hourly", mobileStart, now).mobile
        val preview = LiveTrafficBridge.getPreview()

        return CombinedTraffic(
            wifi = TrafficBytes(wifiPart.rxBytes + preview.wifi.rxBytes, wifiPart.txBytes + preview.wifi.txBytes),
            mobile = TrafficBytes(mobilePart.rxBytes + preview.mobile.rxBytes, mobilePart.txBytes + preview.mobile.txBytes)
        )
    }

    fun queryCoreChartPoints(range: TimeRange): List<HourlyPoint> {
        val now = System.currentTimeMillis()
        return when (range) {
            TimeRange.HOURLY, TimeRange.TODAY -> {
                queryAccurateHourlyChart(TrafficDatabase.alignToLocalMidnight(now), 24, now)
            }
            TimeRange.DAILY -> {
                val startCal = Calendar.getInstance().apply {
                    timeInMillis = TrafficDatabase.alignToHour(now)
                    add(Calendar.HOUR_OF_DAY, -23)
                }
                queryAccurateHourlyChart(startCal.timeInMillis, 24, now)
            }
            TimeRange.WEEKLY -> queryAccurateDailyChart(days = 7, includeMonth = true, now = now)
            TimeRange.MONTHLY -> queryAccurateDailyChart(days = 30, includeMonth = false, now = now)
        }
    }

    private fun queryAccurateHourlyChart(startHourMillis: Long, count: Int, now: Long): List<HourlyPoint> {
        val localPoints = db.queryHourlyWindowLocal(startHourMillis, count)
        val preview = LiveTrafficBridge.getPreview()
        val currentHourStart = TrafficDatabase.alignToHour(now)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || !PermissionHelper.hasUsageStatsPermission(context)) {
            return localPoints.map { pt ->
                if (pt.hourStartMillis == currentHourStart) {
                    pt.copy(
                        wifiRx = pt.wifiRx + preview.wifi.rxBytes,
                        wifiTx = pt.wifiTx + preview.wifi.txBytes,
                        mobileRx = pt.mobileRx + preview.mobile.rxBytes,
                        mobileTx = pt.mobileTx + preview.mobile.txBytes
                    )
                } else pt
            }
        }

        val endCal = Calendar.getInstance().apply {
            timeInMillis = TrafficDatabase.alignToHour(startHourMillis)
            add(Calendar.HOUR_OF_DAY, count)
        }
        val queryEnd = minOf(now + 4L * 3600L * 1000L, endCal.timeInMillis)
        val wifiSlots = fetchDeduplicatedOsSlots(ConnectivityManager.TYPE_WIFI, startHourMillis, queryEnd)
        val mobileSlots = fetchDeduplicatedOsSlots(ConnectivityManager.TYPE_MOBILE, startHourMillis, queryEnd)

        // هم ترازسازی جمع بلوک های قدیمی با آمار فیزیکی واقعی کارت شبکه برای حذف هرگونه دوبارشماری فیلترشکن
        val realWindow = queryOsDeviceStats(startHourMillis, queryEnd)
        val rawSlotWifiRx = wifiSlots.sumOf { it.rxBytes }.coerceAtLeast(1L)
        val rawSlotWifiTx = wifiSlots.sumOf { it.txBytes }.coerceAtLeast(1L)
        val rawSlotMobRx = mobileSlots.sumOf { it.rxBytes }.coerceAtLeast(1L)
        val rawSlotMobTx = mobileSlots.sumOf { it.txBytes }.coerceAtLeast(1L)

        val wifiRxScale = if (realWindow.wifi.rxBytes > 0L && rawSlotWifiRx > realWindow.wifi.rxBytes) {
            realWindow.wifi.rxBytes.toDouble() / rawSlotWifiRx.toDouble()
        } else 1.0
        val wifiTxScale = if (realWindow.wifi.txBytes > 0L && rawSlotWifiTx > realWindow.wifi.txBytes) {
            realWindow.wifi.txBytes.toDouble() / rawSlotWifiTx.toDouble()
        } else 1.0
        val mobRxScale = if (realWindow.mobile.rxBytes > 0L && rawSlotMobRx > realWindow.mobile.rxBytes) {
            realWindow.mobile.rxBytes.toDouble() / rawSlotMobRx.toDouble()
        } else 1.0
        val mobTxScale = if (realWindow.mobile.txBytes > 0L && rawSlotMobTx > realWindow.mobile.txBytes) {
            realWindow.mobile.txBytes.toDouble() / rawSlotMobTx.toDouble()
        } else 1.0

        val cal = Calendar.getInstance()
        val result = ArrayList<HourlyPoint>(count)
        for (i in 0 until count) {
            val hStart = localPoints.getOrNull(i)?.hourStartMillis ?: run {
                Calendar.getInstance().apply {
                    timeInMillis = TrafficDatabase.alignToHour(startHourMillis)
                    add(Calendar.HOUR_OF_DAY, i)
                }.timeInMillis
            }
            val hEnd = Calendar.getInstance().apply {
                timeInMillis = hStart
                add(Calendar.HOUR_OF_DAY, 1)
            }.timeInMillis
            cal.timeInMillis = hStart
            val label = String.format(Locale.US, "%02d", cal.get(Calendar.HOUR_OF_DAY))
            val loc = localPoints.getOrNull(i)

            if (hStart > now) {
                result.add(HourlyPoint(hStart, label, 0L, 0L, 0L, 0L))
                continue
            }

            // اگر دیتابیس محلی برای این ساعت داده مستقیم از هسته فیزیکی ثبت کرده، همان اولویت اول است
            val locTotal = (loc?.wifiRx ?: 0L) + (loc?.wifiTx ?: 0L) + (loc?.mobileRx ?: 0L) + (loc?.mobileTx ?: 0L)
            if (hStart == currentHourStart) {
                result.add(
                    HourlyPoint(
                        hourStartMillis = hStart,
                        hourLabel = label,
                        wifiRx = (loc?.wifiRx ?: 0L) + preview.wifi.rxBytes,
                        wifiTx = (loc?.wifiTx ?: 0L) + preview.wifi.txBytes,
                        mobileRx = (loc?.mobileRx ?: 0L) + preview.mobile.rxBytes,
                        mobileTx = (loc?.mobileTx ?: 0L) + preview.mobile.txBytes
                    )
                )
            } else if (locTotal > 0L) {
                result.add(
                    HourlyPoint(
                        hourStartMillis = hStart,
                        hourLabel = label,
                        wifiRx = loc!!.wifiRx,
                        wifiTx = loc.wifiTx,
                        mobileRx = loc.mobileRx,
                        mobileTx = loc.mobileTx
                    )
                )
            } else {
                val wOs = sumClippedSlots(wifiSlots, hStart, minOf(now, hEnd))
                val mOs = sumClippedSlots(mobileSlots, hStart, minOf(now, hEnd))
                result.add(
                    HourlyPoint(
                        hourStartMillis = hStart,
                        hourLabel = label,
                        wifiRx = (wOs.rxBytes * wifiRxScale).toLong(),
                        wifiTx = (wOs.txBytes * wifiTxScale).toLong(),
                        mobileRx = (mOs.rxBytes * mobRxScale).toLong(),
                        mobileTx = (mOs.txBytes * mobTxScale).toLong()
                    )
                )
            }
        }
        return result
    }

    private fun queryAccurateDailyChart(days: Int, includeMonth: Boolean, now: Long): List<HourlyPoint> {
        val useOs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            PermissionHelper.hasUsageStatsPermission(context)
        val sdf = SimpleDateFormat(if (includeMonth) "MM/dd" else "dd", Locale.US)
        val todayStart = TrafficDatabase.alignToLocalMidnight(now)
        val points = ArrayList<HourlyPoint>(days)

        for (offset in (days - 1) downTo 0) {
            val dayCal = Calendar.getInstance().apply {
                timeInMillis = todayStart
                add(Calendar.DAY_OF_YEAR, -offset)
            }
            val dStart = dayCal.timeInMillis
            val nextCal = Calendar.getInstance().apply {
                timeInMillis = dStart
                add(Calendar.DAY_OF_YEAR, 1)
            }
            val dEnd = if (offset == 0) now + 4L * 3600L * 1000L else nextCal.timeInMillis

            val dayTraffic = if (offset == 0) {
                queryCoreUsage(TimeRange.TODAY)
            } else if (useOs) {
                queryOsDeviceStats(dStart, dEnd)
            } else {
                db.queryRange("core_hourly", dStart, nextCal.timeInMillis - 1L)
            }

            points.add(
                HourlyPoint(
                    hourStartMillis = dStart,
                    hourLabel = sdf.format(Date(dStart)),
                    wifiRx = dayTraffic.wifi.rxBytes,
                    wifiTx = dayTraffic.wifi.txBytes,
                    mobileRx = dayTraffic.mobile.rxBytes,
                    mobileTx = dayTraffic.mobile.txBytes
                )
            )
        }
        return points
    }

    private fun fetchDeduplicatedOsSlots(
        networkType: Int,
        start: Long,
        end: Long
    ): List<TimeSlotBucket> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || end <= start) return emptyList()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return emptyList()

        val vpnUids = getVpnAppUids()
        val smartFilter = prefs.vpnSmartFilter
        val slotMap = LinkedHashMap<Pair<Long, Long>, LongArray>()

        var loaded = readDetailsIntoMap(nsm, networkType, null, start, end, vpnUids, slotMap)
        if (!loaded && networkType == ConnectivityManager.TYPE_MOBILE) {
            val legacySub = getLegacySubscriberId()
            if (legacySub != null) {
                loaded = readDetailsIntoMap(nsm, networkType, legacySub, start, end, vpnUids, slotMap)
            }
        }

        if (!loaded || slotMap.isEmpty()) return emptyList()

        val result = ArrayList<TimeSlotBucket>(slotMap.size)
        for ((window, arr) in slotMap) {
            val finalRx = deduplicateVpnPair(arr[0], arr[2], smartFilter)
            val finalTx = deduplicateVpnPair(arr[1], arr[3], smartFilter)
            if (finalRx > 0L || finalTx > 0L) {
                result.add(TimeSlotBucket(window.first, window.second, finalRx, finalTx))
            }
        }
        return result
    }

    private fun deduplicateVpnPair(vpnBytes: Long, otherBytes: Long, smartFilter: Boolean): Long {
        val rawSum = vpnBytes + otherBytes
        if (!smartFilter || vpnBytes < 64L * 1024L || otherBytes < 64L * 1024L) return rawSum
        val smaller = minOf(vpnBytes, otherBytes).toDouble()
        val larger = maxOf(vpnBytes, otherBytes).toDouble()
        return if (smaller / larger >= 0.45) maxOf(vpnBytes, otherBytes) else rawSum
    }

    private fun readDetailsIntoMap(
        nsm: NetworkStatsManager,
        networkType: Int,
        subscriberId: String?,
        start: Long,
        end: Long,
        vpnUids: Set<Int>,
        slotMap: MutableMap<Pair<Long, Long>, LongArray>
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        var added = false
        runCatching {
            val stats = nsm.queryDetails(networkType, subscriberId, start, end)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                if (bucket.tag != NetworkStats.Bucket.TAG_NONE) continue
                val rx = bucket.rxBytes.coerceAtLeast(0L)
                val tx = bucket.txBytes.coerceAtLeast(0L)
                if (rx + tx <= 0L) continue
                val key = Pair(bucket.startTimeStamp, bucket.endTimeStamp)
                val arr = slotMap.getOrPut(key) { LongArray(4) }
                if (vpnUids.contains(bucket.uid)) {
                    arr[0] += rx
                    arr[1] += tx
                } else {
                    arr[2] += rx
                    arr[3] += tx
                }
                added = true
            }
            stats.close()
        }
        return added
    }

    private fun sumClippedSlots(
        slots: List<TimeSlotBucket>,
        winStart: Long,
        winEnd: Long
    ): TrafficBytes {
        if (slots.isEmpty() || winEnd <= winStart) return TrafficBytes()
        var rxTotal = 0.0
        var txTotal = 0.0

        for (slot in slots) {
            val dur = slot.endMs - slot.startMs
            if (dur <= 0L) {
                if (slot.startMs in winStart..winEnd) {
                    rxTotal += slot.rxBytes
                    txTotal += slot.txBytes
                }
            } else {
                val ovStart = maxOf(winStart, slot.startMs)
                val ovEnd = minOf(winEnd, slot.endMs)
                val overlap = ovEnd - ovStart
                if (overlap > 0L) {
                    val ratio = overlap.toDouble() / dur.toDouble()
                    rxTotal += slot.rxBytes.toDouble() * ratio
                    txTotal += slot.txBytes.toDouble() * ratio
                }
            }
        }
        return TrafficBytes(
            rxBytes = rxTotal.toLong().coerceAtLeast(0L),
            txBytes = txTotal.toLong().coerceAtLeast(0L)
        )
    }

    fun queryPerAppUsage(range: TimeRange): List<AppUsageItem> {
        return runCatching {
            val (start, end) = getTimeWindow(range)
            val vpnUids = getVpnAppUids()
            val pm = context.packageManager

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && PermissionHelper.hasUsageStatsPermission(context)) {
                val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
                if (nsm != null) {
                    val map = mutableMapOf<Int, LongArray>()
                    collectPerAppBuckets(nsm, ConnectivityManager.TYPE_WIFI, null, start, end, map, isWifi = true)
                    val mobileAdded = collectPerAppBuckets(
                        nsm,
                        ConnectivityManager.TYPE_MOBILE,
                        null,
                        start,
                        end,
                        map,
                        isWifi = false
                    )
                    if (!mobileAdded) {
                        val subId = getLegacySubscriberId()
                        if (subId != null) {
                            collectPerAppBuckets(
                                nsm,
                                ConnectivityManager.TYPE_MOBILE,
                                subId,
                                start,
                                end,
                                map,
                                isWifi = false
                            )
                        }
                    }

                    val list = mutableListOf<AppUsageItem>()
                    for ((uid, arr) in map) {
                        val total = arr[0] + arr[1] + arr[2] + arr[3]
                        if (total <= 0L) continue
                        val pkgs = runCatching { pm.getPackagesForUid(uid) }.getOrNull()
                        val pkg = pkgs?.firstOrNull() ?: "uid.$uid"
                        val label = resolveAppName(pm, uid, pkg)
                        list.add(
                            AppUsageItem(
                                packageName = pkg,
                                appName = label,
                                uid = uid,
                                wifiRx = arr[0],
                                wifiTx = arr[1],
                                mobileRx = arr[2],
                                mobileTx = arr[3],
                                isVpnApp = vpnUids.contains(uid)
                            )
                        )
                    }
                    return@runCatching list.sortedByDescending { it.totalFor(NetworkFilter.ALL) }
                }
            }

            val fallbackByUid = mutableMapOf<Int, AppUsageItem>()
            val apps = runCatching { pm.getInstalledApplications(PackageManager.GET_META_DATA) }.getOrDefault(emptyList())
            for (app in apps) {
                if (fallbackByUid.containsKey(app.uid)) continue
                val rx = TrafficStats.getUidRxBytes(app.uid).coerceAtLeast(0L)
                val tx = TrafficStats.getUidTxBytes(app.uid).coerceAtLeast(0L)
                if (rx + tx <= 0L) continue
                val label = runCatching { pm.getApplicationLabel(app).toString() }.getOrDefault(app.packageName)
                fallbackByUid[app.uid] = AppUsageItem(
                    packageName = app.packageName,
                    appName = label,
                    uid = app.uid,
                    wifiRx = rx,
                    wifiTx = tx,
                    mobileRx = 0L,
                    mobileTx = 0L,
                    isVpnApp = vpnUids.contains(app.uid)
                )
            }
            fallbackByUid.values.sortedByDescending { it.totalFor(NetworkFilter.ALL) }
        }.getOrDefault(emptyList())
    }

    private fun resolveAppName(pm: PackageManager, uid: Int, pkg: String): String {
        if (uid == 0) return "Android OS / Kernel"
        if (uid == 1000) return "Android System"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            if (uid == NetworkStats.Bucket.UID_TETHERING) return "Hotspot / Tethering"
            if (uid == NetworkStats.Bucket.UID_REMOVED) return "Removed Apps"
        }
        if (uid < 0) return "System ($uid)"
        return runCatching {
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(pkg)
    }

    private fun queryOsDeviceStats(start: Long, end: Long): CombinedTraffic {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || end <= start) return CombinedTraffic()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return CombinedTraffic()

        val wifi = queryDeviceBucket(nsm, ConnectivityManager.TYPE_WIFI, null, start, end)
        var mobile = queryDeviceBucket(nsm, ConnectivityManager.TYPE_MOBILE, null, start, end)
        if (mobile.totalBytes == 0L) {
            val subId = getLegacySubscriberId()
            if (subId != null) {
                mobile = queryDeviceBucket(nsm, ConnectivityManager.TYPE_MOBILE, subId, start, end)
            }
        }
        return CombinedTraffic(wifi = wifi, mobile = mobile)
    }

    private fun queryDeviceBucket(
        nsm: NetworkStatsManager,
        networkType: Int,
        subscriberId: String?,
        start: Long,
        end: Long
    ): TrafficBytes {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return TrafficBytes()
        return runCatching {
            val bucket = nsm.querySummaryForDevice(networkType, subscriberId, start, end)
            TrafficBytes(
                rxBytes = bucket.rxBytes.coerceAtLeast(0L),
                txBytes = bucket.txBytes.coerceAtLeast(0L)
            )
        }.getOrDefault(TrafficBytes())
    }

    private fun collectPerAppBuckets(
        nsm: NetworkStatsManager,
        networkType: Int,
        subscriberId: String?,
        start: Long,
        end: Long,
        target: MutableMap<Int, LongArray>,
        isWifi: Boolean
    ): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
        var addedAny = false
        runCatching {
            val stats = nsm.querySummary(networkType, subscriberId, start, end)
            val bucket = NetworkStats.Bucket()
            while (stats.hasNextBucket()) {
                stats.getNextBucket(bucket)
                if (bucket.tag != NetworkStats.Bucket.TAG_NONE) continue
                val rx = bucket.rxBytes.coerceAtLeast(0L)
                val tx = bucket.txBytes.coerceAtLeast(0L)
                if (rx + tx <= 0L) continue
                val arr = target.getOrPut(bucket.uid) { LongArray(4) }
                if (isWifi) {
                    arr[0] += rx
                    arr[1] += tx
                } else {
                    arr[2] += rx
                    arr[3] += tx
                }
                addedAny = true
            }
            stats.close()
        }
        return addedAny
    }

    @Suppress("DEPRECATION", "MissingPermission", "HardwareIds")
    private fun getLegacySubscriberId(): String? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return null
        if (!PermissionHelper.hasPhoneStatePermission(context)) return null
        return runCatching {
            val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            tm?.subscriberId
        }.getOrNull()
    }
}
