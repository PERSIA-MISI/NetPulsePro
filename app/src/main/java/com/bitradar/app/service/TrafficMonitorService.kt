// BitRadar v2.6
package com.bitradar.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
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
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.text.SpannableString
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import android.util.LruCache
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
import com.bitradar.app.core.PermissionHelper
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
import com.bitradar.app.widget.BitRadarWidgetProvider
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
import kotlin.math.roundToLong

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
    private var cachedOverlayBg: GradientDrawable? = null
    private var cachedOverlayBgColor: Int = Int.MIN_VALUE
    private var cachedCutoutRightPx: Int = -1
    private var fixedNotifTimestampMs: Long = 0L

    private val openAppPendingIntent: PendingIntent by lazy {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val piFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        PendingIntent.getActivity(this, 0, openIntent, piFlags)
    }

    private val condensedBoldTypeface: Typeface by lazy {
        Typeface.create("sans-serif-condensed", Typeface.BOLD)
    }
    private val iconPaint: Paint by lazy {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = condensedBoldTypeface
            textAlign = Paint.Align.LEFT
            style = Paint.Style.FILL_AND_STROKE
        }
    }
    private val iconTextBounds = Rect()
    private val speedIconCache = LruCache<String, IconCompat>(32)

    private val wakeChannel = Channel<Unit>(Channel.CONFLATED)
    @Volatile private var isScreenInteractive: Boolean = true
    @Volatile private var configRevision: Long = 1L

    @Volatile private var prevOverlayRxBucket: Long = -1L
    @Volatile private var prevOverlayTxBucket: Long = -1L
    @Volatile private var prevOverlayRev: Long = -1L
    @Volatile private var prevNotifRxBucket: Long = -1L
    @Volatile private var prevNotifTxBucket: Long = -1L
    @Volatile private var prevNotifTodayMb: Long = -1L
    @Volatile private var prevNotifRev: Long = -1L
    @Volatile private var lastNotifPostMs: Long = 0L
    @Volatile private var lastRenderedStatusBarEnabled: Boolean? = null

    @Volatile private var lastWidgetCheckMs: Long = 0L
    @Volatile private var cachedHasWidgets: Boolean = false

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
                    engine.unregisterNetworkObserver()
                    wakeChannel.trySend(Unit)
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    engine.registerNetworkObserver()
                    invalidateRenderCache()
                    wakeChannel.trySend(Unit)
                }
            }
        }
    }

    private fun invalidateRenderCache() {
        configRevision++
        prevOverlayRxBucket = -1L
        prevOverlayTxBucket = -1L
        prevOverlayRev = -1L
        prevNotifRxBucket = -1L
        prevNotifTxBucket = -1L
        prevNotifRev = -1L
    }

    override fun onCreate() {
        super.onCreate()
        isServiceRunning = true
        fixedNotifTimestampMs = System.currentTimeMillis()
        prefs = PrefsManager(this)
        displayConfig = DisplayConfigManager(this)
        db = TrafficDatabase(this)
        engine = CoreTrafficEngine(this, db, prefs)

        notifManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        windowManager = getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        isScreenInteractive = runCatching { powerManager.isInteractive }.getOrDefault(true)

        if (isScreenInteractive) {
            engine.registerNetworkObserver()
        }

        createChannels()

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
        val action = intent?.action
        val hasKernelStats = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
            PermissionHelper.hasUsageStatsPermission(this)
        val isHybrid = displayConfig.hybridModeActive || action == ACTION_HYBRID_MODE

        // خروج کامل: توقف مطلق سرویس، حذف نمایشگر شناور و پاک کردن اعلان
        if (action == ACTION_STOP) {
            ensureForegroundStarted(buildSilentBackgroundNotification())
            removeFloatingOverlay()
            isServiceRunning = false
            stopForeground(true)
            runCatching { notifManager.cancel(LIVE_NOTIF_ID) }
            stopSelf()
            return START_NOT_STICKY
        }

        val showOverlay = isFloatingOverlayEnabled(this) && canDrawOverlays(this)

        // حالت هیبریدی فوق‌کم‌مصرف (متفاوت از خروج کامل):
        // ۱- نمایشگر شناور رنگی بالای صفحه را حفظ می‌کند (در صورت روشن بودن)
        // ۲- تمام بخش‌های اضافی (اعلان سرعت کنار ساعت، ویجت، گراف ۶۰ ثانیه‌ای، همگام‌سازی پس‌زمینه) را فریز می‌کند
        // ۳- اگر نمایشگر شناور خاموش بود و روی اندروید ۶+ هستیم، سرویس کامل می‌خوابد چون هسته سخت‌افزاری می‌شمارد
        if (isHybrid) {
            isServiceRunning = true
            invalidateRenderCache()
            if (!showOverlay && hasKernelStats && !prefs.alarmConfig.enabled) {
                ensureForegroundStarted(buildSilentBackgroundNotification())
                removeFloatingOverlay()
                isServiceRunning = false
                stopForeground(true)
                runCatching { notifManager.cancel(LIVE_NOTIF_ID) }
                stopSelf()
                return START_NOT_STICKY
            }
            val silentNotif = buildSilentBackgroundNotification()
            ensureForegroundStarted(silentNotif)
            runCatching { notifManager.notify(LIVE_NOTIF_ID, silentNotif) }
            lastRenderedStatusBarEnabled = false
            if (showOverlay) {
                syncFloatingOverlay(lastRxBps, lastTxBps, lastVpnActive, forceUpdate = true)
            } else {
                removeFloatingOverlay()
            }
            wakeChannel.trySend(Unit)
            startMonitoringLoop()
            return START_STICKY
        }

        val hasNotifPerm = PermissionHelper.hasNotificationPermission(this)
        val showStatusBar = displayConfig.statusBarSpeedEnabled && hasNotifPerm
        val needLegacyRecorder = !hasKernelStats

        if (!showStatusBar && !showOverlay && !hasActiveWidgets(force = true) && !needLegacyRecorder) {
            ensureForegroundStarted(buildSilentBackgroundNotification())
            removeFloatingOverlay()
            isServiceRunning = false
            stopForeground(true)
            runCatching { notifManager.cancel(LIVE_NOTIF_ID) }
            stopSelf()
            return START_NOT_STICKY
        }

        isServiceRunning = true
        if (isScreenInteractive) {
            engine.registerNetworkObserver()
        }
        invalidateRenderCache()
        lastNotifPostMs = 0L
        lastRenderedStatusBarEnabled = showStatusBar

        val notif = if (showStatusBar) {
            buildLiveNotification(
                rxBps = lastRxBps,
                txBps = lastTxBps,
                todayWifi = lastTodayWifi,
                todayMobile = lastTodayMobile,
                vpnActive = lastVpnActive
            )
        } else {
            buildSilentBackgroundNotification()
        }
        ensureForegroundStarted(notif)
        runCatching { notifManager.notify(LIVE_NOTIF_ID, notif) }
        lastNotifPostMs = System.currentTimeMillis()

        syncFloatingOverlay(lastRxBps, lastTxBps, lastVpnActive, forceUpdate = true)
        wakeChannel.trySend(Unit)
        startMonitoringLoop()
        return START_STICKY
    }

    private fun hasActiveWidgets(force: Boolean = false): Boolean {
        val now = System.currentTimeMillis()
        if (!force && now - lastWidgetCheckMs < 180_000L) return cachedHasWidgets
        lastWidgetCheckMs = now
        cachedHasWidgets = runCatching {
            val mgr = AppWidgetManager.getInstance(this)
            val ids = mgr.getAppWidgetIds(ComponentName(this, BitRadarWidgetProvider::class.java))
            ids != null && ids.isNotEmpty()
        }.getOrDefault(false)
        return cachedHasWidgets
    }

    private fun startMonitoringLoop() {
        if (monitorJob?.isActive == true) return
        monitorJob = serviceScope.launch {
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }

            val hasKernelStats = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                PermissionHelper.hasUsageStatsPermission(this@TrafficMonitorService)

            var prevSample: PhysicalCounterSample = runCatching {
                engine.readPhysicalCounterSample()
            }.getOrDefault(
                PhysicalCounterSample(false, false, 0L, 0L, 0L, 0L, 0L, 0L)
            )
            // ساعت یکنواخت دقیق برای جلوگیری از خطای تقسیم زمان و جهش‌های کاذب سرعت (مثل ۱ مگ -> ۶ مگ)
            var prevSampleElapsedMs: Long = SystemClock.elapsedRealtime()
            var smoothedRxBps = 0.0
            var smoothedTxBps = 0.0

            var prevKernelSnap: KernelCumulativeSnapshot? = if (hasKernelStats) {
                runCatching {
                    engine.ensureManualKernelBaseline()
                    engine.readKernelCumulativeSnapshot()
                }.getOrNull()
            } else null

            var rawWifiRxSinceFlush = 0L
            var rawWifiTxSinceFlush = 0L
            var trafficSinceSyncBytes = 0L
            var lastKernelSyncMs = System.currentTimeMillis()
            var lastWidgetBroadcastMs = 0L
            var idleZeroStreak = 0
            var wasScreenOff = !isScreenInteractive

            var cachedToday = if (displayConfig.statusBarSpeedEnabled || hasActiveWidgets() || prefs.alarmConfig.enabled) {
                runCatching { engine.queryCoreUsage(TimeRange.TODAY) }.getOrDefault(CombinedTraffic())
            } else CombinedTraffic()

            while (isActive) {
                val isHybridNow = displayConfig.hybridModeActive
                val screenOn = isScreenInteractive
                val uiVisible = isUiObserving
                val overlayOn = isFloatingOverlayEnabled(this@TrafficMonitorService) && canDrawOverlays(this@TrafficMonitorService)

                // خواب مطلق هنگام خاموشی صفحه (۰٪ مصرف باتری)
                if (!screenOn) {
                    if (!hasKernelStats && trafficSinceSyncBytes > 0L) {
                        val currS = engine.readPhysicalCounterSample()
                        if (currS.valid && prevSample.valid && prevSample.fromProcNetDev == currS.fromProcNetDev) {
                            val d = engine.computeCleanLiveDeltas(prevSample, currS, engine.isVpnActive())
                            if (d.grandTotal > 0L) {
                                db.addTrafficDelta(d.wifi.rxBytes, d.wifi.txBytes, d.mobile.rxBytes, d.mobile.txBytes)
                            }
                            prevSample = currS
                            prevSampleElapsedMs = SystemClock.elapsedRealtime()
                        }
                        trafficSinceSyncBytes = 0L
                    }
                    wasScreenOff = true
                    smoothedRxBps = 0.0
                    smoothedTxBps = 0.0
                    wakeChannel.receive()
                    continue
                }

                // زمان‌بندی فوق‌بهینه باتری:
                // - در حالت هیبریدی با نمایشگر شناور: ۳ ثانیه هنگام فعالیت و ۸ ثانیه هنگام بیکاری
                // - در حالت عادی خارج از برنامه: ۲ ثانیه (یا تنظیم کاربر) هنگام فعالیت، و تا ۸ ثانیه هنگام بیکاری
                // - داخل برنامه (گراف ۶۰ ثانیه‌ای): ۱ ثانیه
                val configuredSec = displayConfig.refreshInterval.seconds.coerceAtLeast(1)
                val sleepDurationMs = when {
                    wasScreenOff -> 300L
                    isHybridNow -> when {
                        !overlayOn -> 30_000L
                        idleZeroStreak >= 2 -> 8000L
                        else -> maxOf(3000L, configuredSec * 1000L)
                    }
                    uiVisible -> 1000L
                    idleZeroStreak >= 4 -> maxOf(8000L, configuredSec * 1000L)
                    idleZeroStreak >= 2 -> maxOf(4000L, configuredSec * 1000L)
                    else -> configuredSec * 1000L
                }

                if (sleepDurationMs <= 1000L && !wasScreenOff) {
                    delay(sleepDurationMs)
                } else {
                    withTimeoutOrNull(sleepDurationMs) { wakeChannel.receive() }
                }

                if (!isScreenInteractive) continue

                try {
                    val now = System.currentTimeMillis()
                    val currElapsedMs = SystemClock.elapsedRealtime()
                    val dtMs = (currElapsedMs - prevSampleElapsedMs).coerceAtLeast(1L)
                    val wokeFromScreenOff = wasScreenOff
                    wasScreenOff = false

                    // اگر بیدارباش خیلی زود (کمتر از ۵۰۰ میلی‌ثانیه) اتفاق افتاد، نمونه را بدون محاسبه سرعت تازه کن
                    // این دقیقاً ریشه باگ جهش ۶ برابری سرعت هنگام بیدارباش‌های لحظه‌ای بود!
                    if (dtMs < 500L && !wokeFromScreenOff) {
                        continue
                    }

                    val elapsedSec = dtMs / 1000.0
                    val currSample = engine.readPhysicalCounterSample()
                    val vpnActive = engine.isVpnActive()
                    val activeNet = engine.getActivePhysicalNetwork()

                    var deltaRx = 0L
                    var deltaTx = 0L

                    if (currSample.valid) {
                        if (!prevSample.valid || prevSample.fromProcNetDev != currSample.fromProcNetDev) {
                            prevSample = currSample
                            prevSampleElapsedMs = currElapsedMs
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
                            prevSampleElapsedMs = currElapsedMs

                            deltaRx = cleanDeltas.totalRx
                            deltaTx = cleanDeltas.totalTx
                            val sumDelta = deltaRx + deltaTx
                            if (sumDelta > 0L) {
                                trafficSinceSyncBytes += sumDelta
                            }

                            if (!hasKernelStats && sumDelta > 0L) {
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

                    // در حالت هیبریدی: فقط نمایشگر شناور رنگی (اگر روشن است) با حداقل مصرف به‌روز می‌شود و بقیه بخش‌ها فریز هستند
                    if (isHybridNow) {
                        val rawRxBps = if (wokeFromScreenOff) 0L else (deltaRx / elapsedSec).toLong()
                        val rawTxBps = if (wokeFromScreenOff) 0L else (deltaTx / elapsedSec).toLong()
                        val isIdle = (rawRxBps + rawTxBps) < 512L
                        if (isIdle) {
                            if (idleZeroStreak < 100) idleZeroStreak++
                            smoothedRxBps = 0.0
                            smoothedTxBps = 0.0
                        } else {
                            idleZeroStreak = 0
                            smoothedRxBps = if (smoothedRxBps <= 0.0) rawRxBps.toDouble() else smoothedRxBps * 0.4 + rawRxBps * 0.6
                            smoothedTxBps = if (smoothedTxBps <= 0.0) rawTxBps.toDouble() else smoothedTxBps * 0.4 + rawTxBps * 0.6
                        }
                        if (overlayOn) {
                            val dispRx = if (smoothedRxBps < 512.0) 0L else smoothedRxBps.toLong()
                            val dispTx = if (smoothedTxBps < 512.0) 0L else smoothedTxBps.toLong()
                            val rxB = speedDisplayBucket(dispRx)
                            val txB = speedDisplayBucket(dispTx)
                            val revNow = configRevision
                            if (rxB != prevOverlayRxBucket || txB != prevOverlayTxBucket || revNow != prevOverlayRev) {
                                prevOverlayRxBucket = rxB
                                prevOverlayTxBucket = txB
                                prevOverlayRev = revNow
                                syncFloatingOverlay(dispRx, dispTx, vpnActive, forceUpdate = false)
                            }
                        }
                        continue
                    }

                    val showStatusBarNow = displayConfig.statusBarSpeedEnabled &&
                        PermissionHelper.hasNotificationPermission(this@TrafficMonitorService)
                    val widgetsActive = hasActiveWidgets()
                    val alarmActive = prefs.alarmConfig.enabled
                    val needBackgroundKernelSync = hasKernelStats && (showStatusBarNow || widgetsActive || alarmActive || vpnActive)

                    if (needBackgroundKernelSync &&
                        ((trafficSinceSyncBytes >= 512L * 1024L && (now - lastKernelSyncMs >= 300_000L)) || (wokeFromScreenOff && (showStatusBarNow || widgetsActive)))
                    ) {
                        lastKernelSyncMs = now
                        trafficSinceSyncBytes = 0L

                        val currKernel = engine.readKernelCumulativeSnapshot(now)
                        if (currKernel != null) {
                            val oldKernel = prevKernelSnap
                            if (oldKernel != null && oldKernel.anchorStartMs == currKernel.anchorStartMs) {
                                val kWRx = (currKernel.wifiRx - oldKernel.wifiRx).coerceAtLeast(0L)
                                val kWTx = (currKernel.wifiTx - oldKernel.wifiTx).coerceAtLeast(0L)
                                val kMRx = (currKernel.mobileRx - oldKernel.mobileRx).coerceAtLeast(0L)
                                val kMTx = (currKernel.mobileTx - oldKernel.mobileTx).coerceAtLeast(0L)
                                if (kWRx + kWTx + kMRx + kMTx > 0L) {
                                    db.addTrafficDelta(kWRx, kWTx, kMRx, kMTx, now)
                                    LiveTrafficBridge.onKernelFlushed(kWRx + kWTx > 0L, kMRx + kMTx > 0L)
                                    if (vpnActive && (kWRx + kWTx) > 0L) {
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
                        }

                        if (showStatusBarNow || widgetsActive || alarmActive) {
                            cachedToday = engine.queryCoreUsage(TimeRange.TODAY)
                            if (widgetsActive) {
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
                            }
                            if (alarmActive) {
                                checkUsageAlarm(cachedToday)
                            }
                        }
                    }

                    // محاسبه دقیق سرعت لحظه‌ای با هموارسازی ملایم (حذف جهش‌های کاذب بافر هسته)
                    val rawRxBps = if (wokeFromScreenOff) 0L else (deltaRx / elapsedSec).toLong()
                    val rawTxBps = if (wokeFromScreenOff) 0L else (deltaTx / elapsedSec).toLong()

                    val isEffectivelyIdle = (rawRxBps + rawTxBps) < 512L
                    if (isEffectivelyIdle) {
                        if (idleZeroStreak < 100) idleZeroStreak++
                        smoothedRxBps = 0.0
                        smoothedTxBps = 0.0
                    } else {
                        idleZeroStreak = 0
                        smoothedRxBps = if (smoothedRxBps <= 0.0) rawRxBps.toDouble() else smoothedRxBps * 0.35 + rawRxBps * 0.65
                        smoothedTxBps = if (smoothedTxBps <= 0.0) rawTxBps.toDouble() else smoothedTxBps * 0.35 + rawTxBps * 0.65
                    }

                    val secRxBps = smoothedRxBps.toLong().coerceAtLeast(0L)
                    val secTxBps = smoothedTxBps.toLong().coerceAtLeast(0L)

                    val stepCount = if (wokeFromScreenOff) 1 else elapsedSec.toInt().coerceIn(1, 4)
                    pushPulseSample(secRxBps, secTxBps, stepCount)

                    lastRxBps = secRxBps
                    lastTxBps = secTxBps
                    lastTodayWifi = cachedToday.wifi.totalBytes
                    lastTodayMobile = cachedToday.mobile.totalBytes
                    lastVpnActive = vpnActive

                    if (isUiObserving) {
                        emitCurrentSnapshotToUi(secRxBps, secTxBps, activeNet, vpnActive, cachedToday, now)
                    }

                    val revNow = configRevision
                    val dispRx = if (secRxBps < 512L) 0L else secRxBps
                    val dispTx = if (secTxBps < 512L) 0L else secTxBps

                    val rxBucket = speedDisplayBucket(dispRx)
                    val txBucket = speedDisplayBucket(dispTx)

                    if (rxBucket != prevOverlayRxBucket || txBucket != prevOverlayTxBucket || revNow != prevOverlayRev) {
                        prevOverlayRxBucket = rxBucket
                        prevOverlayTxBucket = txBucket
                        prevOverlayRev = revNow
                        syncFloatingOverlay(dispRx, dispTx, vpnActive, forceUpdate = false)
                    }

                    if (showStatusBarNow) {
                        val notifMinGapMs = maxOf(3000L, configuredSec * 1000L)
                        val todayMb = cachedToday.grandTotal / (2L * 1024L * 1024L)
                        val changed = rxBucket != prevNotifRxBucket ||
                            txBucket != prevNotifTxBucket ||
                            todayMb != prevNotifTodayMb ||
                            revNow != prevNotifRev ||
                            lastRenderedStatusBarEnabled != true

                        if (changed && ((now - lastNotifPostMs >= notifMinGapMs) || revNow != prevNotifRev)) {
                            prevNotifRxBucket = rxBucket
                            prevNotifTxBucket = txBucket
                            prevNotifTodayMb = todayMb
                            prevNotifRev = revNow
                            lastRenderedStatusBarEnabled = true
                            lastNotifPostMs = now
                            val notif = buildLiveNotification(
                                rxBps = dispRx,
                                txBps = dispTx,
                                todayWifi = cachedToday.wifi.totalBytes,
                                todayMobile = cachedToday.mobile.totalBytes,
                                vpnActive = vpnActive
                            )
                            runCatching { notifManager.notify(LIVE_NOTIF_ID, notif) }
                        }
                    } else if (lastRenderedStatusBarEnabled != false) {
                        lastRenderedStatusBarEnabled = false
                        prevNotifRev = -1L
                        runCatching { notifManager.notify(LIVE_NOTIF_ID, buildSilentBackgroundNotification()) }
                    }

                    if (widgetsActive) {
                        val widgetMinGapMs = if (rxBucket + txBucket > 0L) 25_000L else 90_000L
                        if (now - lastWidgetBroadcastMs >= widgetMinGapMs) {
                            lastWidgetBroadcastMs = now
                            prefs.saveWidgetSnapshot(
                                rxSpd = dispRx,
                                txSpd = dispTx,
                                todayWifiTotal = cachedToday.wifi.totalBytes,
                                todayMobileTotal = cachedToday.mobile.totalBytes,
                                activeNet = activeNet,
                                vpnActive = vpnActive
                            )
                            runCatching {
                                sendBroadcast(Intent(ACTION_UPDATE_WIDGET).setPackage(packageName))
                            }
                        }
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    // محافظت از حلقه در برابر خطاهای لحظه‌ای سیستم‌عامل
                }
            }
        }
    }

    private fun speedDisplayBucket(bps: Long): Long {
        if (bps < 512L) return 0L
        return if (bps >= 1024L * 1024L) {
            100_000L + (bps / (102L * 1024L))
        } else {
            (bps + 512L) / 1024L
        }
    }

    @Suppress("DEPRECATION")
    private fun syncFloatingOverlay(rxBps: Long, txBps: Long, vpnActive: Boolean, forceUpdate: Boolean) {
        val shouldShow = isFloatingOverlayEnabled(this) && canDrawOverlays(this)
        val baseX = displayConfig.floatingRightX
        val baseY = displayConfig.floatingTopY
        val autoShift = displayConfig.autoShiftNearCamera
        val liveIconActive = !displayConfig.hybridModeActive &&
            displayConfig.statusBarSpeedEnabled &&
            PermissionHelper.hasNotificationPermission(this)

        mainHandler.post {
            if (!shouldShow) {
                removeFloatingOverlayInternal()
                return@post
            }

            val wm = windowManager ?: return@post
            val dm = resources.displayMetrics
            val density = dm.density.coerceAtLeast(1f)
            val screenW = dm.widthPixels.coerceAtLeast(480)
            val lang = prefs.language
            val spdUnit = prefs.speedUnit
            val mode = displayConfig.statusBarMode
            val colorArgb = displayConfig.statusBarColor.argb
            val rawSp = displayConfig.floatingSpeedSize.sp
            val textSp = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M && rawSp <= 12f) 10.0f else rawSp

            val formattedContent = buildStackedOverlaySpannable(rxBps, txBps, mode, spdUnit, lang)

            if (overlayView == null) {
                val padH = (6f * density).toInt().coerceAtLeast(6)
                val padV = (1.5f * density).toInt().coerceAtLeast(1)
                val minWidthPx = (40f * density).toInt()

                val tv = TextView(this).apply {
                    typeface = condensedBoldTypeface
                    gravity = Gravity.CENTER
                    minWidth = minWidthPx
                    maxLines = 2
                    includeFontPadding = false
                    setLineSpacing(0f, 0.84f)
                    setPadding(padH, padV, padH, padV)
                }

                val targetX = computeAutoShiftedRightX(wm, baseX, baseY, autoShift, liveIconActive, vpnActive, minWidthPx)
                val clampedX = targetX.coerceIn(0, (screenW - minWidthPx).coerceAtLeast(0))
                val clampedY = baseY.coerceIn(0, displayConfig.maxOverlayTopY())

                val legacySystemOverlayType = WindowManager.LayoutParams.TYPE_SYSTEM_OVERLAY
                val candidateTypes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    intArrayOf(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
                } else {
                    intArrayOf(
                        WindowManager.LayoutParams.TYPE_SYSTEM_ERROR,
                        legacySystemOverlayType,
                        WindowManager.LayoutParams.TYPE_PHONE
                    )
                }

                var addedParams: WindowManager.LayoutParams? = null
                for (winType in candidateTypes) {
                    val baseFlags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL
                    val flags = if (winType == legacySystemOverlayType) {
                        baseFlags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
                    } else {
                        baseFlags
                    }

                    val params = WindowManager.LayoutParams(
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        WindowManager.LayoutParams.WRAP_CONTENT,
                        winType,
                        flags,
                        PixelFormat.TRANSLUCENT
                    ).apply {
                        gravity = Gravity.TOP or Gravity.RIGHT
                        x = clampedX
                        y = clampedY
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            layoutInDisplayCutoutMode =
                                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                        }
                    }

                    val ok = runCatching {
                        wm.addView(tv, params)
                        true
                    }.getOrDefault(false)

                    if (ok) {
                        addedParams = params
                        break
                    }
                }

                if (addedParams != null) {
                    val params = addedParams
                    var initialX = 0
                    var initialY = 0
                    var initialTouchX = 0f
                    var initialTouchY = 0f
                    val maxX = displayConfig.maxOverlayRightX()
                    val maxY = displayConfig.maxOverlayTopY()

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
                                params.x = (initialX - (event.rawX - initialTouchX).toInt()).coerceIn(0, maxX)
                                params.y = (initialY + (event.rawY - initialTouchY).toInt()).coerceIn(0, maxY)
                                runCatching { wm.updateViewLayout(tv, params) }
                                true
                            }
                            MotionEvent.ACTION_UP -> {
                                displayConfig.floatingRightX = params.x
                                displayConfig.floatingTopY = params.y
                                invalidateRenderCache()
                                true
                            }
                            else -> false
                        }
                    }

                    overlayView = tv
                    overlayParams = params
                }
            }

            overlayView?.let { tv ->
                tv.text = formattedContent
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
                tv.setTextColor(colorArgb)
                if (cachedOverlayBg == null || cachedOverlayBgColor != colorArgb) {
                    cachedOverlayBgColor = colorArgb
                    val radiusPx = 10f * density
                    val strokePx = (1.1f * density).toInt().coerceAtLeast(1)
                    cachedOverlayBg = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = radiusPx
                        setColor(0xBA050914.toInt())
                        setStroke(strokePx, (colorArgb and 0x00FFFFFF) or 0xA8000000.toInt())
                    }
                    tv.background = cachedOverlayBg
                } else if (tv.background !== cachedOverlayBg) {
                    tv.background = cachedOverlayBg
                }

                overlayParams?.let { params ->
                    val badgeW = tv.width.takeIf { it > 0 } ?: (42f * density).toInt()
                    val targetX = computeAutoShiftedRightX(wm, baseX, baseY, autoShift, liveIconActive, vpnActive, badgeW)
                        .coerceIn(0, (screenW - badgeW).coerceAtLeast(0))
                    val targetY = baseY.coerceIn(0, displayConfig.maxOverlayTopY())
                    if (forceUpdate || params.x != targetX || params.y != targetY) {
                        params.x = targetX
                        params.y = targetY
                        runCatching { wm.updateViewLayout(tv, params) }
                    }
                }
            }
        }
    }

    private fun computeAutoShiftedRightX(
        wm: WindowManager,
        baseX: Int,
        baseY: Int,
        autoShiftEnabled: Boolean,
        liveIconActive: Boolean,
        vpnActive: Boolean,
        badgeWidthPx: Int
    ): Int {
        if (!autoShiftEnabled || Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return baseX

        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val screenW = resources.displayMetrics.widthPixels.coerceAtLeast(480)
        if (baseY > (36f * density).toInt() || baseX >= (105f * density).toInt()) return baseX

        if (cachedCutoutRightPx < 0) {
            var cutoutRight = (screenW / 2) + (18f * density).toInt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    val cutout = wm.currentWindowMetrics.windowInsets.displayCutout
                    val topRect = cutout?.boundingRects?.firstOrNull { it.top <= 40 && it.width() < screenW / 2 }
                    if (topRect != null && topRect.right > screenW / 3 && topRect.left < (screenW * 2) / 3) {
                        cutoutRight = topRect.right + (4f * density).toInt()
                    }
                }
            }
            cachedCutoutRightPx = cutoutRight
        }

        val maxSafeXBeforeCamera = (screenW - cachedCutoutRightPx - badgeWidthPx).coerceAtLeast(baseX)
        if (baseX > maxSafeXBeforeCamera) return baseX

        var extraShift = 0
        if (liveIconActive && baseX < (95f * density).toInt()) extraShift += (20f * density).toInt()
        if (vpnActive) extraShift += (8f * density).toInt()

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
                sb.append("\u200E$num\n")
                val uStart = sb.length
                sb.append(u)
                sb.setSpan(RelativeSizeSpan(0.74f), uStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            StatusBarSpeedMode.DOWNLOAD_ONLY -> {
                val (num, u) = DisplayConfigManager.formatSpeedNumberAndUnit(rxBps, unit, lang, allowDecimalAboveTen = true)
                sb.append("\u200E↓ $num\n")
                val uStart = sb.length
                sb.append(u)
                sb.setSpan(RelativeSizeSpan(0.74f), uStart, sb.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            StatusBarSpeedMode.UPLOAD_ONLY -> {
                val (num, u) = DisplayConfigManager.formatSpeedNumberAndUnit(txBps, unit, lang, allowDecimalAboveTen = true)
                sb.append("\u200E↑ $num\n")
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
            "Usage reached $usedText (Limit: $limitText)"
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

    private fun buildSilentBackgroundNotification(): Notification {
        val lang = prefs.language
        val isHybrid = displayConfig.hybridModeActive
        val title = when (lang) {
            AppLanguage.FA -> if (isHybrid) "بیت‌رادار • حالت هیبریدی کم‌مصرف" else "بیت‌رادار فعال است"
            AppLanguage.AR -> if (isHybrid) "بيت رادار • الوضع الهجين" else "بيت رادار نشط"
            AppLanguage.ZH -> if (isHybrid) "BitRadar • 混合省电模式" else "BitRadar 运行中"
            else -> if (isHybrid) "BitRadar • Hybrid Low-Power" else "BitRadar Running"
        }
        val body = when (lang) {
            AppLanguage.FA -> "نمایشگر سرعت و رصد فوق‌کم‌مصرف فعال است"
            AppLanguage.AR -> "مراقبة فائقة التوفير للنواة والعداد اليدوي"
            AppLanguage.ZH -> "超低功耗悬浮网速与核心流量追踪"
            else -> "Ultra-low-power speed & Core tracking"
        }

        return NotificationCompat.Builder(this, CHANNEL_SILENT_BG)
            .setSmallIcon(R.drawable.ic_bitradar_fg)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openAppPendingIntent)
            .build()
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
        val contentText = when (lang) {
            AppLanguage.FA -> "وای‌فای: $wifiStr  •  دیتا: $mobStr$vpnTag"
            AppLanguage.AR -> "واي فاي: $wifiStr  •  بيانات: $mobStr$vpnTag"
            AppLanguage.ZH -> "Wi-Fi: $wifiStr  •  流量: $mobStr$vpnTag"
            else -> "Wi-Fi: $wifiStr  •  Mobile: $mobStr$vpnTag"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_LIVE)
            .setContentTitle(styledTitle)
            .setContentText(contentText)
            .setColor(chosenColor)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setWhen(fixedNotifTimestampMs)
            .setShowWhen(false)
            .setSortKey("000")
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppPendingIntent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val icon = getOrCreateSpeedIcon(rxBps, txBps, mode, spdUnit, lang)
            builder.setSmallIcon(icon)
        } else {
            builder.setSmallIcon(R.drawable.ic_bitradar_fg)
        }

        return builder.build()
    }

    private fun getOrCreateSpeedIcon(
        rxBps: Long,
        txBps: Long,
        mode: StatusBarSpeedMode,
        unit: DisplayUnit,
        lang: AppLanguage
    ): IconCompat {
        val (line1, line2) = when (mode) {
            StatusBarSpeedMode.TOTAL_FACTORY -> {
                val (num, u) = DisplayConfigManager.formatSpeedNumberAndUnit(rxBps + txBps, unit, lang)
                Pair(num, u)
            }
            StatusBarSpeedMode.DOWNLOAD_ONLY -> {
                val (num, u) = DisplayConfigManager.formatSpeedNumberAndUnit(rxBps, unit, lang)
                Pair(num, "↓$u")
            }
            StatusBarSpeedMode.UPLOAD_ONLY -> {
                val (num, u) = DisplayConfigManager.formatSpeedNumberAndUnit(txBps, unit, lang)
                Pair(num, "↑$u")
            }
            StatusBarSpeedMode.BOTH -> {
                val (dNum, dUnit) = tinyLetterParts(rxBps, unit)
                val (uNum, uUnit) = tinyLetterParts(txBps, unit)
                Pair("↓$dNum$dUnit", "↑$uNum$uUnit")
            }
        }
        val key = "$mode|$line1|$line2"
        speedIconCache.get(key)?.let { return it }

        val size = 48
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        if (mode == StatusBarSpeedMode.BOTH) {
            iconPaint.strokeWidth = 0.9f
            drawTightCenteredText(canvas, line1, topY = 0f, bottomY = 22f, canvasW = size.toFloat())
            drawTightCenteredText(canvas, line2, topY = 25f, bottomY = 48f, canvasW = size.toFloat())
        } else {
            iconPaint.strokeWidth = 1.1f
            drawTightCenteredText(canvas, line1, topY = 0f, bottomY = 27f, canvasW = size.toFloat())
            iconPaint.strokeWidth = 0.8f
            drawTightCenteredText(canvas, line2, topY = 30f, bottomY = 48f, canvasW = size.toFloat())
        }
        val icon = IconCompat.createWithBitmap(bmp)
        speedIconCache.put(key, icon)
        return icon
    }

    private fun drawTightCenteredText(
        canvas: Canvas,
        text: String,
        topY: Float,
        bottomY: Float,
        canvasW: Float
    ) {
        if (text.isBlank()) return
        val targetH = (bottomY - topY).coerceAtLeast(6f)
        val maxW = canvasW - 2f

        iconPaint.textScaleX = 1.0f
        iconPaint.textSize = targetH * 1.38f
        iconPaint.getTextBounds(text, 0, text.length, iconTextBounds)

        if (iconTextBounds.height() > 0) {
            iconPaint.textSize = iconPaint.textSize * (targetH / iconTextBounds.height().toFloat())
            iconPaint.getTextBounds(text, 0, text.length, iconTextBounds)
        }

        if (iconTextBounds.width() > maxW && iconTextBounds.width() > 0) {
            val widthRatio = maxW / iconTextBounds.width().toFloat()
            if (widthRatio >= 0.72f) {
                iconPaint.textScaleX = widthRatio
            } else {
                iconPaint.textScaleX = 0.74f
                iconPaint.textSize = iconPaint.textSize * (widthRatio / 0.74f)
            }
            iconPaint.getTextBounds(text, 0, text.length, iconTextBounds)
        }

        val x = (canvasW - iconTextBounds.width()) / 2f - iconTextBounds.left
        val baseline = (topY + bottomY) / 2f - (iconTextBounds.top + iconTextBounds.bottom) / 2f
        canvas.drawText(text, x, baseline, iconPaint)
    }

    private fun tinyLetterParts(bps: Long, unit: DisplayUnit): Pair<String, String> {
        val safe = bps.coerceAtLeast(0L).toDouble()
        val isBitMode = unit == DisplayUnit.AUTO_BIT ||
            unit == DisplayUnit.KILOBIT ||
            unit == DisplayUnit.MEGABIT ||
            unit == DisplayUnit.GIGABIT

        var isLarge = false
        val (v, suffix) = if (isBitMode) {
            val bits = safe * 8.0
            when {
                unit == DisplayUnit.GIGABIT || bits >= 1_000_000_000.0 -> { isLarge = true; Pair(bits / 1_000_000_000.0, "g") }
                unit == DisplayUnit.MEGABIT || bits >= 1_000_000.0 -> { isLarge = true; Pair(bits / 1_000_000.0, "m") }
                else -> Pair(bits / 1000.0, "k")
            }
        } else {
            when {
                unit == DisplayUnit.GIGABYTE || safe >= 1024.0 * 1024.0 * 1024.0 -> { isLarge = true; Pair(safe / (1024.0 * 1024.0 * 1024.0), "G") }
                unit == DisplayUnit.MEGABYTE || safe >= 1024.0 * 1024.0 -> { isLarge = true; Pair(safe / (1024.0 * 1024.0), "M") }
                else -> Pair(safe / 1024.0, "K")
            }
        }

        val numStr = if (isLarge) {
            when {
                v >= 10.0 -> String.format(Locale.US, "%.0f", v)
                v >= 0.05 -> String.format(Locale.US, "%.1f", v)
                else -> "0"
            }
        } else {
            if (v < 0.5) "0" else v.roundToLong().toString()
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
            val silentBg = NotificationChannel(
                CHANNEL_SILENT_BG,
                "Background Floating Speed Meter",
                NotificationManager.IMPORTANCE_MIN
            ).apply {
                setSound(null, null)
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
            notifManager.createNotificationChannel(silentBg)
            notifManager.createNotificationChannel(alarm)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        isServiceRunning = false
        engine.unregisterNetworkObserver()
        runCatching { unregisterReceiver(screenReceiver) }
        removeFloatingOverlay()
        serviceScope.cancel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val PULSE_WINDOW_SECONDS = 60
        const val CHANNEL_LIVE = "bitradar_speed_status_v4"
        const val CHANNEL_SILENT_BG = "bitradar_silent_bg_v1"
        const val CHANNEL_ALARM = "bitradar_alarm_channel"
        const val LIVE_NOTIF_ID = 1001
        const val ALARM_NOTIF_ID = 1002
        const val ACTION_STOP = "com.bitradar.app.ACTION_STOP_SERVICE"
        const val ACTION_HYBRID_MODE = "com.bitradar.app.ACTION_HYBRID_MODE"
        const val ACTION_UPDATE_WIDGET = "com.bitradar.app.ACTION_UPDATE_WIDGET"
        const val ACTION_REFRESH_CONFIG = "com.bitradar.app.ACTION_REFRESH_CONFIG"

        @Volatile
        var isServiceRunning: Boolean = false
            private set

        @Volatile
        var isUiObserving: Boolean = false
            private set

        private val pulseLock = Any()
        private val sharedRxRing = LongArray(PULSE_WINDOW_SECONDS)
        private val sharedTxRing = LongArray(PULSE_WINDOW_SECONDS)
        private var ringWriteIdx: Int = 0

        @Volatile private var lastKnownNet: NetworkFilter = NetworkFilter.ALL
        @Volatile private var lastKnownVpn: Boolean = false
        @Volatile private var lastKnownToday: CombinedTraffic = CombinedTraffic()

        private val _liveSnapshot = MutableStateFlow(LiveSpeedSnapshot())
        val liveSnapshot: StateFlow<LiveSpeedSnapshot> = _liveSnapshot

        private fun pushPulseSample(rxBps: Long, txBps: Long, steps: Int) {
            synchronized(pulseLock) {
                repeat(steps.coerceIn(1, 4)) {
                    sharedRxRing[ringWriteIdx] = rxBps
                    sharedTxRing[ringWriteIdx] = txBps
                    ringWriteIdx = (ringWriteIdx + 1) % PULSE_WINDOW_SECONDS
                }
            }
        }

        private fun buildOrderedPulseLists(): Pair<List<Long>, List<Long>> {
            synchronized(pulseLock) {
                val rxList = ArrayList<Long>(PULSE_WINDOW_SECONDS)
                val txList = ArrayList<Long>(PULSE_WINDOW_SECONDS)
                var idx = ringWriteIdx
                for (i in 0 until PULSE_WINDOW_SECONDS) {
                    rxList.add(sharedRxRing[idx])
                    txList.add(sharedTxRing[idx])
                    idx++
                    if (idx >= PULSE_WINDOW_SECONDS) idx = 0
                }
                return Pair(rxList, txList)
            }
        }

        private fun emitCurrentSnapshotToUi(
            rxBps: Long,
            txBps: Long,
            activeNet: NetworkFilter,
            vpnActive: Boolean,
            todayTraffic: CombinedTraffic,
            now: Long
        ) {
            lastKnownNet = activeNet
            lastKnownVpn = vpnActive
            lastKnownToday = todayTraffic
            val (rxList, txList) = buildOrderedPulseLists()
            _liveSnapshot.value = LiveSpeedSnapshot(
                rxBytesPerSec = rxBps,
                txBytesPerSec = txBps,
                activeNetwork = activeNet,
                isVpnActive = vpnActive,
                todayTraffic = todayTraffic,
                rxHistory = rxList,
                txHistory = txList,
                intervalSeconds = 1,
                timestamp = now
            )
        }

        fun pushInAppLiveSample(
            rxBps: Long,
            txBps: Long,
            activeNet: NetworkFilter,
            vpnActive: Boolean,
            now: Long = System.currentTimeMillis()
        ) {
            pushPulseSample(rxBps, txBps, 1)
            emitCurrentSnapshotToUi(rxBps, txBps, activeNet, vpnActive, lastKnownToday, now)
        }

        fun setUiObserving(observing: Boolean) {
            isUiObserving = observing
            if (observing) {
                val (rxList, txList) = buildOrderedPulseLists()
                val latestRx = rxList.lastOrNull() ?: 0L
                val latestTx = txList.lastOrNull() ?: 0L
                _liveSnapshot.value = LiveSpeedSnapshot(
                    rxBytesPerSec = latestRx,
                    txBytesPerSec = latestTx,
                    activeNetwork = lastKnownNet,
                    isVpnActive = lastKnownVpn,
                    todayTraffic = lastKnownToday,
                    rxHistory = rxList,
                    txHistory = txList,
                    intervalSeconds = 1,
                    timestamp = System.currentTimeMillis()
                )
            }
        }

        fun enterHybridMode(context: Context) {
            val dc = DisplayConfigManager(context)
            val prefs = PrefsManager(context)
            dc.hybridModeActive = true

            val showOverlay = isFloatingOverlayEnabled(context) && canDrawOverlays(context)
            val hasKernelStats = Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                PermissionHelper.hasUsageStatsPermission(context)

            if (!showOverlay && hasKernelStats && !prefs.alarmConfig.enabled) {
                if (isServiceRunning) {
                    stop(context)
                }
            } else {
                val intent = Intent(context, TrafficMonitorService::class.java).apply {
                    action = ACTION_HYBRID_MODE
                }
                runCatching { ContextCompat.startForegroundService(context, intent) }
            }
        }

        fun syncServiceLifecycle(context: Context) {
            val dc = DisplayConfigManager(context)
            val prefs = PrefsManager(context)
            if (dc.hybridModeActive) {
                enterHybridMode(context)
                return
            }

            val needStatusBar = dc.statusBarSpeedEnabled && PermissionHelper.hasNotificationPermission(context)
            val needOverlay = isFloatingOverlayEnabled(context) && canDrawOverlays(context)
            val needLegacyRecorder = Build.VERSION.SDK_INT < Build.VERSION_CODES.M
            prefs.liveNotificationEnabled = needStatusBar || needOverlay

            if (needStatusBar || needOverlay || needLegacyRecorder) {
                val intent = Intent(context, TrafficMonitorService::class.java).apply {
                    action = ACTION_REFRESH_CONFIG
                }
                runCatching { ContextCompat.startForegroundService(context, intent) }
            } else if (isServiceRunning) {
                stop(context)
            }
        }

        fun start(context: Context) {
            syncServiceLifecycle(context)
        }

        fun stop(context: Context) {
            val intent = Intent(context, TrafficMonitorService::class.java).apply {
                action = ACTION_STOP
            }
            runCatching { context.startService(intent) }
        }

        fun refreshConfig(context: Context) {
            syncServiceLifecycle(context)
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
            return sp.getBoolean("floating_overlay_enabled", false)
        }

        fun setFloatingOverlayEnabled(context: Context, enabled: Boolean) {
            val sp = context.applicationContext.getSharedPreferences("bitradar_display_config", Context.MODE_PRIVATE)
            sp.edit().putBoolean("floating_overlay_enabled", enabled).apply()
        }

        fun isPendingOverlayEnable(context: Context): Boolean {
            val sp = context.applicationContext.getSharedPreferences("bitradar_display_config", Context.MODE_PRIVATE)
            return sp.getBoolean("pending_overlay_enable", false)
        }

        fun setPendingOverlayEnable(context: Context, pending: Boolean) {
            val sp = context.applicationContext.getSharedPreferences("bitradar_display_config", Context.MODE_PRIVATE)
            sp.edit().putBoolean("pending_overlay_enable", pending).apply()
        }
    }
}
