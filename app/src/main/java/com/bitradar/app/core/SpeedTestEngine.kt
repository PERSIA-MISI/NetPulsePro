package com.bitradar.app.core

import android.os.Build
import com.bitradar.app.data.SpeedTestConfig
import com.bitradar.app.data.SpeedTestMode
import com.bitradar.app.data.SpeedTestState
import com.bitradar.app.data.TestServer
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
    val isp: String,
    val city: String,
    val country: String,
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

class SpeedTestEngine {

    private val cancelled = AtomicBoolean(false)

    val servers: List<TestServer> = listOf(
        // سرورهای داخلی ایران با مختصات دقیق دیتاسنتر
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
        // سرورهای خارجی با مختصات دقیق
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
        )
    )

    private val cfColoMap: Map<String, ColoLocation> = mapOf(
        "FRA" to ColoLocation("فرانکفورت", "Frankfurt", "آلمان", "Germany", 50.1109, 8.6821),
        "AMS" to ColoLocation("آمستردام", "Amsterdam", "هلند", "Netherlands", 52.3676, 4.9041),
        "DXB" to ColoLocation("دبی", "Dubai", "امارات", "UAE", 25.2048, 55.2708),
        "IST" to ColoLocation("استانبول", "Istanbul", "ترکیه", "Turkey", 41.0082, 28.9784),
        "DOH" to ColoLocation("دوحه", "Doha", "قطر", "Qatar", 25.2854, 51.5310),
        "MCT" to ColoLocation("مسقط", "Muscat", "عمان", "Oman", 23.5880, 58.3829),
        "BAH" to ColoLocation("منامه", "Manama", "بحرین", "Bahrain", 26.2285, 50.5860),
        "KWI" to ColoLocation("کویت", "Kuwait City", "کویت", "Kuwait", 29.3759, 47.9774),
        "LHR" to ColoLocation("لندن", "London", "انگلستان", "United Kingdom", 51.5074, -0.1278),
        "CDG" to ColoLocation("پاریس", "Paris", "فرانسه", "France", 48.8566, 2.3522),
        "VIE" to ColoLocation("وین", "Vienna", "اتریش", "Austria", 48.2082, 16.3738),
        "ZRH" to ColoLocation("زوریخ", "Zurich", "سوئیس", "Switzerland", 47.3769, 8.5417),
        "MXP" to ColoLocation("میلان", "Milan", "ایتالیا", "Italy", 45.4642, 9.1900),
        "SOF" to ColoLocation("صوفیه", "Sofia", "بلغارستان", "Bulgaria", 42.6977, 23.3219),
        "HEL" to ColoLocation("هلسینکی", "Helsinki", "فنلاند", "Finland", 60.1699, 24.9384),
        "ARN" to ColoLocation("استکهلم", "Stockholm", "سوئد", "Sweden", 59.3293, 18.0686),
        "WAW" to ColoLocation("ورشو", "Warsaw", "لهستان", "Poland", 52.2297, 21.0122),
        "SIN" to ColoLocation("سنگاپور", "Singapore", "سنگاپور", "Singapore", 1.3521, 103.8198),
        "IAD" to ColoLocation("اشبرن", "Ashburn", "آمریکا", "United States", 39.0438, -77.4874),
        "EWR" to ColoLocation("نیویورک", "Newark", "آمریکا", "United States", 40.7357, -74.1724),
        "LAX" to ColoLocation("لس‌آنجلس", "Los Angeles", "آمریکا", "United States", 34.0522, -118.2437),
        "TBS" to ColoLocation("تفلیس", "Tbilisi", "گرجستان", "Georgia", 41.7151, 44.8271),
        "EVN" to ColoLocation("ایروان", "Yerevan", "ارمنستان", "Armenia", 40.1872, 44.5152),
        "GYD" to ColoLocation("باکو", "Baku", "آذربایجان", "Azerbaijan", 40.4093, 49.8671),
        "BOM" to ColoLocation("بمبئی", "Mumbai", "هند", "India", 19.0760, 72.8777),
        "NRT" to ColoLocation("توکیو", "Tokyo", "ژاپن", "Japan", 35.6762, 139.6503)
    )

    fun cancel() {
        cancelled.set(true)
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
                activeServerName = cleanHost,
                stageLabel = if (isFa) "در حال اندازه‌گیری پینگ واقعی ($cleanHost)..." else "Measuring real RTT ($cleanHost)...",
                progress = 0.08f,
                isVpnActive = isVpnActive
            )
        )

        val (avgPing, jitter, loss) = measureRealPingAndJitter(
            host = cleanHost,
            probes = 8,
            isVpnActive = isVpnActive
        ) { idx, p, j, l ->
            onUpdate(
                SpeedTestState(
                    isRunning = true,
                    activeServerName = cleanHost,
                    stageLabel = if (isFa) "پینگ واقعی $cleanHost ($idx/8)" else "Real ping $cleanHost ($idx/8)",
                    progress = idx / 8f,
                    pingMs = p,
                    jitterMs = j,
                    packetLossPercent = l,
                    isVpnActive = isVpnActive
                )
            )
        }

        onUpdate(
            SpeedTestState(
                isRunning = false,
                activeServerName = cleanHost,
                stageLabel = if (isFa) "تست پینگ واقعی $cleanHost کامل شد" else "Real ping to $cleanHost completed",
                progress = 1f,
                pingMs = avgPing,
                jitterMs = jitter,
                packetLossPercent = loss,
                isVpnActive = isVpnActive,
                errorMessage = if (loss >= 100.0) {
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
            stageLabel = if (isFa) "شناسایی ISP و یافتن بهترین سرور..." else "Detecting ISP & best server...",
            progress = 0.03f,
            isVpnActive = isVpnActive
        )
        onUpdate(currentState)

        try {
            // استعلام موازی موقعیت جغرافیایی ISP کاربر همزمان با انتخاب نزدیک ترین سرور
            val (clientGeo, server) = coroutineScope {
                val geoJob = async(Dispatchers.IO) { fetchClientGeoInfo() }
                val srvJob = async(Dispatchers.IO) {
                    when (config.serverId) {
                        AUTO_IRAN_ID -> findNearestServer(servers.filter { it.isIran }, isVpnActive)
                        AUTO_GLOBAL_ID -> findNearestServer(servers.filter { !it.isIran }, isVpnActive)
                        else -> servers.find { it.id == config.serverId } ?: servers.first()
                    }
                }
                Pair(geoJob.await(), srvJob.await())
            }

            if (cancelled.get()) {
                onUpdate(currentState.copy(isRunning = false, stageLabel = if (isFa) "تست متوقف شد" else "Stopped"))
                return@withContext
            }

            // تشخیص دقیق شهر و کشور سرور کلودفلر بر اساس کد فرودگاهی POP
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

            val userLocStr = buildString {
                if (!clientGeo?.city.isNullOrBlank()) append(clientGeo!!.city)
                if (!clientGeo?.country.isNullOrBlank()) {
                    if (isNotEmpty()) append("، ")
                    append(clientGeo!!.country)
                }
            }

            currentState = currentState.copy(
                activeServerName = srvName,
                serverCountry = srvCountry,
                serverCity = srvCity,
                userIsp = clientGeo?.isp ?: "",
                userLocation = userLocStr,
                distanceKm = distanceKm,
                stageLabel = if (isFa) "پینگ واقعی سرور: $srvName..." else "Measuring real ping: $srvName...",
                progress = 0.12f
            )
            onUpdate(currentState)

            val (pingMs, jitterMs, lossPct) = measureRealPingAndJitter(
                host = server.pingHost,
                probes = 6,
                isVpnActive = isVpnActive
            ) { idx, p, j, l ->
                currentState = currentState.copy(
                    pingMs = p,
                    jitterMs = j,
                    packetLossPercent = l,
                    progress = 0.12f + (idx / 6f) * 0.10f
                )
                onUpdate(currentState)
            }

            if (cancelled.get()) {
                onUpdate(currentState.copy(isRunning = false, stageLabel = if (isFa) "تست متوقف شد" else "Stopped"))
                return@withContext
            }

            currentState = currentState.copy(
                pingMs = pingMs,
                jitterMs = jitterMs,
                packetLossPercent = lossPct
            )

            val totalBytesTarget = config.sizeMb.coerceIn(10, 200).toLong() * 1024L * 1024L
            val connCount = config.connections.coerceIn(1, 8)

            // مرحله تست دانلود
            if (config.mode == SpeedTestMode.DOWNLOAD || config.mode == SpeedTestMode.BOTH) {
                currentState = currentState.copy(
                    stageLabel = if (isFa) "تست دانلود از $srvName (${config.sizeMb} مگابایت)..." else "Downloading from $srvName (${config.sizeMb} MB)..."
                )
                onUpdate(currentState)

                val dlSpeed = runDownloadPhase(
                    server = server,
                    targetBytes = totalBytesTarget,
                    connections = connCount
                ) { fraction, liveBps ->
                    val overall = if (config.mode == SpeedTestMode.BOTH) {
                        0.22f + fraction * 0.39f
                    } else {
                        0.22f + fraction * 0.78f
                    }
                    currentState = currentState.copy(
                        progress = overall.coerceIn(0f, 1f),
                        currentBytesPerSec = liveBps,
                        downloadBytesPerSec = liveBps
                    )
                    onUpdate(currentState)
                }
                currentState = currentState.copy(downloadBytesPerSec = dlSpeed)
            }

            if (cancelled.get()) {
                onUpdate(currentState.copy(isRunning = false, stageLabel = if (isFa) "تست متوقف شد" else "Stopped"))
                return@withContext
            }

            // مرحله تست آپلود
            if (config.mode == SpeedTestMode.UPLOAD || config.mode == SpeedTestMode.BOTH) {
                currentState = currentState.copy(
                    stageLabel = if (isFa) "تست آپلود (${config.sizeMb} مگابایت)..." else "Testing Upload (${config.sizeMb} MB)..."
                )
                onUpdate(currentState)

                val ulSpeed = runUploadPhase(
                    uploadUrl = server.uploadUrl,
                    targetBytes = totalBytesTarget,
                    connections = connCount
                ) { fraction, liveBps ->
                    val overall = if (config.mode == SpeedTestMode.BOTH) {
                        0.61f + fraction * 0.39f
                    } else {
                        0.22f + fraction * 0.78f
                    }
                    currentState = currentState.copy(
                        progress = overall.coerceIn(0f, 1f),
                        currentBytesPerSec = liveBps,
                        uploadBytesPerSec = liveBps
                    )
                    onUpdate(currentState)
                }
                currentState = currentState.copy(uploadBytesPerSec = ulSpeed)
            }

            onUpdate(
                currentState.copy(
                    isRunning = false,
                    progress = 1f,
                    currentBytesPerSec = 0L,
                    stageLabel = if (isFa) "تست روی $srvName کامل شد" else "Completed on $srvName"
                )
            )
        } catch (_: CancellationException) {
            onUpdate(currentState.copy(isRunning = false, stageLabel = if (isFa) "تست متوقف شد" else "Stopped"))
        } catch (e: Exception) {
            onUpdate(
                currentState.copy(
                    isRunning = false,
                    errorMessage = if (isFa) "خطا در اتصال به سرور تست. سرور دیگری را امتحان کنید." else "Connection error: ${e.message}"
                )
            )
        }
    }

    private fun fetchClientGeoInfo(): ClientGeoInfo? {
        // ۱- استعلام سریع از کلودفلر متا (هم ISP، هم مختصات و هم کد نود کلودفلر را یکجا می دهد)
        val cfMeta = runCatching {
            val jsonStr = httpsGetText("https://speed.cloudflare.com/meta", 3500) ?: return@runCatching null
            val obj = JSONObject(jsonStr)
            val isp = obj.optString("asOrganization", "")
            val city = obj.optString("city", "")
            val country = obj.optString("country", "")
            val lat = obj.optString("latitude", "").toDoubleOrNull()
            val lon = obj.optString("longitude", "").toDoubleOrNull()
            val colo = obj.optString("colo", "").ifBlank { null }
            if (isp.isNotBlank() || lat != null) {
                ClientGeoInfo(isp = isp, city = city, country = country, lat = lat, lon = lon, cfColo = colo)
            } else null
        }.getOrNull()
        if (cfMeta != null && cfMeta.lat != null && cfMeta.lon != null) {
            return cfMeta
        }

        // ۲- پشتیبان ipwho.is برای مختصات و نام ISP
        val ipWho = runCatching {
            val jsonStr = httpsGetText("https://ipwho.is/", 3500) ?: return@runCatching null
            val obj = JSONObject(jsonStr)
            if (!obj.optBoolean("success", true)) return@runCatching null
            val connObj = obj.optJSONObject("connection")
            val isp = connObj?.optString("isp", "")?.ifBlank { connObj.optString("org", "") } ?: ""
            val city = obj.optString("city", "")
            val country = obj.optString("country", "")
            val lat = if (obj.has("latitude")) obj.optDouble("latitude") else null
            val lon = if (obj.has("longitude")) obj.optDouble("longitude") else null
            ClientGeoInfo(isp = isp, city = city, country = country, lat = lat, lon = lon, cfColo = cfMeta?.cfColo)
        }.getOrNull()

        return ipWho ?: cfMeta
    }

    private fun httpsGetText(urlStr: String, timeoutMs: Int): String? {
        var conn: HttpsURLConnection? = null
        return try {
            conn = (URL(urlStr).openConnection() as HttpsURLConnection).apply {
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                requestMethod = "GET"
                setRequestProperty("User-Agent", "BitRadar/1.2")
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

    private suspend fun findNearestServer(
        candidates: List<TestServer>,
        isVpnActive: Boolean
    ): TestServer = coroutineScope {
        if (candidates.isEmpty()) return@coroutineScope servers.first()
        val results = candidates.map { srv ->
            async(Dispatchers.IO) {
                val rtt = quickRealRttMs(srv.pingHost, isVpnActive)
                Pair(srv, rtt)
            }
        }.awaitAll()

        val best = results
            .filter { it.second != null && it.second!! > 0.0 }
            .minByOrNull { it.second!! }

        best?.first ?: candidates.first()
    }

    private fun quickRealRttMs(host: String, isVpnActive: Boolean): Double? {
        val tlsSamples = probeTlsKeepAliveHead(host, probes = 2)
        if (tlsSamples.isNotEmpty()) return tlsSamples.average()
        val httpSamples = probePlainHttpHead(host, probes = 2)
        if (httpSamples.isNotEmpty()) return httpSamples.average()
        if (!isVpnActive) {
            return tcpConnectMs(host, 443, 1800) ?: tcpConnectMs(host, 80, 1800)
        }
        return null
    }

    private suspend fun measureRealPingAndJitter(
        host: String,
        probes: Int,
        isVpnActive: Boolean,
        onStep: (Int, Double, Double, Double) -> Unit
    ): Triple<Double, Double, Double> {
        val samples = mutableListOf<Double>()
        var failures = 0

        var sslSocket = openWarmTlsSocket(host, 443, 2500)
        if (sslSocket != null) {
            try {
                for (i in 1..probes) {
                    if (cancelled.get()) break
                    var rtt = sendHeadOnConnectedSocket(sslSocket!!, host)
                    if (rtt == null) {
                        runCatching { sslSocket?.close() }
                        sslSocket = openWarmTlsSocket(host, 443, 2500)
                        if (sslSocket != null) {
                            rtt = sendHeadOnConnectedSocket(sslSocket!!, host)
                        }
                    }
                    if (rtt != null) samples.add(rtt) else failures++
                    val avg = if (samples.isEmpty()) 0.0 else samples.average()
                    val jitter = computeJitter(samples)
                    val loss = (failures * 100.0) / i.toDouble()
                    onStep(i, avg, jitter, loss)
                    delay(120L)
                }
            } finally {
                runCatching { sslSocket?.close() }
            }
            if (samples.isNotEmpty()) {
                val total = (samples.size + failures).coerceAtLeast(1)
                return Triple(samples.average(), computeJitter(samples), (failures * 100.0) / total.toDouble())
            }
            samples.clear()
            failures = 0
        }

        val dnsTest = probeDnsTcpOrUdp(host, 2200)
        if (dnsTest != null) {
            samples.add(dnsTest)
            onStep(1, dnsTest, 0.0, 0.0)
            for (i in 2..probes) {
                if (cancelled.get()) break
                delay(120L)
                val r = probeDnsTcpOrUdp(host, 2200)
                if (r != null) samples.add(r) else failures++
                val avg = if (samples.isEmpty()) 0.0 else samples.average()
                val jitter = computeJitter(samples)
                val loss = (failures * 100.0) / i.toDouble()
                onStep(i, avg, jitter, loss)
            }
            val total = (samples.size + failures).coerceAtLeast(1)
            return Triple(samples.average(), computeJitter(samples), (failures * 100.0) / total.toDouble())
        }

        var plainSocket = openPlainSocket(host, 80, 2200)
        if (plainSocket != null) {
            try {
                for (i in 1..probes) {
                    if (cancelled.get()) break
                    var rtt = sendHeadOnConnectedSocket(plainSocket!!, host)
                    if (rtt == null) {
                        runCatching { plainSocket?.close() }
                        plainSocket = openPlainSocket(host, 80, 2200)
                        if (plainSocket != null) {
                            rtt = sendHeadOnConnectedSocket(plainSocket!!, host)
                        }
                    }
                    if (rtt != null) samples.add(rtt) else failures++
                    val avg = if (samples.isEmpty()) 0.0 else samples.average()
                    val jitter = computeJitter(samples)
                    val loss = (failures * 100.0) / i.toDouble()
                    onStep(i, avg, jitter, loss)
                    delay(120L)
                }
            } finally {
                runCatching { plainSocket?.close() }
            }
            if (samples.isNotEmpty()) {
                val total = (samples.size + failures).coerceAtLeast(1)
                return Triple(samples.average(), computeJitter(samples), (failures * 100.0) / total.toDouble())
            }
            samples.clear()
            failures = 0
        }

        if (!isVpnActive) {
            for (i in 1..probes) {
                if (cancelled.get()) break
                val r = tcpConnectMs(host, 443, 1800) ?: tcpConnectMs(host, 80, 1800)
                if (r != null) samples.add(r) else failures++
                val avg = if (samples.isEmpty()) 0.0 else samples.average()
                val jitter = computeJitter(samples)
                val loss = (failures * 100.0) / i.toDouble()
                onStep(i, avg, jitter, loss)
                delay(120L)
            }
        } else {
            failures = probes
        }

        val finalAvg = if (samples.isEmpty()) 0.0 else samples.average()
        val total = (samples.size + failures).coerceAtLeast(1)
        return Triple(finalAvg, computeJitter(samples), (failures * 100.0) / total.toDouble())
    }

    private fun probeTlsKeepAliveHead(host: String, probes: Int): List<Double> {
        val list = mutableListOf<Double>()
        val s = openWarmTlsSocket(host, 443, 2200) ?: return list
        try {
            for (i in 1..probes) {
                if (cancelled.get()) break
                val rtt = sendHeadOnConnectedSocket(s, host) ?: break
                list.add(rtt)
            }
        } finally {
            runCatching { s.close() }
        }
        return list
    }

    private fun probePlainHttpHead(host: String, probes: Int): List<Double> {
        val list = mutableListOf<Double>()
        val s = openPlainSocket(host, 80, 2000) ?: return list
        try {
            for (i in 1..probes) {
                if (cancelled.get()) break
                val rtt = sendHeadOnConnectedSocket(s, host) ?: break
                list.add(rtt)
            }
        } finally {
            runCatching { s.close() }
        }
        return list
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

    private fun sendHeadOnConnectedSocket(socket: Socket, host: String): Double? {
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

            var state = if (firstByte == '\r'.code) 1 else 0
            var readLimit = 4096
            while (readLimit-- > 0) {
                val b = input.read()
                if (b == -1) break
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
            (endNs - startNs) / 1_000_000.0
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

    private fun computeJitter(samples: List<Double>): Double {
        if (samples.size < 2) return 0.0
        var sumDiff = 0.0
        for (i in 1 until samples.size) {
            sumDiff += abs(samples[i] - samples[i - 1])
        }
        return sumDiff / (samples.size - 1)
    }

    private suspend fun runDownloadPhase(
        server: TestServer,
        targetBytes: Long,
        connections: Int,
        onProgress: (Float, Long) -> Unit
    ): Long = coroutineScope {
        val totalRead = AtomicLong(0L)
        val startTimeNs = System.nanoTime()
        val perConnTarget = (targetBytes / connections).coerceAtLeast(1024L * 1024L)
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
            while (isActive && !cancelled.get()) {
                val read = totalRead.get()
                val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.1)
                val bps = (read / elapsedSec).toLong()
                val frac = (read.toFloat() / targetBytes.toFloat()).coerceIn(0f, 1f)
                onProgress(frac, bps)
                if (read >= targetBytes) break
                delay(250L)
            }
        }

        val workers = (0 until connections).map {
            async(Dispatchers.IO) {
                downloadWorker(primaryUrl, fallbackUrl, perConnTarget, totalRead)
            }
        }
        workers.awaitAll()
        monitor.cancel()

        val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.1)
        val finalRead = totalRead.get()
        if (finalRead == 0L && !cancelled.get()) {
            throw IllegalStateException("Download failed")
        }
        val finalBps = (finalRead / elapsedSec).toLong()
        onProgress(1f, finalBps)
        finalBps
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
                    useCaches = false
                    requestMethod = "GET"
                    setRequestProperty("Cache-Control", "no-cache")
                    setRequestProperty("User-Agent", "BitRadar/1.2")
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
        onProgress: (Float, Long) -> Unit
    ): Long = coroutineScope {
        val totalSent = AtomicLong(0L)
        val startTimeNs = System.nanoTime()
        val perConnTarget = (targetBytes / connections).coerceAtLeast(1024L * 1024L)

        val monitor = async(Dispatchers.IO) {
            while (isActive && !cancelled.get()) {
                val sent = totalSent.get()
                val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.1)
                val bps = (sent / elapsedSec).toLong()
                val frac = (sent.toFloat() / targetBytes.toFloat()).coerceIn(0f, 1f)
                onProgress(frac, bps)
                if (sent >= targetBytes) break
                delay(250L)
            }
        }

        val workers = (0 until connections).map {
            async(Dispatchers.IO) {
                uploadWorker(uploadUrl, perConnTarget, totalSent)
            }
        }
        workers.awaitAll()
        monitor.cancel()

        val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0).coerceAtLeast(0.1)
        val finalSent = totalSent.get()
        if (finalSent == 0L && !cancelled.get()) {
            throw IllegalStateException("Upload failed")
        }
        val finalBps = (finalSent / elapsedSec).toLong()
        onProgress(1f, finalBps)
        finalBps
    }

    private fun uploadWorker(
        uploadUrl: String,
        limitBytes: Long,
        counter: AtomicLong
    ) {
        val chunkSize = 2 * 1024 * 1024L
        val buffer = ByteArray(32 * 1024) { 0x5A }
        var remaining = limitBytes

        while (remaining > 0L && !cancelled.get()) {
            val partBytes = minOf(remaining, chunkSize)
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
                    setRequestProperty("User-Agent", "BitRadar/1.2")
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
                runCatching { conn.inputStream.use { it.readBytes() } }
            } catch (_: Exception) {
                break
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
