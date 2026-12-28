// BitRadar v2.7
package com.bitradar.app.core

import android.app.usage.NetworkStats
import android.app.usage.NetworkStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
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
import java.lang.reflect.Method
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

object LiveTrafficBridge {
    private val lock = Any()

    private var coreWifiRx: Long = 0L
    private var coreWifiTx: Long = 0L
    private var coreMobRx: Long = 0L
    private var coreMobTx: Long = 0L

    private var manualWifiRx: Long = 0L
    private var manualWifiTx: Long = 0L
    private var manualMobRx: Long = 0L
    private var manualMobTx: Long = 0L

    private var lastSyncedKernelSnap: KernelCumulativeSnapshot? = null
    private var lastSyncedHourMs: Long = 0L

    private val rangeAnchorMap = mutableMapOf<TimeRange, Long>()
    private val rangeHighWater = mutableMapOf<TimeRange, CombinedTraffic>()

    private var manualHighWaterWifi: TrafficBytes = TrafficBytes()
    private var manualHighWaterMob: TrafficBytes = TrafficBytes()

    // ضریب کالیبراسیون زنده برای حذف خطای ۳ تا ۶ برابری TrafficStats (در حالت مستقیم و فیلترشکن)
    @Volatile var liveWifiRxRatio: Double = 1.0
    @Volatile var liveWifiTxRatio: Double = 1.0

    fun addUnflushedPreview(deltas: CombinedTraffic) {
        if (deltas.grandTotal <= 0L) return
        synchronized(lock) {
            val wRx = deltas.wifi.rxBytes.coerceAtLeast(0L)
            val wTx = deltas.wifi.txBytes.coerceAtLeast(0L)
            val mRx = deltas.mobile.rxBytes.coerceAtLeast(0L)
            val mTx = deltas.mobile.txBytes.coerceAtLeast(0L)

            coreWifiRx += wRx
            coreWifiTx += wTx
            coreMobRx += mRx
            coreMobTx += mTx

            manualWifiRx += wRx
            manualWifiTx += wTx
            manualMobRx += mRx
            manualMobTx += mTx
        }
    }

    fun onKernelFlushed(wifiFlushed: Boolean, mobileFlushed: Boolean) {
        synchronized(lock) {
            if (wifiFlushed) {
                coreWifiRx = 0L
                coreWifiTx = 0L
                manualWifiRx = 0L
                manualWifiTx = 0L
            }
            if (mobileFlushed) {
                coreMobRx = 0L
                coreMobTx = 0L
                manualMobRx = 0L
                manualMobTx = 0L
            }
        }
    }

    fun syncKernelDeltaToDb(
        db: TrafficDatabase,
        currKernel: KernelCumulativeSnapshot,
        nowMs: Long
    ) {
        synchronized(lock) {
            val prev = lastSyncedKernelSnap
            val hourStart = TrafficDatabase.alignToHour(nowMs)
            if (prev != null && prev.anchorStartMs == currKernel.anchorStartMs) {
                val dWRx = (currKernel.wifiRx - prev.wifiRx).coerceAtLeast(0L)
                val dWTx = (currKernel.wifiTx - prev.wifiTx).coerceAtLeast(0L)
                val dMRx = (currKernel.mobileRx - prev.mobileRx).coerceAtLeast(0L)
                val dMTx = (currKernel.mobileTx - prev.mobileTx).coerceAtLeast(0L)
                if (dWRx + dWTx + dMRx + dMTx > 0L) {
                    db.addTrafficDelta(dWRx, dWTx, dMRx, dMTx, nowMs)
                }
            }
            lastSyncedKernelSnap = currKernel
            lastSyncedHourMs = hourStart
            coreWifiRx = 0L
            coreWifiTx = 0L
            coreMobRx = 0L
            coreMobTx = 0L
            manualWifiRx = 0L
            manualWifiTx = 0L
            manualMobRx = 0L
            manualMobTx = 0L
        }
    }

    fun stabilizeManualMonotonic(wifiCandidate: TrafficBytes, mobCandidate: TrafficBytes): CombinedTraffic {
        synchronized(lock) {
            val w = TrafficBytes(
                rxBytes = maxOf(manualHighWaterWifi.rxBytes, wifiCandidate.rxBytes),
                txBytes = maxOf(manualHighWaterWifi.txBytes, wifiCandidate.txBytes)
            )
            val m = TrafficBytes(
                rxBytes = maxOf(manualHighWaterMob.rxBytes, mobCandidate.rxBytes),
                txBytes = maxOf(manualHighWaterMob.txBytes, mobCandidate.txBytes)
            )
            manualHighWaterWifi = w
            manualHighWaterMob = m
            return CombinedTraffic(wifi = w, mobile = m)
        }
    }

    fun resetManualPreview(filter: NetworkFilter) {
        synchronized(lock) {
            when (filter) {
                NetworkFilter.ALL -> {
                    manualWifiRx = 0L
                    manualWifiTx = 0L
                    manualMobRx = 0L
                    manualMobTx = 0L
                    manualHighWaterWifi = TrafficBytes()
                    manualHighWaterMob = TrafficBytes()
                }
                NetworkFilter.WIFI -> {
                    manualWifiRx = 0L
                    manualWifiTx = 0L
                    manualHighWaterWifi = TrafficBytes()
                }
                NetworkFilter.MOBILE -> {
                    manualMobRx = 0L
                    manualMobTx = 0L
                    manualHighWaterMob = TrafficBytes()
                }
            }
        }
    }

    fun getCorePreview(): CombinedTraffic = synchronized(lock) {
        CombinedTraffic(
            wifi = TrafficBytes(coreWifiRx, coreWifiTx),
            mobile = TrafficBytes(coreMobRx, coreMobTx)
        )
    }

    fun getManualPreview(): CombinedTraffic = synchronized(lock) {
        CombinedTraffic(
            wifi = TrafficBytes(manualWifiRx, manualWifiTx),
            mobile = TrafficBytes(manualMobRx, manualMobTx)
        )
    }

    fun stabilizeMonotonic(
        range: TimeRange,
        anchorStartMs: Long,
        candidate: CombinedTraffic
    ): CombinedTraffic {
        synchronized(lock) {
            val prevAnchor = rangeAnchorMap[range]
            val prev = rangeHighWater[range]
            if (prevAnchor != anchorStartMs || prev == null) {
                rangeAnchorMap[range] = anchorStartMs
                rangeHighWater[range] = candidate
                return candidate
            }
            val merged = CombinedTraffic(
                wifi = TrafficBytes(
                    rxBytes = maxOf(prev.wifi.rxBytes, candidate.wifi.rxBytes),
                    txBytes = maxOf(prev.wifi.txBytes, candidate.wifi.txBytes)
                ),
                mobile = TrafficBytes(
                    rxBytes = maxOf(prev.mobile.rxBytes, candidate.mobile.rxBytes),
                    txBytes = maxOf(prev.mobile.txBytes, candidate.mobile.txBytes)
                )
            )
            rangeHighWater[range] = merged
            return merged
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

    @Volatile private var procNetDevAvailable: Boolean? = null
    @Volatile private var ifaceReflectChecked: Boolean = false
    @Volatile private var getRxIfaceMethod: Method? = null
    @Volatile private var getTxIfaceMethod: Method? = null
    @Volatile private var activeWifiIfaceName: String? = null

    @Volatile private var networkCallbackRegistered: Boolean = false
    @Volatile private var lastNetStateTime: Long = 0L
    @Volatile private var cachedVpnActive: Boolean = false
    @Volatile private var cachedActivePhysical: NetworkFilter = NetworkFilter.ALL

    private var netCallback: ConnectivityManager.NetworkCallback? = null

    private val appPrevTotals = mutableMapOf<Int, Pair<Long, Long>>()
    private val appLastRange = mutableMapOf<String, TimeRange>()

    fun registerNetworkObserver() {
        refreshNetworkStateNow()
        if (networkCallbackRegistered || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) return
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                refreshNetworkStateNow()
            }

            override fun onLost(network: Network) {
                refreshNetworkStateNow()
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                val isVpn = caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                if (isVpn != cachedVpnActive) {
                    refreshNetworkStateNow()
                } else if (!isVpn) {
                    val newPhys = when {
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkFilter.WIFI
                        caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkFilter.MOBILE
                        else -> cachedActivePhysical
                    }
                    if (newPhys != cachedActivePhysical) {
                        cachedActivePhysical = newPhys
                        lastNetStateTime = System.currentTimeMillis()
                    }
                }
            }
        }
        val ok = runCatching {
            cm.registerDefaultNetworkCallback(cb)
            true
        }.getOrDefault(false)
        if (ok) {
            netCallback = cb
            networkCallbackRegistered = true
        }
    }

    fun unregisterNetworkObserver() {
        val cb = netCallback ?: return
        netCallback = null
        networkCallbackRegistered = false
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        runCatching { cm.unregisterNetworkCallback(cb) }
    }

    private fun refreshNetworkStateNow() {
        lastNetStateTime = System.currentTimeMillis()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            var vpn = false
            var phys = NetworkFilter.ALL
            val active = cm.activeNetwork
            val activeCaps = if (active != null) cm.getNetworkCapabilities(active) else null
            if (activeCaps != null && !activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                if (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) phys = NetworkFilter.WIFI
                else if (activeCaps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) phys = NetworkFilter.MOBILE
            }
            for (net in cm.allNetworks) {
                val caps = cm.getNetworkCapabilities(net) ?: continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) {
                    vpn = true
                    continue
                }
                if (phys == NetworkFilter.ALL && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) {
                    if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) phys = NetworkFilter.WIFI
                    else if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) phys = NetworkFilter.MOBILE
                }
            }
            cachedVpnActive = vpn
            cachedActivePhysical = phys
        } else {
            @Suppress("DEPRECATION")
            cachedVpnActive = cm.getNetworkInfo(ConnectivityManager.TYPE_VPN)?.isConnected == true
            @Suppress("DEPRECATION")
            val info = cm.activeNetworkInfo
            @Suppress("DEPRECATION")
            cachedActivePhysical = when (info?.type) {
                ConnectivityManager.TYPE_WIFI -> NetworkFilter.WIFI
                ConnectivityManager.TYPE_MOBILE -> NetworkFilter.MOBILE
                else -> NetworkFilter.ALL
            }
        }
    }

    private fun refreshNetworkStateIfStale(force: Boolean = false) {
        if (force) {
            refreshNetworkStateNow()
            return
        }
        val now = System.currentTimeMillis()
        val ttl = if (networkCallbackRegistered) 45_000L else 10_000L
        if (now - lastNetStateTime >= ttl) {
            refreshNetworkStateNow()
        }
    }

    fun isVpnActive(forceRefresh: Boolean = false): Boolean {
        refreshNetworkStateIfStale(forceRefresh)
        return cachedVpnActive
    }

    fun getActivePhysicalNetwork(forceRefresh: Boolean = false): NetworkFilter {
        refreshNetworkStateIfStale(forceRefresh)
        return cachedActivePhysical
    }

    fun getVpnAppUids(): Set<Int> {
        val now = System.currentTimeMillis()
        if (cachedVpnUids.isNotEmpty() && now - lastVpnScanTime < 180_000L) {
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

    fun ensureManualKernelBaseline(nowMs: Long = System.currentTimeMillis()) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || !PermissionHelper.hasUsageStatsPermission(context)) {
            return
        }
        val anchor = TrafficDatabase.alignToLocalMidnight(nowMs) - 1L * 24L * 3600L * 1000L
        val needWifi = displayConfig.manualBaseWifiAnchorMs <= 0L
        val needMob = displayConfig.manualBaseMobAnchorMs <= 0L
        if (!needWifi && !needMob) return

        val stats = queryOsDeviceStats(anchor, nowMs + 4L * 3600L * 1000L)
        if (needWifi) {
            displayConfig.saveManualWifiBaseline(anchor, stats.wifi.rxBytes, stats.wifi.txBytes, 0L, 0L)
            LiveTrafficBridge.resetManualPreview(NetworkFilter.WIFI)
        }
        if (needMob) {
            displayConfig.saveManualMobBaseline(anchor, stats.mobile.rxBytes, stats.mobile.txBytes, 0L, 0L)
            LiveTrafficBridge.resetManualPreview(NetworkFilter.MOBILE)
        }
    }

    fun resetManualCounter(filter: NetworkFilter, nowMs: Long = System.currentTimeMillis()) {
        db.resetManual(filter)
        LiveTrafficBridge.resetManualPreview(filter)

        when (filter) {
            NetworkFilter.ALL -> {
                prefs.manualResetWifiAt = nowMs
                prefs.manualResetMobileAt = nowMs
            }
            NetworkFilter.WIFI -> prefs.manualResetWifiAt = nowMs
            NetworkFilter.MOBILE -> prefs.manualResetMobileAt = nowMs
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && PermissionHelper.hasUsageStatsPermission(context)) {
            val anchor = TrafficDatabase.alignToLocalMidnight(nowMs) - 1L * 24L * 3600L * 1000L
            val stats = queryOsDeviceStats(anchor, nowMs + 4L * 3600L * 1000L)
            if (filter == NetworkFilter.ALL || filter == NetworkFilter.WIFI) {
                displayConfig.saveManualWifiBaseline(anchor, stats.wifi.rxBytes, stats.wifi.txBytes, 0L, 0L)
            }
            if (filter == NetworkFilter.ALL || filter == NetworkFilter.MOBILE) {
                displayConfig.saveManualMobBaseline(anchor, stats.mobile.rxBytes, stats.mobile.txBytes, 0L, 0L)
            }
        }
    }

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

    /**
     * تلاش برای خواندن مستقیم کارت شبکه فیزیکی wlan0 (مانند نمایشگر سرعت فابریک اندروید)
     * تا ترافیک مجازی/لوپ‌بک/پروکسی داخلی هرگز باعث نمایش ۳ یا ۶ برابری سرعت نشود.
     */
    private fun readDirectWifiIfaceSample(): PhysicalCounterSample? {
        if (!ifaceReflectChecked) {
            ifaceReflectChecked = true
            runCatching {
                val rxM = TrafficStats::class.java.getMethod("getRxBytes", String::class.java)
                val txM = TrafficStats::class.java.getMethod("getTxBytes", String::class.java)
                for (cand in listOf("wlan0", "wlan1")) {
                    val r = (rxM.invoke(null, cand) as? Long) ?: -1L
                    val t = (txM.invoke(null, cand) as? Long) ?: -1L
                    if (r >= 0L && t >= 0L && (r + t) > 0L) {
                        getRxIfaceMethod = rxM
                        getTxIfaceMethod = txM
                        activeWifiIfaceName = cand
                        break
                    }
                }
            }
        }
        val rxM = getRxIfaceMethod ?: return null
        val txM = getTxIfaceMethod ?: return null
        val iface = activeWifiIfaceName ?: return null
        return runCatching {
            val wRx = (rxM.invoke(null, iface) as? Long) ?: -1L
            val wTx = (txM.invoke(null, iface) as? Long) ?: -1L
            if (wRx < 0L || wTx < 0L) return null
            val mRx = TrafficStats.getMobileRxBytes().coerceAtLeast(0L)
            val mTx = TrafficStats.getMobileTxBytes().coerceAtLeast(0L)
            PhysicalCounterSample(
                valid = true,
                fromProcNetDev = true,
                wifiRx = wRx,
                wifiTx = wTx,
                mobileRx = mRx,
                mobileTx = mTx,
                totalRx = wRx + mRx,
                totalTx = wTx + mTx
            )
        }.getOrNull()
    }

    fun readPhysicalCounterSample(): PhysicalCounterSample {
        if (procNetDevAvailable != false) {
            val proc = readProcNetDev()
            if (proc != null) {
                procNetDevAvailable = true
                return proc
            } else {
                procNetDevAvailable = false
            }
        }

        // اولویت دوم: خواندن مستقیم اینترفیس فیزیکی wlan0 (دقیقاً مشابه سرعت‌سنج فابریک اندروید)
        readDirectWifiIfaceSample()?.let { return it }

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

    fun computeRawWifiRxTxDelta(prev: PhysicalCounterSample, curr: PhysicalCounterSample): Pair<Long, Long> {
        if (!prev.valid || !curr.valid || prev.fromProcNetDev || curr.fromProcNetDev) return Pair(0L, 0L)
        val maxSpike = 250L * 1024L * 1024L
        val dTotalRx = safeDelta(prev.totalRx, curr.totalRx, maxSpike)
        val dTotalTx = safeDelta(prev.totalTx, curr.totalTx, maxSpike)
        val dMobRx = safeDelta(prev.mobileRx, curr.mobileRx, maxSpike)
        val dMobTx = safeDelta(prev.mobileTx, curr.mobileTx, maxSpike)
        return Pair((dTotalRx - dMobRx).coerceAtLeast(0L), (dTotalTx - dMobTx).coerceAtLeast(0L))
    }

    fun computeCleanLiveDeltas(
        prev: PhysicalCounterSample,
        curr: PhysicalCounterSample,
        vpnActive: Boolean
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

        // کالیبراسیون همیشگی (چه با فیلترشکن چه بدون فیلترشکن) برای حذف تورم ۳ تا ۴ برابری TrafficStats
        val rxDiv = if (vpnActive) {
            maxOf(LiveTrafficBridge.liveWifiRxRatio, displayConfig.autoVpnWifiRxRatio.toDouble())
        } else {
            LiveTrafficBridge.liveWifiRxRatio
        }.coerceIn(1.0, 12.0)

        val txDiv = if (vpnActive) {
            maxOf(LiveTrafficBridge.liveWifiTxRatio, displayConfig.autoVpnWifiTxRatio.toDouble())
        } else {
            LiveTrafficBridge.liveWifiTxRatio
        }.coerceIn(1.0, 100.0)

        if (rxDiv > 1.05) dWifiRx = (dWifiRx.toDouble() / rxDiv).toLong()
        if (txDiv > 1.05) dWifiTx = (dWifiTx.toDouble() / txDiv).toLong()

        return CombinedTraffic(
            wifi = TrafficBytes(dWifiRx, dWifiTx),
            mobile = TrafficBytes(dMobRx, dMobTx)
        )
    }

    /**
     * کالیبراسیون دقیق و همیشگی سرعت لحظه‌ای TrafficStats در برابر آمار واقعی هسته اندروید
     */
    fun calibrateLiveWifiRatios(rawWifiRxSum: Long, rawWifiTxSum: Long, kernelWifiRxDelta: Long, kernelWifiTxDelta: Long, vpnActive: Boolean) {
        if (kernelWifiRxDelta >= 64L * 1024L && rawWifiRxSum >= 64L * 1024L) {
            val measuredRx = (rawWifiRxSum.toDouble() / kernelWifiRxDelta.toDouble()).coerceIn(1.0, 12.0)
            LiveTrafficBridge.liveWifiRxRatio = (LiveTrafficBridge.liveWifiRxRatio * 0.30 + measuredRx * 0.70).coerceIn(1.0, 12.0)
            if (vpnActive) {
                displayConfig.autoVpnWifiRxRatio = LiveTrafficBridge.liveWifiRxRatio.toFloat().coerceIn(1.0f, 4.0f)
            }
        }
        if (kernelWifiTxDelta >= 16L * 1024L && rawWifiTxSum >= 32L * 1024L) {
            val measuredTx = (rawWifiTxSum.toDouble() / kernelWifiTxDelta.toDouble()).coerceIn(1.0, 100.0)
            LiveTrafficBridge.liveWifiTxRatio = (LiveTrafficBridge.liveWifiTxRatio * 0.30 + measuredTx * 0.70).coerceIn(1.0, 100.0)
            if (vpnActive) {
                displayConfig.autoVpnWifiTxRatio = LiveTrafficBridge.liveWifiTxRatio.toFloat().coerceIn(1.0f, 4.0f)
            }
        }
    }

    fun updateAutoVpnRxRatio(rawWifiRxSum: Long, kernelWifiRxDelta: Long) {
        calibrateLiveWifiRatios(rawWifiRxSum, 0L, kernelWifiRxDelta, 0L, vpnActive = true)
    }

    fun updateAutoVpnTxRatio(rawWifiTxSum: Long, kernelWifiTxDelta: Long) {
        calibrateLiveWifiRatios(0L, rawWifiTxSum, 0L, kernelWifiTxDelta, vpnActive = true)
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
            TimeRange.DAILY -> {
                val start = Calendar.getInstance().apply {
                    timeInMillis = TrafficDatabase.alignToHour(now)
                    add(Calendar.HOUR_OF_DAY, -23)
                }.timeInMillis
                Pair(start, futureEnd)
            }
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

    fun queryCoreUsage(range: TimeRange): CombinedTraffic {
        val now = System.currentTimeMillis()
        val (start, futureEnd) = getTimeWindow(range, now)
        val hasKernel = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            PermissionHelper.hasUsageStatsPermission(context)

        if (hasKernel) {
            if (range == TimeRange.HOURLY) {
                val currSnap = readKernelCumulativeSnapshot(now)
                if (currSnap != null) {
                    LiveTrafficBridge.syncKernelDeltaToDb(db, currSnap, now)
                }
                val hourlyDb = db.queryRange("core_hourly", start, now)
                return LiveTrafficBridge.stabilizeMonotonic(range, start, hourlyDb)
            }
            val confirmed = queryOsDeviceStats(start, futureEnd)
            return LiveTrafficBridge.stabilizeMonotonic(range, start, confirmed)
        }

        val dbConfirmed = db.queryRange("core_hourly", start, now)
        return LiveTrafficBridge.stabilizeMonotonic(range, start, dbConfirmed)
    }

    private fun queryManualSinceResetFromKernel(now: Long): CombinedTraffic? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || !PermissionHelper.hasUsageStatsPermission(context)) {
            return null
        }
        ensureManualKernelBaseline(now)
        val futureEnd = now + 4L * 3600L * 1000L

        val wAnchor = displayConfig.manualBaseWifiAnchorMs
        val mAnchor = displayConfig.manualBaseMobAnchorMs
        if (wAnchor <= 0L || mAnchor <= 0L) return null

        val wifiNow = querySingleNetworkDeviceStats(ConnectivityManager.TYPE_WIFI, wAnchor, futureEnd)
        val mobNow = querySingleNetworkDeviceStats(ConnectivityManager.TYPE_MOBILE, mAnchor, futureEnd)

        val wifiSince = TrafficBytes(
            rxBytes = displayConfig.manualCarryWifiRx + (wifiNow.rxBytes - displayConfig.manualBaseWifiRx).coerceAtLeast(0L),
            txBytes = displayConfig.manualCarryWifiTx + (wifiNow.txBytes - displayConfig.manualBaseWifiTx).coerceAtLeast(0L)
        )
        val mobSince = TrafficBytes(
            rxBytes = displayConfig.manualCarryMobRx + (mobNow.rxBytes - displayConfig.manualBaseMobRx).coerceAtLeast(0L),
            txBytes = displayConfig.manualCarryMobTx + (mobNow.txBytes - displayConfig.manualBaseMobTx).coerceAtLeast(0L)
        )

        val maxAnchorAgeMs = 25L * 24L * 3600L * 1000L
        if (now - wAnchor > maxAnchorAgeMs) {
            val freshAnchor = TrafficDatabase.alignToLocalMidnight(now) - 1L * 24L * 3600L * 1000L
            val freshWifi = querySingleNetworkDeviceStats(ConnectivityManager.TYPE_WIFI, freshAnchor, futureEnd)
            displayConfig.saveManualWifiBaseline(freshAnchor, freshWifi.rxBytes, freshWifi.txBytes, wifiSince.rxBytes, wifiSince.txBytes)
        }
        if (now - mAnchor > maxAnchorAgeMs) {
            val freshAnchor = TrafficDatabase.alignToLocalMidnight(now) - 1L * 24L * 3600L * 1000L
            val freshMob = querySingleNetworkDeviceStats(ConnectivityManager.TYPE_MOBILE, freshAnchor, futureEnd)
            displayConfig.saveManualMobBaseline(freshAnchor, freshMob.rxBytes, freshMob.txBytes, mobSince.rxBytes, mobSince.txBytes)
        }

        return LiveTrafficBridge.stabilizeManualMonotonic(wifiSince, mobSince)
    }

    fun queryManualUsage(period: ManualPeriod): CombinedTraffic {
        val now = System.currentTimeMillis()
        val kernelSinceReset = queryManualSinceResetFromKernel(now)

        if (period == ManualPeriod.SINCE_RESET && kernelSinceReset != null) {
            return kernelSinceReset
        }

        val windowStart = when (period) {
            ManualPeriod.SINCE_RESET -> 0L
            ManualPeriod.ONE_HOUR -> TrafficDatabase.alignToHour(now)
            ManualPeriod.ONE_DAY -> Calendar.getInstance().apply {
                timeInMillis = TrafficDatabase.alignToHour(now)
                add(Calendar.HOUR_OF_DAY, -23)
            }.timeInMillis
            ManualPeriod.ONE_WEEK -> Calendar.getInstance().apply {
                timeInMillis = TrafficDatabase.alignToLocalMidnight(now)
                add(Calendar.DAY_OF_YEAR, -6)
            }.timeInMillis
            ManualPeriod.ONE_MONTH -> Calendar.getInstance().apply {
                timeInMillis = TrafficDatabase.alignToLocalMidnight(now)
                add(Calendar.DAY_OF_YEAR, -29)
            }.timeInMillis
        }

        if (kernelSinceReset != null) {
            val currSnap = readKernelCumulativeSnapshot(now)
            if (currSnap != null) {
                LiveTrafficBridge.syncKernelDeltaToDb(db, currSnap, now)
            }
        }

        val alignedResetWifi = TrafficDatabase.alignToHour(prefs.manualResetWifiAt)
        val alignedResetMob = TrafficDatabase.alignToHour(prefs.manualResetMobileAt)
        val wifiStart = maxOf(windowStart, alignedResetWifi)
        val mobileStart = maxOf(windowStart, alignedResetMob)
        val wifiPart = db.queryRange("manual_hourly", wifiStart, now).wifi
        val mobilePart = db.queryRange("manual_hourly", mobileStart, now).mobile

        if (kernelSinceReset != null) {
            val wifiOut = if (prefs.manualResetWifiAt >= windowStart) kernelSinceReset.wifi else TrafficBytes(
                rxBytes = minOf(wifiPart.rxBytes, kernelSinceReset.wifi.rxBytes),
                txBytes = minOf(wifiPart.txBytes, kernelSinceReset.wifi.txBytes)
            )
            val mobOut = if (prefs.manualResetMobileAt >= windowStart) kernelSinceReset.mobile else TrafficBytes(
                rxBytes = minOf(mobilePart.rxBytes, kernelSinceReset.mobile.rxBytes),
                txBytes = minOf(mobilePart.txBytes, kernelSinceReset.mobile.txBytes)
            )
            return CombinedTraffic(wifi = wifiOut, mobile = mobOut)
        }

        return CombinedTraffic(wifi = wifiPart, mobile = mobilePart)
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
        val hasKernel = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            PermissionHelper.hasUsageStatsPermission(context)

        if (hasKernel) {
            val currSnap = readKernelCumulativeSnapshot(now)
            if (currSnap != null) {
                LiveTrafficBridge.syncKernelDeltaToDb(db, currSnap, now)
            }
        }

        val localPoints = db.queryHourlyWindowLocal(startHourMillis, count)
        val currentHourStart = TrafficDatabase.alignToHour(now)

        if (!hasKernel) {
            return localPoints
        }

        val endCal = Calendar.getInstance().apply {
            timeInMillis = TrafficDatabase.alignToHour(startHourMillis)
            add(Calendar.HOUR_OF_DAY, count)
        }
        val queryEnd = minOf(now + 4L * 3600L * 1000L, endCal.timeInMillis)
        val wifiSlots = fetchDeduplicatedOsSlots(ConnectivityManager.TYPE_WIFI, startHourMillis, queryEnd)
        val mobileSlots = fetchDeduplicatedOsSlots(ConnectivityManager.TYPE_MOBILE, startHourMillis, queryEnd)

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

            val locTotal = (loc?.wifiRx ?: 0L) + (loc?.wifiTx ?: 0L) + (loc?.mobileRx ?: 0L) + (loc?.mobileTx ?: 0L)
            if (hStart == currentHourStart || locTotal > 0L) {
                result.add(
                    HourlyPoint(
                        hourStartMillis = hStart,
                        hourLabel = label,
                        wifiRx = loc?.wifiRx ?: 0L,
                        wifiTx = loc?.wifiTx ?: 0L,
                        mobileRx = loc?.mobileRx ?: 0L,
                        mobileTx = loc?.mobileTx ?: 0L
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
            val finalRx = deduplicateVpnPair(arr[0], arr[2])
            val finalTx = deduplicateVpnPair(arr[1], arr[3])
            if (finalRx > 0L || finalTx > 0L) {
                result.add(TimeSlotBucket(window.first, window.second, finalRx, finalTx))
            }
        }
        return result
    }

    private fun deduplicateVpnPair(vpnBytes: Long, otherBytes: Long): Long {
        val rawSum = vpnBytes + otherBytes
        if (vpnBytes < 64L * 1024L || otherBytes < 64L * 1024L) return rawSum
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
            val now = System.currentTimeMillis()
            val (start, futureEnd) = getTimeWindow(range, now)
            val vpnUids = getVpnAppUids()
            val pm = context.packageManager

            if (appLastRange["current"] != range) {
                appPrevTotals.clear()
                appLastRange["current"] = range
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && PermissionHelper.hasUsageStatsPermission(context)) {
                val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
                if (nsm != null) {
                    val map = mutableMapOf<Int, LongArray>()
                    collectPerAppBuckets(nsm, ConnectivityManager.TYPE_WIFI, null, start, futureEnd, map, isWifi = true)
                    val mobileAdded = collectPerAppBuckets(
                        nsm,
                        ConnectivityManager.TYPE_MOBILE,
                        null,
                        start,
                        futureEnd,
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
                                futureEnd,
                                map,
                                isWifi = false
                            )
                        }
                    }

                    val list = mutableListOf<AppUsageItem>()
                    for ((uid, arr) in map) {
                        val total = arr[0] + arr[1] + arr[2] + arr[3]
                        if (total <= 0L) continue
                        val prev = appPrevTotals[uid]
                        val liveSpd = if (prev != null && now > prev.second && total > prev.first) {
                            val dtSec = ((now - prev.second) / 1000.0).coerceAtLeast(0.5)
                            ((total - prev.first) / dtSec).toLong()
                        } else 0L
                        appPrevTotals[uid] = Pair(total, now)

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
                                isVpnApp = vpnUids.contains(uid),
                                liveSpeedBps = liveSpd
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
                val total = rx + tx
                if (total <= 0L) continue
                val prev = appPrevTotals[app.uid]
                val liveSpd = if (prev != null && now > prev.second && total > prev.first) {
                    val dtSec = ((now - prev.second) / 1000.0).coerceAtLeast(0.5)
                    ((total - prev.first) / dtSec).toLong()
                } else 0L
                appPrevTotals[app.uid] = Pair(total, now)

                val label = runCatching { pm.getApplicationLabel(app).toString() }.getOrDefault(app.packageName)
                fallbackByUid[app.uid] = AppUsageItem(
                    packageName = app.packageName,
                    appName = label,
                    uid = app.uid,
                    wifiRx = rx,
                    wifiTx = tx,
                    mobileRx = 0L,
                    mobileTx = 0L,
                    isVpnApp = vpnUids.contains(app.uid),
                    liveSpeedBps = liveSpd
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

    private fun querySingleNetworkDeviceStats(networkType: Int, start: Long, end: Long): TrafficBytes {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M || end <= start) return TrafficBytes()
        val nsm = context.getSystemService(Context.NETWORK_STATS_SERVICE) as? NetworkStatsManager
            ?: return TrafficBytes()
        var res = queryDeviceBucket(nsm, networkType, null, start, end)
        if (networkType == ConnectivityManager.TYPE_MOBILE && res.totalBytes == 0L) {
            val subId = getLegacySubscriberId()
            if (subId != null) {
                res = queryDeviceBucket(nsm, networkType, subId, start, end)
            }
        }
        return res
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
