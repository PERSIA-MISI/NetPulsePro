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

private data class TimeSlotBucket(
    val startMs: Long,
    val endMs: Long,
    val rxBytes: Long,
    val txBytes: Long
)

class CoreTrafficEngine(
    private val context: Context,
    private val db: TrafficDatabase,
    private val prefs: PrefsManager
) {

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

    fun computeCleanDeltas(
        prev: PhysicalCounterSample,
        curr: PhysicalCounterSample,
        vpnActive: Boolean,
        smartFilter: Boolean
    ): CombinedTraffic {
        if (!prev.valid || !curr.valid || prev.fromProcNetDev != curr.fromProcNetDev) {
            return CombinedTraffic()
        }

        val maxSpike = 250L * 1024L * 1024L

        // در صورت خواندن مستقیم از کارت شبکه فیزیکی هسته، ترافیک تونل مجازی از ابتدا حذف شده است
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
            // شمارنده فیزیکی موبایل در اندروید شامل تونل مجازی نیست، پس دقیقاً 1 برابر ثبت می شود
            return CombinedTraffic(
                wifi = TrafficBytes(0L, 0L),
                mobile = TrafficBytes(dMobRx, dMobTx)
            )
        }

        var dWifiRx = (dTotalRx - dMobRx).coerceAtLeast(0L)
        var dWifiTx = (dTotalTx - dMobTx).coerceAtLeast(0L)

        // در حالت وای فای + فیلترشکن، TrafficStats ترافیک wlan0 و tun0 را با هم جمع می زند (دوبرابر)
        if (vpnActive && smartFilter) {
            dWifiRx /= 2L
            dWifiTx /= 2L
        }

        return CombinedTraffic(
            wifi = TrafficBytes(dWifiRx, dWifiTx),
            mobile = TrafficBytes(dMobRx, dMobTx)
        )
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

            // انتخاب تک رابط اصلی وای فای و تک رابط اصلی دیتای موبایل برای جلوگیری از جمع تکراری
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
        val start = when (range) {
            TimeRange.HOURLY -> now - 3600L * 1000L
            TimeRange.DAILY -> now - 24L * 3600L * 1000L
            TimeRange.WEEKLY -> now - 7L * 24L * 3600L * 1000L
            TimeRange.MONTHLY -> now - 30L * 24L * 3600L * 1000L
        }
        return Pair(start, now)
    }

    fun queryCoreForWidgetScope(scope: WidgetCoreScope): CombinedTraffic {
        val range = when (scope) {
            WidgetCoreScope.HOURLY -> TimeRange.HOURLY
            WidgetCoreScope.DAILY -> TimeRange.DAILY
            WidgetCoreScope.WEEKLY -> TimeRange.WEEKLY
            WidgetCoreScope.MONTHLY -> TimeRange.MONTHLY
        }
        return queryCoreUsage(range)
    }

    fun queryCoreUsage(range: TimeRange): CombinedTraffic {
        val (start, end) = getTimeWindow(range)
        if (range == TimeRange.HOURLY) {
            val local = db.queryRange("core_hourly", start, end)
            if (local.grandTotal > 0L) return local
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && PermissionHelper.hasUsageStatsPermission(context)) {
            val exactOs = queryExactOsTraffic(start, end)
            if (exactOs.grandTotal > 0L) return exactOs
        }
        return db.queryRange("core_hourly", start, end)
    }

    fun queryCoreChartPoints(range: TimeRange): List<HourlyPoint> {
        return when (range) {
            TimeRange.HOURLY, TimeRange.DAILY -> queryAccurate24HourChart()
            TimeRange.WEEKLY -> queryAccurateDailyChart(days = 7, includeMonth = true)
            TimeRange.MONTHLY -> queryAccurateDailyChart(days = 30, includeMonth = false)
        }
    }

    private fun queryAccurate24HourChart(): List<HourlyPoint> {
        val now = System.currentTimeMillis()
        val currentHour = TrafficDatabase.alignToHour(now)
        val startHour = currentHour - 23L * 3600L * 1000L
        val localPoints = db.queryLast24HoursLocal(now)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || !PermissionHelper.hasUsageStatsPermission(context)) {
            return localPoints
        }

        val wifiSlots = fetchDeduplicatedOsSlots(ConnectivityManager.TYPE_WIFI, startHour, now)
        val mobileSlots = fetchDeduplicatedOsSlots(ConnectivityManager.TYPE_MOBILE, startHour, now)
        val cal = Calendar.getInstance()
        val result = ArrayList<HourlyPoint>(24)

        for (i in 0 until 24) {
            val hStart = startHour + i * 3600L * 1000L
            val hEnd = if (i == 23) now else hStart + 3600L * 1000L
            cal.timeInMillis = hStart
            val label = String.format(Locale.US, "%02d", cal.get(Calendar.HOUR_OF_DAY))

            val w = sumClippedSlots(wifiSlots, hStart, hEnd)
            val m = sumClippedSlots(mobileSlots, hStart, hEnd)
            val loc = localPoints.getOrNull(i)

            // اگر دیتابیس محلی برای این ساعت داده دقیق ثبت کرده و OS هنوز بلوک را ثبت نکرده باشد، از محلی استفاده می شود
            val finalWRx = if (w.rxBytes > 0L) w.rxBytes else (loc?.wifiRx ?: 0L)
            val finalWTx = if (w.txBytes > 0L) w.txBytes else (loc?.wifiTx ?: 0L)
            val finalMRx = if (m.rxBytes > 0L) m.rxBytes else (loc?.mobileRx ?: 0L)
            val finalMTx = if (m.txBytes > 0L) m.txBytes else (loc?.mobileTx ?: 0L)

            result.add(
                HourlyPoint(
                    hourStartMillis = hStart,
                    hourLabel = label,
                    wifiRx = finalWRx,
                    wifiTx = finalWTx,
                    mobileRx = finalMRx,
                    mobileTx = finalMTx
                )
            )
        }
        return result
    }

    private fun queryAccurateDailyChart(days: Int, includeMonth: Boolean): List<HourlyPoint> {
        val now = System.currentTimeMillis()
        val useOs = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            PermissionHelper.hasUsageStatsPermission(context)
        val sdf = SimpleDateFormat(if (includeMonth) "MM/dd" else "dd", Locale.US)

        val cal = Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val todayStart = cal.timeInMillis
        val firstDayStart = Calendar.getInstance().apply {
            timeInMillis = todayStart
            add(Calendar.DAY_OF_YEAR, -(days - 1))
        }.timeInMillis

        val wifiSlots = if (useOs) fetchDeduplicatedOsSlots(ConnectivityManager.TYPE_WIFI, firstDayStart, now) else emptyList()
        val mobileSlots = if (useOs) fetchDeduplicatedOsSlots(ConnectivityManager.TYPE_MOBILE, firstDayStart, now) else emptyList()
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
            val dEnd = if (offset == 0) now else (nextCal.timeInMillis - 1L)

            val w = if (useOs) sumClippedSlots(wifiSlots, dStart, dEnd) else db.queryRange("core_hourly", dStart, dEnd).wifi
            val m = if (useOs) sumClippedSlots(mobileSlots, dStart, dEnd) else db.queryRange("core_hourly", dStart, dEnd).mobile

            points.add(
                HourlyPoint(
                    hourStartMillis = dStart,
                    hourLabel = sdf.format(Date(dStart)),
                    wifiRx = w.rxBytes,
                    wifiTx = w.txBytes,
                    mobileRx = m.rxBytes,
                    mobileTx = m.txBytes
                )
            )
        }
        return points
    }

    /**
     * استعلام دقیق از جزئیات هسته با برش دقیق زمانی و حذف خودکار دوبارشماری ترافیک فیلترشکن در هر بازه
     */
    private fun queryExactOsTraffic(start: Long, end: Long): CombinedTraffic {
        val wifiSlots = fetchDeduplicatedOsSlots(ConnectivityManager.TYPE_WIFI, start, end)
        val mobileSlots = fetchDeduplicatedOsSlots(ConnectivityManager.TYPE_MOBILE, start, end)
        return CombinedTraffic(
            wifi = sumClippedSlots(wifiSlots, start, end),
            mobile = sumClippedSlots(mobileSlots, start, end)
        )
    }

    private fun fetchDeduplicatedOsSlots(
        networkType: Int,
        start: Long,
        end: Long
    ): List<TimeSlotBucket> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return emptyList()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return emptyList()

        val vpnUids = getVpnAppUids()
        val smartFilter = prefs.vpnSmartFilter

        // کلید هر بلوک زمانی: Pair(startTimeStamp, endTimeStamp) -> [vpnRx, vpnTx, otherRx, otherTx]
        val slotMap = LinkedHashMap<Pair<Long, Long>, LongArray>()

        val subIdToUse = if (networkType == ConnectivityManager.TYPE_MOBILE) null else null
        var loaded = readDetailsIntoMap(nsm, networkType, subIdToUse, start, end, vpnUids, slotMap)
        if (!loaded && networkType == ConnectivityManager.TYPE_MOBILE) {
            val legacySub = getLegacySubscriberId()
            if (legacySub != null) {
                loaded = readDetailsIntoMap(nsm, networkType, legacySub, start, end, vpnUids, slotMap)
            }
        }

        if (!loaded || slotMap.isEmpty()) {
            // پشتیبان در صورت خالی بودن queryDetails روی برخی نسخه های قدیمی
            val fallback = queryDeviceBucket(nsm, networkType, null, start, end)
            return if (fallback.totalBytes > 0L) {
                listOf(TimeSlotBucket(start, end, fallback.rxBytes, fallback.txBytes))
            } else {
                emptyList()
            }
        }

        val result = ArrayList<TimeSlotBucket>(slotMap.size)
        for ((window, arr) in slotMap) {
            val vpnRx = arr[0]
            val vpnTx = arr[1]
            val otherRx = arr[2]
            val otherTx = arr[3]

            val finalRx = deduplicateVpnPair(vpnRx, otherRx, smartFilter)
            val finalTx = deduplicateVpnPair(vpnTx, otherTx, smartFilter)
            if (finalRx > 0L || finalTx > 0L) {
                result.add(TimeSlotBucket(window.first, window.second, finalRx, finalTx))
            }
        }
        return result
    }

    private fun deduplicateVpnPair(vpnBytes: Long, otherBytes: Long, smartFilter: Boolean): Long {
        val rawSum = vpnBytes + otherBytes
        if (!smartFilter || vpnBytes < 100L * 1024L || otherBytes < 100L * 1024L) {
            return rawSum
        }
        // اگر سیستم عامل ترافیک تونل را هم روی فیلترشکن و هم روی برنامه ها ثبت کرده باشد، مقدار تکراری حذف می شود
        val smaller = minOf(vpnBytes, otherBytes).toDouble()
        val larger = maxOf(vpnBytes, otherBytes).toDouble()
        return if (smaller / larger >= 0.60) {
            rawSum - minOf(vpnBytes, otherBytes)
        } else {
            rawSum
        }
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
        return CombinedTraffic(wifi = wifiPart, mobile = mobilePart)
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
