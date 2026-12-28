// BitRadar v2.6
package com.bitradar.app.core

import android.os.Build
import com.bitradar.app.data.SpeedTestConfig
import com.bitradar.app.data.SpeedTestMode
import com.bitradar.app.data.SpeedTestPhase
import com.bitradar.app.data.SpeedTestState
import com.bitradar.app.data.TestServer
import com.bitradar.app.data.UserIpInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.ArrayDeque
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

private data class ClientGeoInfo(
    val ip: String,
    val isp: String,
    val city: String,
    val countryCode: String,
    val countryNameEn: String,
    val lat: Double?,
    val lon: Double?,
    val cfColo: String?
)

private data class ColoLocation(
    val cityFa: String,
    val cityEn: String,
    val countryFa: String,
    val countryEn: String,
    val lat: Double,
    val lon: Double
)

private data class HeadProbeResult(
    val rttMs: Double,
    val serverClosed: Boolean
)

data class PingStatsResult(
    val avgMs: Double,
    val minMs: Double,
    val maxMs: Double,
    val jitterMs: Double,
    val lossPercent: Double
)

data class PhaseSpeedResult(
    val avgBps: Long,
    val minBps: Long,
    val maxBps: Long
)

class SpeedTestEngine {

    private val cancelled = AtomicBoolean(false)

    val servers: List<TestServer> = listOf(
        TestServer(
            id = "ir_arvan",
            nameFa = "ایران - ابر آروان",
            nameEn = "Iran - ArvanCloud",
            countryFa = "ایران",
            countryEn = "Iran",
            cityFa = "تهران",
            cityEn = "Tehran",
            lat = 35.6892,
            lon = 51.3890,
            isIran = true,
            pingHost = "mirror.arvancloud.ir",
            pingPort = 443,
            downloadUrl = "https://mirror.arvancloud.ir/ubuntu/ls-lR.gz",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        TestServer(
            id = "ir_shatel",
            nameFa = "ایران - شاتل",
            nameEn = "Iran - Shatel",
            countryFa = "ایران",
            countryEn = "Iran",
            cityFa = "تهران",
            cityEn = "Tehran",
            lat = 35.7219,
            lon = 51.3347,
            isIran = true,
            pingHost = "mirror.shatel.ir",
            pingPort = 443,
            downloadUrl = "https://mirror.shatel.ir/ubuntu/ls-lR.gz",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        TestServer(
            id = "ir_hostiran",
            nameFa = "ایران - هاست ایران",
            nameEn = "Iran - HostIran",
            countryFa = "ایران",
            countryEn = "Iran",
            cityFa = "تهران",
            cityEn = "Tehran",
            lat = 35.7010,
            lon = 51.4010,
            isIran = true,
            pingHost = "mirror.hostiran.ir",
            pingPort = 443,
            downloadUrl = "https://mirror.hostiran.ir/ubuntu/ls-lR.gz",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        TestServer(
            id = "ir_ubuntu",
            nameFa = "ایران - دیتاسنتر تهران",
            nameEn = "Iran - Tehran Mirror",
            countryFa = "ایران",
            countryEn = "Iran",
            cityFa = "تهران",
            cityEn = "Tehran",
            lat = 35.6961,
            lon = 51.4231,
            isIran = true,
            pingHost = "ir.archive.ubuntu.com",
            pingPort = 443,
            downloadUrl = "https://ir.archive.ubuntu.com/ubuntu/ls-lR.gz",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        TestServer(
            id = "cf_global",
            nameFa = "خارج - کلودفلر جهانی",
            nameEn = "Global - Cloudflare Edge",
            countryFa = "شبکه جهانی کلودفلر",
            countryEn = "Cloudflare Edge",
            cityFa = "نزدیک‌ترین نود",
            cityEn = "Nearest POP",
            lat = 50.1109,
            lon = 8.6821,
            isIran = false,
            pingHost = "speed.cloudflare.com",
            pingPort = 443,
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=52428800",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        TestServer(
            id = "de_hetzner",
            nameFa = "آلمان - فالکنشتاین",
            nameEn = "Germany - Falkenstein",
            countryFa = "آلمان",
            countryEn = "Germany",
            cityFa = "فالکنشتاین",
            cityEn = "Falkenstein",
            lat = 50.4779,
            lon = 12.3713,
            isIran = false,
            pingHost = "fsn1-speed.hetzner.com",
            pingPort = 443,
            downloadUrl = "https://fsn1-speed.hetzner.com/100MB.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        TestServer(
            id = "de_nbg",
            nameFa = "آلمان - نورنبرگ",
            nameEn = "Germany - Nuremberg",
            countryFa = "آلمان",
            countryEn = "Germany",
            cityFa = "نورنبرگ",
            cityEn = "Nuremberg",
            lat = 49.4521,
            lon = 11.0767,
            isIran = false,
            pingHost = "nbg1-speed.hetzner.com",
            pingPort = 443,
            downloadUrl = "https://nbg1-speed.hetzner.com/100MB.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        TestServer(
            id = "fr_ovh",
            nameFa = "فرانسه - استراسبورگ",
            nameEn = "France - Strasbourg (OVH)",
            countryFa = "فرانسه",
            countryEn = "France",
            cityFa = "استراسبورگ",
            cityEn = "Strasbourg",
            lat = 48.5734,
            lon = 7.7521,
            isIran = false,
            pingHost = "proof.ovh.net",
            pingPort = 443,
            downloadUrl = "https://proof.ovh.net/files/100Mb.dat",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        TestServer(
            id = "fi_hetzner",
            nameFa = "فنلاند - هلسینکی",
            nameEn = "Finland - Helsinki",
            countryFa = "فنلاند",
            countryEn = "Finland",
            cityFa = "هلسینکی",
            cityEn = "Helsinki",
            lat = 60.1699,
            lon = 24.9384,
            isIran = false,
            pingHost = "hel1-speed.hetzner.com",
            pingPort = 443,
            downloadUrl = "https://hel1-speed.hetzner.com/100MB.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        TestServer(
            id = "sg_hetzner",
            nameFa = "سنگاپور - آسیا",
            nameEn = "Singapore - Asia",
            countryFa = "سنگاپور",
            countryEn = "Singapore",
            cityFa = "سنگاپور",
            cityEn = "Singapore",
            lat = 1.3521,
            lon = 103.8198,
            isIran = false,
            pingHost = "sin-speed.hetzner.com",
            pingPort = 443,
            downloadUrl = "https://sin-speed.hetzner.com/100MB.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        TestServer(
            id = "us_hetzner",
            nameFa = "آمریکا - اشبرن",
            nameEn = "USA - Ashburn",
            countryFa = "آمریکا",
            countryEn = "United States",
            cityFa = "اشبرن",
            cityEn = "Ashburn",
            lat = 39.0438,
            lon = -77.4874,
            isIran = false,
            pingHost = "ash-speed.hetzner.com",
            pingPort = 443,
            downloadUrl = "https://ash-speed.hetzner.com/100MB.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        )
    )

    private val cfColoMap: Map<String, ColoLocation> = mapOf(
        "FRA" to ColoLocation("فرانکفورت", "Frankfurt", "آلمان", "Germany", 50.1109, 8.6821),
        "MUC" to ColoLocation("مونیخ", "Munich", "آلمان", "Germany", 48.1351, 11.5820),
        "DUS" to ColoLocation("دوسلدورف", "Dusseldorf", "آلمان", "Germany", 51.2277, 6.7735),
        "HAM" to ColoLocation("هامبورگ", "Hamburg", "آلمان", "Germany", 53.5511, 9.9937),
        "TXL" to ColoLocation("برلین", "Berlin", "آلمان", "Germany", 52.5200, 13.4050),
        "AMS" to ColoLocation("آمستردام", "Amsterdam", "هلند", "Netherlands", 52.3676, 4.9041),
        "DXB" to ColoLocation("دبی", "Dubai", "امارات", "UAE", 25.2048, 55.2708),
        "AUH" to ColoLocation("ابوظبی", "Abu Dhabi", "امارات", "UAE", 24.4539, 54.3773),
        "IST" to ColoLocation("استانبول", "Istanbul", "ترکیه", "Turkey", 41.0082, 28.9784),
        "ADB" to ColoLocation("ازمیر", "Izmir", "ترکیه", "Turkey", 38.4237, 27.1428),
        "DOH" to ColoLocation("دوحه", "Doha", "قطر", "Qatar", 25.2854, 51.5310),
        "MCT" to ColoLocation("مسقط", "Muscat", "عمان", "Oman", 23.5880, 58.3829),
        "BAH" to ColoLocation("منامه", "Manama", "بحرین", "Bahrain", 26.2285, 50.5860),
        "KWI" to ColoLocation("کویت", "Kuwait City", "کویت", "Kuwait", 29.3759, 47.9774),
        "RUH" to ColoLocation("ریاض", "Riyadh", "عربستان", "Saudi Arabia", 24.7136, 46.6753),
        "JED" to ColoLocation("جده", "Jeddah", "عربستان", "Saudi Arabia", 21.4858, 39.1925),
        "DMM" to ColoLocation("دمام", "Dammam", "عربستان", "Saudi Arabia", 26.4207, 50.0888),
        "BGW" to ColoLocation("بغداد", "Baghdad", "عراق", "Iraq", 33.3152, 44.3661),
        "EBL" to ColoLocation("اربیل", "Erbil", "عراق", "Iraq", 36.1911, 44.0092),
        "TBS" to ColoLocation("تفلیس", "Tbilisi", "گرجستان", "Georgia", 41.7151, 44.8271),
        "EVN" to ColoLocation("ایروان", "Yerevan", "ارمنستان", "Armenia", 40.1872, 44.5152),
        "GYD" to ColoLocation("باکو", "Baku", "آذربایجان", "Azerbaijan", 40.4093, 49.8671),
        "ALA" to ColoLocation("آلماتی", "Almaty", "قزاقستان", "Kazakhstan", 43.2220, 76.8512),
        "LHR" to ColoLocation("لندن", "London", "انگلستان", "United Kingdom", 51.5074, -0.1278),
        "MAN" to ColoLocation("منچستر", "Manchester", "انگلستان", "United Kingdom", 53.4808, -2.2426),
        "CDG" to ColoLocation("پاریس", "Paris", "فرانسه", "France", 48.8566, 2.3522),
        "MRS" to ColoLocation("مارسی", "Marseille", "فرانسه", "France", 43.2965, 5.3698),
        "VIE" to ColoLocation("وین", "Vienna", "اتریش", "Austria", 48.2082, 16.3738),
        "ZRH" to ColoLocation("زوریخ", "Zurich", "سوئیس", "Switzerland", 47.3769, 8.5417),
        "MXP" to ColoLocation("میلان", "Milan", "ایتالیا", "Italy", 45.4642, 9.1900),
        "FCO" to ColoLocation("رم", "Rome", "ایتالیا", "Italy", 41.9028, 12.4964),
        "SOF" to ColoLocation("صوفیه", "Sofia", "بلغارستان", "Bulgaria", 42.6977, 23.3219),
        "OTP" to ColoLocation("بخارست", "Bucharest", "رومانی", "Romania", 44.4268, 26.1025),
        "BUD" to ColoLocation("بوداپست", "Budapest", "مجارستان", "Hungary", 47.4979, 19.0402),
        "PRG" to ColoLocation("پراگ", "Prague", "چک", "Czechia", 50.0755, 14.4378),
        "WAW" to ColoLocation("ورشو", "Warsaw", "لهستان", "Poland", 52.2297, 21.0122),
        "ATH" to ColoLocation("آتن", "Athens", "یونان", "Greece", 37.9838, 23.7275),
        "HEL" to ColoLocation("هلسینکی", "Helsinki", "فنلاند", "Finland", 60.1699, 24.9384),
        "ARN" to ColoLocation("استکهلم", "Stockholm", "سوئد", "Sweden", 59.3293, 18.0686),
        "CPH" to ColoLocation("کپنهاگ", "Copenhagen", "دانمارک", "Denmark", 55.6761, 12.5683),
        "OSL" to ColoLocation("اسلو", "Oslo", "نروژ", "Norway", 59.9139, 10.7522),
        "MAD" to ColoLocation("مادرید", "Madrid", "اسپانیا", "Spain", 40.4168, -3.7038),
        "BRU" to ColoLocation("بروکسل", "Brussels", "بلژیک", "Belgium", 50.8503, 4.3517),
        "SIN" to ColoLocation("سنگاپور", "Singapore", "سنگاپور", "Singapore", 1.3521, 103.8198),
        "BOM" to ColoLocation("بمبئی", "Mumbai", "هند", "India", 19.0760, 72.8777),
        "DEL" to ColoLocation("دهلی نو", "New Delhi", "هند", "India", 28.6139, 77.2090),
        "KHI" to ColoLocation("کراچی", "Karachi", "پاکستان", "Pakistan", 24.8607, 67.0011),
        "IAD" to ColoLocation("اشبرن", "Ashburn", "آمریکا", "United States", 39.0438, -77.4874),
        "EWR" to ColoLocation("نیویورک", "Newark", "آمریکا", "United States", 40.7357, -74.1724),
        "LAX" to ColoLocation("لس‌آنجلس", "Los Angeles", "آمریکا", "United States", 34.0522, -118.2437),
        "ORD" to ColoLocation("شیکاگو", "Chicago", "آمریکا", "United States", 41.8781, -87.6298),
        "NRT" to ColoLocation("توکیو", "Tokyo", "ژاپن", "Japan", 35.6762, 139.6503)
    )

    private val faCountryNames: Map<String, String> = mapOf(
        "IR" to "ایران", "DE" to "آلمان", "NL" to "هلند", "US" to "آمریکا",
        "GB" to "انگلستان", "FR" to "فرانسه", "FI" to "فنلاند", "TR" to "ترکیه",
        "AE" to "امارات", "CA" to "کانادا", "SE" to "سوئد", "CH" to "سوئیس",
        "AT" to "اتریش", "IT" to "ایتالیا", "ES" to "اسپانیا", "PL" to "لهستان",
        "SG" to "سنگاپور", "JP" to "ژاپن", "RU" to "روسیه", "AM" to "ارمنستان",
        "GE" to "گرجستان", "AZ" to "آذربایجان", "QA" to "قطر", "OM" to "عمان",
        "KW" to "کویت", "BH" to "بحرین", "SA" to "عربستان", "IQ" to "عراق",
        "IN" to "هند", "PK" to "پاکستان", "AU" to "استرالیا", "NO" to "نروژ",
        "DK" to "دانمارک", "BE" to "بلژیک", "CZ" to "چک", "HU" to "مجارستان",
        "RO" to "رومانی", "BG" to "بلغارستان", "GR" to "یونان", "HK" to "هنگ‌کنگ",
        "KR" to "کره جنوبی", "UA" to "اوکراین", "IE" to "ایرلند", "PT" to "پرتغال",
        "BR" to "برزیل", "KZ" to "قزاقستان", "CN" to "چین", "MY" to "مالزی",
        "LU" to "لوکزامبورگ", "LV" to "لتونی", "LT" to "لیتوانی", "EE" to "استونی",
        "MD" to "مولداوی", "RS" to "صربستان", "SK" to "اسلواکی", "CY" to "قبرس"
    )

    fun cancel() {
        cancelled.set(true)
    }

    suspend fun fetchUserIpInfo(isFa: Boolean): UserIpInfo = withContext(Dispatchers.IO) {
        val geo = fetchClientGeoInfo()
        if (geo == null || geo.ip.isBlank()) {
            UserIpInfo(
                isLoading = false,
                error = if (isFa) "خطا در دریافت آی‌پی؛ اتصال اینترنت را بررسی کنید" else "Failed to detect IP; check connection"
            )
        } else {
            val localizedCountry = resolveCountryName(geo.countryCode, geo.countryNameEn, isFa)
            UserIpInfo(
                ip = geo.ip,
                countryCode = geo.countryCode,
                countryName = localizedCountry,
                city = geo.city,
                isp = geo.isp,
                flagEmoji = countryCodeToFlag(geo.countryCode),
                isLoading = false,
                error = null
            )
        }
    }

    suspend fun runCustomPing(
        hostInput: String,
        isVpnActive: Boolean,
        isFa: Boolean,
        onUpdate: (SpeedTestState) -> Unit
    ) = withContext(Dispatchers.IO) {
        cancelled.set(false)
        val cleanHost = hostInput.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
            .ifEmpty { "8.8.8.8" }

        onUpdate(
            SpeedTestState(
                isRunning = true,
                activePhase = SpeedTestPhase.PING,
                activeServerName = cleanHost,
                stageLabel = if (isFa) "در حال اندازه‌گیری پینگ (کمترین، میانگین، بیشترین) برای $cleanHost..." else "Measuring Ping (Min/Avg/Max) for $cleanHost...",
                progress = 0.08f,
                isVpnActive = isVpnActive
            )
        )

        val stats = measureRealPingAndJitter(
            host = cleanHost,
            probes = 10,
            isVpnActive = isVpnActive
        ) { idx, cur ->
            onUpdate(
                SpeedTestState(
                    isRunning = true,
                    activePhase = SpeedTestPhase.PING,
                    activeServerName = cleanHost,
                    stageLabel = if (isFa) "پینگ واقعی $cleanHost ($idx/10)" else "Real ping $cleanHost ($idx/10)",
                    progress = idx / 10f,
                    pingMs = cur.avgMs,
                    pingMinMs = cur.minMs,
                    pingMaxMs = cur.maxMs,
                    jitterMs = cur.jitterMs,
                    packetLossPercent = cur.lossPercent,
                    isVpnActive = isVpnActive
                )
            )
        }

        onUpdate(
            SpeedTestState(
                isRunning = false,
                activePhase = SpeedTestPhase.DONE,
                activeServerName = cleanHost,
                stageLabel = if (isFa) "تست پینگ واقعی $cleanHost کامل شد" else "Real ping to $cleanHost completed",
                progress = 1f,
                pingMs = stats.avgMs,
                pingMinMs = stats.minMs,
                pingMaxMs = stats.maxMs,
                jitterMs = stats.jitterMs,
                packetLossPercent = stats.lossPercent,
                isVpnActive = isVpnActive,
                errorMessage = if (stats.lossPercent >= 100.0) {
                    if (isFa) "پاسخی از $cleanHost دریافت نشد" else "No response from $cleanHost"
                } else null
            )
        )
    }

    suspend fun runSpeedTest(
        config: SpeedTestConfig,
        isVpnActive: Boolean,
        isFa: Boolean,
        onUpdate: (SpeedTestState) -> Unit
    ) = withContext(Dispatchers.IO) {
        cancelled.set(false)

        var currentState = SpeedTestState(
            isRunning = true,
            activePhase = SpeedTestPhase.PING,
            stageLabel = if (isFa) "شناسایی آی‌پی، لوکیشن و یافتن نزدیک‌ترین سرور..." else "Detecting IP, location & nearest server...",
            progress = 0.03f,
            isVpnActive = isVpnActive
        )
        onUpdate(currentState)

        try {
            val clientGeo = fetchClientGeoInfo()
            if (cancelled.get()) {
                onUpdate(currentState.copy(isRunning = false, activePhase = SpeedTestPhase.IDLE, stageLabel = if (isFa) "تست متوقف شد" else "Stopped"))
                return@withContext
            }

            val resolvedUserCountry = if (clientGeo != null) {
                resolveCountryName(clientGeo.countryCode, clientGeo.countryNameEn, isFa)
            } else ""
            val userFlag = if (clientGeo != null) countryCodeToFlag(clientGeo.countryCode) else ""
            val userLocStr = buildString {
                if (!clientGeo?.city.isNullOrBlank()) append(clientGeo!!.city)
                if (resolvedUserCountry.isNotBlank()) {
                    if (isNotEmpty()) append(if (isFa) "، " else ", ")
                    append(resolvedUserCountry)
                }
            }

            currentState = currentState.copy(
                userIp = clientGeo?.ip ?: "",
                userCountryCode = clientGeo?.countryCode ?: "",
                userCountryName = resolvedUserCountry,
                userCity = clientGeo?.city ?: "",
                userFlagEmoji = userFlag,
                userIsp = clientGeo?.isp ?: "",
                userLocation = userLocStr,
                progress = 0.06f
            )
            onUpdate(currentState)

            val server: TestServer = when (config.serverId) {
                AUTO_IRAN_ID -> {
                    currentState = currentState.copy(
                        stageLabel = if (isFa) "سنجش دقیق نزدیک‌ترین سرور ایران..." else "Probing nearest Iran server...",
                        progress = 0.08f
                    )
                    onUpdate(currentState)
                    findNearestServer(servers.filter { it.isIran }, clientGeo, isVpnActive)
                }
                AUTO_GLOBAL_ID -> {
                    currentState = currentState.copy(
                        stageLabel = if (isFa) "سنجش دقیق نزدیک‌ترین سرور خارجی..." else "Probing nearest Global server...",
                        progress = 0.08f
                    )
                    onUpdate(currentState)
                    findNearestServer(servers.filter { !it.isIran }, clientGeo, isVpnActive)
                }
                else -> servers.find { it.id == config.serverId } ?: servers.first()
            }

            if (cancelled.get()) {
                onUpdate(currentState.copy(isRunning = false, activePhase = SpeedTestPhase.IDLE, stageLabel = if (isFa) "تست متوقف شد" else "Stopped"))
                return@withContext
            }

            var srvName = if (isFa) server.nameFa else server.nameEn
            var srvCountry = if (isFa) server.countryFa else server.countryEn
            var srvCity = if (isFa) server.cityFa else server.cityEn
            var srvLat = server.lat
            var srvLon = server.lon

            if (server.id == "cf_global") {
                val colo = clientGeo?.cfColo
                val mapped = if (colo != null) cfColoMap[colo.uppercase()] else null
                if (mapped != null) {
                    srvCountry = if (isFa) mapped.countryFa else mapped.countryEn
                    srvCity = if (isFa) mapped.cityFa else mapped.cityEn
                    srvName = if (isFa) "کلودفلر ($srvCity - $colo)" else "Cloudflare ($srvCity - $colo)"
                    srvLat = mapped.lat
                    srvLon = mapped.lon
                } else if (!colo.isNullOrBlank()) {
                    srvName = if (isFa) "کلودفلر (نود $colo)" else "Cloudflare ($colo)"
                }
            }

            val distanceKm = if (clientGeo?.lat != null && clientGeo.lon != null) {
                haversineKm(clientGeo.lat, clientGeo.lon, srvLat, srvLon)
            } else {
                null
            }

            currentState = currentState.copy(
                activePhase = SpeedTestPhase.PING,
                activeServerName = srvName,
                serverCountry = srvCountry,
                serverCity = srvCity,
                distanceKm = distanceKm,
                stageLabel = if (isFa) "اندازه‌گیری پینگ و جیتر: $srvName..." else "Measuring Ping & Jitter: $srvName...",
                progress = 0.12f
            )
            onUpdate(currentState)

            val pingStats = measureRealPingAndJitter(
                host = server.pingHost,
                probes = 8,
                isVpnActive = isVpnActive
            ) { idx, cur ->
                currentState = currentState.copy(
                    pingMs = cur.avgMs,
                    pingMinMs = cur.minMs,
                    pingMaxMs = cur.maxMs,
                    jitterMs = cur.jitterMs,
                    packetLossPercent = cur.lossPercent,
                    progress = 0.12f + (idx / 8f) * 0.10f
                )
                onUpdate(currentState)
            }

            if (cancelled.get()) {
                onUpdate(currentState.copy(isRunning = false, activePhase = SpeedTestPhase.IDLE, stageLabel = if (isFa) "تست متوقف شد" else "Stopped"))
                return@withContext
            }

            currentState = currentState.copy(
                pingMs = pingStats.avgMs,
                pingMinMs = pingStats.minMs,
                pingMaxMs = pingStats.maxMs,
                jitterMs = pingStats.jitterMs,
                packetLossPercent = pingStats.lossPercent,
                progress = 0.22f
            )
            onUpdate(currentState)

            for (sec in 3 downTo 1) {
                if (cancelled.get()) {
                    onUpdate(currentState.copy(isRunning = false, activePhase = SpeedTestPhase.IDLE, stageLabel = if (isFa) "تست متوقف شد" else "Stopped"))
                    return@withContext
                }
                currentState = currentState.copy(
                    activePhase = SpeedTestPhase.PING,
                    stageLabel = if (isFa) {
                        "پینگ ثبت شد • شروع تست سرعت تا $sec ثانیه دیگر..."
                    } else {
                        "Ping ready • Starting speed test in ${sec}s..."
                    }
                )
                onUpdate(currentState)
                delay(1000L)
            }

            val totalBytesTarget = config.sizeMb.coerceIn(10, 200).toLong() * 1024L * 1024L
            // پشتیبانی واقعی و هم‌زمان از ۱ تا ۳۲ کانکشن موازی
            val connCount = config.connections.coerceIn(1, 32)

            if (config.mode == SpeedTestMode.DOWNLOAD || config.mode == SpeedTestMode.BOTH) {
                currentState = currentState.copy(
                    activePhase = SpeedTestPhase.DOWNLOAD,
                    stageLabel = if (isFa) "تست دانلود ($connCount کانکشن • ${config.sizeMb} مگابایت)..." else "Downloading ($connCount conns • ${config.sizeMb} MB)..."
                )
                onUpdate(currentState)

                val dlRes = runDownloadPhase(
                    server = server,
                    targetBytes = totalBytesTarget,
                    connections = connCount
                ) { fraction, liveBps, curMin, curMax ->
                    val overall = if (config.mode == SpeedTestMode.BOTH) {
                        0.24f + fraction * 0.38f
                    } else {
                        0.24f + fraction * 0.76f
                    }
                    currentState = currentState.copy(
                        activePhase = SpeedTestPhase.DOWNLOAD,
                        progress = overall.coerceIn(0f, 1f),
                        currentBytesPerSec = liveBps,
                        downloadBytesPerSec = liveBps,
                        downloadMinBps = curMin,
                        downloadMaxBps = curMax
                    )
                    onUpdate(currentState)
                }
                currentState = currentState.copy(
                    activePhase = SpeedTestPhase.DOWNLOAD,
                    downloadBytesPerSec = dlRes.avgBps,
                    downloadMinBps = dlRes.minBps,
                    downloadMaxBps = dlRes.maxBps,
                    currentBytesPerSec = dlRes.avgBps
                )
                onUpdate(currentState)
            }

            if (cancelled.get()) {
                onUpdate(currentState.copy(isRunning = false, activePhase = SpeedTestPhase.IDLE, stageLabel = if (isFa) "تست متوقف شد" else "Stopped"))
                return@withContext
            }

            if (config.mode == SpeedTestMode.UPLOAD || config.mode == SpeedTestMode.BOTH) {
                currentState = currentState.copy(
                    activePhase = SpeedTestPhase.UPLOAD,
                    stageLabel = if (isFa) "تست آپلود ($connCount کانکشن • ${config.sizeMb} مگابایت)..." else "Uploading ($connCount conns • ${config.sizeMb} MB)...",
                    currentBytesPerSec = 0L
                )
                onUpdate(currentState)

                val ulRes = runUploadPhase(
                    uploadUrl = server.uploadUrl,
                    targetBytes = totalBytesTarget,
                    connections = connCount
                ) { fraction, liveBps, curMin, curMax ->
                    val overall = if (config.mode == SpeedTestMode.BOTH) {
                        0.62f + fraction * 0.38f
                    } else {
                        0.24f + fraction * 0.76f
                    }
                    currentState = currentState.copy(
                        activePhase = SpeedTestPhase.UPLOAD,
                        progress = overall.coerceIn(0f, 1f),
                        currentBytesPerSec = liveBps,
                        uploadBytesPerSec = liveBps,
                        uploadMinBps = curMin,
                        uploadMaxBps = curMax
                    )
                    onUpdate(currentState)
                }
                currentState = currentState.copy(
                    activePhase = SpeedTestPhase.UPLOAD,
                    uploadBytesPerSec = ulRes.avgBps,
                    uploadMinBps = ulRes.minBps,
                    uploadMaxBps = ulRes.maxBps,
                    currentBytesPerSec = ulRes.avgBps
                )
                onUpdate(currentState)
            }

            onUpdate(
                currentState.copy(
                    isRunning = false,
                    activePhase = SpeedTestPhase.DONE,
                    progress = 1f,
                    currentBytesPerSec = 0L,
                    stageLabel = if (isFa) "تست روی $srvName کامل شد ($connCount کانکشن)" else "Completed on $srvName ($connCount conns)"
                )
            )
        } catch (_: CancellationException) {
            onUpdate(currentState.copy(isRunning = false, activePhase = SpeedTestPhase.IDLE, stageLabel = if (isFa) "تست متوقف شد" else "Stopped"))
        } catch (e: Exception) {
            onUpdate(
                currentState.copy(
                    isRunning = false,
                    activePhase = SpeedTestPhase.IDLE,
                    errorMessage = if (isFa) "خطا در اتصال به سرور تست. سرور دیگری را امتحان کنید." else "Connection error: ${e.message}"
                )
            )
        }
    }

    private fun resolveCountryName(code: String, fallbackEn: String, isFa: Boolean): String {
        val c = code.trim().uppercase(Locale.US)
        if (isFa) {
            faCountryNames[c]?.let { return it }
            if (c.length == 2) {
                val locName = runCatching { Locale("", c).getDisplayCountry(Locale("fa")) }.getOrDefault("")
                if (locName.isNotBlank() && !locName.equals(c, ignoreCase = true)) return locName
            }
        }
        if (fallbackEn.isNotBlank() && fallbackEn.length > 2) return fallbackEn
        if (c.length == 2) {
            val enName = runCatching { Locale("", c).getDisplayCountry(Locale.US) }.getOrDefault("")
            if (enName.isNotBlank()) return enName
        }
        return fallbackEn.ifBlank { c }
    }

    private fun countryCodeToFlag(code: String): String {
        val c = code.trim().uppercase(Locale.US)
        if (c.length != 2 || !c[0].isLetter() || !c[1].isLetter()) return "🌐"
        val first = Character.toChars(0x1F1E6 + (c[0] - 'A'))
        val second = Character.toChars(0x1F1E6 + (c[1] - 'A'))
        return String(first) + String(second)
    }

    private suspend fun findNearestServer(
        candidates: List<TestServer>,
        clientGeo: ClientGeoInfo?,
        isVpnActive: Boolean
    ): TestServer = coroutineScope {
        if (candidates.isEmpty()) return@coroutineScope servers.first()

        fun resolvedCoords(srv: TestServer): Pair<Double, Double> {
            if (srv.id == "cf_global") {
                val colo = clientGeo?.cfColo?.uppercase()
                val mapped = if (colo != null) cfColoMap[colo] else null
                if (mapped != null) return Pair(mapped.lat, mapped.lon)
            }
            return Pair(srv.lat, srv.lon)
        }

        val ordered = if (clientGeo?.lat != null && clientGeo.lon != null) {
            candidates.sortedBy { srv ->
                val (lat, lon) = resolvedCoords(srv)
                haversineKm(clientGeo.lat, clientGeo.lon, lat, lon)
            }
        } else {
            candidates
        }

        val shortlist = if (ordered.size > 4 && !ordered.first().isIran) {
            ordered.take(4)
        } else {
            ordered
        }

        val scored = mutableListOf<Pair<TestServer, Double>>()
        for (batch in shortlist.chunked(2)) {
            if (cancelled.get()) break
            val batchResults = batch.map { srv ->
                async(Dispatchers.IO) {
                    val rtt = quickAccurateMedianRttMs(srv.pingHost, isVpnActive)
                    if (rtt != null && rtt > 0.0) {
                        val distKm = if (clientGeo?.lat != null && clientGeo.lon != null) {
                            val (lat, lon) = resolvedCoords(srv)
                            haversineKm(clientGeo.lat, clientGeo.lon, lat, lon)
                        } else 0
                        val score = rtt + (distKm * 0.012)
                        Pair(srv, score)
                    } else null
                }
            }.awaitAll().filterNotNull()
            scored.addAll(batchResults)
        }

        scored.minByOrNull { it.second }?.first ?: shortlist.first()
    }

    private fun quickAccurateMedianRttMs(host: String, isVpnActive: Boolean): Double? {
        val tlsSamples = probeTlsWarmKeepAlive(host, timedProbes = 3, timeoutMs = 2200)
        if (tlsSamples.isNotEmpty()) return medianOf(tlsSamples)

        val httpSamples = probePlainWarmKeepAlive(host, timedProbes = 3, timeoutMs = 2000)
        if (httpSamples.isNotEmpty()) return medianOf(httpSamples)

        if (!isVpnActive) {
            val t = tcpConnectMs(host, 443, 1800) ?: tcpConnectMs(host, 80, 1800)
            if (t != null) return t
        }
        return null
    }

    private fun fetchClientGeoInfo(): ClientGeoInfo? {
        var ip = ""
        var isp = ""
        var city = ""
        var countryCode = ""
        var countryNameEn = ""
        var lat: Double? = null
        var lon: Double? = null
        var cfColo: String? = null

        runCatching {
            val jsonStr = httpsGetText("https://speed.cloudflare.com/meta", 2800) ?: return@runCatching
            val obj = JSONObject(jsonStr)
            ip = obj.optString("clientIp", "").trim()
            isp = obj.optString("asOrganization", "").trim()
            city = obj.optString("city", "").trim()
            val c = obj.optString("country", "").trim()
            if (c.length == 2) countryCode = c.uppercase(Locale.US) else countryNameEn = c
            lat = obj.optString("latitude", "").toDoubleOrNull()
            lon = obj.optString("longitude", "").toDoubleOrNull()
            cfColo = obj.optString("colo", "").trim().ifBlank { null }
        }

        if (ip.isBlank() || countryCode.isBlank() || city.isBlank() || lat == null) {
            runCatching {
                val jsonStr = httpsGetText("https://ipwho.is/", 3200) ?: return@runCatching
                val obj = JSONObject(jsonStr)
                if (!obj.optBoolean("success", true)) return@runCatching
                if (ip.isBlank()) ip = obj.optString("ip", "").trim()
                if (countryCode.isBlank()) countryCode = obj.optString("country_code", "").trim().uppercase(Locale.US)
                if (countryNameEn.isBlank()) countryNameEn = obj.optString("country", "").trim()
                if (city.isBlank()) city = obj.optString("city", "").trim()
                val connObj = obj.optJSONObject("connection")
                if (isp.isBlank()) {
                    isp = connObj?.optString("isp", "")?.ifBlank { connObj.optString("org", "") }?.trim() ?: ""
                }
                if (lat == null && obj.has("latitude")) lat = obj.optDouble("latitude")
                if (lon == null && obj.has("longitude")) lon = obj.optDouble("longitude")
            }
        }

        if (ip.isBlank() || cfColo == null || countryCode.isBlank()) {
            runCatching {
                val trace = httpsGetText("https://speed.cloudflare.com/cdn-cgi/trace", 2400) ?: return@runCatching
                for (line in trace.lineSequence()) {
                    when {
                        line.startsWith("ip=") && ip.isBlank() -> ip = line.substringAfter("ip=").trim()
                        line.startsWith("loc=") && countryCode.isBlank() -> countryCode = line.substringAfter("loc=").trim().uppercase(Locale.US)
                        line.startsWith("colo=") && cfColo == null -> cfColo = line.substringAfter("colo=").trim().ifBlank { null }
                    }
                }
            }
        }

        if (ip.isBlank() && countryCode.isBlank() && isp.isBlank()) return null
        return ClientGeoInfo(
            ip = ip,
            isp = isp,
            city = city,
            countryCode = countryCode,
            countryNameEn = countryNameEn,
            lat = lat,
            lon = lon,
            cfColo = cfColo
        )
    }

    private fun httpsGetText(urlStr: String, timeoutMs: Int): String? {
        var conn: HttpsURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpsURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                requestMethod = "GET"
                setRequestProperty("User-Agent", "BitRadar/2.6")
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.bufferedReader().use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            conn?.disconnect()
        }
    }

    private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Int {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2.0).pow(2.0) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2.0).pow(2.0)
        val c = 2.0 * atan2(sqrt(a), sqrt((1.0 - a).coerceAtLeast(0.0)))
        return (earthRadiusKm * c).roundToInt().coerceAtLeast(1)
    }

    private fun buildPingStats(samples: List<Double>, failures: Int, totalCount: Int): PingStatsResult {
        if (samples.isEmpty()) {
            val loss = (failures * 100.0) / totalCount.coerceAtLeast(1).toDouble()
            return PingStatsResult(0.0, 0.0, 0.0, 0.0, loss)
        }
        val avg = samples.average()
        val min = samples.minOrNull() ?: 0.0
        val max = samples.maxOrNull() ?: 0.0
        val jitter = computeStandardJitterRfc3393(samples)
        val loss = (failures * 100.0) / totalCount.coerceAtLeast(1).toDouble()
        return PingStatsResult(avg, min, max, jitter, loss)
    }

    private suspend fun measureRealPingAndJitter(
        host: String,
        probes: Int,
        isVpnActive: Boolean,
        onStep: (Int, PingStatsResult) -> Unit
    ): PingStatsResult {
        val samples = mutableListOf<Double>()
        var failures = 0

        var sslSocket = openAndWarmTlsSocket(host, 443, 2500)
        if (sslSocket != null) {
            try {
                for (i in 1..probes) {
                    if (cancelled.get()) break
                    var res = sendHeadOnConnectedSocket(sslSocket!!, host)
                    if (res == null) {
                        runCatching { sslSocket?.close() }
                        sslSocket = openWarmTlsSocket(host, 443, 2500)
                        if (sslSocket != null) {
                            res = sendHeadOnConnectedSocket(sslSocket!!, host)
                        }
                    }
                    if (res != null) {
                        samples.add(res.rttMs)
                        if (res.serverClosed) {
                            runCatching { sslSocket?.close() }
                            sslSocket = openWarmTlsSocket(host, 443, 2500)
                        }
                    } else {
                        failures++
                    }
                    onStep(i, buildPingStats(samples, failures, i))
                    delay(130L)
                }
            } finally {
                runCatching { sslSocket?.close() }
            }
            if (samples.isNotEmpty()) {
                return buildPingStats(samples, failures, samples.size + failures)
            }
            samples.clear()
            failures = 0
        }

        val warmDns = probeDnsTcpOrUdp(host, 2200)
        if (warmDns != null) {
            for (i in 1..probes) {
                if (cancelled.get()) break
                delay(130L)
                val r = probeDnsTcpOrUdp(host, 2200)
                if (r != null) samples.add(r) else failures++
                onStep(i, buildPingStats(samples, failures, i))
            }
            if (samples.isEmpty()) samples.add(warmDns)
            return buildPingStats(samples, failures, samples.size + failures)
        }

        var plainSocket = openAndWarmPlainSocket(host, 80, 2200)
        if (plainSocket != null) {
            try {
                for (i in 1..probes) {
                    if (cancelled.get()) break
                    var res = sendHeadOnConnectedSocket(plainSocket!!, host)
                    if (res == null) {
                        runCatching { plainSocket?.close() }
                        plainSocket = openPlainSocket(host, 80, 2200)
                        if (plainSocket != null) {
                            res = sendHeadOnConnectedSocket(plainSocket!!, host)
                        }
                    }
                    if (res != null) {
                        samples.add(res.rttMs)
                        if (res.serverClosed) {
                            runCatching { plainSocket?.close() }
                            plainSocket = openPlainSocket(host, 80, 2200)
                        }
                    } else {
                        failures++
                    }
                    onStep(i, buildPingStats(samples, failures, i))
                    delay(130L)
                }
            } finally {
                runCatching { plainSocket?.close() }
            }
            if (samples.isNotEmpty()) {
                return buildPingStats(samples, failures, samples.size + failures)
            }
            samples.clear()
            failures = 0
        }

        if (!isVpnActive) {
            for (i in 1..probes) {
                if (cancelled.get()) break
                val r = tcpConnectMs(host, 443, 1800) ?: tcpConnectMs(host, 80, 1800)
                if (r != null) samples.add(r) else failures++
                onStep(i, buildPingStats(samples, failures, i))
                delay(130L)
            }
        } else {
            failures = probes
        }

        return buildPingStats(samples, failures, samples.size + failures)
    }

    private fun computeStandardJitterRfc3393(samples: List<Double>): Double {
        if (samples.size < 2) return 0.0
        val diffs = ArrayList<Double>(samples.size - 1)
        for (i in 1 until samples.size) {
            diffs.add(abs(samples[i] - samples[i - 1]))
        }
        return if (diffs.size >= 5) {
            diffs.sorted().dropLast(1).average()
        } else {
            diffs.average()
        }
    }

    private fun medianOf(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val s = values.sorted()
        val mid = s.size / 2
        return if (s.size % 2 == 0) (s[mid - 1] + s[mid]) / 2.0 else s[mid]
    }

    private fun probeTlsWarmKeepAlive(host: String, timedProbes: Int, timeoutMs: Int): List<Double> {
        val list = mutableListOf<Double>()
        val s = openAndWarmTlsSocket(host, 443, timeoutMs) ?: return list
        try {
            for (i in 1..timedProbes) {
                if (cancelled.get()) break
                val res = sendHeadOnConnectedSocket(s, host) ?: break
                list.add(res.rttMs)
                if (res.serverClosed) break
            }
        } finally {
            runCatching { s.close() }
        }
        return list
    }

    private fun probePlainWarmKeepAlive(host: String, timedProbes: Int, timeoutMs: Int): List<Double> {
        val list = mutableListOf<Double>()
        val s = openAndWarmPlainSocket(host, 80, timeoutMs) ?: return list
        try {
            for (i in 1..timedProbes) {
                if (cancelled.get()) break
                val res = sendHeadOnConnectedSocket(s, host) ?: break
                list.add(res.rttMs)
                if (res.serverClosed) break
            }
        } finally {
            runCatching { s.close() }
        }
        return list
    }

    private fun openAndWarmTlsSocket(host: String, port: Int, timeoutMs: Int): SSLSocket? {
        val sock = openWarmTlsSocket(host, port, timeoutMs) ?: return null
        val warm = sendHeadOnConnectedSocket(sock, host)
        if (warm == null || warm.serverClosed) {
            runCatching { sock.close() }
            return if (warm != null) openWarmTlsSocket(host, port, timeoutMs) else null
        }
        return sock
    }

    private fun openAndWarmPlainSocket(host: String, port: Int, timeoutMs: Int): Socket? {
        val sock = openPlainSocket(host, port, timeoutMs) ?: return null
        val warm = sendHeadOnConnectedSocket(sock, host)
        if (warm == null || warm.serverClosed) {
            runCatching { sock.close() }
            return if (warm != null) openPlainSocket(host, port, timeoutMs) else null
        }
        return sock
    }

    private fun openWarmTlsSocket(host: String, port: Int, timeoutMs: Int): SSLSocket? {
        return runCatching {
            val factory = SSLSocketFactory.getDefault() as SSLSocketFactory
            val sock = factory.createSocket() as SSLSocket
            sock.soTimeout = timeoutMs
            sock.tcpNoDelay = true
            val isIp = host.all { it.isDigit() || it == '.' || it == ':' }
            if (!isIp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val params = sock.sslParameters
                params.serverNames = listOf(SNIHostName(host))
                sock.sslParameters = params
            }
            sock.connect(InetSocketAddress(host, port), timeoutMs)
            sock.startHandshake()
            sock
        }.getOrNull()
    }

    private fun openPlainSocket(host: String, port: Int, timeoutMs: Int): Socket? {
        return runCatching {
            Socket().apply {
                soTimeout = timeoutMs
                tcpNoDelay = true
                connect(InetSocketAddress(host, port), timeoutMs)
            }
        }.getOrNull()
    }

    private fun sendHeadOnConnectedSocket(socket: Socket, host: String): HeadProbeResult? {
        return runCatching {
            val req = "HEAD / HTTP/1.1\r\nHost: $host\r\nUser-Agent: BitRadar\r\nConnection: keep-alive\r\n\r\n"
                .toByteArray(Charsets.US_ASCII)
            val out = socket.getOutputStream()
            val input = socket.getInputStream()

            val startNs = System.nanoTime()
            out.write(req)
            out.flush()

            val firstByte = input.read()
            if (firstByte == -1) return null
            val endNs = System.nanoTime()

            val headerBuilder = StringBuilder(256)
            headerBuilder.append(firstByte.toChar())
            var state = if (firstByte == '\r'.code) 1 else 0
            var readLimit = 4096
            while (readLimit-- > 0) {
                val b = input.read()
                if (b == -1) break
                if (headerBuilder.length < 1024) headerBuilder.append(b.toChar())
                state = when {
                    state == 0 && b == '\r'.code -> 1
                    state == 1 && b == '\n'.code -> 2
                    state == 2 && b == '\r'.code -> 3
                    state == 3 && b == '\n'.code -> 4
                    b == '\r'.code -> 1
                    else -> 0
                }
                if (state == 4) break
            }
            val headers = headerBuilder.toString().lowercase()
            val closed = headers.contains("connection: close")
            val rtt = (endNs - startNs) / 1_000_000.0
            HeadProbeResult(rttMs = rtt, serverClosed = closed)
        }.getOrNull()
    }

    private fun probeDnsTcpOrUdp(host: String, timeoutMs: Int): Double? {
        val query = buildRandomDnsQuery()
        val tcpResult = runCatching {
            Socket().use { s ->
                s.soTimeout = timeoutMs
                s.tcpNoDelay = true
                s.connect(InetSocketAddress(host, 53), timeoutMs)
                val dos = DataOutputStream(s.getOutputStream())
                val dis = DataInputStream(s.getInputStream())
                val startNs = System.nanoTime()
                dos.writeShort(query.size)
                dos.write(query)
                dos.flush()
                val respLen = dis.readUnsignedShort()
                if (respLen <= 0) return@use null
                val endNs = System.nanoTime()
                (endNs - startNs) / 1_000_000.0
            }
        }.getOrNull()
        if (tcpResult != null) return tcpResult

        return runCatching {
            DatagramSocket().use { ds ->
                ds.soTimeout = timeoutMs
                val addr = InetAddress.getByName(host)
                val outPacket = DatagramPacket(query, query.size, addr, 53)
                val buf = ByteArray(512)
                val inPacket = DatagramPacket(buf, buf.size)
                val startNs = System.nanoTime()
                ds.send(outPacket)
                ds.receive(inPacket)
                val endNs = System.nanoTime()
                if (inPacket.length >= 12) (endNs - startNs) / 1_000_000.0 else null
            }
        }.getOrNull()
    }

    private fun buildRandomDnsQuery(): ByteArray {
        val baos = ByteArrayOutputStream()
        val txId = Random.nextInt(1, 65535)
        baos.write((txId shr 8) and 0xFF)
        baos.write(txId and 0xFF)
        baos.write(0x01)
        baos.write(0x00)
        baos.write(0x00); baos.write(0x01)
        baos.write(0x00); baos.write(0x00)
        baos.write(0x00); baos.write(0x00)
        baos.write(0x00); baos.write(0x00)

        val randLabel = "p${Random.nextInt(10000, 99999)}"
        for (label in listOf(randLabel, "dns", "google")) {
            val bytes = label.toByteArray(Charsets.US_ASCII)
            baos.write(bytes.size)
            baos.write(bytes)
        }
        baos.write(0x00)
        baos.write(0x00); baos.write(0x01)
        baos.write(0x00); baos.write(0x01)
        return baos.toByteArray()
    }

    private fun tcpConnectMs(host: String, port: Int, timeoutMs: Int): Double? {
        return runCatching {
            Socket().use { socket ->
                val startNs = System.nanoTime()
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                val endNs = System.nanoTime()
                (endNs - startNs) / 1_000_000.0
            }
        }.getOrNull()
    }

    private suspend fun runDownloadPhase(
        server: TestServer,
        targetBytes: Long,
        connections: Int,
        onProgress: (Float, Long, Long, Long) -> Unit
    ): PhaseSpeedResult = coroutineScope {
        val totalRead = AtomicLong(0L)
        val startTimeNs = System.nanoTime()
        val warmupBytes = AtomicLong(-1L)
        val warmupTimeNs = AtomicLong(-1L)
        val minLiveBps = AtomicLong(Long.MAX_VALUE)
        val maxLiveBps = AtomicLong(0L)

        // تقسیم دقیق حجم میان ۱ تا ۳۲ کانکشن واقعی هم‌زمان
        val perConnTarget = (targetBytes / connections).coerceAtLeast(256L * 1024L)
        val primaryUrl = if (server.id == "cf_global") {
            "https://speed.cloudflare.com/__down?bytes=$perConnTarget"
        } else {
            server.downloadUrl
        }
        val fallbackUrl = if (server.isIran) {
            "https://mirror.arvancloud.ir/ubuntu/ls-lR.gz"
        } else {
            "https://speed.cloudflare.com/__down?bytes=$perConnTarget"
        }

        val monitor = async(Dispatchers.IO) {
            val window = ArrayDeque<Pair<Long, Long>>()
            window.addLast(Pair(startTimeNs, 0L))
            while (isActive && !cancelled.get()) {
                delay(200L)
                val nowNs = System.nanoTime()
                val read = totalRead.get()
                val elapsedTotalNs = nowNs - startTimeNs
                if (warmupBytes.get() < 0L && elapsedTotalNs >= 400_000_000L && read > 0L) {
                    warmupBytes.set(read)
                    warmupTimeNs.set(nowNs)
                }
                window.addLast(Pair(nowNs, read))
                while (window.size > 2 && (nowNs - window.first().first) > 1_200_000_000L) {
                    window.removeFirst()
                }
                val oldest = window.first()
                val dtSec = ((nowNs - oldest.first) / 1_000_000_000.0).coerceAtLeast(0.15)
                val liveBps = ((read - oldest.second).coerceAtLeast(0L) / dtSec).toLong()

                // ثبت کمترین و بیشترین سرعت پایدار پس از عبور از ۰.۴ ثانیه گرم‌شدن اولیه
                if (elapsedTotalNs >= 400_000_000L && liveBps > 0L) {
                    var curMin = minLiveBps.get()
                    while (liveBps < curMin && !minLiveBps.compareAndSet(curMin, liveBps)) {
                        curMin = minLiveBps.get()
                    }
                    var curMax = maxLiveBps.get()
                    while (liveBps > curMax && !maxLiveBps.compareAndSet(curMax, liveBps)) {
                        curMax = maxLiveBps.get()
                    }
                }

                val reportedMin = minLiveBps.get().let { if (it == Long.MAX_VALUE) liveBps else it }
                val reportedMax = maxLiveBps.get().coerceAtLeast(liveBps)
                val frac = (read.toFloat() / targetBytes.toFloat()).coerceIn(0f, 1f)
                onProgress(frac, liveBps, reportedMin, reportedMax)
                if (read >= targetBytes) break
            }
        }

        // اجرای واقعی و هم‌زمان تمام کانکشن‌ها (۱، ۴، ۸، ۱۶ یا ۳۲ سوکت موازی)
        val workers = (0 until connections).map {
            async(Dispatchers.IO) {
                downloadWorker(primaryUrl, fallbackUrl, perConnTarget, totalRead)
            }
        }
        workers.awaitAll()
        monitor.cancel()

        val endNs = System.nanoTime()
        val finalRead = totalRead.get()
        if (finalRead == 0L && !cancelled.get()) {
            throw IllegalStateException("Download failed")
        }

        val wB = warmupBytes.get()
        val wT = warmupTimeNs.get()
        val finalAvg = if (wB > 0L && wT > 0L && (endNs - wT) >= 700_000_000L && finalRead > wB) {
            val steadySec = (endNs - wT) / 1_000_000_000.0
            ((finalRead - wB) / steadySec).toLong()
        } else {
            val elapsedSec = ((endNs - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.1)
            (finalRead / elapsedSec).toLong()
        }

        val finalMin = minLiveBps.get().let { if (it == Long.MAX_VALUE) finalAvg else minOf(it, finalAvg) }
        val finalMax = maxLiveBps.get().coerceAtLeast(finalAvg)
        onProgress(1f, finalAvg, finalMin, finalMax)
        PhaseSpeedResult(avgBps = finalAvg, minBps = finalMin, maxBps = finalMax)
    }

    private fun downloadWorker(
        primaryUrl: String,
        fallbackUrl: String,
        limitBytes: Long,
        counter: AtomicLong
    ) {
        var remaining = limitBytes
        var activeUrl = primaryUrl
        val buffer = ByteArray(32 * 1024)
        var attempts = 0

        while (remaining > 0L && !cancelled.get() && attempts < 6) {
            attempts++
            var conn: HttpsURLConnection? = null
            try {
                conn = (URL(activeUrl).openConnection() as HttpsURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 12000
                    instanceFollowRedirects = true
                    useCaches = false
                    requestMethod = "GET"
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("User-Agent", "BitRadar/2.6")
                }
                if (conn.responseCode !in 200..299) {
                    if (activeUrl != fallbackUrl) {
                        activeUrl = fallbackUrl
                        continue
                    } else {
                        break
                    }
                }
                val stream: InputStream = conn.inputStream
                while (remaining > 0L && !cancelled.get()) {
                    val toRead = minOf(buffer.size.toLong(), remaining).toInt()
                    val n = stream.read(buffer, 0, toRead)
                    if (n <= 0) break
                    remaining -= n
                    counter.addAndGet(n.toLong())
                }
                stream.close()
            } catch (_: Exception) {
                if (activeUrl != fallbackUrl) {
                    activeUrl = fallbackUrl
                } else {
                    break
                }
            } finally {
                conn?.disconnect()
            }
        }
    }

    private suspend fun runUploadPhase(
        uploadUrl: String,
        targetBytes: Long,
        connections: Int,
        onProgress: (Float, Long, Long, Long) -> Unit
    ): PhaseSpeedResult = coroutineScope {
        val totalSent = AtomicLong(0L)
        val startTimeNs = System.nanoTime()
        val warmupBytes = AtomicLong(-1L)
        val warmupTimeNs = AtomicLong(-1L)
        val minLiveBps = AtomicLong(Long.MAX_VALUE)
        val maxLiveBps = AtomicLong(0L)
        val perConnTarget = (targetBytes / connections).coerceAtLeast(256L * 1024L)

        val monitor = async(Dispatchers.IO) {
            val window = ArrayDeque<Pair<Long, Long>>()
            window.addLast(Pair(startTimeNs, 0L))
            while (isActive && !cancelled.get()) {
                delay(200L)
                val nowNs = System.nanoTime()
                val sent = totalSent.get()
                val elapsedTotalNs = nowNs - startTimeNs
                if (warmupBytes.get() < 0L && elapsedTotalNs >= 400_000_000L && sent > 0L) {
                    warmupBytes.set(sent)
                    warmupTimeNs.set(nowNs)
                }
                window.addLast(Pair(nowNs, sent))
                while (window.size > 2 && (nowNs - window.first().first) > 1_200_000_000L) {
                    window.removeFirst()
                }
                val oldest = window.first()
                val dtSec = ((nowNs - oldest.first) / 1_000_000_000.0).coerceAtLeast(0.15)
                val liveBps = ((sent - oldest.second).coerceAtLeast(0L) / dtSec).toLong()

                if (elapsedTotalNs >= 400_000_000L && liveBps > 0L) {
                    var curMin = minLiveBps.get()
                    while (liveBps < curMin && !minLiveBps.compareAndSet(curMin, liveBps)) {
                        curMin = minLiveBps.get()
                    }
                    var curMax = maxLiveBps.get()
                    while (liveBps > curMax && !maxLiveBps.compareAndSet(curMax, liveBps)) {
                        curMax = maxLiveBps.get()
                    }
                }

                val reportedMin = minLiveBps.get().let { if (it == Long.MAX_VALUE) liveBps else it }
                val reportedMax = maxLiveBps.get().coerceAtLeast(liveBps)
                val frac = (sent.toFloat() / targetBytes.toFloat()).coerceIn(0f, 1f)
                onProgress(frac, liveBps, reportedMin, reportedMax)
                if (sent >= targetBytes) break
            }
        }

        val workers = (0 until connections).map {
            async(Dispatchers.IO) {
                uploadWorker(uploadUrl, perConnTarget, totalSent)
            }
        }
        workers.awaitAll()
        monitor.cancel()

        val endNs = System.nanoTime()
        val finalSent = totalSent.get()
        if (finalSent == 0L && !cancelled.get()) {
            throw IllegalStateException("Upload failed")
        }

        val wB = warmupBytes.get()
        val wT = warmupTimeNs.get()
        val finalAvg = if (wB > 0L && wT > 0L && (endNs - wT) >= 700_000_000L && finalSent > wB) {
            val steadySec = (endNs - wT) / 1_000_000_000.0
            ((finalSent - wB) / steadySec).toLong()
        } else {
            val elapsedSec = ((endNs - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.1)
            (finalSent / elapsedSec).toLong()
        }

        val finalMin = minLiveBps.get().let { if (it == Long.MAX_VALUE) finalAvg else minOf(it, finalAvg) }
        val finalMax = maxLiveBps.get().coerceAtLeast(finalAvg)
        onProgress(1f, finalAvg, finalMin, finalMax)
        PhaseSpeedResult(avgBps = finalAvg, minBps = finalMin, maxBps = finalMax)
    }

    private fun uploadWorker(
        uploadUrl: String,
        limitBytes: Long,
        counter: AtomicLong
    ) {
        var chunkSize = 256L * 1024L
        val buffer = ByteArray(16 * 1024) { 0x5A }
        var remaining = limitBytes
        var consecutiveErrors = 0

        while (remaining > 0L && !cancelled.get() && consecutiveErrors < 3) {
            val partBytes = minOf(remaining, chunkSize)
            val chunkStartNs = System.nanoTime()
            var conn: HttpsURLConnection? = null
            try {
                conn = (URL(uploadUrl).openConnection() as HttpsURLConnection).apply {
                    connectTimeout = 8000
                    readTimeout = 15000
                    doOutput = true
                    useCaches = false
                    requestMethod = "POST"
                    setFixedLengthStreamingMode(partBytes)
                    setRequestProperty("Content-Type", "application/octet-stream")
                    setRequestProperty("User-Agent", "BitRadar/2.6")
                }
                conn.outputStream.use { os ->
                    var partLeft = partBytes
                    while (partLeft > 0L && !cancelled.get()) {
                        val toWrite = minOf(buffer.size.toLong(), partLeft).toInt()
                        os.write(buffer, 0, toWrite)
                        partLeft -= toWrite
                        remaining -= toWrite
                        counter.addAndGet(toWrite.toLong())
                    }
                    os.flush()
                }
                val code = conn.responseCode
                runCatching { conn.inputStream.use { it.readBytes() } }
                if (code in 200..299) {
                    consecutiveErrors = 0
                    val chunkSec = (System.nanoTime() - chunkStartNs) / 1_000_000_000.0
                    if (chunkSec < 0.6 && chunkSize < 1024L * 1024L) {
                        chunkSize = (chunkSize * 2L).coerceAtMost(1024L * 1024L)
                    }
                } else {
                    consecutiveErrors++
                }
            } catch (_: Exception) {
                consecutiveErrors++
                chunkSize = (chunkSize / 2L).coerceAtLeast(128L * 1024L)
            } finally {
                conn?.disconnect()
            }
        }
    }

    companion object {
        const val AUTO_IRAN_ID = "auto_iran"
        const val AUTO_GLOBAL_ID = "auto_global"
    }
}
