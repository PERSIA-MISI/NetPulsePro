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
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import kotlin.math.abs
import kotlin.math.roundToInt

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
    floatingRightX: Int,
    onFloatingRightXChange: (Int) -> Unit,
    floatingTopY: Int,
    onFloatingTopYChange: (Int) -> Unit,
    onResetFloatingPos: () -> Unit,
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
    vpnWifiDivisor: Float,
    onVpnWifiDivisorChange: (Float) -> Unit,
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

        // 1- ظاهر، دو سبک تم شیشه ای (شیشه ای شفاف و دارک شیشه ای) و زبان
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

        // 3- نوار سرعت بالای صفحه، اهرم جابه جایی دقیق، اندازه فونت و رنگ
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
                    title = if (isFa) "نوار سرعت شناور رنگی (کنار ساعت)" else "Floating Colored Speed Bar (Near Clock)",
                    subtitle = if (isFa) {
                        "در کنار ساعت ظاهر می‌شود و هم با انگشت و هم با اهرم‌های زیر با دقت میلی‌متری جابه‌جا می‌شود"
                    } else {
                        "Appears next to clock; move with finger or fine-tune with sliders below"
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

                // اهرم های تنظیم دقیق مکان نوار سرعت شناور (تا هرگز زیر دوربین گیر نکند)
                if (floatingOverlayEnabled && hasOverlayPerm) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.glassSurface)
                            .border(1.dp, p.glassBorder.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GlassChip(
                                text = if (isFa) "کنار ساعت (پیش‌فرض)" else "Next to Clock",
                                selected = false,
                                onClick = onResetFloatingPos,
                                modifier = Modifier.weight(1f)
                            )
                            GlassChip(
                                text = if (isFa) "کمی پایین‌تر از ساعت" else "Below Clock",
                                selected = false,
                                onClick = {
                                    onFloatingRightXChange(160)
                                    onFloatingTopYChange(88)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isFa) "جابه‌جایی افقی (فاصله از راست)" else "Horizontal Offset (From Right)",
                                color = p.textSecondary,
                                fontSize = 11.sp
                            )
                            Text(
                                text = "\u200E$floatingRightX px",
                                color = p.primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = floatingRightX.toFloat(),
                            onValueChange = { onFloatingRightXChange(it.roundToInt()) },
                            valueRange = 0f..900f,
                            colors = SliderDefaults.colors(
                                thumbColor = p.primary,
                                activeTrackColor = p.primary,
                                inactiveTrackColor = p.glassSurfaceStrong
                            )
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = if (isFa) "جابه‌جایی عمودی (فاصله از بالا)" else "Vertical Offset (From Top)",
                                color = p.textSecondary,
                                fontSize = 11.sp
                            )
                            Text(
                                text = "\u200E$floatingTopY px",
                                color = p.primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = floatingTopY.toFloat(),
                            onValueChange = { onFloatingTopYChange(it.roundToInt()) },
                            valueRange = 0f..450f,
                            colors = SliderDefaults.colors(
                                thumbColor = p.primary,
                                activeTrackColor = p.primary,
                                inactiveTrackColor = p.glassSurfaceStrong
                            )
                        )
                    }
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

        // 5- موتور فیلترشکن، ضریب کالیبراسیون و اعلان زنده
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(strings.engineSection, color = p.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                SettingSwitchRow(
                    title = strings.vpnFilterLabel,
                    subtitle = strings.vpnFilterDesc,
                    checked = vpnSmartFilter,
                    onCheckedChange = onVpnSmartFilterChange
                )

                if (vpnSmartFilter) {
                    Text(
                        text = if (isFa) "ضریب حذف دوبارشماری فیلترشکن روی وای‌فای (پیش‌فرض: 2x)" else "VPN Wi-Fi Deduplication Factor (Default: 2x)",
                        color = p.textSecondary,
                        fontSize = 11.sp
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(1.0f to "1x", 1.5f to "1.5x", 2.0f to "2x", 2.5f to "2.5x", 3.0f to "3x").forEach { (div, lbl) ->
                            GlassChip(
                                text = lbl,
                                selected = abs(vpnWifiDivisor - div) < 0.05f,
                                onClick = { onVpnWifiDivisorChange(div) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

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
            "1- تب هسته، نبض زنده و نمودار رأس ساعت" to "مصرف واقعی دانلود و آپلود را از ساعت 00:00 بامداد به وقت گوشی و با آپدیت زنده نمایش می‌دهد. در کارت سرعت لحظه‌ای، نمودار نبض زنده با رنگ سبز برای دانلود و نارنجی برای آپلود فعال است. روی نمودار میله‌ای، لمس مستقیم هر میله جزئیات دانلود (بنفش)، آپلود (سبز) و مجموع آن ساعت یا روز را ثابت نگه می‌دارد.",
            "2- فیلتر هوشمند فیلترشکن (V2RayNG)" to "ترافیک تکراری تونل فیلترشکن را حذف می‌کند و در تنظیمات نیز می‌توانید ضریب کالیبراسیون وای‌فای را در صورت نیاز بین 1x تا 3x دقیق تنظیم کنید.",
            "3- تب شمارنده دستی قابل ریست" to "کاملاً مجزا از آمار هسته است و با خاموش و روشن شدن گوشی صفر نمی‌شود.",
            "4- تب برنامه‌ها" to "مصرف دانلود و آپلود تک‌تک اپلیکیشن‌ها را در بازه امروز، ساعتی، 24 ساعته، هفتگی و ماهانه نمایش می‌دهد.",
            "5- تب تست سرعت با درجه آنالوگ و سرور خودکار" to "دارای درجه آنالوگ عقربه‌ای وسط صفحه، پینگ و جیتر واقعی حتی هنگام روشن بودن فیلترشکن (عبور واقعی از داخل تونل فیلترشکن) و دو دکمه اتوماتیک برای انتخاب نزدیک‌ترین سرور داخل ایران یا خارج از ایران.",
            "6- تب رادار وای‌فای و آنتن دو سیم‌کارت" to "رادار صوتی وای‌فای با بوق متناسب با قدرت سیگنال و نمایش جداگانه مشخصات مهندسی آنتن هر دو سیم‌کارت (RSRP، RSRQ، SINR، باند فرکانسی و اطلاعات دکل).",
            "7- نوار سرعت کنار ساعت، اهرم جابه‌جایی و ویجت" to "نوار سرعت رنگی به صورت پیش‌فرض کنار ساعت قرار می‌گیرد و هم با انگشت و هم با اهرم‌های افقی و عمودی در تنظیمات قابل جابه‌جایی است.",
            "8- امنیت و حریم خصوصی" to "تمامی آمارها صددرصد روی حافظه داخلی گوشی باقی می‌مانند و هیچ داده‌ای به بیرون ارسال نمی‌شود."
        )
    } else {
        listOf(
            "1. Core Tab, Live ECG Pulse & Local-Hour Chart" to "Tracks live usage aligned to your phone's 00:00 local midnight. Features a live ECG pulse graph (Green = Download, Orange = Upload) and direct-touch dual-color bar chart.",
            "2. Smart VPN Deduplication (V2RayNG)" to "Eliminates VPN tunnel double-counting, with an optional fine-tune factor (1x-3x) in Settings.",
            "3. Independent Resettable Counter" to "Completely separate from Core stats and persists across reboots.",
            "4. Per-App Usage Tab" to "Displays Download and Upload traffic for each app across Today, Hourly, 24h, Weekly, and Monthly windows.",
            "5. Analog Speed Test & Auto Nearest Server" to "Includes a center analog speedometer dial, real end-to-end ping/jitter even over VPN tunnels, and Auto Nearest Iran / Global server selection.",
            "6. Wi-Fi Audio Sonar & Dual-SIM Antenna Radar" to "Audio sonar beeper for Wi-Fi plus separate Dual-SIM antenna and tower engineering metrics.",
            "7. Clock-Side Speed Bar, Position Sliders & Widget" to "Appears next to the clock by default and can be positioned precisely via finger drag or horizontal/vertical sliders in Settings.",
            "8. Privacy & Security" to "100% offline local storage with zero tracking."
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
