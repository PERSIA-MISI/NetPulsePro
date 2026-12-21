package com.bitradar.app.core

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.net.wifi.WifiManager
import android.os.Build
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma
import android.telephony.CellSignalStrengthNr
import android.telephony.TelephonyManager
import com.bitradar.app.data.CellularSignalState
import com.bitradar.app.data.WifiSignalState
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

class SignalRadarEngine(private val context: Context) {

    @Suppress("DEPRECATION")
    fun readWifiSignal(previousHistory: List<Int>): WifiSignalState {
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            ?: return WifiSignalState()

        if (!wm.isWifiEnabled) return WifiSignalState(isConnected = false, history = previousHistory)

        val info = runCatching { wm.connectionInfo }.getOrNull() ?: return WifiSignalState()
        val rssi = info.rssi
        if (rssi <= -127 || info.networkId == -1 && info.linkSpeed <= 0) {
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

        var rsrp = -120
        var rsrq: Int? = null
        var sinr: Int? = null
        var asu = 0
        var found = false

        if (PermissionHelper.hasLocationPermission(context)) {
            runCatching {
                val cells = tm.allCellInfo ?: emptyList()
                val registered = cells.firstOrNull { it.isRegistered } ?: cells.firstOrNull()
                if (registered != null) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && registered is CellInfoNr) {
                        val ss = registered.cellSignalStrength as? CellSignalStrengthNr
                        if (ss != null) {
                            rsrp = ss.ssRsrp.takeIf { it in -140..-44 } ?: ss.dbm
                            rsrq = ss.ssRsrq.takeIf { it in -34..3 }
                            sinr = ss.ssSinr.takeIf { it in -23..40 }
                            asu = ss.asuLevel.coerceAtLeast(0)
                            found = true
                        }
                    } else if (registered is CellInfoLte) {
                        val ss = registered.cellSignalStrength
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            rsrp = ss.rsrp.takeIf { it in -140..-44 } ?: ss.dbm
                            rsrq = ss.rsrq.takeIf { it in -34..3 }
                            sinr = ss.rssnr.takeIf { it in -20..30 }
                        } else {
                            rsrp = ss.dbm
                        }
                        asu = ss.asuLevel.coerceAtLeast(0)
                        found = true
                    } else if (registered is CellInfoWcdma) {
                        val ss = registered.cellSignalStrength
                        rsrp = ss.dbm
                        asu = ss.asuLevel.coerceAtLeast(0)
                        found = true
                    } else if (registered is CellInfoGsm) {
                        val ss = registered.cellSignalStrength
                        rsrp = ss.dbm
                        asu = ss.asuLevel.coerceAtLeast(0)
                        found = true
                    }
                }
            }
        }

        if (!found && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            runCatching {
                val strength = tm.signalStrength
                val list = strength?.cellSignalStrengths
                val first = list?.firstOrNull()
                if (first != null) {
                    rsrp = first.dbm
                    asu = first.asuLevel.coerceAtLeast(0)
                    found = true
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

        val clampedDbm = rsrp.coerceIn(-130, -50)
        val quality = ((clampedDbm + 130) * 100 / 70).coerceIn(0, 100)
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
            history = updatedHistory
        )
    }

    /**
     * پخش بوق رادار صوتی؛ هرچه درصد کیفیت وای فای بالاتر باشد،
     * فرکانس صدا زیرتر، بلندی صدا بیشتر و فاصله بین بوق ها کوتاه تر می شود.
     */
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
