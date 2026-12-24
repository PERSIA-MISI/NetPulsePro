// BitRadar v2.4
package com.bitradar.app

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitradar.app.core.CoreTrafficEngine
import com.bitradar.app.core.KeepAliveHelper
import com.bitradar.app.core.LiveTrafficBridge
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

class MainActivity : ComponentActivity() {

    private lateinit var prefs: PrefsManager
    private lateinit var displayConfig: DisplayConfigManager
    private lateinit var db: TrafficDatabase
    private lateinit var coreEngine: CoreTrafficEngine
    private lateinit var speedEngine: SpeedTestEngine

    // ساخت تنبل موتور رادار: تا زمانی که کاربر وارد تب رادار نشود، حتی ساخته هم نمی‌شود (صفر مصرف حافظه و باتری)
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

        coreEngine.ensureManualKernelBaseline()
        TrafficMonitorService.syncServiceLifecycle(this)

        setContent {
            BitRadarRootApp(
                resumeTick = resumeTick,
                isAppForeground = isAppForeground,
                prefs = prefs,
                displayConfig = displayConfig,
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
                }
            )
        }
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
        // با خروج از برنامه یا خاموش شدن صفحه، موتور رادار کاملاً آزاد شده و به خواب می‌رود
        releaseRadarEngine()
    }

    override fun onResume() {
        super.onResume()
        isAppForeground = true
        TrafficMonitorService.setUiObserving(true)
        syncPendingPermissionsAndService()

        mainHandler.postDelayed({
            if (!isFinishing && !isDestroyed) {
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
    coreEngine: CoreTrafficEngine,
    speedEngine: SpeedTestEngine,
    obtainRadarEngine: () -> SignalRadarEngine,
    releaseRadarEngine: () -> Unit,
    onRequestRuntimePerms: () -> Unit,
    onRequestNotifPermission: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val appVersionLabel = remember(context) {
        runCatching {
            val pInfo = context.packageManager.getPackageInfo(context.packageName, 0)
            val vName = pInfo.versionName ?: "2.4"
            val vCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                pInfo.versionCode.toLong()
            }
            "v$vName (Build $vCode)"
        }.getOrDefault("v2.4 (Build 14)")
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

    // خواب کامل بخش رادار هر زمان کاربر خارج از تب رادار باشد یا برنامه به پس‌زمینه برود
    LaunchedEffect(selectedTab, isAppForeground) {
        if (selectedTab != 4 || !isAppForeground) {
            releaseRadarEngine()
        }
    }

    var hasUsagePerm by remember { mutableStateOf(PermissionHelper.hasUsageStatsPermission(context)) }
    var hasLocationPerm by remember { mutableStateOf(PermissionHelper.hasLocationPermission(context)) }
    var hasPhonePerm by remember { mutableStateOf(PermissionHelper.hasPhoneStatePermission(context)) }
    var hasNotifPerm by remember { mutableStateOf(PermissionHelper.hasNotificationPermission(context)) }
    var hasOverlayPerm by remember { mutableStateOf(TrafficMonitorService.canDrawOverlays(context)) }
    var hasBatteryExemption by remember {
        mutableStateOf(
            PermissionHelper.isIgnoringBatteryOptimizations(context, displayConfig.batterySettingsVisited)
        )
    }
    var hasKeepAlive by remember { mutableStateOf(KeepAliveHelper.isUnusedAppPauseDisabled(context)) }
    var hasRestrictedUnlocked by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                hasUsagePerm ||
                displayConfig.restrictedSettingsVisited
        )
    }

    var showSetupWizard by rememberSaveable {
        mutableStateOf(
            !prefs.firstLaunchDone && (!hasUsagePerm || !hasBatteryExemption || !hasKeepAlive)
        )
    }

    LaunchedEffect(resumeTick) {
        hasUsagePerm = PermissionHelper.hasUsageStatsPermission(context)
        hasLocationPerm = PermissionHelper.hasLocationPermission(context)
        hasPhonePerm = PermissionHelper.hasPhoneStatePermission(context)
        hasNotifPerm = PermissionHelper.hasNotificationPermission(context)
        hasOverlayPerm = TrafficMonitorService.canDrawOverlays(context)
        statusBarSpeedEnabled = displayConfig.statusBarSpeedEnabled
        floatingOverlayEnabled = TrafficMonitorService.isFloatingOverlayEnabled(context)
        hasBatteryExemption = PermissionHelper.isIgnoringBatteryOptimizations(
            context,
            displayConfig.batterySettingsVisited
        )
        hasKeepAlive = KeepAliveHelper.isUnusedAppPauseDisabled(context)
        hasRestrictedUnlocked = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            hasUsagePerm ||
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
            while (isActive && !TrafficMonitorService.isServiceRunning) {
                delay(1000L)
                val curr = coreEngine.readPhysicalCounterSample()
                val vpn = coreEngine.isVpnActive()
                val net = coreEngine.getActivePhysicalNetwork()
                if (curr.valid && prev.valid && prev.fromProcNetDev == curr.fromProcNetDev) {
                    val deltas = coreEngine.computeCleanLiveDeltas(prev, curr, vpn)
                    LiveTrafficBridge.addUnflushedPreview(deltas)
                    TrafficMonitorService.pushInAppLiveSample(
                        rxBps = deltas.totalRx,
                        txBps = deltas.totalTx,
                        activeNet = net,
                        vpnActive = vpn
                    )
                }
                prev = curr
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
            delay(4000L)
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
            delay(4000L)
        }
    }

    val strings = remember(language) { getAppStrings(language) }

    val openBatteryAction = {
        displayConfig.batterySettingsVisited = true
        PermissionHelper.openBatteryOptimizationSettings(context)
    }

    val openRestrictedAction = {
        displayConfig.restrictedSettingsVisited = true
        hasRestrictedUnlocked = true
        openAppDetailsSettings(context)
    }

    BitRadarTheme(
        themeStyle = themeStyle,
        isDark = isDark,
        isRtl = language == AppLanguage.FA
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
                            onRefresh = { manualRefreshCounter++ },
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
                            onRefresh = { manualRefreshCounter++ }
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
                            onRefresh = { manualRefreshCounter++ }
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

                        // بخش رادار فقط وقتی کاربر داخل تب رادار و در پیش‌زمینه باشد فعال است؛ با خروج از تب یا بستن صفحه فوراً به خواب کامل می‌رود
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
                            onFloatingRightXChange = {
                                floatingRightX = it
                                displayConfig.floatingRightX = it
                                TrafficMonitorService.syncServiceLifecycle(context)
                            },
                            floatingTopY = floatingTopY,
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
                            onOpenAutoStart = { KeepAliveHelper.openBackgroundAutoStartSettings(context) },
                            onOpenSetupWizard = { showSetupWizard = true },
                            onOpenGuide = { showGuide = true }
                        )
                    }
                }

                GlassBottomNavBar(
                    tabs = listOf(
                        Pair("⚡", strings.tabCore),
                        Pair("↺", strings.tabManual),
                        Pair("▤", strings.tabApps),
                        Pair("◎", strings.tabSpeed),
                        Pair("◉", strings.tabRadar),
                        Pair("⚙", strings.tabSettings)
                    ),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it }
                )
            }

            if (showSetupWizard) {
                InitialSetupDialog(
                    lang = language,
                    hasRestrictedUnlocked = hasRestrictedUnlocked,
                    hasUsagePerm = hasUsagePerm,
                    hasBatteryExemption = hasBatteryExemption,
                    hasKeepAlive = hasKeepAlive,
                    onOpenRestrictedSettings = openRestrictedAction,
                    onOpenUsage = { PermissionHelper.openUsageAccessSettings(context) },
                    onOpenBattery = openBatteryAction,
                    onOpenKeepAlive = { KeepAliveHelper.openUnusedAppPauseSettings(context) },
                    onOpenAutoStart = { KeepAliveHelper.openBackgroundAutoStartSettings(context) },
                    onDismiss = {
                        prefs.firstLaunchDone = true
                        showSetupWizard = false
                    }
                )
            }

            if (showGuide) {
                UserGuideDialog(
                    lang = language,
                    onDismiss = { showGuide = false }
                )
            }
        }
    }
}

@Composable
private fun GlassBottomNavBar(
    tabs: List<Pair<String, String>>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit
) {
    val p = LocalGlassPalette.current
    val shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(p.glassSurfaceStrong, p.bgTop.copy(alpha = 0.90f))
                )
            )
            .border(1.1.dp, p.glassRimTop.copy(alpha = 0.45f), shape)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        tabs.forEachIndexed { index, (symbol, label) ->
            val selected = index == selectedIndex
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (selected) p.primary.copy(alpha = if (p.isDark) 0.34f else 0.22f) else Color.Transparent
                    )
                    .border(
                        width = if (selected) 1.dp else 0.dp,
                        color = if (selected) p.primary.copy(alpha = 0.75f) else Color.Transparent,
                        shape = RoundedCornerShape(14.dp)
                    )
                    .clickable { onSelect(index) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = symbol,
                    color = if (selected) p.primary else p.textSecondary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = label,
                    color = if (selected) {
                        if (p.isDark) Color.White else p.primary
                    } else {
                        p.textSecondary
                    },
                    fontSize = 10.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1
                )
            }
        }
    }
}
