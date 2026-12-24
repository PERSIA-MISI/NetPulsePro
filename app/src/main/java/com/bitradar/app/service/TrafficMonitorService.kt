// BitRadar v2.4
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

    // کش حافظه‌ای برای ۳۲ آیکون پرتکرار سرعت (صفر ساخت Bitmap و صفر مصرف CPU برای اعداد تکراری مثل ۰، ۱، ۲...)
    private val speedIconCache = LruCache<String, IconCompat>(32)

    private val wakeChannel = Channel<Unit>(Channel.CONFLATED)
    @Volatile private var isScreenInteractive: Boolean = true
    @Volatile private var configRevision: Long = 1L
    @Volatile private var lastNotifWasZero: Boolean = false
    @Volatile private var lastNotifRev: Long = -1L
    @Volatile private var lastNotifPostMs: Long = 0L
    @Volatile private var lastOverlayWasZero: Boolean = false
    @Volatile private var lastOverlayRev: Long = -1L
    @Volatile private var lastRenderedNotifKey: String = ""
    @Volatile private var lastRenderedOverlayKey: String = ""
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
                    // قطع کامل ناظر شبکه در زمان خاموشی صفحه تا نوسان وای‌فای پردازنده را بیدار نکند
                    engine.unregisterNetworkObserver()
                    wakeChannel.trySend(Unit)
                }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = true
                    engine.registerNetworkObserver()
                    configRevision++
                    lastNotifWasZero = false
                    lastOverlayWasZero = false
                    wakeChannel.trySend(Unit)
                }
            }
        }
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
        val hasNotifPerm = PermissionHelper.hasNotificationPermission(this)
        val showStatusBar = displayConfig.statusBarSpeedEnabled && hasNotifPerm
        val showOverlay = isFloatingOverlayEnabled(this) && canDrawOverlays(this)

        if (action == ACTION_STOP || (!showStatusBar && !showOverlay && !hasActiveWidgets(force = true))) {
            ensureForegroundStarted(buildSilentBackgroundNotification())
            removeFloatingOverlay()
            isServiceRunning = false
            stopForeground(true)
            stopSelf()
            return START_NOT_STICKY
        }

        isServiceRunning = true
        configRevision++
        lastRenderedNotifKey = ""
        lastRenderedOverlayKey = ""
        lastNotifWasZero = false
        lastOverlayWasZero = false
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
        if (!force && now - lastWidgetCheckMs < 120_000L) return cachedHasWidgets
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
            var prevSample: PhysicalCounterSample = runCatching {
                engine.readPhysicalCounterSample()
            }.getOrDefault(
                PhysicalCounterSample(false, false, 0L, 0L, 0L, 0L, 0L, 0L)
            )
            var prevKernelSnap: KernelCumulativeSnapshot? = runCatching {
                engine.ensureManualKernelBaseline()
                engine.readKernelCumulativeSnapshot()
            }.getOrNull()

            var rawWifiRxSinceFlush = 0L
            var rawWifiTxSinceFlush = 0L
            var trafficSinceSyncBytes = 0L
            var lastKernelSyncMs = System.currentTimeMillis()
            var lastWidgetBroadcastMs = 0L
            var idleZeroStreak = 0
            var wasScreenOff = !isScreenInteractive

            var cachedToday = runCatching { engine.queryCoreUsage(TimeRange.TODAY) }.getOrDefault(CombinedTraffic())

            while (isActive) {
                val screenOn = isScreenInteractive
                val uiVisible = isUiObserving

                // خواب عمیق واقعی در زمان خاموشی صفحه: صفر بیدارباش، صفر CPU، صفر مصرف باتری
                if (!screenOn) {
                    if (trafficSinceSyncBytes >= 256L * 1024L) {
                        runCatching {
                            val nowFlush = System.currentTimeMillis()
                            val currK = engine.readKernelCumulativeSnapshot(nowFlush)
                            if (currK != null && prevKernelSnap != null && prevKernelSnap!!.anchorStartMs == currK.anchorStartMs) {
                                val kWRx = (currK.wifiRx - prevKernelSnap!!.wifiRx).coerceAtLeast(0L)
                                val kWTx = (currK.wifiTx - prevKernelSnap!!.wifiTx).coerceAtLeast(0L)
                                val kMRx = (currK.mobileRx - prevKernelSnap!!.mobileRx).coerceAtLeast(0L)
                                val kMTx = (currK.mobileTx - prevKernelSnap!!.mobileTx).coerceAtLeast(0L)
                                if (kWRx + kWTx + kMRx + kMTx > 0L) {
                                    db.addTrafficDelta(kWRx, kWTx, kMRx, kMTx, nowFlush)
                                    LiveTrafficBridge.onKernelFlushed(kWRx + kWTx > 0L, kMRx + kMTx > 0L)
                                }
                                prevKernelSnap = currK
                            }
                            trafficSinceSyncBytes = 0L
                        }
                    }
                    wasScreenOff = true
                    wakeChannel.receive()
                    continue
                }

                val configuredSec = displayConfig.refreshInterval.seconds.coerceAtLeast(1)
                val sleepDurationMs = when {
                    wasScreenOff -> 250L
                    uiVisible -> 1000L
                    idleZeroStreak >= 2 -> maxOf(4000L, configuredSec * 1000L)
                    else -> configuredSec * 1000L
                }
                val loopStartMs = System.currentTimeMillis()

                if (sleepDurationMs <= 1000L && !wasScreenOff) {
                    delay(sleepDurationMs)
                } else {
                    withTimeoutOrNull(sleepDurationMs) { wakeChannel.receive() }
                }

                if (!isScreenInteractive) continue

                try {
                    val now = System.currentTimeMillis()
                    val elapsedSec = ((now - loopStartMs) / 1000.0).coerceAtLeast(0.5)
                    val wokeFromScreenOff = wasScreenOff
                    wasScreenOff = false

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
                            val sumDelta = deltaRx + deltaTx
                            if (sumDelta > 0L) {
                                trafficSinceSyncBytes += sumDelta
                            }

                            if (prevKernelSnap != null) {
                                LiveTrafficBridge.addUnflushedPreview(cleanDeltas)
                            } else if (sumDelta > 0L) {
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

                    // کاهش چشمگیر استعلام هسته و نوشتن دیسک: حداکثر هر ۳ دقیقه (و فقط هنگام عبور حداقل ۲۵۶ کیلوبایت ترافیک)
                    val showStatusBarNow = displayConfig.statusBarSpeedEnabled &&
                        PermissionHelper.hasNotificationPermission(this@TrafficMonitorService)
                    val needTodayStats = showStatusBarNow || hasActiveWidgets() || prefs.alarmConfig.enabled

                    val kernelIntervalMs = 180_000L
                    if ((trafficSinceSyncBytes >= 256L * 1024L && (now - lastKernelSyncMs >= kernelIntervalMs)) || wokeFromScreenOff) {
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

                        if (needTodayStats) {
                            cachedToday = engine.queryCoreUsage(TimeRange.TODAY)
                            if (hasActiveWidgets()) {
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
                            if (prefs.alarmConfig.enabled) {
                                checkUsageAlarm(cachedToday)
                            }
                        }
                    }

                    val secRxBps = if (wokeFromScreenOff) 0L else (deltaRx / elapsedSec).toLong()
                    val secTxBps = if (wokeFromScreenOff) 0L else (deltaTx / elapsedSec).toLong()

                    // حذف نویز ریز زیر ۵۱۲ بایت بر ثانیه برای جلوگیری از بیدار ماندن چرخه رندر و مصرف باتری
                    val isEffectivelyIdle = (secRxBps + secTxBps) < 512L
                    if (isEffectivelyIdle) {
                        if (idleZeroStreak < 100) idleZeroStreak++
                    } else {
                        idleZeroStreak = 0
                    }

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
                    val isZeroDisplay = dispRx == 0L && dispTx == 0L

                    // نمایشگر شناور رنگی (بسیار سبک؛ در حالت صفر بدون هیچ تماس WindowManager)
                    if (!(isZeroDisplay && lastOverlayWasZero && lastOverlayRev == revNow && overlayView != null)) {
                        syncFloatingOverlay(dispRx, dispTx, vpnActive, forceUpdate = false)
                        lastOverlayWasZero = isZeroDisplay
                        lastOverlayRev = revNow
                    }

                    // آیکون کنار ساعت (محدودکننده سخت‌گیرانه IPC: در بیکاری صفر تماس، در فعالیت حداقل ۳ ثانیه فاصله)
                    if (showStatusBarNow) {
                        val notifMinGapMs = maxOf(3000L, configuredSec * 1000L)
                        val canPostNotif = (now - lastNotifPostMs >= notifMinGapMs) || (lastNotifRev != revNow)
                        if (canPostNotif && !(isZeroDisplay && lastNotifWasZero && lastNotifRev == revNow && lastRenderedStatusBarEnabled == true)) {
                            val notifKey = computeRenderKey(
                                dispRx,
                                dispTx,
                                vpnActive,
                                cachedToday.grandTotal / (2L * 1024L * 1024L)
                            )
                            if (notifKey != lastRenderedNotifKey || lastRenderedStatusBarEnabled != true) {
                                lastRenderedNotifKey = notifKey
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
                            lastNotifWasZero = isZeroDisplay
                            lastNotifRev = revNow
                        }
                    } else if (lastRenderedStatusBarEnabled != false) {
                        lastRenderedStatusBarEnabled = false
                        lastRenderedNotifKey = ""
                        lastNotifWasZero = false
                        runCatching { notifManager.notify(LIVE_NOTIF_ID, buildSilentBackgroundNotification()) }
                    }

                    if (hasActiveWidgets()) {
                        val widgetMinGapMs = if (!isZeroDisplay) 20_000L else 60_000L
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

    private fun syncFloatingOverlay(rxBps: Long, txBps: Long, vpnActive: Boolean, forceUpdate: Boolean) {
        val shouldShow = isFloatingOverlayEnabled(this) && canDrawOverlays(this)
        val baseX = displayConfig.floatingRightX
        val baseY = displayConfig.floatingTopY
        val autoShift = displayConfig.autoShiftNearCamera
        val liveIconActive = displayConfig.statusBarSpeedEnabled && PermissionHelper.hasNotificationPermission(this)
        val key = computeRenderKey(
            rxBps,
            txBps,
            vpnActive,
            (baseX * 1000L) + baseY + (if (autoShift) 1 else 0) + (if (liveIconActive) 2 else 0)
        )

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
                val minWidthPx = TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP,
                    46f,
                    resources.displayMetrics
                ).toInt()

                val tv = TextView(this).apply {
                    typeface = condensedBoldTypeface
                    gravity = Gravity.CENTER
                    minWidth = minWidthPx
                    maxLines = 2
                    includeFontPadding = false
                    setLineSpacing(0f, 0.88f)
                    setPadding(10, 3, 10, 3)
                    setShadowLayer(3f, 0f, 1.2f, Color.BLACK)
                }

                val winType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                } else {
                    @Suppress("DEPRECATION")
                    WindowManager.LayoutParams.TYPE_PHONE
                }

                val targetX = computeAutoShiftedRightX(wm, baseX, baseY, autoShift, liveIconActive, vpnActive, minWidthPx)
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
                            configRevision++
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
                if (cachedOverlayBg == null || cachedOverlayBgColor != colorArgb) {
                    cachedOverlayBgColor = colorArgb
                    cachedOverlayBg = GradientDrawable().apply {
                        shape = GradientDrawable.RECTANGLE
                        cornerRadius = 18f
                        setColor(0x9E050914.toInt())
                        setStroke(2, (colorArgb and 0x00FFFFFF) or 0xA8000000.toInt())
                    }
                    tv.background = cachedOverlayBg
                } else if (tv.background !== cachedOverlayBg) {
                    tv.background = cachedOverlayBg
                }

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

    private fun computeAutoShiftedRightX(
        wm: WindowManager,
        baseX: Int,
        baseY: Int,
        autoShiftEnabled: Boolean,
        liveIconActive: Boolean,
        vpnActive: Boolean,
        badgeWidthPx: Int
    ): Int {
        if (!autoShiftEnabled || baseY > 95 || baseX >= 260) return baseX

        val screenW = resources.displayMetrics.widthPixels.coerceAtLeast(720)
        if (cachedCutoutRightPx < 0) {
            var cutoutRight = (screenW / 2) + 52
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                runCatching {
                    val cutout = wm.currentWindowMetrics.windowInsets.displayCutout
                    val topRect = cutout?.boundingRects?.firstOrNull { it.top <= 40 && it.width() < screenW / 2 }
                    if (topRect != null && topRect.right > screenW / 3 && topRect.left < (screenW * 2) / 3) {
                        cutoutRight = topRect.right + 10
                    }
                }
            }
            cachedCutoutRightPx = cutoutRight
        }

        val maxSafeXBeforeCamera = (screenW - cachedCutoutRightPx - badgeWidthPx).coerceAtLeast(baseX)
        if (baseX > maxSafeXBeforeCamera) return baseX

        var extraShift = 0
        if (liveIconActive && baseX < 250) extraShift += 58
        if (vpnActive) extraShift += 24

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

    private fun buildSilentBackgroundNotification(): Notification {
        val lang = prefs.language
        val title = if (lang == AppLanguage.FA) "بیت‌رادار فعال است" else "BitRadar Running"
        val body = if (lang == AppLanguage.FA) "نمایشگر شناور و ثبت مصرف در پس‌زمینه" else "Floating speed meter & usage tracking active"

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
        val contentText = if (lang == AppLanguage.FA) {
            "وای‌فای: $wifiStr  •  دیتا: $mobStr$vpnTag"
        } else {
            "Wi-Fi: $wifiStr  •  Mobile: $mobStr$vpnTag"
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

        fun syncServiceLifecycle(context: Context) {
            val dc = DisplayConfigManager(context)
            val prefs = PrefsManager(context)
            val needStatusBar = dc.statusBarSpeedEnabled && PermissionHelper.hasNotificationPermission(context)
            val needOverlay = isFloatingOverlayEnabled(context) && canDrawOverlays(context)
            prefs.liveNotificationEnabled = needStatusBar || needOverlay

            if (needStatusBar || needOverlay) {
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
