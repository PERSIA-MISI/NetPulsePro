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
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.StyleSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.TextView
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
    private val mainHandler = Handler(Looper.getMainLooper())
    private var monitorJob: Job? = null

    private lateinit var prefs: PrefsManager
    private lateinit var displayConfig: DisplayConfigManager
    private lateinit var db: TrafficDatabase
    private lateinit var engine: CoreTrafficEngine
    private lateinit var notifManager: NotificationManager

    private var windowManager: WindowManager? = null
    private var overlayView: TextView? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    @Volatile private var lastRxBps: Long = 0L
    @Volatile private var lastTxBps: Long = 0L
    @Volatile private var lastTodayWifi: Long = 0L
    @Volatile private var lastTodayMobile: Long = 0L
    @Volatile private var lastVpnActive: Boolean = false

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        displayConfig = DisplayConfigManager(this)
        db = TrafficDatabase(this)
        engine = CoreTrafficEngine(this, db, prefs)
        notifManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                removeFloatingOverlay()
                stopForeground(true)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_REFRESH_CONFIG -> {
                syncFloatingOverlay(lastRxBps, lastTxBps)
                if (prefs.liveNotificationEnabled) {
                    val notif = buildLiveNotification(
                        rxBps = lastRxBps,
                        txBps = lastTxBps,
                        todayWifi = lastTodayWifi,
                        todayMobile = lastTodayMobile,
                        vpnActive = lastVpnActive
                    )
                    notifManager.notify(LIVE_NOTIF_ID, notif)
                }
                return START_STICKY
            }
        }

        val initialNotif = buildLiveNotification(lastRxBps, lastTxBps, lastTodayWifi, lastTodayMobile, lastVpnActive)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                LIVE_NOTIF_ID,
                initialNotif,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(LIVE_NOTIF_ID, initialNotif)
        }

        syncFloatingOverlay(lastRxBps, lastTxBps)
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

            var wifiVpnDivisor = 2.0
            var calibSec = 0
            var calibRawWifiSum = 0L
            var calibKernelStart = engine.queryKernelTodayWifiTotal()

            while (isActive) {
                delay(1000L)
                val currSample = engine.readPhysicalCounterSample()
                val vpnActive = engine.isVpnActive()
                val activeNet = engine.getActivePhysicalNetwork()

                if (!currSample.valid) continue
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

                    lastRxBps = avgRxPerSec
                    lastTxBps = avgTxPerSec
                    lastTodayWifi = cachedToday.wifi.totalBytes
                    lastTodayMobile = cachedToday.mobile.totalBytes
                    lastVpnActive = vpnActive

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

                    syncFloatingOverlay(avgRxPerSec, avgTxPerSec)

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

    /**
     * نوار سرعت شناور رنگی و شیشه ای روی بالای صفحه با فونت درشت و قابلیت جابه جایی با انگشت
     */
    private fun syncFloatingOverlay(rxBps: Long, txBps: Long) {
        val shouldShow = isFloatingOverlayEnabled(this) && canDrawOverlays(this)
        mainHandler.post {
            if (!shouldShow) {
                removeFloatingOverlayInternal()
                return@post
            }

            val wm = windowManager ?: return@post
            val lang = prefs.language
            val spdUnit = prefs.speedUnit
            val mode = displayConfig.statusBarMode
            val colorArgb = displayConfig.statusBarColor.argb

            val dlStr = UnitFormatter.formatBytes(rxBps, spdUnit, lang, isSpeed = true)
            val ulStr = UnitFormatter.formatBytes(txBps, spdUnit, lang, isSpeed = true)
            val labelText = when (mode) {
                StatusBarSpeedMode.DOWNLOAD_ONLY -> "↓ $dlStr"
                StatusBarSpeedMode.UPLOAD_ONLY -> "↑ $ulStr"
                StatusBarSpeedMode.BOTH -> "↓ $dlStr  ↑ $ulStr"
            }

            if (overlayView == null) {
                val tv = TextView(this).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    typeface = Typeface.DEFAULT_BOLD
                    setPadding(22, 7, 22, 7)
                    setShadowLayer(4f, 0f, 1.5f, Color.BLACK)
                }

                val winType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val savedPos = readOverlayPos(this)
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    winType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                    x = savedPos.first
                    y = savedPos.second
                }

                // قابلیت جابه جایی نوار سرعت با کشیدن انگشت
                var initialX = 0
                var initialY = 0
                var initialTouchX = 0f
                var initialTouchY = 0f
                tv.setOnTouchListener { _, event ->
                    when (event.action) {
                        MotionEvent.ACTION_DOWN -> {
                            initialX = params.x
                            initialY = params.y
                            initialTouchX = event.rawX
                            initialTouchY = event.rawY
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            params.x = initialX + (event.rawX - initialTouchX).toInt()
                            params.y = (initialY + (event.rawY - initialTouchY).toInt()).coerceAtLeast(0)
                            runCatching { wm.updateViewLayout(tv, params) }
                            true
                        }
                        MotionEvent.ACTION_UP -> {
                            saveOverlayPos(this, params.x, params.y)
                            true
                        }
                        else -> false
                    }
                }

                val added = runCatching {
                    wm.addView(tv, params)
                    true
                }.getOrDefault(false)

                if (added) {
                    overlayView = tv
                    overlayParams = params
                }
            }

            overlayView?.let { tv ->
                tv.text = labelText
                tv.setTextColor(colorArgb)
                val bg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 36f
                    setColor(0xBD081126.toInt())
                    setStroke(2, (colorArgb and 0x00FFFFFF) or 0xAA000000.toInt())
                }
                tv.background = bg
            }
        }
    }

    private fun removeFloatingOverlay() {
        mainHandler.post { removeFloatingOverlayInternal() }
    }

    private fun removeFloatingOverlayInternal() {
        val tv = overlayView ?: return
        runCatching { windowManager?.removeView(tv) }
        overlayView = null
        overlayParams = null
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
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val bmp = createLargeSpeedIconBitmap(rxBps, txBps, mode, spdUnit)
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
        unit: DisplayUnit
    ): Bitmap {
        val size = 96
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        when (mode) {
            StatusBarSpeedMode.DOWNLOAD_ONLY -> {
                val (num, u) = compactParts(rxBps, unit)
                paint.textSize = if (num.length <= 2) 58f else 48f
                canvas.drawText(num, size / 2f, 52f, paint)
                paint.textSize = 34f
                canvas.drawText("↓$u", size / 2f, 92f, paint)
            }
            StatusBarSpeedMode.UPLOAD_ONLY -> {
                val (num, u) = compactParts(txBps, unit)
                paint.textSize = if (num.length <= 2) 58f else 48f
                canvas.drawText(num, size / 2f, 52f, paint)
                paint.textSize = 34f
                canvas.drawText("↑$u", size / 2f, 92f, paint)
            }
            StatusBarSpeedMode.BOTH -> {
                val (dNum, dUnit) = compactParts(rxBps, unit)
                val (uNum, uUnit) = compactParts(txBps, unit)
                paint.textSize = 42f
                paint.textScaleX = 0.80f
                canvas.drawText("↓$dNum$dUnit", size / 2f, 42f, paint)
                canvas.drawText("↑$uNum$uUnit", size / 2f, 90f, paint)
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
            DisplayUnit.KILOBIT -> Pair((safe * 8.0) / 1000.0, "k")
            DisplayUnit.KILOBYTE -> Pair(safe / 1024.0, "K")
            DisplayUnit.MEGABIT -> Pair((safe * 8.0) / 1_000_000.0, "m")
            DisplayUnit.MEGABYTE -> Pair(safe / (1024.0 * 1024.0), "M")
            DisplayUnit.GIGABIT -> Pair((safe * 8.0) / 1_000_000_000.0, "g")
            DisplayUnit.GIGABYTE -> Pair(safe / (1024.0 * 1024.0 * 1024.0), "G")
            DisplayUnit.AUTO_BIT -> {
                val bits = safe * 8.0
                when {
                    bits >= 1_000_000_000.0 -> Pair(bits / 1_000_000_000.0, "g")
                    bits >= 1_000_000.0 -> Pair(bits / 1_000_000.0, "m")
                    else -> Pair(bits / 1000.0, "k")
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
        val cleanSuffix = if (isBitMode) suffix.lowercase() else suffix.uppercase()
        return Pair(numStr, cleanSuffix)
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val live = NotificationChannel(
                CHANNEL_LIVE,
                "Live Speed Status Bar",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                setSound(null, null)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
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
        removeFloatingOverlay()
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_LIVE = "bitradar_live_channel_v2"
        const val CHANNEL_ALARM = "bitradar_alarm_channel"
        const val LIVE_NOTIF_ID = 1001
        const val ALARM_NOTIF_ID = 1002
        const val ACTION_STOP = "com.bitradar.app.ACTION_STOP_SERVICE"
        const val ACTION_UPDATE_WIDGET = "com.bitradar.app.ACTION_UPDATE_WIDGET"
        const val ACTION_REFRESH_CONFIG = "com.bitradar.app.ACTION_REFRESH_CONFIG"

        private val _liveSnapshot = MutableStateFlow(LiveSpeedSnapshot())
        val liveSnapshot: StateFlow<LiveSpeedSnapshot> = _liveSnapshot

        fun start(context: Context) {
            val intent = Intent(context, TrafficMonitorService::class.java)
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun stop(context: Context) {
            val intent = Intent(context, TrafficMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun refreshConfig(context: Context) {
            val intent = Intent(context, TrafficMonitorService::class.java).apply {
                action = ACTION_REFRESH_CONFIG
            }
            runCatching { ContextCompat.startForegroundService(context, intent) }
        }

        fun canDrawOverlays(context: Context): Boolean {
            return Build.VERSION.SDK_INT < Build.VERSION_CODES.M || Settings.canDrawOverlays(context)
        }

        fun openOverlayPermissionSettings(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:${context.packageName}")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }
            }
        }

        fun isFloatingOverlayEnabled(context: Context): Boolean {
            val sp = context.applicationContext.getSharedPreferences("bitradar_display_config", Context.MODE_PRIVATE)
            return sp.getBoolean("floating_overlay_enabled", true)
        }

        fun setFloatingOverlayEnabled(context: Context, enabled: Boolean) {
            val sp = context.applicationContext.getSharedPreferences("bitradar_display_config", Context.MODE_PRIVATE)
            sp.edit().putBoolean("floating_overlay_enabled", enabled).apply()
        }

        private fun readOverlayPos(context: Context): Pair<Int, Int> {
            val sp = context.applicationContext.getSharedPreferences("bitradar_display_config", Context.MODE_PRIVATE)
            return Pair(sp.getInt("overlay_x", 0), sp.getInt("overlay_y", 72))
        }

        private fun saveOverlayPos(context: Context, x: Int, y: Int) {
            val sp = context.applicationContext.getSharedPreferences("bitradar_display_config", Context.MODE_PRIVATE)
            sp.edit().putInt("overlay_x", x).putInt("overlay_y", y).apply()
        }
    }
}
