package com.bitradar.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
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
import com.bitradar.app.core.KernelCumulativeSnapshot
import com.bitradar.app.core.LiveTrafficBridge
import com.bitradar.app.core.PhysicalCounterSample
import com.bitradar.app.data.AppLanguage
import com.bitradar.app.data.CombinedTraffic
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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
    private lateinit var powerManager: PowerManager

    private var windowManager: WindowManager? = null
    private var overlayView: TextView? = null
    private var overlayParams: WindowManager.LayoutParams? = null

    // کانال بیدارباش آنی برای بازگشت فوری به حالت 1 ثانیه ای هنگام روشن شدن صفحه (کاهش شدید مصرف باتری)
    private val wakeChannel = Channel<Unit>(Channel.CONFLATED)
    @Volatile private var isScreenInteractive: Boolean = true
    @Volatile private var lastRenderedNotifKey: String = ""
    @Volatile private var lastRenderedOverlayKey: String = ""

    @Volatile private var lastRxBps: Long = 0L
    @Volatile private var lastTxBps: Long = 0L
    @Volatile private var lastTodayWifi: Long = 0L
    @Volatile private var lastTodayMobile: Long = 0L
    @Volatile private var lastVpnActive: Boolean = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    lastRenderedNotifKey = ""
                    lastRenderedOverlayKey = ""
                    wakeChannel.trySend(Unit)
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        displayConfig = DisplayConfigManager(this)
        db = TrafficDatabase(this)
        engine = CoreTrafficEngine(this, db, prefs)
        notifManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        isScreenInteractive = runCatching { powerManager.isInteractive }.getOrDefault(true)

        createChannels()
        ensurePulseHistoryInitialized()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        runCatching {
            ContextCompat.registerReceiver(
                this,
                screenReceiver,
                filter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
        }
    }

    private fun ensureForegroundStarted(notif: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    LIVE_NOTIF_ID,
                    notif,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(LIVE_NOTIF_ID, notif)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            removeFloatingOverlay()
            stopForeground(true)
            stopSelf()
            return START_NOT_STICKY
        }

        // بازنشانی کش نمایش تا هنگام روشن کردن یا تغییر تنظیمات، آیکون کنار ساعت در کمتر از 100 میلی ثانیه ظاهر شود
        lastRenderedNotifKey = ""
        lastRenderedOverlayKey = ""

        val currentNotif = buildLiveNotification(
            rxBps = lastRxBps,
            txBps = lastTxBps,
            todayWifi = lastTodayWifi,
            todayMobile = lastTodayMobile,
            vpnActive = lastVpnActive
        )
        ensureForegroundStarted(currentNotif)
        if (prefs.liveNotificationEnabled) {
            runCatching { notifManager.notify(LIVE_NOTIF_ID, currentNotif) }
        }
        syncFloatingOverlay(lastRxBps, lastTxBps, lastVpnActive, forceUpdate = true)

        wakeChannel.trySend(Unit)
        startMonitoringLoop()
        return START_STICKY
    }

    private fun startMonitoringLoop() {
        if (monitorJob?.isActive == true) return
        monitorJob = serviceScope.launch {
            var prevSample: PhysicalCounterSample = runCatching {
                engine.readPhysicalCounterSample()
            }.getOrDefault(
                PhysicalCounterSample(false, false, 0L, 0L, 0L, 0L, 0L, 0L)
            )
            var prevKernelSnap: KernelCumulativeSnapshot? = runCatching {
                engine.readKernelCumulativeSnapshot()
            }.getOrNull()

            var rawWifiRxSinceFlush = 0L
            var rawWifiTxSinceFlush = 0L
            var lastKernelSyncMs = System.currentTimeMillis()
            var lastWidgetBroadcastMs = 0L
            var hadTrafficSinceSync = false

            var secondsElapsedSinceNotif = 0
            var accRxNotif = 0L
            var accTxNotif = 0L
            var cachedToday = runCatching { engine.queryCoreUsage(TimeRange.TODAY) }.getOrDefault(CombinedTraffic())

            while (isActive) {
                val screenOn = isScreenInteractive
                val sleepDurationMs = if (screenOn) 1000L else 15_000L
                val loopStartMs = System.currentTimeMillis()

                if (screenOn) {
                    delay(1000L)
                } else {
                    // در زمان خاموشی صفحه 15 ثانیه می خوابد و به محض روشن شدن صفحه در کمتر از 5 میلی ثانیه بیدار می شود
                    withTimeoutOrNull(sleepDurationMs) { wakeChannel.receive() }
                }

                try {
                    val now = System.currentTimeMillis()
                    val elapsedSec = ((now - loopStartMs) / 1000.0).coerceAtLeast(0.5)
                    val interactiveNow = isScreenInteractive

                    val currSample = engine.readPhysicalCounterSample()
                    val vpnActive = engine.isVpnActive()
                    val activeNet = engine.getActivePhysicalNetwork()

                    var deltaRx = 0L
                    var deltaTx = 0L

                    if (currSample.valid) {
                        if (!prevSample.valid || prevSample.fromProcNetDev != currSample.fromProcNetDev) {
                            prevSample = currSample
                        } else {
                            val cleanDeltas = engine.computeCleanLiveDeltas(
                                prev = prevSample,
                                curr = currSample,
                                vpnActive = vpnActive
                            )

                            if (vpnActive && activeNet == NetworkFilter.WIFI && !currSample.fromProcNetDev) {
                                val (rawRx, rawTx) = engine.computeRawWifiRxTxDelta(prevSample, currSample)
                                rawWifiRxSinceFlush += rawRx
                                rawWifiTxSinceFlush += rawTx
                            } else if (!vpnActive) {
                                rawWifiRxSinceFlush = 0L
                                rawWifiTxSinceFlush = 0L
                            }
                            prevSample = currSample

                            deltaRx = cleanDeltas.totalRx
                            deltaTx = cleanDeltas.totalTx
                            if (deltaRx > 0L || deltaTx > 0L) {
                                hadTrafficSinceSync = true
                            }

                            if (prevKernelSnap != null) {
                                LiveTrafficBridge.addUnflushedPreview(cleanDeltas)
                            } else {
                                db.addTrafficDelta(
                                    wifiRxDelta = cleanDeltas.wifi.rxBytes,
                                    wifiTxDelta = cleanDeltas.wifi.txBytes,
                                    mobileRxDelta = cleanDeltas.mobile.rxBytes,
                                    mobileTxDelta = cleanDeltas.mobile.txBytes,
                                    nowMillis = now
                                )
                            }
                        }
                    }

                    // زمان بندی هوشمند استعلام از هسته برای کاهش مصرف باتری:
                    // هنگام صفحه روشن با ترافیک: هر 8 ثانیه | صفحه روشن بیکار: هر 25 ثانیه | صفحه خاموش: هر 60 ثانیه
                    val kernelIntervalMs = when {
                        !interactiveNow -> 60_000L
                        hadTrafficSinceSync -> 8_000L
                        else -> 25_000L
                    }
                    if (now - lastKernelSyncMs >= kernelIntervalMs) {
                        lastKernelSyncMs = now
                        hadTrafficSinceSync = false

                        val currKernel = engine.readKernelCumulativeSnapshot(now)
                        if (currKernel != null) {
                            val oldKernel = prevKernelSnap
                            if (oldKernel != null && oldKernel.anchorStartMs == currKernel.anchorStartMs) {
                                val kWRx = (currKernel.wifiRx - oldKernel.wifiRx).coerceAtLeast(0L)
                                val kWTx = (currKernel.wifiTx - oldKernel.wifiTx).coerceAtLeast(0L)
                                val kMRx = (currKernel.mobileRx - oldKernel.mobileRx).coerceAtLeast(0L)
                                val kMTx = (currKernel.mobileTx - oldKernel.mobileTx).coerceAtLeast(0L)

                                val wifiFlushed = (kWRx + kWTx) > 0L
                                val mobileFlushed = (kMRx + kMTx) > 0L

                                if (wifiFlushed || mobileFlushed) {
                                    db.addTrafficDelta(
                                        wifiRxDelta = kWRx,
                                        wifiTxDelta = kWTx,
                                        mobileRxDelta = kMRx,
                                        mobileTxDelta = kMTx,
                                        nowMillis = now
                                    )
                                    LiveTrafficBridge.onKernelFlushed(
                                        wifiFlushed = wifiFlushed,
                                        mobileFlushed = mobileFlushed
                                    )

                                    if (vpnActive && wifiFlushed) {
                                        if (kWRx >= 64L * 1024L && rawWifiRxSinceFlush > 0L) {
                                            engine.updateAutoVpnRxRatio(rawWifiRxSinceFlush, kWRx)
                                            rawWifiRxSinceFlush = 0L
                                        }
                                        if (kWTx >= 32L * 1024L && rawWifiTxSinceFlush > 0L) {
                                            engine.updateAutoVpnTxRatio(rawWifiTxSinceFlush, kWTx)
                                            rawWifiTxSinceFlush = 0L
                                        }
                                    }
                                }
                            }
                            prevKernelSnap = currKernel
                        } else {
                            prevKernelSnap = null
                        }

                        cachedToday = engine.queryCoreUsage(TimeRange.TODAY)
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
                    }

                    // هنگام خاموشی صفحه، هیچ رندر گرافیکی، اعلان یا بروزرسانی ویجت انجام نمی شود (صرفه جویی حداکثری باتری)
                    if (!interactiveNow) {
                        continue
                    }

                    val secRxBps = (deltaRx / elapsedSec).toLong()
                    val secTxBps = (deltaTx / elapsedSec).toLong()

                    val rxHistCopy: List<Long>
                    val txHistCopy: List<Long>
                    synchronized(pulseLock) {
                        ensurePulseHistoryInitialized()
                        sharedRxPulseHistory.add(secRxBps)
                        if (sharedRxPulseHistory.size > PULSE_WINDOW_SECONDS) sharedRxPulseHistory.removeAt(0)
                        sharedTxPulseHistory.add(secTxBps)
                        if (sharedTxPulseHistory.size > PULSE_WINDOW_SECONDS) sharedTxPulseHistory.removeAt(0)
                        rxHistCopy = sharedRxPulseHistory.toList()
                        txHistCopy = sharedTxPulseHistory.toList()
                    }

                    _liveSnapshot.value = LiveSpeedSnapshot(
                        rxBytesPerSec = secRxBps,
                        txBytesPerSec = secTxBps,
                        activeNetwork = activeNet,
                        isVpnActive = vpnActive,
                        todayTraffic = cachedToday,
                        rxHistory = rxHistCopy,
                        txHistory = txHistCopy,
                        intervalSeconds = 1,
                        timestamp = now
                    )

                    accRxNotif += secRxBps
                    accTxNotif += secTxBps
                    secondsElapsedSinceNotif++
                    val targetIntervalSec = displayConfig.refreshInterval.seconds.coerceAtLeast(1)
                    if (secondsElapsedSinceNotif >= targetIntervalSec) {
                        val avgRxPerSec = accRxNotif / secondsElapsedSinceNotif
                        val avgTxPerSec = accTxNotif / secondsElapsedSinceNotif
                        accRxNotif = 0L
                        accTxNotif = 0L
                        secondsElapsedSinceNotif = 0

                        lastRxBps = avgRxPerSec
                        lastTxBps = avgTxPerSec
                        lastTodayWifi = cachedToday.wifi.totalBytes
                        lastTodayMobile = cachedToday.mobile.totalBytes
                        lastVpnActive = vpnActive

                        prefs.saveWidgetSnapshot(
                            rxSpd = avgRxPerSec,
                            txSpd = avgTxPerSec,
                            todayWifiTotal = cachedToday.wifi.totalBytes,
                            todayMobileTotal = cachedToday.mobile.totalBytes,
                            activeNet = activeNet,
                            vpnActive = vpnActive
                        )

                        syncFloatingOverlay(avgRxPerSec, avgTxPerSec, vpnActive, forceUpdate = false)

                        if (prefs.liveNotificationEnabled) {
                            val notifKey = computeRenderKey(avgRxPerSec, avgTxPerSec, vpnActive, cachedToday.grandTotal / (64L * 1024L))
                            if (notifKey != lastRenderedNotifKey) {
                                lastRenderedNotifKey = notifKey
                                val notif = buildLiveNotification(
                                    rxBps = avgRxPerSec,
                                    txBps = avgTxPerSec,
                                    todayWifi = cachedToday.wifi.totalBytes,
                                    todayMobile = cachedToday.mobile.totalBytes,
                                    vpnActive = vpnActive
                                )
                                runCatching { notifManager.notify(LIVE_NOTIF_ID, notif) }
                            }
                        }

                        // ارسال بروزرسانی ویجت حداکثر هر 12 ثانیه (یا 6 ثانیه هنگام ترافیک فعال) برای حفظ باتری
                        val widgetMinGapMs = if (avgRxPerSec + avgTxPerSec > 2048L) 6_000L else 15_000L
                        if (now - lastWidgetBroadcastMs >= widgetMinGapMs) {
                            lastWidgetBroadcastMs = now
                            runCatching {
                                sendBroadcast(Intent(ACTION_UPDATE_WIDGET).setPackage(packageName))
                            }
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // محافظت از حلقه در برابر خطاهای لحظه ای سیستم عامل
                }
            }
        }
    }

    private fun computeRenderKey(rxBps: Long, txBps: Long, vpnActive: Boolean, extraTag: Long = 0L): String {
        val lang = prefs.language
        val unit = prefs.speedUnit
        val mode = displayConfig.statusBarMode
        val color = displayConfig.statusBarColor
        val size = displayConfig.floatingSpeedSize
        val (dN, dU) = DisplayConfigManager.formatSpeedNumberAndUnit(rxBps, unit, lang)
        val (uN, uU) = DisplayConfigManager.formatSpeedNumberAndUnit(txBps, unit, lang)
        val (tN, tU) = DisplayConfigManager.formatSpeedNumberAndUnit(rxBps + txBps, unit, lang)
        return "$lang|$mode|$color|$size|$vpnActive|$dN$dU|$uN$uU|$tN$tU|$extraTag"
    }

    /**
     * نمایشگر شناور رنگی دوخطی (دقیقاً مشابه سبک فابریک گوشی: عدد درشت بالا و «ک بایت / م بایت» زیر آن)
     * به همراه جابه‌جایی هوشمند به سمت دوربین سلفی هنگام وجود آیکون‌های اضافه در نوار بالا (بدون افتادن زیر دوربین)
     */
    private fun syncFloatingOverlay(rxBps: Long, txBps: Long, vpnActive: Boolean, forceUpdate: Boolean) {
        val shouldShow = isFloatingOverlayEnabled(this) && canDrawOverlays(this)
        val baseX = displayConfig.floatingRightX
        val baseY = displayConfig.floatingTopY
        val autoShift = displayConfig.autoShiftNearCamera
        val liveIconActive = prefs.liveNotificationEnabled
        val key = computeRenderKey(rxBps, txBps, vpnActive, (baseX * 1000L) + baseY + (if (autoShift) 1 else 0) + (if (liveIconActive) 2 else 0))

        if (!forceUpdate && shouldShow && overlayView != null && key == lastRenderedOverlayKey) {
            return
        }
        lastRenderedOverlayKey = key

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
            val textSp = displayConfig.floatingSpeedSize.sp

            val formattedContent = buildStackedOverlaySpannable(rxBps, txBps, mode, spdUnit, lang)

            if (overlayView == null) {
                val tv = TextView(this).apply {
                    typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
                    gravity = Gravity.CENTER
                    maxLines = 2
                    includeFontPadding = false
                    setLineSpacing(0f, 0.88f)
                    setPadding(12, 3, 12, 3)
                    setShadowLayer(4f, 0f, 1.5f, Color.BLACK)
                }

                val winType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val targetX = computeAutoShiftedRightX(wm, baseX, baseY, autoShift, liveIconActive, vpnActive, 110)
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.WRAP_CONTENT,
                    winType,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT
                ).apply {
                    gravity = Gravity.TOP or Gravity.RIGHT
                    x = targetX
                    y = baseY
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }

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
                            params.x = (initialX - (event.rawX - initialTouchX).toInt()).coerceIn(0, 900)
                            params.y = (initialY + (event.rawY - initialTouchY).toInt()).coerceIn(0, 450)
                            runCatching { wm.updateViewLayout(tv, params) }
                            true
                        }
                        MotionEvent.ACTION_UP -> {
                            displayConfig.floatingRightX = params.x
                            displayConfig.floatingTopY = params.y
                            lastRenderedOverlayKey = ""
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
                tv.text = formattedContent
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
                tv.setTextColor(colorArgb)
                val bg = GradientDrawable().apply {
                    shape = GradientDrawable.RECTANGLE
                    cornerRadius = 18f
                    setColor(0x9E050914.toInt())
                    setStroke(2, (colorArgb and 0x00FFFFFF) or 0xA8000000.toInt())
                }
                tv.background = bg

                overlayParams?.let { params ->
                    val badgeW = tv.width.takeIf { it > 0 } ?: 110
                    val targetX = computeAutoShiftedRightX(wm, baseX, baseY, autoShift, liveIconActive, vpnActive, badgeW)
                    if (params.x != targetX || params.y != baseY) {
                        params.x = targetX
                        params.y = baseY
                        runCatching { wm.updateViewLayout(tv, params) }
                    }
                }
            }
        }
    }

    /**
     * جابه‌جایی هوشمند به سمت دوربین سلفی هنگام شلوغی نوار بالا (وجود آیکون اعلان یا فیلترشکن)
     * با محاسبه دقیق حاشیه ایمن دوربین (DisplayCutout) تا هرگز زیر دوربین سلفی مخفی نشود.
     */
    private fun computeAutoShiftedRightX(
        wm: WindowManager,
        baseX: Int,
        baseY: Int,
        autoShiftEnabled: Boolean,
        liveIconActive: Boolean,
        vpnActive: Boolean,
        badgeWidthPx: Int
    ): Int {
        if (!autoShiftEnabled || baseY > 95) return baseX

        val screenW = resources.displayMetrics.widthPixels.coerceAtLeast(720)
        // محاسبه لبه راست بریدگی دوربین سلفی روی گوشی های جدید
        var cutoutRightPx = (screenW / 2) + 52
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val cutout = wm.currentWindowMetrics.windowInsets.displayCutout
                val topRect = cutout?.boundingRects?.firstOrNull { it.top <= 40 && it.width() < screenW / 2 }
                if (topRect != null && topRect.right > screenW / 3 && topRect.left < (screenW * 2) / 3) {
                    cutoutRightPx = topRect.right + 10
                }
            }
        }

        // اگر کاربر نوار شناور را در ناحیه ساعت/اعلان (سمت راست) قرار داده و آیکون دیگری در آن محل ظاهر شده،
        // کمی به سمت چپ (سمت دوربین سلفی) کشیده می شود تا روی آیکون نیفتد
        val maxSafeXBeforeCamera = (screenW - cutoutRightPx - badgeWidthPx).coerceAtLeast(baseX)
        if (baseX > maxSafeXBeforeCamera) return baseX

        var extraShift = 0
        if (liveIconActive && baseX < 250) extraShift += 58
        if (vpnActive && baseX < 260) extraShift += 24

        // بررسی وجود اعلان های فعال دیگر از همین برنامه
        val activeCount = runCatching { notifManager.activeNotifications?.size ?: 0 }.getOrDefault(0)
        if (activeCount > 1 && baseX < 260) extraShift += 34

        return (baseX + extraShift).coerceAtMost(maxSafeXBeforeCamera)
    }

    private fun buildStackedOverlaySpannable(
        rxBps: Long,
        txBps: Long,
        mode: StatusBarSpeedMode,
        unit: DisplayUnit,
        lang: AppLanguage
    ): CharSequence {
        val sb = SpannableStringBuilder()
        when (mode) {
            StatusBarSpeedMode.TOTAL_FACTORY -> {
                val (num, u) = DisplayConfigManager.formatSpeedNumberAndUnit(rxBps + txBps, unit, lang, allowDecimalAboveTen = true)
                val line1 = "\u200E$num"
                sb.append(line1)
                sb.append("\n")
                val uStart = sb.length
                sb.append(u)
                sb.setSpan(RelativeSizeSpan(0.74f), uStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            StatusBarSpeedMode.DOWNLOAD_ONLY -> {
                val (num, u) = DisplayConfigManager.formatSpeedNumberAndUnit(rxBps, unit, lang, allowDecimalAboveTen = true)
                sb.append("\u200E↓ $num")
                sb.append("\n")
                val uStart = sb.length
                sb.append(u)
                sb.setSpan(RelativeSizeSpan(0.74f), uStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            StatusBarSpeedMode.UPLOAD_ONLY -> {
                val (num, u) = DisplayConfigManager.formatSpeedNumberAndUnit(txBps, unit, lang, allowDecimalAboveTen = true)
                sb.append("\u200E↑ $num")
                sb.append("\n")
                val uStart = sb.length
                sb.append(u)
                sb.setSpan(RelativeSizeSpan(0.74f), uStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            StatusBarSpeedMode.BOTH -> {
                val (dNum, dU) = DisplayConfigManager.formatSpeedNumberAndUnit(rxBps, unit, lang, allowDecimalAboveTen = false)
                val (uNum, uU) = DisplayConfigManager.formatSpeedNumberAndUnit(txBps, unit, lang, allowDecimalAboveTen = false)
                sb.append("\u200E↓ $dNum $dU\n\u200E↑ $uNum $uU")
                sb.setSpan(RelativeSizeSpan(0.84f), 0, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return sb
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

    private fun checkUsageAlarm(todayTraffic: CombinedTraffic) {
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
        runCatching { notifManager.notify(ALARM_NOTIF_ID, notif) }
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
            StatusBarSpeedMode.BOTH, StatusBarSpeedMode.TOTAL_FACTORY -> "↓ $dlStr   ↑ $ulStr"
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
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(pendingIntent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val bmp = createLargeSpeedIconBitmap(rxBps, txBps, mode, spdUnit, lang)
            builder.setSmallIcon(IconCompat.createWithBitmap(bmp))
        } else {
            builder.setSmallIcon(R.drawable.ic_bitradar_fg)
        }

        return builder.build()
    }

    /**
     * رسم لبه‌به‌لبه آیکون کنار ساعت با حداکثر خوانایی:
     * عدد درشت و واضح در بالا، و واحد منفک «ک بایت / م بایت / ک بیت / م بیت» در پایین (با تبدیل فوری بالای 1024)
     */
    private fun createLargeSpeedIconBitmap(
        rxBps: Long,
        txBps: Long,
        mode: StatusBarSpeedMode,
        unit: DisplayUnit,
        lang: AppLanguage
    ): Bitmap {
        val size = 128
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val condensedBold = Typeface.create("sans-serif-condensed", Typeface.BOLD)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = condensedBold
            textAlign = Paint.Align.LEFT
            style = Paint.Style.FILL_AND_STROKE
            strokeWidth = 2.6f
        }

        when (mode) {
            StatusBarSpeedMode.TOTAL_FACTORY -> {
                val (num, u) = DisplayConfigManager.formatSpeedNumberAndUnit(rxBps + txBps, unit, lang)
                drawTightCenteredText(canvas, num, topY = 0f, bottomY = 72f, canvasW = size.toFloat(), paint = paint)
                paint.strokeWidth = 1.8f
                drawTightCenteredText(canvas, u, topY = 80f, bottomY = 128f, canvasW = size.toFloat(), paint = paint)
            }
            StatusBarSpeedMode.DOWNLOAD_ONLY -> {
                val (num, u) = DisplayConfigManager.formatSpeedNumberAndUnit(rxBps, unit, lang)
                drawTightCenteredText(canvas, num, topY = 0f, bottomY = 72f, canvasW = size.toFloat(), paint = paint)
                paint.strokeWidth = 1.8f
                drawTightCenteredText(canvas, "↓$u", topY = 80f, bottomY = 128f, canvasW = size.toFloat(), paint = paint)
            }
            StatusBarSpeedMode.UPLOAD_ONLY -> {
                val (num, u) = DisplayConfigManager.formatSpeedNumberAndUnit(txBps, unit, lang)
                drawTightCenteredText(canvas, num, topY = 0f, bottomY = 72f, canvasW = size.toFloat(), paint = paint)
                paint.strokeWidth = 1.8f
                drawTightCenteredText(canvas, "↑$u", topY = 80f, bottomY = 128f, canvasW = size.toFloat(), paint = paint)
            }
            StatusBarSpeedMode.BOTH -> {
                val (dNum, dUnit) = tinyLetterParts(rxBps, unit)
                val (uNum, uUnit) = tinyLetterParts(txBps, unit)
                paint.strokeWidth = 2.0f
                drawTightCenteredText(canvas, "↓$dNum$dUnit", topY = 0f, bottomY = 58f, canvasW = size.toFloat(), paint = paint)
                drawTightCenteredText(canvas, "↑$uNum$uUnit", topY = 68f, bottomY = 128f, canvasW = size.toFloat(), paint = paint)
            }
        }
        return bmp
    }

    private fun drawTightCenteredText(
        canvas: Canvas,
        text: String,
        topY: Float,
        bottomY: Float,
        canvasW: Float,
        paint: Paint
    ) {
        if (text.isBlank()) return
        val targetH = (bottomY - topY).coerceAtLeast(10f)
        val maxW = canvasW - 2f
        val bounds = Rect()

        paint.textScaleX = 1.0f
        paint.textSize = targetH * 1.38f
        paint.getTextBounds(text, 0, text.length, bounds)

        if (bounds.height() > 0) {
            paint.textSize = paint.textSize * (targetH / bounds.height().toFloat())
            paint.getTextBounds(text, 0, text.length, bounds)
        }

        if (bounds.width() > maxW && bounds.width() > 0) {
            val widthRatio = maxW / bounds.width().toFloat()
            if (widthRatio >= 0.72f) {
                paint.textScaleX = widthRatio
            } else {
                paint.textScaleX = 0.74f
                paint.textSize = paint.textSize * (widthRatio / 0.74f)
            }
            paint.getTextBounds(text, 0, text.length, bounds)
        }

        val x = (canvasW - bounds.width()) / 2f - bounds.left
        val baseline = (topY + bottomY) / 2f - (bounds.top + bounds.bottom) / 2f
        canvas.drawText(text, x, baseline, paint)
    }

    private fun tinyLetterParts(bps: Long, unit: DisplayUnit): Pair<String, String> {
        val safe = bps.coerceAtLeast(0L).toDouble()
        val isBitMode = unit == DisplayUnit.AUTO_BIT ||
            unit == DisplayUnit.KILOBIT ||
            unit == DisplayUnit.MEGABIT ||
            unit == DisplayUnit.GIGABIT

        val (v, suffix) = if (isBitMode) {
            val bits = safe * 8.0
            when {
                unit == DisplayUnit.GIGABIT || bits >= 1_000_000_000.0 -> Pair(bits / 1_000_000_000.0, "g")
                unit == DisplayUnit.MEGABIT || bits >= 1_000_000.0 -> Pair(bits / 1_000_000.0, "m")
                else -> Pair(bits / 1000.0, "k")
            }
        } else {
            when {
                unit == DisplayUnit.GIGABYTE || safe >= 1024.0 * 1024.0 * 1024.0 -> Pair(safe / (1024.0 * 1024.0 * 1024.0), "G")
                unit == DisplayUnit.MEGABYTE || safe >= 1024.0 * 1024.0 -> Pair(safe / (1024.0 * 1024.0), "M")
                else -> Pair(safe / 1024.0, "K")
            }
        }

        val numStr = when {
            v >= 10.0 -> String.format(Locale.US, "%.0f", v)
            v >= 0.05 -> String.format(Locale.US, "%.1f", v)
            else -> "0"
        }
        return Pair(numStr, suffix)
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
        runCatching { unregisterReceiver(screenReceiver) }
        removeFloatingOverlay()
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val PULSE_WINDOW_SECONDS = 60
        const val CHANNEL_LIVE = "bitradar_live_channel_v3"
        const val CHANNEL_ALARM = "bitradar_alarm_channel"
        const val LIVE_NOTIF_ID = 1001
        const val ALARM_NOTIF_ID = 1002
        const val ACTION_STOP = "com.bitradar.app.ACTION_STOP_SERVICE"
        const val ACTION_UPDATE_WIDGET = "com.bitradar.app.ACTION_UPDATE_WIDGET"
        const val ACTION_REFRESH_CONFIG = "com.bitradar.app.ACTION_REFRESH_CONFIG"

        private val pulseLock = Any()
        private val sharedRxPulseHistory = ArrayList<Long>(PULSE_WINDOW_SECONDS)
        private val sharedTxPulseHistory = ArrayList<Long>(PULSE_WINDOW_SECONDS)

        private fun ensurePulseHistoryInitialized() {
            synchronized(pulseLock) {
                while (sharedRxPulseHistory.size < PULSE_WINDOW_SECONDS) sharedRxPulseHistory.add(0L)
                while (sharedTxPulseHistory.size < PULSE_WINDOW_SECONDS) sharedTxPulseHistory.add(0L)
            }
        }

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
    }
}
