// BitRadar v2.7
package com.bitradar.app

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitradar.app.core.CoreTrafficEngine
import com.bitradar.app.core.KeepAliveHelper
import com.bitradar.app.core.PermissionHelper
import com.bitradar.app.core.SignalRadarEngine
import com.bitradar.app.core.SpeedTestEngine
import com.bitradar.app.data.AppLanguage
import com.bitradar.app.data.AppUsageItem
import com.bitradar.app.data.CombinedTraffic
import com.bitradar.app.data.DisplayConfigManager
import com.bitradar.app.data.HourlyPoint
import com.bitradar.app.data.ManualPeriod
import com.bitradar.app.data.NetworkFilter
import com.bitradar.app.data.PrefsManager
import com.bitradar.app.data.RefreshInterval
import com.bitradar.app.data.SpeedTestConfig
import com.bitradar.app.data.SpeedTestState
import com.bitradar.app.data.TimeRange
import com.bitradar.app.data.TrafficDatabase
import com.bitradar.app.data.UserIpInfo
import com.bitradar.app.data.getAppStrings
import com.bitradar.app.data.isRtl
import com.bitradar.app.service.TrafficMonitorService
import com.bitradar.app.ui.screens.AppsUsageScreen
import com.bitradar.app.ui.screens.CoreMonitorScreen
import com.bitradar.app.ui.screens.InitialSetupDialog
import com.bitradar.app.ui.screens.ManualCounterScreen
import com.bitradar.app.ui.screens.RadarScreen
import com.bitradar.app.ui.screens.SettingsScreen
import com.bitradar.app.ui.screens.SpeedTestScreen
import com.bitradar.app.ui.screens.UserGuideDialog
import com.bitradar.app.ui.theme.BitRadarTheme
import com.bitradar.app.ui.theme.GlassBackground
import com.bitradar.app.ui.theme.LocalGlassPalette
import com.bitradar.app.widget.BitRadarWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

class MainActivity : ComponentActivity() {

    private lateinit var prefs: PrefsManager
    private lateinit var displayConfig: DisplayConfigManager
    private lateinit var db: TrafficDatabase
    private lateinit var coreEngine: CoreTrafficEngine
    private lateinit var speedEngine: SpeedTestEngine

    private var lazyRadarEngine: SignalRadarEngine? = null

    private fun obtainRadarEngine(): SignalRadarEngine {
        return lazyRadarEngine ?: SignalRadarEngine(this).also { lazyRadarEngine = it }
    }

    private fun releaseRadarEngine() {
        lazyRadarEngine = null
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private var resumeTick by mutableIntStateOf(0)
    private var isAppForeground by mutableStateOf(true)

    private val runtimePermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        resumeTick++
        TrafficMonitorService.syncServiceLifecycle(this)
    }

    private val notifPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        displayConfig.pendingStatusBarEnable = false
        displayConfig.statusBarSpeedEnabled = granted
        resumeTick++
        TrafficMonitorService.syncServiceLifecycle(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = PrefsManager(this)
        displayConfig = DisplayConfigManager(this)
        db = TrafficDatabase(this)
        coreEngine = CoreTrafficEngine(this, db, prefs)
        speedEngine = SpeedTestEngine()

        if (!displayConfig.v23DefaultsInitialized) {
            displayConfig.v23DefaultsInitialized = true
            displayConfig.refreshInterval = RefreshInterval.SEC_2
            displayConfig.pendingStatusBarEnable = false
            TrafficMonitorService.setPendingOverlayEnable(this, false)
            if (!PermissionHelper.hasNotificationPermission(this)) {
                displayConfig.statusBarSpeedEnabled = false
            }
            if (!TrafficMonitorService.canDrawOverlays(this)) {
                TrafficMonitorService.setFloatingOverlayEnabled(this, false)
            }
        }

        displayConfig.hybridModeActive = false
        coreEngine.ensureManualKernelBaseline()
        TrafficMonitorService.syncServiceLifecycle(this)

        setContent {
            BitRadarRootApp(
                resumeTick = resumeTick,
                isAppForeground = isAppForeground,
                prefs = prefs,
                displayConfig = displayConfig,
                db = db,
                coreEngine = coreEngine,
                speedEngine = speedEngine,
                obtainRadarEngine = { obtainRadarEngine() },
                releaseRadarEngine = { releaseRadarEngine() },
                onRequestRuntimePerms = { requestAllRuntimePermissions() },
                onRequestNotifPermission = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        PermissionHelper.openNotificationSettings(this)
                    }
                },
                onFullExitApp = { performFullExit() },
                onEnterHybridApp = { toastMsg -> performEnterHybridMode(toastMsg) }
            )
        }
    }

    private fun performFullExit() {
        speedEngine.cancel()
        releaseRadarEngine()
        displayConfig.hybridModeActive = false
        TrafficMonitorService.setUiObserving(false)
        TrafficMonitorService.stop(this)
        finishAffinity()
    }

    private fun performEnterHybridMode(toastMsg: String) {
        speedEngine.cancel()
        releaseRadarEngine()
        coreEngine.ensureManualKernelBaseline()
        TrafficMonitorService.setUiObserving(false)
        TrafficMonitorService.enterHybridMode(this)
        runCatching { Toast.makeText(this, toastMsg, Toast.LENGTH_SHORT).show() }
        moveTaskToBack(true)
    }

    override fun onStart() {
        super.onStart()
        isAppForeground = true
        TrafficMonitorService.setUiObserving(true)
    }

    override fun onStop() {
        super.onStop()
        isAppForeground = false
        TrafficMonitorService.setUiObserving(false)
        releaseRadarEngine()
    }

    override fun onResume() {
        super.onResume()
        isAppForeground = true
        TrafficMonitorService.setUiObserving(true)
        if (displayConfig.hybridModeActive) {
            displayConfig.hybridModeActive = false
        }
        syncPendingPermissionsAndService()

        mainHandler.postDelayed({
            if (!isFinishing && !isDestroyed && isAppForeground) {
                syncPendingPermissionsAndService()
            }
        }, 400L)
    }

    private fun syncPendingPermissionsAndService() {
        coreEngine.ensureManualKernelBaseline()

        if (TrafficMonitorService.isPendingOverlayEnable(this) && TrafficMonitorService.canDrawOverlays(this)) {
            TrafficMonitorService.setPendingOverlayEnable(this, false)
            TrafficMonitorService.setFloatingOverlayEnabled(this, true)
        }
        if (displayConfig.pendingStatusBarEnable && PermissionHelper.hasNotificationPermission(this)) {
            displayConfig.pendingStatusBarEnable = false
            displayConfig.statusBarSpeedEnabled = true
        }

        resumeTick++
        TrafficMonitorService.syncServiceLifecycle(this)
        BitRadarWidgetProvider.requestUpdate(this)
    }

    private fun requestAllRuntimePermissions() {
        val list = mutableListOf(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_PHONE_STATE
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        runtimePermLauncher.launch(list.toTypedArray())
    }
}

/**
 * مسیریاب هوشمند و خودکار تنظیمات برای تمامی برندهای اندروید
 * (شیائومی/ردمی/پوکو، سامسونگ، هواوی/آنر، اوپو/ریلمی/وان‌پلاس، ویوو، ایسوس، سونی و اندروید خام)
 */
private object OemSettingsRouter {

    private val brand: String
        get() = "${Build.MANUFACTURER} ${Build.BRAND}".lowercase(Locale.US)

    fun isXiaomiFamily(): Boolean =
        brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco")

    fun isBatteryUnrestricted(context: Context, visitedFallback: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val standardOk = runCatching { pm?.isIgnoringBatteryOptimizations(context.packageName) == true }.getOrDefault(false)
        if (standardOk) return true
        // در MIUI/HyperOS شیائومی، انتخاب گزینه «بدون محدودیت» در صفحه باتری اختصاصی PowerKeeper
        // گاهی پرچم استاندارد اندروید را تغییر نمی‌دهد؛ بنابراین پس از تنظیم در آن صفحه، وضعیت تاییدشده در نظر گرفته می‌شود.
        if (isXiaomiFamily() && visitedFallback) return true
        return false
    }

    fun openBatterySettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
            openAppDetailsSettings(context)
            return
        }
        val pkg = context.packageName
        val candidates = mutableListOf<Intent>()

        when {
            isXiaomiFamily() -> {
                candidates.add(Intent().apply {
                    component = ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
                    putExtra("package_name", pkg)
                    putExtra("package_label", "BitRadar")
                })
                candidates.add(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg")))
            }
            brand.contains("samsung") -> {
                candidates.add(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg")))
                candidates.add(Intent().apply {
                    component = ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity")
                })
            }
            brand.contains("huawei") || brand.contains("honor") -> {
                candidates.add(Intent().apply {
                    component = ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")
                })
                candidates.add(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg")))
            }
            brand.contains("oppo") || brand.contains("realme") || brand.contains("oneplus") -> {
                candidates.add(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg")))
                candidates.add(Intent().apply {
                    component = ComponentName("com.coloros.oppoguardelf", "com.coloros.powermanager.fuelgaue.PowerUsageModelActivity")
                })
            }
            brand.contains("vivo") || brand.contains("iqoo") -> {
                candidates.add(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg")))
                candidates.add(Intent().apply {
                    component = ComponentName("com.vivo.abe", "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity")
                })
            }
            else -> {
                candidates.add(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$pkg")))
            }
        }
        candidates.add(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        candidates.add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))

        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return
        }
    }

    fun openAutoStartSettings(context: Context) {
        val candidates = mutableListOf<Intent>()
        when {
            isXiaomiFamily() -> {
                candidates.add(Intent().setComponent(ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")))
            }
            brand.contains("huawei") || brand.contains("honor") -> {
                candidates.add(Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity")))
                candidates.add(Intent().setComponent(ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity")))
            }
            brand.contains("oppo") || brand.contains("realme") -> {
                candidates.add(Intent().setComponent(ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity")))
                candidates.add(Intent().setComponent(ComponentName("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity")))
            }
            brand.contains("oneplus") -> {
                candidates.add(Intent().setComponent(ComponentName("com.oneplus.security", "com.oneplus.security.chainlaunch.view.ChainLaunchAppListActivity")))
            }
            brand.contains("vivo") || brand.contains("iqoo") -> {
                candidates.add(Intent().setComponent(ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity")))
                candidates.add(Intent().setComponent(ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity")))
            }
            brand.contains("samsung") -> {
                candidates.add(Intent().setComponent(ComponentName("com.samsung.android.lool", "com.samsung.android.sm.ui.battery.BatteryActivity")))
            }
            brand.contains("asus") -> {
                candidates.add(Intent().setComponent(ComponentName("com.asus.mobilemanager", "com.asus.mobilemanager.autostart.AutoStartActivity")))
            }
        }
        candidates.add(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))

        for (intent in candidates) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val ok = runCatching {
                context.startActivity(intent)
                true
            }.getOrDefault(false)
            if (ok) return
        }
    }
}

private fun openAppDetailsSettings(context: Context) {
    val intent = Intent(
        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
        Uri.parse("package:${context.packageName}")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

@Composable
private fun BitRadarRootApp(
    resumeTick: Int,
    isAppForeground: Boolean,
    prefs: PrefsManager,
    displayConfig: DisplayConfigManager,
    db: TrafficDatabase,
    coreEngine: CoreTrafficEngine,
    speedEngine: SpeedTestEngine,
    obtainRadarEngine: () -> SignalRadarEngine,
    releaseRadarEngine: () -> Unit,
    onRequestRuntimePerms: () -> Unit,
    onRequestNotifPermission: () -> Unit,
    onFullExitApp: () -> Unit,
    onEnterHybridApp: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val appVersionLabel = remember(context) {
        runCatching {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val vName = pInfo.versionName ?: "2.7"
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode.toLong()
            }
            "v$vName (Build $vCode)"
        }.getOrDefault("v2.7 (Build 17)")
    }

    var language by remember { mutableStateOf(prefs.language) }
    var isDark by remember { mutableStateOf(prefs.isDarkMode) }
    var themeStyle by remember { mutableStateOf(prefs.themeStyle) }
    var volumeUnit by remember { mutableStateOf(prefs.volumeUnit) }
    var speedUnit by remember { mutableStateOf(prefs.speedUnit) }
    var statusBarSpeedEnabled by remember { mutableStateOf(displayConfig.statusBarSpeedEnabled) }
    var alarmConfig by remember { mutableStateOf(prefs.alarmConfig) }

    var statusBarMode by remember { mutableStateOf(displayConfig.statusBarMode) }
    var statusBarColor by remember { mutableStateOf(displayConfig.statusBarColor) }
    var floatingOverlayEnabled by remember { mutableStateOf(TrafficMonitorService.isFloatingOverlayEnabled(context)) }
    var autoShiftNearCamera by remember { mutableStateOf(displayConfig.autoShiftNearCamera) }
    var floatingSpeedSize by remember { mutableStateOf(displayConfig.floatingSpeedSize) }
    var floatingRightX by remember { mutableIntStateOf(displayConfig.floatingRightX) }
    var floatingTopY by remember { mutableIntStateOf(displayConfig.floatingTopY) }
    var refreshInterval by remember { mutableStateOf(displayConfig.refreshInterval) }
    var widgetCoreScope by remember { mutableStateOf(displayConfig.widgetCoreScope) }
    var widgetShowManual by remember { mutableStateOf(displayConfig.widgetShowManual) }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var showGuide by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(selectedTab, isAppForeground) {
        if (selectedTab != 4 || !isAppForeground) {
            releaseRadarEngine()
        }
    }

    var hasUsagePerm by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.M || PermissionHelper.hasUsageStatsPermission(context)
        )
    }
    var hasLocationPerm by remember { mutableStateOf(PermissionHelper.hasLocationPermission(context)) }
    var hasPhonePerm by remember { mutableStateOf(PermissionHelper.hasPhoneStatePermission(context)) }
    var hasNotifPerm by remember { mutableStateOf(PermissionHelper.hasNotificationPermission(context)) }
    var hasOverlayPerm by remember { mutableStateOf(TrafficMonitorService.canDrawOverlays(context)) }
    var hasBatteryExemption by remember {
        mutableStateOf(OemSettingsRouter.isBatteryUnrestricted(context, displayConfig.batterySettingsVisited))
    }
    var hasKeepAlive by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.R || KeepAliveHelper.isUnusedAppPauseDisabled(context)
        )
    }
    var hasRestrictedUnlocked by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                hasUsagePerm ||
                hasOverlayPerm ||
                displayConfig.restrictedSettingsVisited
        )
    }

    var showSetupWizard by rememberSaveable {
        mutableStateOf(
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.M &&
                !prefs.firstLaunchDone &&
                (!hasUsagePerm || !hasBatteryExemption || !hasKeepAlive)
        )
    }

    LaunchedEffect(resumeTick, selectedTab) {
        hasUsagePerm = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || PermissionHelper.hasUsageStatsPermission(context)
        hasLocationPerm = PermissionHelper.hasLocationPermission(context)
        hasPhonePerm = PermissionHelper.hasPhoneStatePermission(context)
        hasNotifPerm = PermissionHelper.hasNotificationPermission(context)
        hasOverlayPerm = TrafficMonitorService.canDrawOverlays(context)
        statusBarSpeedEnabled = displayConfig.statusBarSpeedEnabled
        floatingOverlayEnabled = TrafficMonitorService.isFloatingOverlayEnabled(context)
        hasBatteryExemption = OemSettingsRouter.isBatteryUnrestricted(context, displayConfig.batterySettingsVisited)
        hasKeepAlive = Build.VERSION.SDK_INT < Build.VERSION_CODES.R || KeepAliveHelper.isUnusedAppPauseDisabled(context)
        hasRestrictedUnlocked = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            hasUsagePerm ||
            hasOverlayPerm ||
            displayConfig.restrictedSettingsVisited
        floatingRightX = displayConfig.floatingRightX
        floatingTopY = displayConfig.floatingTopY
    }

    var coreRange by rememberSaveable { mutableStateOf(TimeRange.TODAY) }
    var coreFilter by rememberSaveable { mutableStateOf(NetworkFilter.ALL) }
    var coreTraffic by remember { mutableStateOf(CombinedTraffic()) }
    var chartPoints by remember { mutableStateOf<List<HourlyPoint>>(emptyList()) }

    var manualPeriod by rememberSaveable { mutableStateOf(ManualPeriod.SINCE_RESET) }
    var manualFilter by rememberSaveable { mutableStateOf(NetworkFilter.ALL) }
    var manualTraffic by remember { mutableStateOf(CombinedTraffic()) }
    var wifiResetAt by remember { mutableStateOf(prefs.manualResetWifiAt) }
    var mobileResetAt by remember { mutableStateOf(prefs.manualResetMobileAt) }

    var appsRange by rememberSaveable { mutableStateOf(TimeRange.TODAY) }
    var appsFilter by rememberSaveable { mutableStateOf(NetworkFilter.ALL) }
    var appItems by remember { mutableStateOf<List<AppUsageItem>>(emptyList()) }
    var appsLoading by remember { mutableStateOf(false) }

    var speedConfig by remember { mutableStateOf(SpeedTestConfig()) }
    var speedState by remember { mutableStateOf(SpeedTestState()) }
    var userIpInfo by remember { mutableStateOf(UserIpInfo()) }
    var speedJob by remember { mutableStateOf<Job?>(null) }
    var ipLookupJob by remember { mutableStateOf<Job?>(null) }

    var manualRefreshCounter by remember { mutableIntStateOf(0) }

    LaunchedEffect(isAppForeground, selectedTab, statusBarSpeedEnabled, floatingOverlayEnabled) {
        if (!isAppForeground || (selectedTab != 0 && selectedTab != 1)) return@LaunchedEffect
        delay(300L)
        if (TrafficMonitorService.isServiceRunning) return@LaunchedEffect

        withContext(Dispatchers.IO) {
            var prev = coreEngine.readPhysicalCounterSample()
            var prevElapsed = android.os.SystemClock.elapsedRealtime()
            val legacyApi = Build.VERSION.SDK_INT < Build.VERSION_CODES.M
            while (isActive && !TrafficMonitorService.isServiceRunning) {
                delay(1000L)
                val currElapsed = android.os.SystemClock.elapsedRealtime()
                val dtSec = ((currElapsed - prevElapsed) / 1000.0).coerceAtLeast(0.8)
                val curr = coreEngine.readPhysicalCounterSample()
                val vpn = coreEngine.isVpnActive()
                val net = coreEngine.getActivePhysicalNetwork()
                if (curr.valid && prev.valid && prev.fromProcNetDev == curr.fromProcNetDev) {
                    val deltas = coreEngine.computeCleanLiveDeltas(prev, curr, vpn)
                    if (legacyApi && deltas.grandTotal > 0L) {
                        db.addTrafficDelta(deltas.wifi.rxBytes, deltas.wifi.txBytes, deltas.mobile.rxBytes, deltas.mobile.txBytes)
                    }
                    TrafficMonitorService.pushInAppLiveSample(
                        rxBps = (deltas.totalRx / dtSec).toLong(),
                        txBps = (deltas.totalTx / dtSec).toLong(),
                        activeNet = net,
                        vpnActive = vpn
                    )
                }
                prev = curr
                prevElapsed = currElapsed
            }
        }
    }

    LaunchedEffect(isAppForeground, selectedTab, coreRange, resumeTick, manualRefreshCounter) {
        if (!isAppForeground || selectedTab != 0) return@LaunchedEffect
        val pts = withContext(Dispatchers.IO) {
            runCatching { coreEngine.queryCoreChartPoints(coreRange) }.getOrDefault(emptyList())
        }
        chartPoints = pts
    }

    LaunchedEffect(isAppForeground, selectedTab, coreRange, manualPeriod, resumeTick, manualRefreshCounter) {
        if (!isAppForeground || (selectedTab != 0 && selectedTab != 1)) return@LaunchedEffect
        while (isActive) {
            withContext(Dispatchers.IO) {
                if (selectedTab == 0) {
                    coreTraffic = coreEngine.queryCoreUsage(coreRange)
                } else if (selectedTab == 1) {
                    manualTraffic = coreEngine.queryManualUsage(manualPeriod)
                }
            }
            delay(6000L)
        }
    }

    LaunchedEffect(isAppForeground, selectedTab, appsRange, resumeTick, manualRefreshCounter) {
        if (!isAppForeground || selectedTab != 2) return@LaunchedEffect
        if (appItems.isEmpty()) appsLoading = true
        while (isActive) {
            val updated = withContext(Dispatchers.IO) {
                runCatching { coreEngine.queryPerAppUsage(appsRange) }.getOrDefault(emptyList())
            }
            appItems = updated
            appsLoading = false
            delay(8000L)
        }
    }

    val strings = remember(language) { getAppStrings(language) }

    val openBatteryAction = {
        displayConfig.batterySettingsVisited = true
        OemSettingsRouter.openBatterySettings(context)
    }

    val openRestrictedAction = {
        displayConfig.restrictedSettingsVisited = true
        hasRestrictedUnlocked = true
        openAppDetailsSettings(context)
    }

    val fullExitHandler = {
        speedJob?.cancel()
        ipLookupJob?.cancel()
        onFullExitApp()
    }

    val hybridModeHandler = {
        speedJob?.cancel()
        ipLookupJob?.cancel()
        onEnterHybridApp(strings.hybridToast)
    }

    BitRadarTheme(
        themeStyle = themeStyle,
        isDark = isDark,
        isRtl = language.isRtl()
    ) {
        GlassBackground {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                Box(modifier = Modifier.weight(1f)) {
                    when (selectedTab) {
                        0 -> CoreMonitorScreen(
                            strings = strings,
                            lang = language,
                            volumeUnit = volumeUnit,
                            speedUnit = speedUnit,
                            liveSnapshotFlow = TrafficMonitorService.liveSnapshot,
                            selectedRange = coreRange,
                            onRangeChange = { coreRange = it },
                            selectedFilter = coreFilter,
                            onFilterChange = { coreFilter = it },
                            coreTraffic = coreTraffic,
                            chartPoints = chartPoints,
                            hasUsagePermission = hasUsagePerm,
                            onRequestUsagePermission = { PermissionHelper.openUsageAccessSettings(context) },
                            onFullExit = fullExitHandler,
                            onEnterHybridMode = hybridModeHandler,
                            onOpenGuide = { showGuide = true }
                        )

                        1 -> ManualCounterScreen(
                            strings = strings,
                            lang = language,
                            volumeUnit = volumeUnit,
                            speedUnit = speedUnit,
                            liveSnapshotFlow = TrafficMonitorService.liveSnapshot,
                            selectedPeriod = manualPeriod,
                            onPeriodChange = { manualPeriod = it },
                            selectedFilter = manualFilter,
                            onFilterChange = { manualFilter = it },
                            manualTraffic = manualTraffic,
                            wifiResetAt = wifiResetAt,
                            mobileResetAt = mobileResetAt,
                            onReset = { filter ->
                                val now = System.currentTimeMillis()
                                scope.launch(Dispatchers.IO) {
                                    coreEngine.resetManualCounter(filter, now)
                                    val fresh = coreEngine.queryManualUsage(manualPeriod)
                                    withContext(Dispatchers.Main) {
                                        if (filter == NetworkFilter.ALL || filter == NetworkFilter.WIFI) wifiResetAt = now
                                        if (filter == NetworkFilter.ALL || filter == NetworkFilter.MOBILE) mobileResetAt = now
                                        manualTraffic = fresh
                                        manualRefreshCounter++
                                        BitRadarWidgetProvider.requestUpdate(context)
                                    }
                                }
                            },
                            onFullExit = fullExitHandler,
                            onEnterHybridMode = hybridModeHandler
                        )

                        2 -> AppsUsageScreen(
                            strings = strings,
                            lang = language,
                            volumeUnit = volumeUnit,
                            speedUnit = speedUnit,
                            apps = appItems,
                            isLoading = appsLoading,
                            selectedRange = appsRange,
                            onRangeChange = { appsRange = it },
                            selectedFilter = appsFilter,
                            onFilterChange = { appsFilter = it },
                            hasUsagePermission = hasUsagePerm,
                            onRequestUsagePermission = { PermissionHelper.openUsageAccessSettings(context) },
                            onFullExit = fullExitHandler,
                            onEnterHybridMode = hybridModeHandler
                        )

                        3 -> SpeedTestScreen(
                            strings = strings,
                            lang = language,
                            speedUnit = speedUnit,
                            servers = speedEngine.servers,
                            config = speedConfig,
                            onConfigChange = { speedConfig = it },
                            state = speedState,
                            userIpInfo = userIpInfo,
                            onFetchUserIp = {
                                ipLookupJob?.cancel()
                                ipLookupJob = scope.launch {
                                    userIpInfo = userIpInfo.copy(isLoading = true, error = null)
                                    val fetched = speedEngine.fetchUserIpInfo(isFa = language == AppLanguage.FA)
                                    userIpInfo = fetched
                                    if (fetched.ip.isNotBlank()) {
                                        speedState = speedState.copy(
                                            userIp = fetched.ip,
                                            userCountryCode = fetched.countryCode,
                                            userCountryName = fetched.countryName,
                                            userCity = fetched.city,
                                            userFlagEmoji = fetched.flagEmoji
                                        )
                                    }
                                }
                            },
                            isVpnCurrentlyActive = coreEngine.isVpnActive(forceRefresh = true),
                            onStartSpeedTest = {
                                speedJob?.cancel()
                                speedJob = scope.launch {
                                    speedEngine.runSpeedTest(
                                        config = speedConfig,
                                        isVpnActive = coreEngine.isVpnActive(forceRefresh = true),
                                        isFa = language == AppLanguage.FA
                                    ) { updated ->
                                        speedState = updated
                                        if (updated.userIp.isNotBlank()) {
                                            userIpInfo = UserIpInfo(
                                                ip = updated.userIp,
                                                countryCode = updated.userCountryCode,
                                                countryName = updated.userCountryName,
                                                city = updated.userCity,
                                                isp = updated.userIsp,
                                                flagEmoji = updated.userFlagEmoji,
                                                isLoading = false,
                                                error = null
                                            )
                                        }
                                    }
                                }
                            },
                            onStopTest = {
                                speedEngine.cancel()
                                speedJob?.cancel()
                                speedState = speedState.copy(isRunning = false)
                            },
                            onRunCustomPing = { host ->
                                speedJob?.cancel()
                                speedJob = scope.launch {
                                    speedEngine.runCustomPing(
                                        hostInput = host,
                                        isVpnActive = coreEngine.isVpnActive(forceRefresh = true),
                                        isFa = language == AppLanguage.FA
                                    ) { updated -> speedState = updated }
                                }
                            }
                        )

                        4 -> if (isAppForeground) {
                            val activeRadarEngine = remember { obtainRadarEngine() }
                            RadarScreen(
                                strings = strings,
                                lang = language,
                                radarEngine = activeRadarEngine,
                                hasLocationPermission = hasLocationPerm,
                                hasPhonePermission = hasPhonePerm,
                                onRequestPermissions = onRequestRuntimePerms
                            )
                        }

                        5 -> SettingsScreen(
                            strings = strings,
                            lang = language,
                            appVersionLabel = appVersionLabel,
                            onLanguageChange = {
                                language = it
                                prefs.language = it
                                TrafficMonitorService.syncServiceLifecycle(context)
                                BitRadarWidgetProvider.requestUpdate(context)
                            },
                            isDark = isDark,
                            onDarkChange = {
                                isDark = it
                                prefs.isDarkMode = it
                            },
                            themeStyle = themeStyle,
                            onThemeStyleChange = {
                                themeStyle = it
                                prefs.themeStyle = it
                            },
                            volumeUnit = volumeUnit,
                            onVolumeUnitChange = {
                                volumeUnit = it
                                prefs.volumeUnit = it
                                TrafficMonitorService.syncServiceLifecycle(context)
                                BitRadarWidgetProvider.requestUpdate(context)
                            },
                            speedUnit = speedUnit,
                            onSpeedUnitChange = {
                                speedUnit = it
                                prefs.speedUnit = it
                                TrafficMonitorService.syncServiceLifecycle(context)
                                BitRadarWidgetProvider.requestUpdate(context)
                            },
                            statusBarMode = statusBarMode,
                            onStatusBarModeChange = {
                                statusBarMode = it
                                displayConfig.statusBarMode = it
                                TrafficMonitorService.syncServiceLifecycle(context)
                                BitRadarWidgetProvider.requestUpdate(context)
                            },
                            statusBarColor = statusBarColor,
                            onStatusBarColorChange = {
                                statusBarColor = it
                                displayConfig.statusBarColor = it
                                TrafficMonitorService.syncServiceLifecycle(context)
                                BitRadarWidgetProvider.requestUpdate(context)
                            },
                            liveNotification = statusBarSpeedEnabled,
                            onLiveNotificationChange = { enabled ->
                                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotifPerm) {
                                    displayConfig.pendingStatusBarEnable = true
                                    onRequestNotifPermission()
                                } else {
                                    displayConfig.pendingStatusBarEnable = false
                                    statusBarSpeedEnabled = enabled
                                    displayConfig.statusBarSpeedEnabled = enabled
                                    TrafficMonitorService.syncServiceLifecycle(context)
                                }
                            },
                            floatingOverlayEnabled = floatingOverlayEnabled,
                            onFloatingOverlayChange = { enabled ->
                                if (enabled && !hasOverlayPerm) {
                                    TrafficMonitorService.setPendingOverlayEnable(context, true)
                                    TrafficMonitorService.openOverlayPermissionSettings(context)
                                } else {
                                    TrafficMonitorService.setPendingOverlayEnable(context, false)
                                    floatingOverlayEnabled = enabled
                                    TrafficMonitorService.setFloatingOverlayEnabled(context, enabled)
                                    TrafficMonitorService.syncServiceLifecycle(context)
                                }
                            },
                            autoShiftNearCamera = autoShiftNearCamera,
                            onAutoShiftNearCameraChange = {
                                autoShiftNearCamera = it
                                displayConfig.autoShiftNearCamera = it
                                TrafficMonitorService.syncServiceLifecycle(context)
                            },
                            floatingSpeedSize = floatingSpeedSize,
                            onFloatingSpeedSizeChange = {
                                floatingSpeedSize = it
                                displayConfig.floatingSpeedSize = it
                                TrafficMonitorService.syncServiceLifecycle(context)
                            },
                            floatingRightX = floatingRightX,
                            maxFloatingRightX = displayConfig.maxOverlayRightX(),
                            onFloatingRightXChange = {
                                floatingRightX = it
                                displayConfig.floatingRightX = it
                                TrafficMonitorService.syncServiceLifecycle(context)
                            },
                            floatingTopY = floatingTopY,
                            maxFloatingTopY = displayConfig.maxOverlayTopY(),
                            onFloatingTopYChange = {
                                floatingTopY = it
                                displayConfig.floatingTopY = it
                                TrafficMonitorService.syncServiceLifecycle(context)
                            },
                            onResetFloatingPos = {
                                displayConfig.resetFloatingToClockSide()
                                floatingRightX = displayConfig.floatingRightX
                                floatingTopY = displayConfig.floatingTopY
                                TrafficMonitorService.syncServiceLifecycle(context)
                            },
                            onSetFloatingBelowClock = {
                                displayConfig.setFloatingBelowClock()
                                floatingRightX = displayConfig.floatingRightX
                                floatingTopY = displayConfig.floatingTopY
                                TrafficMonitorService.syncServiceLifecycle(context)
                            },
                            hasOverlayPerm = hasOverlayPerm,
                            onOpenOverlayPerm = {
                                TrafficMonitorService.setPendingOverlayEnable(context, true)
                                TrafficMonitorService.openOverlayPermissionSettings(context)
                            },
                            refreshInterval = refreshInterval,
                            onRefreshIntervalChange = {
                                refreshInterval = it
                                displayConfig.refreshInterval = it
                                TrafficMonitorService.syncServiceLifecycle(context)
                            },
                            widgetCoreScope = widgetCoreScope,
                            onWidgetCoreScopeChange = {
                                widgetCoreScope = it
                                displayConfig.widgetCoreScope = it
                                BitRadarWidgetProvider.requestUpdate(context)
                            },
                            widgetShowManual = widgetShowManual,
                            onWidgetShowManualChange = {
                                widgetShowManual = it
                                displayConfig.widgetShowManual = it
                                BitRadarWidgetProvider.requestUpdate(context)
                            },
                            alarmConfig = alarmConfig,
                            onAlarmConfigChange = {
                                alarmConfig = it
                                prefs.alarmConfig = it
                            },
                            hasRestrictedUnlocked = hasRestrictedUnlocked,
                            hasUsagePerm = hasUsagePerm,
                            hasLocationPerm = hasLocationPerm,
                            hasPhonePerm = hasPhonePerm,
                            hasNotifPerm = hasNotifPerm,
                            hasBatteryExemption = hasBatteryExemption,
                            hasKeepAlive = hasKeepAlive,
                            onOpenRestrictedSettings = openRestrictedAction,
                            onOpenUsage = { PermissionHelper.openUsageAccessSettings(context) },
                            onRequestRuntimePerms = onRequestRuntimePerms,
                            onOpenNotif = { PermissionHelper.openNotificationSettings(context) },
                            onOpenBattery = openBatteryAction,
                            onOpenKeepAlive = { KeepAliveHelper.openUnusedAppPauseSettings(context) },
                            onOpenAutoStart = { OemSettingsRouter.openAutoStartSettings(context) },
                            onOpenSetupWizard = { showSetupWizard = true },
                            onOpenGuide = { showGuide = true }
                        )
                    }
                }

                GlassBottomNavBar(
                    labels = listOf(
                        strings.tabCore,
                        strings.tabManual,
                        strings.tabApps,
                        strings.tabSpeed,
                        strings.tabRadar,
                        strings.tabSettings
                    ),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it }
                )
            }

            if (showSetupWizard) {
                InitialSetupDialog(
                    lang = language,
                    strings = strings,
                    hasRestrictedUnlocked = hasRestrictedUnlocked,
                    hasUsagePerm = hasUsagePerm,
                    hasBatteryExemption = hasBatteryExemption,
                    hasKeepAlive = hasKeepAlive,
                    onOpenRestrictedSettings = openRestrictedAction,
                    onOpenUsage = { PermissionHelper.openUsageAccessSettings(context) },
                    onOpenBattery = openBatteryAction,
                    onOpenKeepAlive = { KeepAliveHelper.openUnusedAppPauseSettings(context) },
                    onOpenAutoStart = { OemSettingsRouter.openAutoStartSettings(context) },
                    onDismiss = {
                        prefs.firstLaunchDone = true
                        showSetupWizard = false
                    }
                )
            }

            if (showGuide) {
                UserGuideDialog(
                    lang = language,
                    strings = strings,
                    onDismiss = { showGuide = false }
                )
            }
        }
    }
}

@Composable
private fun GlassBottomNavBar(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val p = LocalGlassPalette.current
    val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(p.glassSurfaceStrong, p.bgTop.copy(alpha = 0.92f))
                )
            )
            .border(1.1.dp, p.glassRimTop.copy(alpha = 0.45f), shape)
            .padding(horizontal = 4.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        labels.forEachIndexed { index, label ->
            val selected = index == selectedIndex
            val iconTint = if (selected) p.primary else p.textSecondary
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(13.dp))
                    .background(
                        if (selected) p.primary.copy(alpha = if (p.isDark) 0.34f else 0.22f) else Color.Transparent
                    )
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) p.primary.copy(alpha = 0.75f) else Color.Transparent,
                        shape = RoundedCornerShape(13.dp)
                    )
                    .clickable { onSelect(index) }
                    .padding(horizontal = 2.dp, vertical = 5.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                NavVectorIcon(index = index, tint = iconTint)
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = label,
                    color = if (selected) {
                        if (p.isDark) Color.White else p.primary
                    } else {
                        p.textSecondary
                    },
                    fontSize = 9.5.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun NavVectorIcon(index: Int, tint: Color) {
    Canvas(modifier = Modifier.size(16.dp)) {
        val w = size.width
        val h = size.height
        val sw = 1.6.dp.toPx()
        when (index) {
            0 -> {
                val path = Path().apply {
                    moveTo(w * 0.58f, h * 0.06f)
                    lineTo(w * 0.20f, h * 0.55f)
                    lineTo(w * 0.50f, h * 0.55f)
                    lineTo(w * 0.40f, h * 0.94f)
                    lineTo(w * 0.80f, h * 0.44f)
                    lineTo(w * 0.50f, h * 0.44f)
                    close()
                }
                drawPath(path, color = tint)
            }
            1 -> {
                drawArc(
                    color = tint,
                    startAngle = 40f,
                    sweepAngle = 285f,
                    useCenter = false,
                    topLeft = Offset(w * 0.14f, h * 0.14f),
                    size = Size(w * 0.72f, h * 0.72f),
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
                drawLine(tint, Offset(w * 0.78f, h * 0.14f), Offset(w * 0.84f, h * 0.36f), sw, StrokeCap.Round)
                drawLine(tint, Offset(w * 0.62f, h * 0.30f), Offset(w * 0.84f, h * 0.36f), sw, StrokeCap.Round)
            }
            2 -> {
                val gap = w * 0.12f
                val cell = (w - gap * 3f) / 2f
                val cr = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                drawRoundRect(tint, Offset(gap, gap), Size(cell, cell), cr, style = Stroke(sw))
                drawRoundRect(tint, Offset(gap * 2 + cell, gap), Size(cell, cell), cr, style = Stroke(sw))
                drawRoundRect(tint, Offset(gap, gap * 2 + cell), Size(cell, cell), cr, style = Stroke(sw))
                drawRoundRect(tint, Offset(gap * 2 + cell, gap * 2 + cell), Size(cell, cell), cr, style = Stroke(sw))
            }
            3 -> {
                drawArc(
                    color = tint,
                    startAngle = 150f,
                    sweepAngle = 240f,
                    useCenter = false,
                    topLeft = Offset(w * 0.10f, h * 0.14f),
                    size = Size(w * 0.80f, h * 0.80f),
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
                drawLine(tint, Offset(w * 0.50f, h * 0.56f), Offset(w * 0.74f, h * 0.34f), sw, StrokeCap.Round)
                drawCircle(tint, radius = 1.8.dp.toPx(), center = Offset(w * 0.50f, h * 0.56f))
            }
            4 -> {
                drawCircle(tint, radius = 2.dp.toPx(), center = Offset(w * 0.5f, h * 0.5f))
                drawCircle(tint, radius = w * 0.28f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(sw * 0.85f))
                drawCircle(tint, radius = w * 0.44f, center = Offset(w * 0.5f, h * 0.5f), style = Stroke(sw * 0.75f))
            }
            else -> {
                val cx = w / 2f
                val cy = h / 2f
                drawCircle(tint, radius = w * 0.20f, center = Offset(cx, cy), style = Stroke(sw))
                val rIn = w * 0.30f
                val rOut = w * 0.44f
                for (i in 0 until 6) {
                    val rad = (i * 60.0) * PI / 180.0
                    drawLine(
                        color = tint,
                        start = Offset(cx + (cos(rad) * rIn).toFloat(), cy + (sin(rad) * rIn).toFloat()),
                        end = Offset(cx + (cos(rad) * rOut).toFloat(), cy + (sin(rad) * rOut).toFloat()),
                        strokeWidth = sw * 1.15f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
    }
}
