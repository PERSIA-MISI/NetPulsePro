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
import kotlin.random.Random

class SpeedTestEngine {

    private val cancelled = AtomicBoolean(false)

    val servers: List<TestServer> = listOf(
        // سرورهای داخلی ایران
        TestServer(
            id = "ir_arvan",
            nameFa = "ایران - ابر آروان",
            nameEn = "Iran - ArvanCloud",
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
            isIran = true,
            pingHost = "ir.archive.ubuntu.com",
            pingPort = 443,
            downloadUrl = "https://ir.archive.ubuntu.com/ubuntu/ls-lR.gz",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        // سرورهای خارجی متنوع در اروپا، آمریکا، آسیا و شبکه جهانی
        TestServer(
            id = "cf_global",
            nameFa = "خارج - کلودفلر جهانی",
            nameEn = "Global - Cloudflare Edge",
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
            isIran = false,
            pingHost = "sin-speed.hetzner.com",
            pingPort = 443,
            downloadUrl = "https://sin-speed.hetzner.com/100MB.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        )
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
            stageLabel = if (isFa) "در حال آماده‌سازی تست..." else "Preparing speed test...",
            progress = 0.03f,
            isVpnActive = isVpnActive
        )
        onUpdate(currentState)

        try {
            // انتخاب خودکار نزدیک ترین سرور در حالت Auto Iran یا Auto Global
            val server: TestServer = when (config.serverId) {
                AUTO_IRAN_ID -> {
                    currentState = currentState.copy(
                        stageLabel = if (isFa) "در حال یافتن نزدیک‌ترین سرور داخل ایران..." else "Finding nearest Iran server...",
                        progress = 0.06f
                    )
                    onUpdate(currentState)
                    findNearestServer(servers.filter { it.isIran }, isVpnActive)
                }
                AUTO_GLOBAL_ID -> {
                    currentState = currentState.copy(
                        stageLabel = if (isFa) "در حال یافتن نزدیک‌ترین سرور خارج از ایران..." else "Finding nearest Global server...",
                        progress = 0.06f
                    )
                    onUpdate(currentState)
                    findNearestServer(servers.filter { !it.isIran }, isVpnActive)
                }
                else -> servers.find { it.id == config.serverId } ?: servers.first()
            }

            if (cancelled.get()) {
                onUpdate(currentState.copy(isRunning = false, stageLabel = if (isFa) "تست متوقف شد" else "Stopped"))
                return@withContext
            }

            val srvName = if (isFa) server.nameFa else server.nameEn
            currentState = currentState.copy(
                activeServerName = srvName,
                stageLabel = if (isFa) "پینگ واقعی سرور: $srvName..." else "Measuring real ping: $srvName...",
                progress = 0.10f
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
                    progress = 0.10f + (idx / 6f) * 0.10f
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
                        0.20f + fraction * 0.40f
                    } else {
                        0.20f + fraction * 0.80f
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
                        0.60f + fraction * 0.40f
                    } else {
                        0.20f + fraction * 0.80f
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

    /**
     * سنجش همزمان پینگ واقعی تمام سرورهای گروه و انتخاب نزدیک ترین و سریع ترین سرور
     */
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

    /**
     * اندازه گیری پینگ و جیتر واقعی لایه برنامه (مصون از پینگ کاذب 2 میلی ثانیه ای فیلترشکن V2RayNG)
     * با استفاده از درخواست HEAD روی نشست TLS باز (دقیقاً 1 رفت و برگشت واقعی تا سرور مقصد)
     */
    private suspend fun measureRealPingAndJitter(
        host: String,
        probes: Int,
        isVpnActive: Boolean,
        onStep: (Int, Double, Double, Double) -> Unit
    ): Triple<Double, Double, Double> {
        val samples = mutableListOf<Double>()
        var failures = 0

        // روش ۱: نشست رمزنگاری شده TLS (پورت 443) — برای تمام سرورها و 8.8.8.8 و 1.1.1.1 و 9.9.9.9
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

        // روش ۲: درخواست واقعی DNS بدون کش (پورت 53) برای آی پی های DNS مثل 4.2.2.4 و 178.22.122.100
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

        // روش ۳: درخواست HTTP روی پورت 80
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

        // روش پشتیبان فقط وقتی فیلترشکن خاموش است (اتصال مستقیم)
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

            // خواندن اولین بایت پاسخ واقعی سرور مقصد
            val firstByte = input.read()
            if (firstByte == -1) return null
            val endNs = System.nanoTime()

            // تخلیه بقیه هدرهای پاسخ تا پایان خط خالی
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

    /**
     * ارسال بسته واقعی DNS با نام تصادفی (برای دور زدن کش محلی فیلترشکن) روی TCP یا UDP پورت 53
     */
    private fun probeDnsTcpOrUdp(host: String, timeoutMs: Int): Double? {
        val query = buildRandomDnsQuery()
        // اول DNS روی TCP (مصون از کش محلی UDP)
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

        // پشتیبان UDP پورت 53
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
        // Flags: standard query with recursion desired (0x0100)
        baos.write(0x01)
        baos.write(0x00)
        // QDCOUNT = 1, ANCOUNT = 0, NSCOUNT = 0, ARCOUNT = 0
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
        baos.write(0x00) // پایان نام دامنه
        baos.write(0x00); baos.write(0x01) // QTYPE = A
        baos.write(0x00); baos.write(0x01) // QCLASS = IN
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
                    setRequestProperty("User-Agent", "BitRadar/1.1")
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
                    setRequestProperty("User-Agent", "BitRadar/1.1")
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
