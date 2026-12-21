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

        // دکمه های راهنمای جامع و ویزارد سه دسترسی ضروری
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
                text = if (isFa) "راه‌اندازی ۳ دسترسی" else "3-Step Setup",
                onClick = onOpenSetupWizard,
                modifier = Modifier.weight(1f)
            )
        }

        // ۱- ظاهر، دو سبک تم شیشه ای، حالت شب و زبان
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

        // ۲- واحد اندازه گیری بیت و بایت در کل برنامه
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

        // ۳- تنظیمات نوار سرعت بالای صفحه، رنگ و بازه بروزرسانی گزارش دهنده
        GlassCard(accentColor = p.primary) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isFa) "نوار سرعت بالای صفحه و زمان گزارش‌دهی" else "Status Bar Speed & Refresh Interval",
                    color = p.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    text = if (isFa) "حالت نمایش سرعت در بالای صفحه (با درشت‌ترین فونت)" else "Status Bar Speed Display Mode",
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

                Text(
                    text = if (isFa) "رنگ نمایش سرعت (در نوار اعلان و ویجت)" else "Speed Display Color",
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

        // ۴- تنظیمات اختصاصی ویجت صفحه اصلی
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

        // ۵- موتور فیلترشکن و نوار اعلان زنده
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

        // ۶- آلارم سقف مصرف اینترنت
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
                            if (isFa) "${UnitFormatter.toPersianDigits(gb.toString())} گیگ" else "$gb GB"
                        } else {
                            if (isFa) "${UnitFormatter.toPersianDigits(mb.toString())} مگ" else "$mb MB"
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

        // ۷- مدیریت تمام دسترسی ها و جلوگیری از توقف در پس زمینه
        GlassCard(accentColor = p.secondary) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(strings.permissionsSection, color = p.secondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

                PermissionRow(strings.permUsage, hasUsagePerm, strings, onOpenUsage)
                PermissionRow(strings.permBattery, hasBatteryExemption, strings, onOpenBattery)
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

        // کارت تضمین امنیت و حریم خصوصی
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
                text = if (isFa) "راه‌اندازی ۳ دسترسی ضروری" else "Essential 3-Step Setup",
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
                        "برای اینکه بیت‌رادار آمار واقعی هسته اندروید را دقیق بخواند و در پس‌زمینه هرگز خاموش نشود، لطفاً این ۳ مورد را فعال کنید:"
                    } else {
                        "To read exact Android kernel traffic and keep monitoring alive in the background, please enable these 3 settings:"
                    },
                    color = p.textSecondary,
                    fontSize = 12.sp
                )

                SetupStepBox(
                    stepTitle = if (isFa) "۱- دسترسی به آمار دیتای هسته و برنامه‌ها" else "1. Usage Data Access",
                    desc = if (isFa) "برای خواندن مصرف واقعی وای‌فای، دیتا و تک‌تک برنامه‌ها" else "Required to query Android Core & per-app traffic",
                    done = hasUsagePerm,
                    btnText = if (isFa) "فعال‌سازی" else "Enable",
                    doneText = if (isFa) "فعال شد" else "Done",
                    onClick = onOpenUsage
                )

                SetupStepBox(
                    stepTitle = if (isFa) "۲- خروج از بهینه‌سازی مصرف باتری" else "2. Ignore Battery Optimization",
                    desc = if (isFa) "جلوگیری از بسته شدن سرویس سرعت و شمارنده دستی" else "Prevents Android from killing live speed monitoring",
                    done = hasBatteryExemption,
                    btnText = if (isFa) "تنظیم باتری" else "Allow",
                    doneText = if (isFa) "انجام شد" else "Done",
                    onClick = onOpenBattery
                )

                SetupStepBox(
                    stepTitle = if (isFa) "۳- عدم توقف برنامه در زمان بیکاری" else "3. Disable Pause When Unused",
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
            "۱- تب هسته (آمار مستقیم هسته اندروید)" to "این بخش کاملاً مستقل است و آمار واقعی دانلود، آپلود و مجموع وای‌فای و دیتای سیم‌کارت را مستقیم از هسته سیستم‌عامل در بازه‌های ساعتی، ۲۴ ساعته، هفتگی و ماهانه استعلام می‌گیرد. نمودار ۲۴ ساعته پایین صفحه کمک می‌کند مصرف‌های مشکوک در زمان خواب را دقیق شناسایی کنید.",
            "۲- فیلتر هوشمند فیلترشکن (مانند V2RayNG)" to "بسیاری از برنامه‌های بازار هنگام روشن بودن فیلترشکن، ترافیک را دو برابر حساب می‌کنند. بیت‌رادار با خواندن مستقیم رابط فیزیکی شبکه و حذف ترافیک تکراری تونل مجازی، سرعت و مصرف واقعی را نمایش می‌دهد.",
            "۳- تب شمارنده (شمارنده دستی قابل ریست)" to "این بخش کاملاً جدا از آمار هسته است. هر زمان (مثلاً اول هر ماه یا قبل از شروع دانلود) می‌توانید وای‌فای، دیتا یا هر دو را صفر کنید و مصرف دقیق همان بازه را ببینید. این آمار در دیتابیس داخلی ذخیره می‌شود و با خاموش و روشن شدن گوشی پاک نمی‌شود.",
            "۴- تب برنامه‌ها (مصرف تک‌تک اپلیکیشن‌ها)" to "میزان دانلود و آپلود هر اپلیکیشن را جداگانه روی وای‌فای و دیتا نمایش می‌دهد. توجه: هنگام روشن بودن فیلترشکن، خود اندروید ترافیک خروجی را به نام برنامه فیلترشکن ثبت می‌کند که با برچسب VPN مشخص می‌شود.",
            "۵- تب تست (اسپید تست، پینگ و جیتر)" to "می‌توانید فقط دانلود، فقط آپلود یا هر دو را با حجم‌های ۱۰، ۵۰، ۱۰۰ یا ۲۰۰ مگابایت و به صورت تک‌کانکشنه یا چندکانکشنه (۴ و ۸) روی سرورهای داخل ایران و خارج تست کنید. در پایین همین بخش می‌توانید هر آی‌پی یا دی‌ان‌اس دلخواه (مثل 8.8.8.8) را برای پینگ و جیتر وارد کنید.",
            "۶- تب رادار (رادار وای‌فای با بوق صوتی و آنتن موبایل)" to "در بخش وای‌فای می‌توانید هنگام راه رفتن در گوشه‌های خانه قدرت سیگنال (dBm)، درصد کیفیت، باند و کانال را ببینید. با روشن کردن «بوق رادار صوتی»، هرچه به مودم نزدیک‌تر و سیگنال قوی‌تر شود، صدای بوق بلندتر و تندتر می‌شود. در بخش آنتن موبایل نیز شاخص‌های مهندسی RSRP، RSRQ، SINR و نسل شبکه نمایش داده می‌شود.",
            "۷- ویجت صفحه اصلی، نوار بالا و بازه گزارش‌دهی" to "از لیست ویجت‌های گوشی خود، ویجت شیشه‌ای بیت‌رادار را به صفحه اصلی اضافه کنید. در تنظیمات می‌توانید مشخص کنید ویجت کدام بازه هسته (ساعتی، روزانه، هفتگی یا ماهانه) و شمارنده دستی را نشان دهد، همچنین رنگ، حالت نمایش سرعت بالای صفحه و بازه به‌روزرسانی (آنی تا ۵ دقیقه) را تنظیم کنید.",
            "۸- امنیت و حریم خصوصی" to "بیت‌رادار صددرصد آفلاین و امن کار می‌کند؛ هیچ سروری برای جمع‌آوری اطلاعات ندارد و هیچ داده‌ای از گوشی شما خارج نمی‌شود."
        )
    } else {
        listOf(
            "1. Core Tab (Android Kernel Stats)" to "Independently queries real Wi-Fi and Mobile Download/Upload usage directly from the Android OS kernel across Hourly, 24h, Weekly, and Monthly windows, plus an interactive 24-hour bar chart to spot background usage.",
            "2. Smart VPN Deduplication (e.g. V2RayNG)" to "Unlike standard meters that double-count tunneled traffic when VPN is active, BitRadar isolates physical network interfaces to report accurate live speeds and real usage totals.",
            "3. Counter Tab (Independent Resettable Counter)" to "Completely separate from Android Core stats. Reset Wi-Fi, Mobile, or All whenever you like (e.g., monthly billing cycle). Stored in a local database so counts survive phone reboots.",
            "4. Apps Tab (Per-App Breakdown)" to "Lists Download and Upload traffic per installed app for Wi-Fi and Mobile. When a VPN is active, Android attributes tunneled traffic to the VPN app, clearly tagged with a VPN badge.",
            "5. Speed Tab (Speed, Ping & Jitter Test)" to "Test Download Only, Upload Only, or Both with selectable 10/50/100/200 MB sizes and Single (1) or Multi-connection (4 or 8) modes across Iran and Global servers, plus Custom IP/DNS Ping & Jitter (e.g. 8.8.8.8).",
            "6. Radar Tab (Wi-Fi Audio Sonar & Mobile Signal)" to "Walk around your home to inspect Wi-Fi dBm strength, quality %, band, channel, and live waveform. Enable Audio Sonar Beep to hear louder, faster beeps as signal strengthens. Switch to Mobile Signal for RSRP, RSRQ, SINR, ASU, and 4G/5G metrics.",
            "7. Home Widget, Status Bar & Refresh Interval" to "Add the glass BitRadar widget to your home screen. Customize its Core period (Hourly/Daily/Weekly/Monthly), toggle the manual counter box, choose status bar speed mode/color, and pick reporting intervals from 1s to 5m.",
            "8. Privacy & Security" to "All statistics remain strictly offline on your device. BitRadar contains zero trackers and never uploads your data."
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
