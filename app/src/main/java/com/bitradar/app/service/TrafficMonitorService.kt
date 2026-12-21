package com.bitradar.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.os.IBinder
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import com.bitradar.app.MainActivity
import com.bitradar.app.R
import com.bitradar.app.core.CoreTrafficEngine
import com.bitradar.app.core.PhysicalCounterSample
import com.bitradar.app.data.AppLanguage
import com.bitradar.app.data.DisplayConfigManager
import com.bitradar.app.data.DisplayUnit
import com.bitradar.app.data.LiveSpeedSnapshot
import com.bitradar.app.data.ManualPeriod
import com.bitradar.app.data.NetworkFilter
import com.bitradar.app.data.PrefsManager
import com.bitradar.app.data.StatusBarSpeedMode
import com.bitradar.app.data.TimeRange
import com.bitradar.app.data.TrafficDatabase
import com.bitradar.app.data.UnitFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale

class TrafficMonitorService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var monitorJob: Job? = null

    private lateinit var prefs: PrefsManager
    private lateinit var displayConfig: DisplayConfigManager
    private lateinit var db: TrafficDatabase
    private lateinit var engine: CoreTrafficEngine
    private lateinit var notifManager: NotificationManager

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        displayConfig = DisplayConfigManager(this)
        db = TrafficDatabase(this)
        engine = CoreTrafficEngine(this, db, prefs)
        notifManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopForeground(true)
            stopSelf()
            return START_NOT_STICKY
        }

        val initialNotif = buildLiveNotification(0L, 0L, 0L, 0L, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                LIVE_NOTIF_ID,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(LIVE_NOTIF_ID, initialNotif)
        }

        startMonitoringLoop()
        return START_STICKY
    }

    private fun startMonitoringLoop() {
        if (monitorJob?.isActive == true) return
        monitorJob = serviceScope.launch {
            var prevSample: PhysicalCounterSample = engine.readPhysicalCounterSample()
            var secondsElapsedSinceReport = 0
            var accRx = 0L
            var accTx = 0L
            var cachedToday = engine.queryCoreUsage(TimeRange.DAILY)
            var lastHeavyQuerySec = 0

            // کالیبراسیون خودکار ضریب فیلترشکن با هسته اندروید روی گوشی کاربر
            var wifiVpnDivisor = 2.0
            var calibSec = 0
            var calibRawWifiSum = 0L
            var calibKernelStart = engine.queryKernelTodayWifiTotal()

            while (isActive) {
                delay(1000L)
                val currSample = engine.readPhysicalCounterSample()
                val vpnActive = engine.isVpnActive()
                val activeNet = engine.getActivePhysicalNetwork()

                if (!currSample.valid) {
                    continue
                }
                if (!prevSample.valid) {
                    prevSample = currSample
                    continue
                }

                if (vpnActive && prefs.vpnSmartFilter && activeNet == NetworkFilter.WIFI && !currSample.fromProcNetDev) {
                    calibRawWifiSum += engine.computeRawWifiDelta(prevSample, currSample)
                    calibSec++
                    if (calibSec >= 30) {
                        val kernelEnd = engine.queryKernelTodayWifiTotal()
                        if (calibKernelStart != null && kernelEnd != null && kernelEnd > calibKernelStart) {
                            val kernelDelta = kernelEnd - calibKernelStart
                            if (kernelDelta >= 256L * 1024L && calibRawWifiSum > 0L) {
                                val ratio = calibRawWifiSum.toDouble() / kernelDelta.toDouble()
                                wifiVpnDivisor = if (ratio > 1.55) 2.0 else 1.0
                            }
                        }
                        calibSec = 0
                        calibRawWifiSum = 0L
                        calibKernelStart = kernelEnd
                    }
                } else {
                    calibSec = 0
                    calibRawWifiSum = 0L
                    calibKernelStart = engine.queryKernelTodayWifiTotal()
                }

                val cleanDeltas = engine.computeCleanDeltas(
                    prev = prevSample,
                    curr = currSample,
                    vpnActive = vpnActive,
                    smartFilter = prefs.vpnSmartFilter,
                    wifiVpnDivisor = wifiVpnDivisor
                )
                prevSample = currSample

                db.addTrafficDelta(
                    wifiRxDelta = cleanDeltas.wifi.rxBytes,
                    wifiTxDelta = cleanDeltas.wifi.txBytes,
                    mobileRxDelta = cleanDeltas.mobile.rxBytes,
                    mobileTxDelta = cleanDeltas.mobile.txBytes
                )

                accRx += cleanDeltas.totalRx
                accTx += cleanDeltas.totalTx
                secondsElapsedSinceReport++
                lastHeavyQuerySec++

                val targetIntervalSec = displayConfig.refreshInterval.seconds.coerceAtLeast(1)
                if (secondsElapsedSinceReport >= targetIntervalSec) {
                    val avgRxPerSec = accRx / secondsElapsedSinceReport
                    val avgTxPerSec = accTx / secondsElapsedSinceReport
                    accRx = 0L
                    accTx = 0L
                    secondsElapsedSinceReport = 0

                    if (lastHeavyQuerySec >= maxOf(5, targetIntervalSec)) {
                        cachedToday = engine.queryCoreUsage(TimeRange.DAILY)
                        val coreForWidget = engine.queryCoreForWidgetScope(displayConfig.widgetCoreScope)
                        val manualForWidget = engine.queryManualUsage(ManualPeriod.SINCE_RESET)
                        displayConfig.saveWidgetExtendedStats(
                            coreTotalBytes = coreForWidget.grandTotal,
                            coreWifiBytes = coreForWidget.wifi.totalBytes,
                            coreMobileBytes = coreForWidget.mobile.totalBytes,
                            manualTotalBytes = manualForWidget.grandTotal,
                            manualWifiBytes = manualForWidget.wifi.totalBytes,
                            manualMobileBytes = manualForWidget.mobile.totalBytes
                        )
                        checkUsageAlarm(cachedToday)
                        lastHeavyQuerySec = 0
                    }

                    val snapshot = LiveSpeedSnapshot(
                        rxBytesPerSec = avgRxPerSec,
                        txBytesPerSec = avgTxPerSec,
                        activeNetwork = activeNet,
                        isVpnActive = vpnActive,
                        todayTraffic = cachedToday,
                        timestamp = System.currentTimeMillis()
                    )
                    _liveSnapshot.value = snapshot

                    prefs.saveWidgetSnapshot(
                        rxSpd = avgRxPerSec,
                        txSpd = avgTxPerSec,
                        todayWifiTotal = cachedToday.wifi.totalBytes,
                        todayMobileTotal = cachedToday.mobile.totalBytes,
                        activeNet = activeNet,
                        vpnActive = vpnActive
                    )

                    if (prefs.liveNotificationEnabled) {
                        val notif = buildLiveNotification(
                            rxBps = avgRxPerSec,
                            txBps = avgTxPerSec,
                            todayWifi = cachedToday.wifi.totalBytes,
                            todayMobile = cachedToday.mobile.totalBytes,
                            vpnActive = vpnActive
                        )
                        notifManager.notify(LIVE_NOTIF_ID, notif)
                    }

                    sendBroadcast(
                        Intent(ACTION_UPDATE_WIDGET).setPackage(packageName)
                    )
                }
            }
        }
    }

    private fun checkUsageAlarm(todayTraffic: com.bitradar.app.data.CombinedTraffic) {
        val alarm = prefs.alarmConfig
        if (!alarm.enabled || alarm.limitMb <= 0L) return

        val dayStamp = System.currentTimeMillis() / (24L * 3600L * 1000L)
        if (prefs.lastAlarmAlertDay == dayStamp) return

        val usedBytes = when (alarm.scope) {
            0 -> todayTraffic.forFilter(alarm.network).totalBytes
            1 -> engine.queryCoreUsage(TimeRange.MONTHLY).forFilter(alarm.network).totalBytes
            else -> engine.queryManualUsage(ManualPeriod.SINCE_RESET).forFilter(alarm.network).totalBytes
        }

        val limitBytes = alarm.limitMb * 1024L * 1024L
        if (usedBytes >= limitBytes) {
            prefs.lastAlarmAlertDay = dayStamp
            fireAlarmNotification(usedBytes, limitBytes)
        }
    }

    private fun fireAlarmNotification(usedBytes: Long, limitBytes: Long) {
        val lang = prefs.language
        val unit = prefs.volumeUnit
        val usedText = UnitFormatter.formatBytes(usedBytes, unit, lang, isSpeed = false)
        val limitText = UnitFormatter.formatBytes(limitBytes, unit, lang, isSpeed = false)
        val title = if (lang == AppLanguage.FA) "هشدار سقف مصرف اینترنت" else "Data Usage Limit Reached"
        val body = if (lang == AppLanguage.FA) {
            "مصرف شما به $usedText رسید (سقف تعیین‌شده: $limitText)"
        } else {
            "Your usage reached $usedText (Limit: $limitText)"
        }

        val notif = NotificationCompat.Builder(this, CHANNEL_ALARM)
            .setSmallIcon(R.drawable.ic_bitradar_fg)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        notifManager.notify(ALARM_NOTIF_ID, notif)
    }

    private fun buildLiveNotification(
        rxBps: Long,
        txBps: Long,
        todayWifi: Long,
        todayMobile: Long,
        vpnActive: Boolean
    ): Notification {
        val lang = prefs.language
        val spdUnit = prefs.speedUnit
        val volUnit = prefs.volumeUnit
        val mode = displayConfig.statusBarMode
        val chosenColor = displayConfig.statusBarColor.argb

        val dlStr = UnitFormatter.formatBytes(rxBps, spdUnit, lang, isSpeed = true)
        val ulStr = UnitFormatter.formatBytes(txBps, spdUnit, lang, isSpeed = true)
        val wifiStr = UnitFormatter.formatBytes(todayWifi, volUnit, lang, isSpeed = false)
        val mobStr = UnitFormatter.formatBytes(todayMobile, volUnit, lang, isSpeed = false)

        val titleRaw = when (mode) {
            StatusBarSpeedMode.DOWNLOAD_ONLY -> "↓ $dlStr"
            StatusBarSpeedMode.UPLOAD_ONLY -> "↑ $ulStr"
            StatusBarSpeedMode.BOTH -> "↓ $dlStr   ↑ $ulStr"
        }

        val styledTitle = SpannableString(titleRaw).apply {
            setSpan(StyleSpan(Typeface.BOLD), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (chosenColor != Color.WHITE) {
                setSpan(ForegroundColorSpan(chosenColor), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }

        val vpnTag = if (vpnActive) " | VPN" else ""
        val contentText = if (lang == AppLanguage.FA) {
            "وای‌فای: $wifiStr  •  دیتا: $mobStr$vpnTag"
        } else {
            "Wi-Fi: $wifiStr  •  Mobile: $mobStr$vpnTag"
        }

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        val pendingIntent = PendingIntent.getActivity(this, 0, openIntent, piFlags)

        val builder = NotificationCompat.Builder(this, CHANNEL_LIVE)
            .setContentTitle(styledTitle)
            .setContentText(contentText)
            .setColor(chosenColor)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val bmp = createLargeSpeedIconBitmap(rxBps, txBps, mode, spdUnit, chosenColor)
            builder.setSmallIcon(IconCompat.createWithBitmap(bmp))
        } else {
            builder.setSmallIcon(R.drawable.ic_bitradar_fg)
        }

        return builder.build()
    }

    private fun createLargeSpeedIconBitmap(
        rxBps: Long,
        txBps: Long,
        mode: StatusBarSpeedMode,
        unit: DisplayUnit,
        colorArgb: Int
    ): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colorArgb
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        when (mode) {
            StatusBarSpeedMode.DOWNLOAD_ONLY -> {
                val (num, u) = compactParts(rxBps, unit)
                paint.textSize = if (num.length <= 2) 56f else 46f
                canvas.drawText(num, size / 2f, 54f, paint)
                paint.textSize = 30f
                canvas.drawText("↓$u", size / 2f, 90f, paint)
            }
            StatusBarSpeedMode.UPLOAD_ONLY -> {
                val (num, u) = compactParts(txBps, unit)
                paint.textSize = if (num.length <= 2) 56f else 46f
                canvas.drawText(num, size / 2f, 54f, paint)
                paint.textSize = 30f
                canvas.drawText("↑$u", size / 2f, 90f, paint)
            }
            StatusBarSpeedMode.BOTH -> {
                val (dNum, dUnit) = compactParts(rxBps, unit)
                val (uNum, uUnit) = compactParts(txBps, unit)
                paint.textSize = 36f
                paint.textScaleX = 0.88f
                canvas.drawText("↓$dNum$dUnit", size / 2f, 40f, paint)
                canvas.drawText("↑$uNum$uUnit", size / 2f, 86f, paint)
            }
        }
        return bmp
    }

    private fun compactParts(bps: Long, unit: DisplayUnit): Pair<String, String> {
        val safe = bps.coerceAtLeast(0L).toDouble()
        val isBitMode = unit == DisplayUnit.AUTO_BIT ||
            unit == DisplayUnit.KILOBIT ||
            unit == DisplayUnit.MEGABIT ||
            unit == DisplayUnit.GIGABIT

        val (v, suffix) = when (unit) {
            DisplayUnit.KILOBIT -> Pair((safe * 8.0) / 1000.0, "Kb")
            DisplayUnit.KILOBYTE -> Pair(safe / 1024.0, "KB")
            DisplayUnit.MEGABIT -> Pair((safe * 8.0) / 1_000_000.0, "Mb")
            DisplayUnit.MEGABYTE -> Pair(safe / (1024.0 * 1024.0), "MB")
            DisplayUnit.GIGABIT -> Pair((safe * 8.0) / 1_000_000_000.0, "Gb")
            DisplayUnit.GIGABYTE -> Pair(safe / (1024.0 * 1024.0 * 1024.0), "GB")
            DisplayUnit.AUTO_BIT -> {
                val bits = safe * 8.0
                when {
                    bits >= 1_000_000_000.0 -> Pair(bits / 1_000_000_000.0, "G")
                    bits >= 1_000_000.0 -> Pair(bits / 1_000_000.0, "M")
                    else -> Pair(bits / 1000.0, "K")
                }
            }
            DisplayUnit.AUTO_BYTE -> {
                when {
                    safe >= 1024.0 * 1024.0 * 1024.0 -> Pair(safe / (1024.0 * 1024.0 * 1024.0), "G")
                    safe >= 1024.0 * 1024.0 -> Pair(safe / (1024.0 * 1024.0), "M")
                    else -> Pair(safe / 1024.0, "K")
                }
            }
        }

        val numStr = when {
            v >= 10.0 -> String.format(Locale.US, "%.0f", v)
            v >= 0.1 -> String.format(Locale.US, "%.1f", v)
            else -> "0"
        }
        val cleanSuffix = if (isBitMode && suffix.length == 1) suffix.lowercase() else suffix
        return Pair(numStr, cleanSuffix)
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val live = NotificationChannel(
                CHANNEL_LIVE,
                "Live Speed Monitor",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            val alarm = NotificationChannel(
                CHANNEL_ALARM,
                "Data Usage Alerts",
                NotificationManager.IMPORTANCE_HIGH
            )
            notifManager.createNotificationChannel(live)
            notifManager.createNotificationChannel(alarm)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_LIVE = "bitradar_live_channel"
        const val CHANNEL_ALARM = "bitradar_alarm_channel"
        const val LIVE_NOTIF_ID = 1001
        const val ALARM_NOTIF_ID = 1002
        const val ACTION_STOP = "com.bitradar.app.ACTION_STOP_SERVICE"
        const val ACTION_UPDATE_WIDGET = "com.bitradar.app.ACTION_UPDATE_WIDGET"

        private val _liveSnapshot = MutableStateFlow(LiveSpeedSnapshot())
        val liveSnapshot: StateFlow<LiveSpeedSnapshot> = _liveSnapshot

        fun start(context: Context) {
            val intent = Intent(context, TrafficMonitorService::class.java)
            runCatching {
                ContextCompat.startForegroundService(context, intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, TrafficMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }
    }
}
