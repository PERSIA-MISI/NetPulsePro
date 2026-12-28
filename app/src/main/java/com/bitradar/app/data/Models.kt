// BitRadar v2.6
package com.bitradar.app.data

enum class AppLanguage { EN, FA, AR, HI, ZH, FR, DE, ES }

fun AppLanguage.isRtl(): Boolean = this == AppLanguage.FA || this == AppLanguage.AR

fun AppLanguage.nativeChipLabel(): String = when (this) {
    AppLanguage.EN -> "English"
    AppLanguage.FA -> "فارسی"
    AppLanguage.AR -> "العربية"
    AppLanguage.HI -> "हिन्दी"
    AppLanguage.ZH -> "中文"
    AppLanguage.FR -> "Français"
    AppLanguage.DE -> "Deutsch"
    AppLanguage.ES -> "Español"
}

enum class ThemeStyle { NEON_GLASS, CRYSTAL_MINIMAL }

enum class DisplayUnit {
    AUTO_BYTE,
    AUTO_BIT,
    KILOBIT,
    KILOBYTE,
    MEGABIT,
    MEGABYTE,
    GIGABIT,
    GIGABYTE
}

enum class NetworkFilter { ALL, WIFI, MOBILE }

enum class TimeRange { HOURLY, TODAY, DAILY, WEEKLY, MONTHLY }

enum class ManualPeriod { SINCE_RESET, ONE_HOUR, ONE_DAY, ONE_WEEK, ONE_MONTH }

enum class SpeedTestMode { DOWNLOAD, UPLOAD, BOTH }

enum class SpeedTestPhase { IDLE, PING, DOWNLOAD, UPLOAD, DONE }

data class UserIpInfo(
    val ip: String = "",
    val countryCode: String = "",
    val countryName: String = "",
    val city: String = "",
    val isp: String = "",
    val flagEmoji: String = "",
    val isLoading: Boolean = false,
    val error: String? = null
)

data class TrafficBytes(
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L
) {
    val totalBytes: Long get() = rxBytes + txBytes
}

data class CombinedTraffic(
    val wifi: TrafficBytes = TrafficBytes(),
    val mobile: TrafficBytes = TrafficBytes()
) {
    val totalRx: Long get() = wifi.rxBytes + mobile.rxBytes
    val totalTx: Long get() = wifi.txBytes + mobile.txBytes
    val grandTotal: Long get() = totalRx + totalTx

    fun forFilter(filter: NetworkFilter): TrafficBytes = when (filter) {
        NetworkFilter.WIFI -> wifi
        NetworkFilter.MOBILE -> mobile
        NetworkFilter.ALL -> TrafficBytes(totalRx, totalTx)
    }
}

data class HourlyPoint(
    val hourStartMillis: Long,
    val hourLabel: String,
    val wifiRx: Long,
    val wifiTx: Long,
    val mobileRx: Long,
    val mobileTx: Long
) {
    fun rxFor(filter: NetworkFilter): Long = when (filter) {
        NetworkFilter.WIFI -> wifiRx
        NetworkFilter.MOBILE -> mobileRx
        NetworkFilter.ALL -> wifiRx + mobileRx
    }

    fun txFor(filter: NetworkFilter): Long = when (filter) {
        NetworkFilter.WIFI -> wifiTx
        NetworkFilter.MOBILE -> mobileTx
        NetworkFilter.ALL -> wifiTx + mobileTx
    }

    fun totalFor(filter: NetworkFilter): Long = rxFor(filter) + txFor(filter)
}

data class LiveSpeedSnapshot(
    val rxBytesPerSec: Long = 0L,
    val txBytesPerSec: Long = 0L,
    val activeNetwork: NetworkFilter = NetworkFilter.ALL,
    val isVpnActive: Boolean = false,
    val todayTraffic: CombinedTraffic = CombinedTraffic(),
    val rxHistory: List<Long> = emptyList(),
    val txHistory: List<Long> = emptyList(),
    val intervalSeconds: Int = 1,
    val timestamp: Long = System.currentTimeMillis()
)

data class AppUsageItem(
    val packageName: String,
    val appName: String,
    val uid: Int,
    val wifiRx: Long,
    val wifiTx: Long,
    val mobileRx: Long,
    val mobileTx: Long,
    val isVpnApp: Boolean = false,
    val liveSpeedBps: Long = 0L
) {
    fun rxFor(filter: NetworkFilter): Long = when (filter) {
        NetworkFilter.WIFI -> wifiRx
        NetworkFilter.MOBILE -> mobileRx
        NetworkFilter.ALL -> wifiRx + mobileRx
    }

    fun txFor(filter: NetworkFilter): Long = when (filter) {
        NetworkFilter.WIFI -> wifiTx
        NetworkFilter.MOBILE -> mobileTx
        NetworkFilter.ALL -> wifiTx + mobileTx
    }

    fun totalFor(filter: NetworkFilter): Long = rxFor(filter) + txFor(filter)
}

data class TestServer(
    val id: String,
    val nameFa: String,
    val nameEn: String,
    val countryFa: String,
    val countryEn: String,
    val cityFa: String,
    val cityEn: String,
    val lat: Double,
    val lon: Double,
    val isIran: Boolean,
    val pingHost: String,
    val pingPort: Int,
    val downloadUrl: String,
    val uploadUrl: String
)

data class SpeedTestConfig(
    val mode: SpeedTestMode = SpeedTestMode.BOTH,
    val sizeMb: Int = 20,
    val connections: Int = 4,
    val serverId: String = "auto_iran",
    val customHost: String = "8.8.8.8",
    val testUnit: DisplayUnit? = null
)

data class SpeedTestState(
    val isRunning: Boolean = false,
    val activePhase: SpeedTestPhase = SpeedTestPhase.IDLE,
    val stageLabel: String = "",
    val activeServerName: String = "",
    val serverCountry: String = "",
    val serverCity: String = "",
    val userIp: String = "",
    val userCountryCode: String = "",
    val userCountryName: String = "",
    val userCity: String = "",
    val userFlagEmoji: String = "",
    val userIsp: String = "",
    val userLocation: String = "",
    val distanceKm: Int? = null,
    val progress: Float = 0f,
    val pingMs: Double = 0.0,
    val pingMinMs: Double = 0.0,
    val pingMaxMs: Double = 0.0,
    val jitterMs: Double = 0.0,
    val packetLossPercent: Double = 0.0,
    val downloadBytesPerSec: Long = 0L,
    val downloadMinBps: Long = 0L,
    val downloadMaxBps: Long = 0L,
    val uploadBytesPerSec: Long = 0L,
    val uploadMinBps: Long = 0L,
    val uploadMaxBps: Long = 0L,
    val currentBytesPerSec: Long = 0L,
    val isVpnActive: Boolean = false,
    val errorMessage: String? = null
)

data class WifiSignalState(
    val isConnected: Boolean = false,
    val ssid: String = "",
    val rssiDbm: Int = -100,
    val qualityPercent: Int = 0,
    val frequencyMhz: Int = 0,
    val channel: Int = 0,
    val linkSpeedMbps: Int = 0,
    val history: List<Int> = emptyList()
)

data class NearbyWifiItem(
    val ssid: String,
    val bssid: String,
    val isHidden: Boolean,
    val rssiDbm: Int,
    val qualityPercent: Int,
    val frequencyMhz: Int,
    val bandLabel: String,
    val channel: Int,
    val channelWidthMhz: Int,
    val wifiStandard: String,
    val securityProtocol: String,
    val hasWps: Boolean,
    val approxDistanceMeters: Double,
    val isConnectedCurrent: Boolean = false
)

data class CellularSignalState(
    val simSlot: Int = 1,
    val subscriptionId: Int = -1,
    val isAvailable: Boolean = false,
    val operatorName: String = "",
    val networkType: String = "",
    val rsrpDbm: Int = -120,
    val rsrqDb: Int? = null,
    val sinrDb: Int? = null,
    val asuLevel: Int = 0,
    val qualityPercent: Int = 0,
    val history: List<Int> = emptyList(),
    val rssiDbm: Int? = null,
    val cqi: Int? = null,
    val pci: Int? = null,
    val tac: Int? = null,
    val cellId: Long? = null,
    val earfcn: Int? = null,
    val bandName: String = "",
    val signalBars: Int = 0
)

data class AlarmConfig(
    val enabled: Boolean = false,
    val limitMb: Long = 2048L,
    val network: NetworkFilter = NetworkFilter.MOBILE,
    val scope: Int = 0
)
