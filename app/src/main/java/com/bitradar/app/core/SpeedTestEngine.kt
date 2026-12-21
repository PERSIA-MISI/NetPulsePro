package com.bitradar.app.core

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
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.HttpsURLConnection
import kotlin.math.abs

class SpeedTestEngine {

    private val cancelled = AtomicBoolean(false)

    val servers: List<TestServer> = listOf(
        TestServer(
            id = "ir_arvan",
            nameFa = "ایران - ابر آروان",
            nameEn = "Iran - ArvanCloud",
            isIran = true,
            pingHost = "www.arvancloud.ir",
            pingPort = 443,
            downloadUrl = "https://mirror.arvancloud.ir/ubuntu/ls-lR.gz",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        TestServer(
            id = "ir_shatel",
            nameFa = "ایران - شاتل",
            nameEn = "Iran - Shatel",
            isIran = true,
            pingHost = "www.shatel.ir",
            pingPort = 443,
            downloadUrl = "https://mirror.shatel.ir/ubuntu/ls-lR.gz",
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
        TestServer(
            id = "cf_global",
            nameFa = "خارج - کلودفلر جهانی",
            nameEn = "Global - Cloudflare",
            isIran = false,
            pingHost = "1.1.1.1",
            pingPort = 443,
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=52428800",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        TestServer(
            id = "de_hetzner",
            nameFa = "آلمان - هتزنر",
            nameEn = "Germany - Hetzner",
            isIran = false,
            pingHost = "fsn1-speed.hetzner.com",
            pingPort = 443,
            downloadUrl = "https://fsn1-speed.hetzner.com/100MB.bin",
            uploadUrl = "https://speed.cloudflare.com/__up"
        ),
        TestServer(
            id = "google_dns",
            nameFa = "جهانی - سرور گوگل",
            nameEn = "Global - Google",
            isIran = false,
            pingHost = "8.8.8.8",
            pingPort = 443,
            downloadUrl = "https://speed.cloudflare.com/__down?bytes=52428800",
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
                stageLabel = if (isFa) "در حال اندازه‌گیری پینگ و جیتر ($cleanHost)..." else "Measuring Ping & Jitter ($cleanHost)...",
                progress = 0.1f,
                isVpnActive = isVpnActive
            )
        )

        val (avgPing, jitter, loss) = measurePingAndJitter(
            host = cleanHost,
            primaryPort = 443,
            probes = 10
        ) { idx, p, j, l ->
            onUpdate(
                SpeedTestState(
                    isRunning = true,
                    stageLabel = if (isFa) "پینگ $cleanHost (${idx}/10)" else "Pinging $cleanHost (${idx}/10)",
                    progress = idx / 10f,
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
                stageLabel = if (isFa) "تست پینگ $cleanHost کامل شد" else "Ping to $cleanHost completed",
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
        val server = servers.find { it.id == config.serverId } ?: servers.first()
        var currentState = SpeedTestState(
            isRunning = true,
            stageLabel = if (isFa) "اندازه‌گیری پینگ و جیتر..." else "Measuring Ping & Jitter...",
            progress = 0.05f,
            isVpnActive = isVpnActive
        )
        onUpdate(currentState)

        try {
            val (pingMs, jitterMs, lossPct) = measurePingAndJitter(
                host = server.pingHost,
                primaryPort = server.pingPort,
                probes = 6
            ) { idx, p, j, l ->
                currentState = currentState.copy(
                    pingMs = p,
                    jitterMs = j,
                    packetLossPercent = l,
                    progress = 0.05f + (idx / 6f) * 0.10f
                )
                onUpdate(currentState)
            }

            if (cancelled.get()) {
                onUpdate(currentState.copy(isRunning = false, stageLabel = if (isFa) "تست متوقف شد" else "Test stopped"))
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
                    stageLabel = if (isFa) "در حال تست سرعت دانلود (${config.sizeMb} مگابایت)..." else "Testing Download (${config.sizeMb} MB)..."
                )
                onUpdate(currentState)

                val dlSpeed = runDownloadPhase(
                    server = server,
                    targetBytes = totalBytesTarget,
                    connections = connCount
                ) { fraction, liveBps ->
                    val overall = if (config.mode == SpeedTestMode.BOTH) {
                        0.15f + fraction * 0.42f
                    } else {
                        0.15f + fraction * 0.85f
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
                onUpdate(currentState.copy(isRunning = false, stageLabel = if (isFa) "تست متوقف شد" else "Test stopped"))
                return@withContext
            }

            // مرحله تست آپلود
            if (config.mode == SpeedTestMode.UPLOAD || config.mode == SpeedTestMode.BOTH) {
                currentState = currentState.copy(
                    stageLabel = if (isFa) "در حال تست سرعت آپلود (${config.sizeMb} مگابایت)..." else "Testing Upload (${config.sizeMb} MB)..."
                )
                onUpdate(currentState)

                val ulSpeed = runUploadPhase(
                    uploadUrl = server.uploadUrl,
                    targetBytes = totalBytesTarget,
                    connections = connCount
                ) { fraction, liveBps ->
                    val overall = if (config.mode == SpeedTestMode.BOTH) {
                        0.57f + fraction * 0.43f
                    } else {
                        0.15f + fraction * 0.85f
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
                    stageLabel = if (isFa) "تست با موفقیت انجام شد" else "Speed test completed"
                )
            )
        } catch (ce: CancellationException) {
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

    private suspend fun measurePingAndJitter(
        host: String,
        primaryPort: Int,
        probes: Int,
        onStep: (Int, Double, Double, Double) -> Unit
    ): Triple<Double, Double, Double> {
        val samples = mutableListOf<Double>()
        var failures = 0
        val ports = listOf(primaryPort, 53, 80).distinct()

        for (i in 1..probes) {
            if (cancelled.get()) break
            var rttMs: Double? = null
            for (port in ports) {
                val measured = tcpConnectMs(host, port, 1500)
                if (measured != null) {
                    rttMs = measured
                    break
                }
            }
            if (rttMs != null) {
                samples.add(rttMs)
            } else {
                failures++
            }
            val avg = if (samples.isEmpty()) 0.0 else samples.average()
            val jitter = computeJitter(samples)
            val loss = (failures * 100.0) / i.toDouble()
            onStep(i, avg, jitter, loss)
            delay(140L)
        }

        val finalAvg = if (samples.isEmpty()) 0.0 else samples.average()
        val finalJitter = computeJitter(samples)
        val total = (samples.size + failures).coerceAtLeast(1)
        val finalLoss = (failures * 100.0) / total.toDouble()
        return Triple(finalAvg, finalJitter, finalLoss)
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
        val primaryUrl = if (server.id == "cf_global" || server.id == "google_dns") {
            "https://speed.cloudflare.com/__down?bytes=$perConnTarget"
        } else {
            server.downloadUrl
        }
        val fallbackUrl = "https://speed.cloudflare.com/__down?bytes=$perConnTarget"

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
                    setRequestProperty("User-Agent", "BitRadar/1.0")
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
        val chunkSize = 2 * 1024 * 1024L // هر بسته ۲ مگابایت برای مصرف رم بسیار کم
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
                    setRequestProperty("User-Agent", "BitRadar/1.0")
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
}
