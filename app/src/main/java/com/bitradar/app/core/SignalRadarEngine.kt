package com.bitradar.app.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthGsm
import android.telephony.CellSignalStrengthLte
import android.telephony.CellSignalStrengthNr
import android.telephony.CellSignalStrengthWcdma
import android.telephony.TelephonyManager
import com.bitradar.app.data.CellularSignalState
import com.bitradar.app.data.WifiSignalState
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class SignalRadarEngine(private val context: Context) {

    @Volatile
    private var cachedLiveCells: List<CellInfo> = emptyList()

    @Volatile
    private var lastCellRefreshReqMs: Long = 0L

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

    @Suppress("MissingPermission", "DEPRECATION")
    fun readCellularSignal(previousHistory: List<Int>): CellularSignalState {
        val tm = context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
            ?: return CellularSignalState()

        val operator = runCatching { tm.networkOperatorName }.getOrDefault("").ifBlank { "SIM" }
        val genLabel = resolveNetworkGen(tm)

        // درخواست تازه سازی زنده اطلاعات سلول شبکه روی اندروید 10 به بالا
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && PermissionHelper.hasLocationPermission(context)) {
            val now = System.currentTimeMillis()
            if (now - lastCellRefreshReqMs >= 1500L) {
                lastCellRefreshReqMs = now
                runCatching {
                    tm.requestCellInfoUpdate(
                        context.mainExecutor,
                        object : TelephonyManager.CellInfoCallback() {
                            override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                                if (cellInfo.isNotEmpty()) {
                                    cachedLiveCells = cellInfo.toList()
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

        // ۱- استخراج مستقیم از SignalStrength هسته (حتی اگر GPS خاموش باشد مقادیر RSRP/RSRQ/SINR/RSSI را می دهد)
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

        // ۲- تکمیل جزئیات دکل (PCI، TAC، شناسه دکل، باند فرکانسی) از لیست سلول های زنده
        if (PermissionHelper.hasLocationPermission(context)) {
            runCatching {
                val cells = cachedLiveCells.ifEmpty { tm.allCellInfo ?: emptyList() }
                val registered = cells.firstOrNull { it.isRegistered } ?: cells.firstOrNull()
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
                        val id = registered.cellIdentity as? android.telephony.CellIdentityNr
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
