package com.bitradar.app.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.CellIdentityGsm
import android.telephony.CellIdentityLte
import android.telephony.CellIdentityNr
import android.telephony.CellIdentityWcdma
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthGsm
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.CellSignalStrengthWcdma
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.bitradar.app.data.CellularSignalState
import com.bitradar.app.data.NearbyWifiItem
import com.bitradar.app.data.WifiSignalState
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

class SignalRadarEngine(private val context: Context) {

    private val cachedCellsBySub = ConcurrentHashMap<Int, List<CellInfo>>()
    private val lastRefreshBySub = ConcurrentHashMap<Int, Long>()

    @Suppress("DEPRECATION")
    fun readWifiSignal(previousHistory: List<Int>): WifiSignalState {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return WifiSignalState()

        if (!wm.isWifiEnabled) return WifiSignalState(isConnected = false, history = previousHistory)

        val info = runCatching { wm.connectionInfo }.getOrNull() ?: return WifiSignalState()
        val rssi = info.rssi
        if (rssi <= -127 || (info.networkId == -1 && info.linkSpeed <= 0)) {
            return WifiSignalState(isConnected = false, history = previousHistory)
        }

        val quality = ((rssi + 100) * 100 / 65).coerceIn(0, 100)
        val freq = info.frequency
        val channel = frequencyToChannel(freq)
        val rawSsid = info.ssid?.trim('"') ?: ""
        val ssid = if (rawSsid.isBlank() || rawSsid.equals("<unknown ssid>", ignoreCase = true)) {
            "Wi-Fi"
        } else {
            rawSsid
        }

        val updatedHistory = (previousHistory + quality).takeLast(30)
        return WifiSignalState(
            isConnected = true,
            ssid = ssid,
            rssiDbm = rssi,
            qualityPercent = quality,
            frequencyMhz = freq,
            channel = channel,
            linkSpeedMbps = info.linkSpeed.coerceAtLeast(0),
            history = updatedHistory
        )
    }

    /**
     * شروع اسکن جدید شبکه های وای فای اطراف (با رعایت محدودیت سیستمی اندروید)
     */
    @Suppress("DEPRECATION", "MissingPermission")
    fun triggerNearbyWifiScan(): Boolean {
        if (!PermissionHelper.hasLocationPermission(context)) return false
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return false
        if (!wm.isWifiEnabled) return false
        return runCatching { wm.startScan() }.getOrDefault(false)
    }

    /**
     * استخراج کامل مشخصات تمام وای فای های اطراف:
     * نام شبکه، مک آدرس، باند و کانال، پهنای باند کانال، نسل وای فای، پروتکل رمزنگاری، WPS و فاصله تقریبی
     */
    @Suppress("DEPRECATION", "MissingPermission")
    fun readNearbyWifiNetworks(): List<NearbyWifiItem> {
        if (!PermissionHelper.hasLocationPermission(context)) return emptyList()
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return emptyList()
        if (!wm.isWifiEnabled) return emptyList()

        val connectedBssid = runCatching { wm.connectionInfo?.bssid?.lowercase() }.getOrNull()
        val results: List<ScanResult> = runCatching { wm.scanResults ?: emptyList() }.getOrDefault(emptyList())
        if (results.isEmpty()) return emptyList()

        return results.mapNotNull { sr ->
            val bssid = sr.BSSID?.uppercase() ?: return@mapNotNull null
            val rawSsid = sr.SSID?.trim() ?: ""
            val isHidden = rawSsid.isBlank()
            val rssi = sr.level
            val quality = ((rssi + 100) * 100 / 65).coerceIn(0, 100)
            val freq = sr.frequency
            val band = when {
                freq >= 5925 -> "6 GHz"
                freq >= 4900 -> "5 GHz"
                freq >= 2400 -> "2.4 GHz"
                else -> "--"
            }
            val channel = frequencyToChannel(freq)
            val widthMhz = resolveChannelWidthMhz(sr)
            val standard = resolveWifiStandard(sr, freq)
            val caps = sr.capabilities ?: ""
            val security = parseSecurityProtocol(caps)
            val hasWps = caps.contains("WPS", ignoreCase = true)
            val distance = estimateWifiDistanceMeters(rssi, freq)
            val isCurrent = connectedBssid != null && connectedBssid == bssid.lowercase()

            NearbyWifiItem(
                ssid = if (isHidden) "" else rawSsid,
                bssid = bssid,
                isHidden = isHidden,
                rssiDbm = rssi,
                qualityPercent = quality,
                frequencyMhz = freq,
                bandLabel = band,
                channel = channel,
                channelWidthMhz = widthMhz,
                wifiStandard = standard,
                securityProtocol = security,
                hasWps = hasWps,
                approxDistanceMeters = distance,
                isConnectedCurrent = isCurrent
            )
        }.sortedWith(
            compareByDescending<NearbyWifiItem> { it.isConnectedCurrent }
                .thenByDescending { it.rssiDbm }
        )
    }

    private fun resolveChannelWidthMhz(sr: ScanResult): Int {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return 20
        return when (sr.channelWidth) {
            ScanResult.CHANNEL_WIDTH_20MHZ -> 20
            ScanResult.CHANNEL_WIDTH_40MHZ -> 40
            ScanResult.CHANNEL_WIDTH_80MHZ -> 80
            ScanResult.CHANNEL_WIDTH_160MHZ,
            ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 160
            else -> 20
        }
    }

    private fun resolveWifiStandard(sr: ScanResult, freqMhz: Int): String {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val std = sr.wifiStandard
            return when (std) {
                ScanResult.WIFI_STANDARD_LEGACY -> "Wi-Fi 1-3 (a/b/g)"
                ScanResult.WIFI_STANDARD_11N -> "Wi-Fi 4 (802.11n)"
                ScanResult.WIFI_STANDARD_11AC -> "Wi-Fi 5 (802.11ac)"
                ScanResult.WIFI_STANDARD_11AX -> if (freqMhz >= 5925) "Wi-Fi 6E (ax)" else "Wi-Fi 6 (802.11ax)"
                8 -> "Wi-Fi 7 (802.11be)"
                else -> if (freqMhz >= 4900) "Wi-Fi 5+" else "Wi-Fi 4"
            }
        }
        return if (freqMhz >= 4900) "5 GHz (ac/n)" else "2.4 GHz (b/g/n)"
    }

    private fun parseSecurityProtocol(capabilities: String): String {
        val c = capabilities.uppercase()
        val hasWpa3 = c.contains("SAE") || c.contains("WPA3")
        val hasWpa2 = c.contains("WPA2") || c.contains("RSN")
        val hasWpa = c.contains("WPA-")
        val hasEap = c.contains("EAP")
        val hasWep = c.contains("WEP")
        val hasOwe = c.contains("OWE")

        val modeSuffix = if (hasEap) " Enterprise" else ""
        return when {
            hasWpa3 && hasWpa2 -> "WPA2 / WPA3$modeSuffix"
            hasWpa3 -> "WPA3-SAE$modeSuffix"
            hasWpa2 && hasWpa -> "WPA / WPA2$modeSuffix"
            hasWpa2 -> "WPA2-PSK$modeSuffix"
            hasWpa -> "WPA-PSK$modeSuffix"
            hasOwe -> "OWE (Enhanced Open)"
            hasWep -> "WEP (Weak)"
            else -> "Open"
        }
    }

    private fun estimateWifiDistanceMeters(rssiDbm: Int, freqMhz: Int): Double {
        val safeFreq = freqMhz.coerceAtLeast(2400).toDouble()
        val exp = (27.55 - (20.0 * log10(safeFreq)) + abs(rssiDbm).toDouble()) / 20.0
        return 10.0.pow(exp).coerceIn(0.3, 180.0)
    }

    @Suppress("MissingPermission", "DEPRECATION")
    fun readAllCellularSignals(previousHistoryBySlot: Map<Int, List<Int>>): List<CellularSignalState> {
        val baseTm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            ?: return emptyList()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && PermissionHelper.hasPhoneStatePermission(context)) {
            val subMgr = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
            val subs: List<SubscriptionInfo> = runCatching {
                subMgr?.activeSubscriptionInfoList?.sortedBy { it.simSlotIndex } ?: emptyList()
            }.getOrDefault(emptyList())

            if (subs.isNotEmpty()) {
                val allModemCells = if (PermissionHelper.hasLocationPermission(context)) {
                    runCatching { baseTm.allCellInfo ?: emptyList() }.getOrDefault(emptyList())
                } else {
                    emptyList()
                }

                return subs.map { sub ->
                    val slotNum = (sub.simSlotIndex + 1).coerceAtLeast(1)
                    val subId = sub.subscriptionId
                    val subTm = runCatching { baseTm.createForSubscriptionId(subId) }.getOrDefault(baseTm)
                    val carrier = sub.carrierName?.toString()?.takeIf { it.isNotBlank() }
                        ?: runCatching { subTm.networkOperatorName }.getOrDefault("").ifBlank { "SIM $slotNum" }
                    val targetMcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        sub.mccString
                    } else {
                        sub.mcc.takeIf { it > 0 }?.toString()
                    }
                    val targetMnc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        sub.mncString
                    } else {
                        sub.mnc.takeIf { it > 0 }?.toString()
                    }

                    readSingleSimSignal(
                        tm = subTm,
                        cacheKey = subId,
                        simSlot = slotNum,
                        subId = subId,
                        operatorOverride = carrier,
                        targetMcc = targetMcc,
                        targetMnc = targetMnc,
                        fallbackAllCells = allModemCells,
                        previousHistory = previousHistoryBySlot[slotNum] ?: emptyList()
                    )
                }
            }
        }

        val single = readSingleSimSignal(
            tm = baseTm,
            cacheKey = -1,
            simSlot = 1,
            subId = -1,
            operatorOverride = null,
            targetMcc = null,
            targetMnc = null,
            fallbackAllCells = emptyList(),
            previousHistory = previousHistoryBySlot[1] ?: emptyList()
        )
        return listOf(single)
    }

    fun readCellularSignal(previousHistory: List<Int>): CellularSignalState {
        return readAllCellularSignals(mapOf(1 to previousHistory)).firstOrNull() ?: CellularSignalState()
    }

    @Suppress("MissingPermission", "DEPRECATION")
    private fun readSingleSimSignal(
        tm: TelephonyManager,
        cacheKey: Int,
        simSlot: Int,
        subId: Int,
        operatorOverride: String?,
        targetMcc: String?,
        targetMnc: String?,
        fallbackAllCells: List<CellInfo>,
        previousHistory: List<Int>
    ): CellularSignalState {
        val operator = operatorOverride
            ?: runCatching { tm.networkOperatorName }.getOrDefault("").ifBlank { "SIM $simSlot" }
        val genLabel = resolveNetworkGen(tm)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && PermissionHelper.hasLocationPermission(context)) {
            val now = System.currentTimeMillis()
            val lastReq = lastRefreshBySub[cacheKey] ?: 0L
            if (now - lastReq >= 1500L) {
                lastRefreshBySub[cacheKey] = now
                runCatching {
                    tm.requestCellInfoUpdate(
                        context.mainExecutor,
                        object : TelephonyManager.CellInfoCallback() {
                            override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                                if (cellInfo.isNotEmpty()) {
                                    cachedCellsBySub[cacheKey] = cellInfo.toList()
                                }
                            }
                        }
                    )
                }
            }
        }

        var rsrp = -120
        var rsrq: Int? = null
        var sinr: Int? = null
        var rssi: Int? = null
        var cqi: Int? = null
        var asu = 0
        var pci: Int? = null
        var tac: Int? = null
        var cellId: Long? = null
        var earfcn: Int? = null
        var bandName = ""
        var bars = 0
        var isLteOrNr = false
        var found = false

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val strength = tm.signalStrength
                val list = strength?.cellSignalStrengths ?: emptyList()
                val preferred = list.firstOrNull { it is CellSignalStrengthNr }
                    ?: list.firstOrNull { it is CellSignalStrengthLte }
                    ?: list.firstOrNull()

                when (preferred) {
                    is CellSignalStrengthNr -> {
                        isLteOrNr = true
                        rsrp = preferred.ssRsrp.takeIf { it in -140..-44 }
                            ?: preferred.csiRsrp.takeIf { it in -140..-44 }
                            ?: preferred.dbm.takeIf { it in -140..-44 }
                            ?: rsrp
                        rsrq = preferred.ssRsrq.takeIf { it in -34..3 }
                            ?: preferred.csiRsrq.takeIf { it in -34..3 }
                        sinr = preferred.ssSinr.takeIf { it in -23..40 }
                            ?: preferred.csiSinr.takeIf { it in -23..40 }
                        asu = preferred.asuLevel.takeIf { it in 0..97 } ?: 0
                        bars = preferred.level.coerceIn(0, 4)
                        found = true
                    }
                    is CellSignalStrengthLte -> {
                        isLteOrNr = true
                        rsrp = preferred.rsrp.takeIf { it in -140..-44 }
                            ?: preferred.dbm.takeIf { it in -140..-44 }
                            ?: rsrp
                        rsrq = preferred.rsrq.takeIf { it in -34..3 }
                        sinr = preferred.rssnr.takeIf { it in -20..30 }
                        rssi = preferred.rssi.takeIf { it in -113..-51 }
                        cqi = preferred.cqi.takeIf { it in 0..15 }
                        asu = preferred.asuLevel.takeIf { it in 0..97 } ?: 0
                        bars = preferred.level.coerceIn(0, 4)
                        found = true
                    }
                    is CellSignalStrengthWcdma -> {
                        rsrp = preferred.dbm.takeIf { it in -130..-44 } ?: rsrp
                        asu = preferred.asuLevel.takeIf { it in 0..97 } ?: 0
                        bars = preferred.level.coerceIn(0, 4)
                        found = true
                    }
                    is CellSignalStrengthGsm -> {
                        rsrp = preferred.dbm.takeIf { it in -130..-44 } ?: rsrp
                        asu = preferred.asuLevel.takeIf { it in 0..97 } ?: 0
                        bars = preferred.level.coerceIn(0, 4)
                        found = true
                    }
                }
            }
        }

        if (PermissionHelper.hasLocationPermission(context)) {
            runCatching {
                val ownCells = cachedCellsBySub[cacheKey]
                    ?: runCatching { tm.allCellInfo ?: emptyList() }.getOrDefault(emptyList())
                val candidatePool = if (ownCells.isNotEmpty()) ownCells else fallbackAllCells

                val matchedByOperator = if (!targetMcc.isNullOrBlank() && !targetMnc.isNullOrBlank()) {
                    candidatePool.filter { cellMatchesOperator(it, targetMcc, targetMnc) }
                } else {
                    emptyList()
                }
                val finalPool = matchedByOperator.ifEmpty {
                    val registeredList = candidatePool.filter { it.isRegistered }
                    if (registeredList.size >= 2 && simSlot in 1..registeredList.size) {
                        listOf(registeredList[simSlot - 1])
                    } else {
                        candidatePool
                    }
                }

                val registered = finalPool.firstOrNull { it.isRegistered } ?: finalPool.firstOrNull()
                if (registered != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && registered is CellInfoNr) {
                        isLteOrNr = true
                        val ss = registered.cellSignalStrength as? CellSignalStrengthNr
                        if (ss != null) {
                            if (!found) {
                                rsrp = ss.ssRsrp.takeIf { it in -140..-44 } ?: ss.dbm
                                asu = ss.asuLevel.takeIf { it in 0..97 } ?: asu
                                bars = ss.level.coerceIn(0, 4)
                                found = true
                            }
                            if (rsrq == null) rsrq = ss.ssRsrq.takeIf { it in -34..3 }
                            if (sinr == null) sinr = ss.ssSinr.takeIf { it in -23..40 }
                        }
                        val id = registered.cellIdentity as? CellIdentityNr
                        if (id != null) {
                            pci = id.pci.takeIf { it in 0..1007 }
                            tac = id.tac.takeIf { it in 0..16777215 }
                            cellId = id.nci.takeIf { it > 0L && it != Long.MAX_VALUE }
                            earfcn = id.nrarfcn.takeIf { it > 0 && it != Int.MAX_VALUE }
                            bandName = "5G NR"
                        }
                    } else if (registered is CellInfoLte) {
                        isLteOrNr = true
                        val ss = registered.cellSignalStrength
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            if (!found) {
                                rsrp = ss.rsrp.takeIf { it in -140..-44 } ?: ss.dbm
                                asu = ss.asuLevel.takeIf { it in 0..97 } ?: asu
                                bars = ss.level.coerceIn(0, 4)
                                found = true
                            }
                            if (rsrq == null) rsrq = ss.rsrq.takeIf { it in -34..3 }
                            if (sinr == null) sinr = ss.rssnr.takeIf { it in -20..30 }
                            if (cqi == null) cqi = ss.cqi.takeIf { it in 0..15 }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && rssi == null) {
                                rssi = ss.rssi.takeIf { it in -113..-51 }
                            }
                        } else if (!found) {
                            rsrp = ss.dbm
                            asu = ss.asuLevel.takeIf { it in 0..97 } ?: asu
                            bars = ss.level.coerceIn(0, 4)
                            found = true
                        }
                        val id = registered.cellIdentity
                        pci = id.pci.takeIf { it in 0..503 }
                        tac = id.tac.takeIf { it in 0..65535 }
                        cellId = id.ci.takeIf { it > 0 && it != Int.MAX_VALUE }?.toLong()
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                            earfcn = id.earfcn.takeIf { it > 0 && it != Int.MAX_VALUE }
                            if (earfcn != null) bandName = earfcnToLteBand(earfcn!!)
                        }
                    } else if (registered is CellInfoWcdma) {
                        val ss = registered.cellSignalStrength
                        if (!found) {
                            rsrp = ss.dbm
                            asu = ss.asuLevel.takeIf { it in 0..97 } ?: asu
                            bars = ss.level.coerceIn(0, 4)
                            found = true
                        }
                        val id = registered.cellIdentity
                        pci = id.psc.takeIf { it in 0..511 }
                        tac = id.lac.takeIf { it in 0..65535 }
                        cellId = id.cid.takeIf { it > 0 && it != Int.MAX_VALUE }?.toLong()
                        bandName = "3G UMTS"
                    } else if (registered is CellInfoGsm) {
                        val ss = registered.cellSignalStrength
                        if (!found) {
                            rsrp = ss.dbm
                            asu = ss.asuLevel.takeIf { it in 0..97 } ?: asu
                            bars = ss.level.coerceIn(0, 4)
                            found = true
                        }
                        val id = registered.cellIdentity
                        tac = id.lac.takeIf { it in 0..65535 }
                        cellId = id.cid.takeIf { it > 0 && it != Int.MAX_VALUE }?.toLong()
                        bandName = "2G GSM"
                    }
                }
            }
        }

        if (!found) {
            return CellularSignalState(
                simSlot = simSlot,
                subscriptionId = subId,
                isAvailable = false,
                operatorName = operator,
                networkType = genLabel,
                history = previousHistory
            )
        }

        val quality = if (isLteOrNr) {
            ((rsrp.coerceIn(-120, -75) + 120) * 100 / 45).coerceIn(0, 100)
        } else {
            ((rsrp.coerceIn(-113, -51) + 113) * 100 / 62).coerceIn(0, 100)
        }
        val updatedHistory = (previousHistory + quality).takeLast(30)

        return CellularSignalState(
            simSlot = simSlot,
            subscriptionId = subId,
            isAvailable = true,
            operatorName = operator,
            networkType = genLabel,
            rsrpDbm = rsrp,
            rsrqDb = rsrq,
            sinrDb = sinr,
            asuLevel = asu,
            qualityPercent = quality,
            history = updatedHistory,
            rssiDbm = rssi,
            cqi = cqi,
            pci = pci,
            tac = tac,
            cellId = cellId,
            earfcn = earfcn,
            bandName = bandName,
            signalBars = bars
        )
    }

    @Suppress("DEPRECATION")
    private fun cellMatchesOperator(cell: CellInfo, targetMcc: String, targetMnc: String): Boolean {
        return runCatching {
            val (mcc, mnc) = when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && cell is CellInfoNr -> {
                    val id = cell.cellIdentity as? CellIdentityNr
                    Pair(id?.mccString, id?.mncString)
                }
                cell is CellInfoLte -> {
                    val id: CellIdentityLte = cell.cellIdentity
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        Pair(id.mccString, id.mncString)
                    } else {
                        Pair(id.mcc.takeIf { it > 0 }?.toString(), id.mnc.takeIf { it > 0 }?.toString())
                    }
                }
                cell is CellInfoWcdma -> {
                    val id: CellIdentityWcdma = cell.cellIdentity
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        Pair(id.mccString, id.mncString)
                    } else {
                        Pair(id.mcc.takeIf { it > 0 }?.toString(), id.mnc.takeIf { it > 0 }?.toString())
                    }
                }
                cell is CellInfoGsm -> {
                    val id: CellIdentityGsm = cell.cellIdentity
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        Pair(id.mccString, id.mncString)
                    } else {
                        Pair(id.mcc.takeIf { it > 0 }?.toString(), id.mnc.takeIf { it > 0 }?.toString())
                    }
                }
                else -> Pair(null, null)
            }
            if (mcc.isNullOrBlank() || mnc.isNullOrBlank()) return false
            mcc.trimStart('0') == targetMcc.trimStart('0') &&
                mnc.trimStart('0') == targetMnc.trimStart('0')
        }.getOrDefault(false)
    }

    private fun earfcnToLteBand(earfcn: Int): String = when (earfcn) {
        in 0..599 -> "B1 (2100 MHz)"
        in 1200..1949 -> "B3 (1800 MHz)"
        in 2750..3449 -> "B7 (2600 MHz)"
        in 3450..3799 -> "B8 (900 MHz)"
        in 6150..6449 -> "B20 (800 MHz)"
        in 9210..9659 -> "B28 (700 MHz)"
        in 37750..38249 -> "B38 (2600 TDD)"
        in 38650..39649 -> "B40 (2300 TDD)"
        in 41590..43589 -> "B42 (3500 TDD)"
        else -> "CH $earfcn"
    }

    fun playRadarBeep(qualityPercent: Int) {
        val q = qualityPercent.coerceIn(0, 100)
        if (q <= 0) return

        val freqHz = 480.0 + (q / 100.0) * 920.0
        val amplitude = 0.14 + (q / 100.0) * 0.86
        val durationMs = 75
        val sampleRate = 22050
        val numSamples = (sampleRate * durationMs) / 1000
        val samples = ShortArray(numSamples)

        for (i in 0 until numSamples) {
            val env = when {
                i < numSamples / 8 -> i.toDouble() / (numSamples / 8.0)
                i > numSamples * 7 / 8 -> (numSamples - i).toDouble() / (numSamples / 8.0)
                else -> 1.0
            }
            val wave = sin(2.0 * PI * i * freqHz / sampleRate)
            samples[i] = (wave * amplitude * env * Short.MAX_VALUE).roundToInt().toShort()
        }

        runCatching {
            val bufferBytes = samples.size * 2
            val track = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(sampleRate)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build()
                    )
                    .setBufferSizeInBytes(bufferBytes)
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .build()
            } else {
                @Suppress("DEPRECATION")
                AudioTrack(
                    AudioManager.STREAM_MUSIC,
                    sampleRate,
                    AudioFormat.CHANNEL_OUT_MONO,
                    AudioFormat.ENCODING_PCM_16BIT,
                    bufferBytes,
                    AudioTrack.MODE_STATIC
                )
            }
            track.write(samples, 0, samples.size)
            track.play()
            Thread.sleep((durationMs + 25).toLong())
            track.stop()
            track.release()
        }
    }

    fun radarBeepDelayMs(qualityPercent: Int): Long {
        val q = qualityPercent.coerceIn(0, 100)
        return (1250L - (q * 10.5).toLong()).coerceIn(180L, 1250L)
    }

    private fun frequencyToChannel(freqMhz: Int): Int {
        return when {
            freqMhz == 2484 -> 14
            freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
            freqMhz in 5170..5825 -> (freqMhz - 5000) / 5
            freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
            else -> 0
        }
    }

    @Suppress("MissingPermission", "DEPRECATION")
    private fun resolveNetworkGen(tm: TelephonyManager): String {
        if (!PermissionHelper.hasPhoneStatePermission(context)) return "Mobile"
        val type = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) tm.dataNetworkType else tm.networkType
        }.getOrDefault(TelephonyManager.NETWORK_TYPE_UNKNOWN)

        return when (type) {
            TelephonyManager.NETWORK_TYPE_NR -> "5G NR"
            TelephonyManager.NETWORK_TYPE_LTE -> "4G LTE"
            TelephonyManager.NETWORK_TYPE_HSPAP,
            TelephonyManager.NETWORK_TYPE_HSPA,
            TelephonyManager.NETWORK_TYPE_HSDPA,
            TelephonyManager.NETWORK_TYPE_HSUPA,
            TelephonyManager.NETWORK_TYPE_UMTS -> "3G H+"
            TelephonyManager.NETWORK_TYPE_EDGE,
            TelephonyManager.NETWORK_TYPE_GPRS -> "2G E"
            else -> "Mobile"
        }
    }
}
