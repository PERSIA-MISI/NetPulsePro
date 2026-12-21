package com.bitradar.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitradar.app.data.AlarmConfig
import com.bitradar.app.data.AppLanguage
import com.bitradar.app.data.AppStrings
import com.bitradar.app.data.DisplayConfigManager
import com.bitradar.app.data.DisplayUnit
import com.bitradar.app.data.FloatingSpeedSize
import com.bitradar.app.data.NetworkFilter
import com.bitradar.app.data.RefreshInterval
import com.bitradar.app.data.StatusBarColor
import com.bitradar.app.data.StatusBarSpeedMode
import com.bitradar.app.data.ThemeStyle
import com.bitradar.app.data.UnitFormatter
import com.bitradar.app.data.WidgetCoreScope
import com.bitradar.app.ui.theme.GlassBadge
import com.bitradar.app.ui.theme.GlassButton
import com.bitradar.app.ui.theme.GlassCard
import com.bitradar.app.ui.theme.GlassChip
import com.bitradar.app.ui.theme.GlassSectionTitle
import com.bitradar.app.ui.theme.LocalGlassPalette

@Composable
fun SettingsScreen(
    strings: AppStrings,
    lang: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    isDark: Boolean,
    onDarkChange: (Boolean) -> Unit,
    themeStyle: ThemeStyle,
    onThemeStyleChange: (ThemeStyle) -> Unit,
    volumeUnit: DisplayUnit,
    onVolumeUnitChange: (DisplayUnit) -> Unit,
    speedUnit: DisplayUnit,
    onSpeedUnitChange: (DisplayUnit) -> Unit,
    statusBarMode: StatusBarSpeedMode,
    onStatusBarModeChange: (StatusBarSpeedMode) -> Unit,
    statusBarColor: StatusBarColor,
    onStatusBarColorChange: (StatusBarColor) -> Unit,
    floatingOverlayEnabled: Boolean,
    onFloatingOverlayChange: (Boolean) -> Unit,
    floatingSpeedSize: FloatingSpeedSize,
    onFloatingSpeedSizeChange: (FloatingSpeedSize) -> Unit,
    hasOverlayPerm: Boolean,
    onOpenOverlayPerm: () -> Unit,
    refreshInterval: RefreshInterval,
    onRefreshIntervalChange: (RefreshInterval) -> Unit,
    widgetCoreScope: WidgetCoreScope,
    onWidgetCoreScopeChange: (WidgetCoreScope) -> Unit,
    widgetShowManual: Boolean,
    onWidgetShowManualChange: (Boolean) -> Unit,
    vpnSmartFilter: Boolean,
    onVpnSmartFilterChange: (Boolean) -> Unit,
    liveNotification: Boolean,
    onLiveNotificationChange: (Boolean) -> Unit,
    alarmConfig: AlarmConfig,
    onAlarmConfigChange: (AlarmConfig) -> Unit,
    hasUsagePerm: Boolean,
    hasLocationPerm: Boolean,
    hasPhonePerm: Boolean,
    hasNotifPerm: Boolean,
    hasBatteryExemption: Boolean,
    hasKeepAlive: Boolean,
    onOpenUsage: () -> Unit,
    onRequestRuntimePerms: () -> Unit,
    onOpenNotif: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenKeepAlive: () -> Unit,
    onOpenAutoStart: () -> Unit,
    onOpenSetupWizard: () -> Unit,
    onOpenGuide: () -> Unit
) {
    val p = LocalGlassPalette.current
    val isFa = lang == AppLanguage.FA
    var limitInput by remember(alarmConfig.limitMb) { mutableStateOf(alarmConfig.limitMb.toString()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassSectionTitle(title = strings.settingsTitle)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassButton(
                text = if (isFa) "راهنمای کامل برنامه" else "Complete Guide",
                onClick = onOpenGuide,
                isPrimary = true,
                modifier = Modifier.weight(1f)
            )
            GlassButton(
                text = if (isFa) "راه‌اندازی 3 دسترسی" else "3-Step Setup",
                onClick = onOpenSetupWizard,
                modifier = Modifier.weight(1f)
            )
        }

        // 1- ظاهر، دو سبک تم شیشه ای و زبان
        GlassCard(accentColor = p.primary) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.appearanceSection, color = p.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

                Text(strings.languageLabel, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassChip("فارسی", lang == AppLanguage.FA, { onLanguageChange(AppLanguage.FA) }, Modifier.weight(1f))
                    GlassChip("English", lang == AppLanguage.EN, { onLanguageChange(AppLanguage.EN) }, Modifier.weight(1f))
                }

                SettingSwitchRow(
                    title = strings.darkModeLabel,
                    subtitle = if (isFa) "تغییر بین تم شب (تیره) و روز (روشن)" else "Switch between dark and light themes",
                    checked = isDark,
                    onCheckedChange = onDarkChange
                )

                Text(strings.themeStyleLabel, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassChip(
                        strings.themeNeon,
                        themeStyle == ThemeStyle.NEON_GLASS,
                        { onThemeStyleChange(ThemeStyle.NEON_GLASS) },
                        Modifier.weight(1f)
                    )
                    GlassChip(
                        strings.themeCrystal,
                        themeStyle == ThemeStyle.CRYSTAL_MINIMAL,
                        { onThemeStyleChange(ThemeStyle.CRYSTAL_MINIMAL) },
                        Modifier.weight(1f)
                    )
                }
            }
        }

        // 2- واحد اندازه گیری بیت و بایت
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.unitsSection, color = p.secondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

                Text(strings.volumeUnitLabel, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DisplayUnit.entries.forEach { u ->
                        GlassChip(
                            text = UnitFormatter.unitDisplayName(u, lang),
                            selected = volumeUnit == u,
                            onClick = { onVolumeUnitChange(u) }
                        )
                    }
                }

                Text(strings.speedUnitLabel, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DisplayUnit.entries.forEach { u ->
                        GlassChip(
                            text = UnitFormatter.unitDisplayName(u, lang),
                            selected = speedUnit == u,
                            onClick = { onSpeedUnitChange(u) }
                        )
                    }
                }
            }
        }

        // 3- نوار سرعت بالای صفحه، اندازه فونت، رنگ و بازه بروزرسانی
        GlassCard(accentColor = p.primary) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isFa) "نوار سرعت بالای صفحه (کنار ساعت و شناور رنگی)" else "Top Speed Meter (Status Bar & Floating)",
                    color = p.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = if (isFa) "حالت نمایش سرعت در بالای صفحه" else "Speed Display Mode",
                    color = p.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    StatusBarSpeedMode.entries.forEach { mode ->
                        GlassChip(
                            text = DisplayConfigManager.modeLabel(mode, lang),
                            selected = statusBarMode == mode,
                            onClick = { onStatusBarModeChange(mode) }
                        )
                    }
                }

                SettingSwitchRow(
                    title = if (isFa) "نوار سرعت شناور رنگی روی بالای صفحه" else "Floating Colored Speed Bar on Top",
                    subtitle = if (isFa) {
                        "با فونت درشت و رنگ دلخواه روی همه برنامه‌ها نمایش داده می‌شود و با انگشت قابل جابه‌جایی است"
                    } else {
                        "Shows large colored live speed over all apps; drag with finger to reposition"
                    },
                    checked = floatingOverlayEnabled,
                    onCheckedChange = { checked ->
                        if (checked && !hasOverlayPerm) {
                            onOpenOverlayPerm()
                        } else {
                            onFloatingOverlayChange(checked)
                        }
                    }
                )

                if (!hasOverlayPerm) {
                    GlassButton(
                        text = if (isFa) "دادن اجازه نمایش روی برنامه‌ها (برای نوار سرعت رنگی)" else "Grant Display Over Other Apps Permission",
                        onClick = onOpenOverlayPerm,
                        isPrimary = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = if (isFa) "اندازه فونت نوار سرعت شناور" else "Floating Speed Font Size",
                    color = p.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FloatingSpeedSize.entries.forEach { sz ->
                        GlassChip(
                            text = DisplayConfigManager.floatingSizeLabel(sz, lang),
                            selected = floatingSpeedSize == sz,
                            onClick = { onFloatingSpeedSizeChange(sz) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    text = if (isFa) "رنگ نوار سرعت شناور، اعلان و ویجت" else "Floating Bar, Notification & Widget Color",
                    color = p.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatusBarColor.entries.forEach { col ->
                        val selected = statusBarColor == col
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(if (selected) p.primary.copy(alpha = 0.28f) else p.glassSurface)
                                .border(
                                    1.2.dp,
                                    if (selected) p.primary else p.glassBorder.copy(alpha = 0.4f),
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { onStatusBarColorChange(col) }
                                .padding(vertical = 8.dp, horizontal = 6.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(12.dp)
                                    .clip(CircleShape)
                                    .background(Color(col.argb))
                                    .border(1.dp, Color.Gray, CircleShape)
                            )
                            Spacer(modifier = Modifier.size(5.dp))
                            Text(
                                text = DisplayConfigManager.colorLabel(col, lang),
                                color = p.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                            )
                        }
                    }
                }

                Text(
                    text = if (isFa) "بازه زمانی به‌روزرسانی سرعت و گزارش مصرف" else "Reporting Refresh Interval",
                    color = p.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RefreshInterval.entries.forEach { interval ->
                        GlassChip(
                            text = DisplayConfigManager.intervalLabel(interval, lang),
                            selected = refreshInterval == interval,
                            onClick = { onRefreshIntervalChange(interval) }
                        )
                    }
                }
            }
        }

        // 4- تنظیمات ویجت صفحه اصلی
        GlassCard(accentColor = p.success) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isFa) "تنظیمات ویجت صفحه اصلی" else "Home Screen Widget Settings",
                    color = p.success,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = if (isFa) "بازه آمار هسته در ویجت" else "Core Stats Period in Widget",
                    color = p.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WidgetCoreScope.entries.forEach { scope ->
                        GlassChip(
                            text = DisplayConfigManager.widgetScopeLabel(scope, lang),
                            selected = widgetCoreScope == scope,
                            onClick = { onWidgetCoreScopeChange(scope) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                SettingSwitchRow(
                    title = if (isFa) "نمایش شمارنده دستی قابل ریست در ویجت" else "Show Manual Counter in Widget",
                    subtitle = if (isFa) "نمایش مصرف بازه ریست‌شده در کنار آمار هسته روی صفحه اصلی" else "Show your resettable counter alongside Core stats on home screen",
                    checked = widgetShowManual,
                    onCheckedChange = onWidgetShowManualChange
                )
            }
        }

        // 5- موتور فیلترشکن و اعلان زنده
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.engineSection, color = p.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                SettingSwitchRow(
                    title = strings.vpnFilterLabel,
                    subtitle = strings.vpnFilterDesc,
                    checked = vpnSmartFilter,
                    onCheckedChange = onVpnSmartFilterChange
                )
                SettingSwitchRow(
                    title = strings.liveNotifLabel,
                    subtitle = strings.liveNotifDesc,
                    checked = liveNotification,
                    onCheckedChange = onLiveNotificationChange
                )
            }
        }

        // 6- آلارم سقف مصرف اینترنت
        GlassCard(accentColor = p.warning) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.alarmSection, color = p.warning, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                SettingSwitchRow(
                    title = strings.alarmEnableLabel,
                    subtitle = if (isFa) "ارسال هشدار هنگام رسیدن به سقف تعیین‌شده" else "Alert when usage reaches your limit",
                    checked = alarmConfig.enabled,
                    onCheckedChange = { onAlarmConfigChange(alarmConfig.copy(enabled = it)) }
                )

                OutlinedTextField(
                    value = limitInput,
                    onValueChange = { raw ->
                        limitInput = raw.filter { it.isDigit() }
                        val num = limitInput.toLongOrNull()
                        if (num != null && num > 0L) {
                            onAlarmConfigChange(alarmConfig.copy(limitMb = num))
                        }
                    },
                    label = { Text(strings.alarmLimitMb, color = p.textSecondary, fontSize = 12.sp) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = p.textPrimary,
                        unfocusedTextColor = p.textPrimary,
                        focusedBorderColor = p.warning,
                        unfocusedBorderColor = p.glassBorder,
                        focusedContainerColor = p.glassSurface,
                        unfocusedContainerColor = p.glassSurface
                    ),
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(500L, 1024L, 2048L, 5120L, 10240L).forEach { mb ->
                        val lbl = if (mb >= 1024L) {
                            val gb = mb / 1024L
                            if (isFa) "\u200E$gb گیگ" else "$gb GB"
                        } else {
                            if (isFa) "\u200E$mb مگ" else "$mb MB"
                        }
                        GlassChip(
                            text = lbl,
                            selected = alarmConfig.limitMb == mb,
                            onClick = {
                                limitInput = mb.toString()
                                onAlarmConfigChange(alarmConfig.copy(limitMb = mb))
                            }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassChip(strings.both, alarmConfig.network == NetworkFilter.ALL, { onAlarmConfigChange(alarmConfig.copy(network = NetworkFilter.ALL)) }, Modifier.weight(1f))
                    GlassChip(strings.wifi, alarmConfig.network == NetworkFilter.WIFI, { onAlarmConfigChange(alarmConfig.copy(network = NetworkFilter.WIFI)) }, Modifier.weight(1f))
                    GlassChip(strings.mobile, alarmConfig.network == NetworkFilter.MOBILE, { onAlarmConfigChange(alarmConfig.copy(network = NetworkFilter.MOBILE)) }, Modifier.weight(1f))
                }

                Text(strings.alarmScopeLabel, color = p.textPrimary, fontSize = 12.sp)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassChip(strings.scopeDaily, alarmConfig.scope == 0, { onAlarmConfigChange(alarmConfig.copy(scope = 0)) }, Modifier.weight(1f))
                    GlassChip(strings.scopeMonthly, alarmConfig.scope == 1, { onAlarmConfigChange(alarmConfig.copy(scope = 1)) }, Modifier.weight(1f))
                    GlassChip(strings.scopeManual, alarmConfig.scope == 2, { onAlarmConfigChange(alarmConfig.copy(scope = 2)) }, Modifier.weight(1f))
                }
            }
        }

        // 7- مدیریت تمام دسترسی ها و جلوگیری از توقف در پس زمینه
        GlassCard(accentColor = p.secondary) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(strings.permissionsSection, color = p.secondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

                PermissionRow(strings.permUsage, hasUsagePerm, strings, onOpenUsage)
                PermissionRow(strings.permBattery, hasBatteryExemption, strings, onOpenBattery)
                PermissionRow(
                    title = if (isFa) "نمایش روی برنامه‌ها (نوار سرعت شناور رنگی)" else "Display Over Other Apps (Floating Speed Bar)",
                    granted = hasOverlayPerm,
                    strings = strings,
                    onClick = onOpenOverlayPerm
                )
                PermissionRow(
                    title = if (isFa) "غیرفعال‌سازی توقف در زمان بیکاری" else "Disable Pause App When Unused",
                    granted = hasKeepAlive,
                    strings = strings,
                    onClick = onOpenKeepAlive
                )
                PermissionRow(
                    title = if (isFa) "شروع خودکار پس‌زمینه (شیائومی/هواوی)" else "Background Auto-Start (MIUI/EMUI)",
                    granted = true,
                    strings = strings,
                    onClick = onOpenAutoStart,
                    forceButtonText = strings.openSettings
                )
                PermissionRow(strings.permLocation, hasLocationPerm, strings, onRequestRuntimePerms)
                PermissionRow(strings.permPhone, hasPhonePerm, strings, onRequestRuntimePerms)
                PermissionRow(strings.permNotif, hasNotifPerm, strings, onOpenNotif)
            }
        }

        GlassCard(accentColor = p.success) {
            Text(
                text = "🔒 ${strings.securityNote}",
                color = p.textSecondary,
                fontSize = 11.sp
            )
        }

        Spacer(modifier = Modifier.height(14.dp))
    }
}

@Composable
fun InitialSetupDialog(
    lang: AppLanguage,
    hasUsagePerm: Boolean,
    hasBatteryExemption: Boolean,
    hasKeepAlive: Boolean,
    onOpenUsage: () -> Unit,
    onOpenBattery: () -> Unit,
    onOpenKeepAlive: () -> Unit,
    onOpenAutoStart: () -> Unit,
    onDismiss: () -> Unit
) {
    val p = LocalGlassPalette.current
    val isFa = lang == AppLanguage.FA

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.bgMid,
        title = {
            Text(
                text = if (isFa) "راه‌اندازی 3 دسترسی ضروری" else "Essential 3-Step Setup",
                color = p.textPrimary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isFa) {
                        "برای اینکه بیت‌رادار آمار واقعی هسته اندروید را دقیق بخواند و در پس‌زمینه هرگز خاموش نشود، لطفاً این 3 مورد را فعال کنید:"
                    } else {
                        "To read exact Android kernel traffic and keep monitoring alive in the background, please enable these 3 settings:"
                    },
                    color = p.textSecondary,
                    fontSize = 12.sp
                )

                SetupStepBox(
                    stepTitle = if (isFa) "1- دسترسی به آمار دیتای هسته و برنامه‌ها" else "1. Usage Data Access",
                    desc = if (isFa) "برای خواندن مصرف واقعی وای‌فای، دیتا و تک‌تک برنامه‌ها" else "Required to query Android Core & per-app traffic",
                    done = hasUsagePerm,
                    btnText = if (isFa) "فعال‌سازی" else "Enable",
                    doneText = if (isFa) "فعال شد" else "Done",
                    onClick = onOpenUsage
                )

                SetupStepBox(
                    stepTitle = if (isFa) "2- خروج از بهینه‌سازی مصرف باتری" else "2. Ignore Battery Optimization",
                    desc = if (isFa) "گزینه بدون محدودیت را انتخاب کنید تا سرویس سرعت و شمارنده دستی بسته نشود" else "Select 'No restrictions' to prevent Android from killing monitoring",
                    done = hasBatteryExemption,
                    btnText = if (isFa) "تنظیم باتری" else "Allow",
                    doneText = if (isFa) "انجام شد" else "Done",
                    onClick = onOpenBattery
                )

                SetupStepBox(
                    stepTitle = if (isFa) "3- عدم توقف برنامه در زمان بیکاری" else "3. Disable Pause When Unused",
                    desc = if (isFa) "گزینه توقف فعالیت در زمان بیکاری را خاموش و شروع خودکار را روشن کنید" else "Disable 'Pause app activity if unused' & allow background auto-start",
                    done = hasKeepAlive,
                    btnText = if (isFa) "تنظیم بیکاری" else "Configure",
                    doneText = if (isFa) "فعال است" else "Done",
                    onClick = onOpenKeepAlive
                )

                GlassButton(
                    text = if (isFa) "تنظیمات شروع خودکار (شیائومی / هواوی)" else "Auto-Start Settings (Xiaomi / Huawei)",
                    onClick = onOpenAutoStart,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            GlassButton(
                text = if (isFa) "تایید و ورود به برنامه" else "Done & Continue",
                onClick = onDismiss,
                isPrimary = true
            )
        }
    )
}

@Composable
fun UserGuideDialog(
    lang: AppLanguage,
    onDismiss: () -> Unit
) {
    val p = LocalGlassPalette.current
    val isFa = lang == AppLanguage.FA

    val sections = if (isFa) {
        listOf(
            "1- تب هسته و نمودار دوزنگ" to "آمار واقعی دانلود، آپلود و مجموع وای‌فای و دیتای سیم‌کارت را مستقیم از هسته اندروید در بازه‌های ساعتی، 24 ساعته، هفتگی و ماهانه نشان می‌دهد. روی نمودار پایین صفحه، رنگ بنفش نشان‌دهنده دانلود و رنگ سبز نشان‌دهنده آپلود است؛ با گذاشتن یا کشیدن انگشت روی هر میله، جزئیات دقیق آن ساعت یا روز ثابت می‌ماند.",
            "2- فیلتر هوشمند فیلترشکن (مانند V2RayNG)" to "بیت‌رادار ترافیک تکراری تونل‌های مجازی را حذف می‌کند تا سرعت و مصرف واقعی ثبت شود.",
            "3- تب شمارنده (شمارنده دستی قابل ریست)" to "کاملاً مستقل از آمار هسته است. هر زمان می‌توانید وای‌فای، دیتا یا هر دو را صفر کنید و مصرف دقیق بازه دلخواهتان را بسنجید.",
            "4- تب برنامه‌ها" to "مصرف دانلود و آپلود تک‌تک اپلیکیشن‌ها را به تفکیک وای‌فای و دیتا نمایش می‌دهد.",
            "5- تب تست سرعت، پینگ و جیتر" to "تست فقط دانلود، فقط آپلود یا هر دو با حجم‌های 10، 50، 100 و 200 مگابایت، حالت تک‌کانکشنه یا چندکانکشنه (4 و 8) روی سرورهای ایران و خارج و همچنین پینگ و جیتر آی‌پی دلخواه (مثل 8.8.8.8).",
            "6- تب رادار وای‌فای و آنتن موبایل" to "در بخش وای‌فای با روشن کردن بوق رادار صوتی، با نزدیک شدن به مودم صدای بوق بلندتر و تندتر می‌شود. در بخش آنتن موبایل نیز شاخص‌های RSRP، RSRQ، SINR، RSSI، CQI، ASU و مشخصات دکل مخابراتی نمایش داده می‌شود.",
            "7- سرعت‌سنج درشت کنار ساعت، نوار شناور و ویجت" to "برای درشت‌ترین حالت کنار ساعت (مثل فابریک گوشی)، گزینه «مجموع (درشت مثل فابریک)» یا «فقط دانلود» را انتخاب کنید. همچنین می‌توانید اندازه فونت و رنگ نوار سرعت شناور را در تنظیمات تغییر داده و با انگشت آن را در بالای صفحه جابه‌جا کنید.",
            "8- امنیت و حریم خصوصی" to "بیت‌رادار صددرصد آفلاین و امن است و هیچ اطلاعاتی به هیچ سروری ارسال نمی‌کند."
        )
    } else {
        listOf(
            "1. Core Tab & Dual-Color Chart" to "Queries real Wi-Fi & Mobile Download/Upload stats directly from the Android kernel across Hourly, 24h, Weekly, and Monthly windows. On the chart, Purple = Download and Green = Upload; tap or drag any bar to lock details.",
            "2. Smart VPN Deduplication (e.g. V2RayNG)" to "Eliminates VPN double-counting and false speeds.",
            "3. Counter Tab (Independent Resettable Counter)" to "Completely separate from Core stats. Reset Wi-Fi, Mobile, or All anytime; persists across reboots.",
            "4. Apps Tab" to "Displays per-app Download and Upload usage separately for Wi-Fi and Mobile.",
            "5. Speed, Ping & Jitter Tab" to "Supports Download Only, Upload Only, or Both with 10/50/100/200 MB sizes, 1/4/8 connections, Iran & Global servers, and custom IP/DNS ping.",
            "6. Wi-Fi Audio Radar & Mobile Signal Tab" to "Walk around with Wi-Fi Audio Sonar Beep enabled. Mobile Signal shows RSRP, RSRQ, SINR, RSSI, CQI, ASU, and Tower info.",
            "7. Factory-Size Status Bar Icon, Floating Bar & Widget" to "Choose 'Total (Factory Size)' or 'Download Only' for the largest status bar icon next to the clock, and customize the floating colored bar font size and position.",
            "8. Privacy & Security" to "All statistics stay strictly offline on your device. Zero tracking."
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.bgMid,
        title = {
            Text(
                text = if (isFa) "راهنمای جامع بیت‌رادار" else "BitRadar Complete Guide",
                color = p.textPrimary,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 17.sp
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                sections.forEach { (title, body) ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.glassSurface)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(text = title, color = p.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        Text(text = body, color = p.textSecondary, fontSize = 11.5.sp, lineHeight = 18.sp)
                    }
                }
            }
        },
        confirmButton = {
            GlassButton(
                text = if (isFa) "متوجه شدم" else "Got it",
                onClick = onDismiss,
                isPrimary = true
            )
        }
    )
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val p = LocalGlassPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(text = title, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, color = p.textSecondary, fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = p.primary
            )
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    granted: Boolean,
    strings: AppStrings,
    onClick: () -> Unit,
    forceButtonText: String? = null
) {
    val p = LocalGlassPalette.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(p.glassSurface)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
            Text(text = title, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(modifier = Modifier.height(2.dp))
            GlassBadge(
                text = if (granted) strings.granted else strings.required,
                color = if (granted) p.success else p.warning
            )
        }
        GlassChip(
            text = forceButtonText ?: if (granted) strings.openSettings else strings.grantPermission,
            selected = !granted,
            onClick = onClick
        )
    }
}

@Composable
private fun SetupStepBox(
    stepTitle: String,
    desc: String,
    done: Boolean,
    btnText: String,
    doneText: String,
    onClick: () -> Unit
) {
    val p = LocalGlassPalette.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(p.glassSurface)
            .border(1.dp, if (done) p.success.copy(alpha = 0.6f) else p.warning.copy(alpha = 0.6f), RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = stepTitle, color = p.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            GlassBadge(text = if (done) doneText else "!", color = if (done) p.success else p.warning)
        }
        Text(text = desc, color = p.textSecondary, fontSize = 11.sp)
        if (!done) {
            GlassButton(text = btnText, onClick = onClick, isPrimary = true, modifier = Modifier.fillMaxWidth())
        }
    }
}
