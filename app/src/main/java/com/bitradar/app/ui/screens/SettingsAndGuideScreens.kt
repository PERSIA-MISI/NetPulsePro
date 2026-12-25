// BitRadar v2.5
package com.bitradar.app.ui.screens

import android.os.Build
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
import androidx.compose.ui.text.style.TextOverflow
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
import com.bitradar.app.data.WidgetCoreScope
import com.bitradar.app.data.nativeChipLabel
import com.bitradar.app.ui.theme.GlassBadge
import com.bitradar.app.ui.theme.GlassButton
import com.bitradar.app.ui.theme.GlassCard
import com.bitradar.app.ui.theme.GlassChip
import com.bitradar.app.ui.theme.GlassSectionTitle
import com.bitradar.app.ui.theme.LocalGlassPalette
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    strings: AppStrings,
    lang: AppLanguage,
    appVersionLabel: String,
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
    liveNotification: Boolean,
    onLiveNotificationChange: (Boolean) -> Unit,
    floatingOverlayEnabled: Boolean,
    onFloatingOverlayChange: (Boolean) -> Unit,
    autoShiftNearCamera: Boolean,
    onAutoShiftNearCameraChange: (Boolean) -> Unit,
    floatingSpeedSize: FloatingSpeedSize,
    onFloatingSpeedSizeChange: (FloatingSpeedSize) -> Unit,
    floatingRightX: Int,
    maxFloatingRightX: Int,
    onFloatingRightXChange: (Int) -> Unit,
    floatingTopY: Int,
    maxFloatingTopY: Int,
    onFloatingTopYChange: (Int) -> Unit,
    onResetFloatingPos: () -> Unit,
    onSetFloatingBelowClock: () -> Unit,
    hasOverlayPerm: Boolean,
    onOpenOverlayPerm: () -> Unit,
    refreshInterval: RefreshInterval,
    onRefreshIntervalChange: (RefreshInterval) -> Unit,
    widgetCoreScope: WidgetCoreScope,
    onWidgetCoreScopeChange: (WidgetCoreScope) -> Unit,
    widgetShowManual: Boolean,
    onWidgetShowManualChange: (Boolean) -> Unit,
    alarmConfig: AlarmConfig,
    onAlarmConfigChange: (AlarmConfig) -> Unit,
    hasRestrictedUnlocked: Boolean,
    hasUsagePerm: Boolean,
    hasLocationPerm: Boolean,
    hasPhonePerm: Boolean,
    hasNotifPerm: Boolean,
    hasBatteryExemption: Boolean,
    hasKeepAlive: Boolean,
    onOpenRestrictedSettings: () -> Unit,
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

    val effectiveStatusBarOn = liveNotification && hasNotifPerm
    val effectiveOverlayOn = floatingOverlayEnabled && hasOverlayPerm

    // ترتیب دقیق درخواستی ۸ زبان در یک ردیف فشرده و قابل اسکرول افقی:
    // انگلیسی، فارسی، عربی، هندی، چینی، فرانسوی، آلمانی، اسپانیایی
    val orderedLanguages = remember {
        listOf(
            AppLanguage.EN,
            AppLanguage.FA,
            AppLanguage.AR,
            AppLanguage.HI,
            AppLanguage.ZH,
            AppLanguage.FR,
            AppLanguage.DE,
            AppLanguage.ES
        )
    }

    val safeMaxX = maxFloatingRightX.coerceAtLeast(200)
    val safeMaxY = maxFloatingTopY.coerceAtLeast(180)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        GlassSectionTitle(
            title = strings.settingsTitle,
            trailing = {
                GlassBadge(text = appVersionLabel, color = p.primary)
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassButton(
                text = strings.completeGuideBtn,
                onClick = onOpenGuide,
                isPrimary = true,
                modifier = Modifier.weight(1f)
            )
            GlassButton(
                text = strings.setupWizardBtn,
                onClick = onOpenSetupWizard,
                modifier = Modifier.weight(1f)
            )
        }

        // ۱- ظاهر، تم شیشه‌ای و انتخاب ۸ زبان در یک ردیف
        GlassCard(accentColor = p.primary) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(strings.appearanceSection, color = p.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

                Text(strings.languageLabel, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    orderedLanguages.forEach { l ->
                        GlassChip(
                            text = l.nativeChipLabel(),
                            selected = lang == l,
                            onClick = { onLanguageChange(l) }
                        )
                    }
                }

                SettingSwitchRow(
                    title = strings.darkModeLabel,
                    subtitle = strings.darkModeSub,
                    checked = isDark,
                    onCheckedChange = onDarkChange
                )

                Text(strings.themeStyleLabel, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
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

        // ۲- واحدهای اندازه‌گیری
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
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
                            text = DisplayConfigManager.unitLabel(u, lang),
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
                            text = DisplayConfigManager.unitLabel(u, lang),
                            selected = speedUnit == u,
                            onClick = { onSpeedUnitChange(u) }
                        )
                    }
                }
            }
        }

        // ۳- نوار سرعت بالای صفحه (کنار ساعت و نمایشگر شناور رنگی)
        GlassCard(accentColor = p.primary) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(
                    text = strings.topSpeedSection,
                    color = p.primary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )

                SettingSwitchRow(
                    title = strings.statusBarLiveTitle,
                    subtitle = if (hasNotifPerm) strings.statusBarLiveSubOn else strings.statusBarLiveSubOff,
                    checked = effectiveStatusBarOn,
                    onCheckedChange = onLiveNotificationChange
                )

                if (effectiveStatusBarOn && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Text(
                        text = strings.xiaomiNotifTip,
                        color = p.warning,
                        fontSize = 10.5.sp,
                        lineHeight = 15.sp
                    )
                }

                Text(
                    text = strings.speedDisplayMode,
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
                    title = strings.floatingTitle,
                    subtitle = if (hasOverlayPerm) strings.floatingSubOn else strings.floatingSubOff,
                    checked = effectiveOverlayOn,
                    onCheckedChange = onFloatingOverlayChange
                )

                if (!hasOverlayPerm) {
                    GlassButton(
                        text = strings.grantOverlayBtn,
                        onClick = onOpenOverlayPerm,
                        isPrimary = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (effectiveOverlayOn) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        SettingSwitchRow(
                            title = strings.autoShiftTitle,
                            subtitle = strings.autoShiftSub,
                            checked = autoShiftNearCamera,
                            onCheckedChange = onAutoShiftNearCameraChange
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(p.glassSurface)
                            .border(1.dp, p.glassBorder.copy(alpha = 0.4f), RoundedCornerShape(13.dp))
                            .padding(9.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GlassChip(
                                text = strings.nextToClock,
                                selected = false,
                                onClick = onResetFloatingPos,
                                modifier = Modifier.weight(1f)
                            )
                            GlassChip(
                                text = strings.belowClock,
                                selected = false,
                                onClick = onSetFloatingBelowClock,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = strings.horizOffset,
                                color = p.textSecondary,
                                fontSize = 11.sp
                            )
                            Text(
                                text = "\u200E${floatingRightX.coerceIn(0, safeMaxX)} px",
                                color = p.primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = floatingRightX.coerceIn(0, safeMaxX).toFloat(),
                            onValueChange = { onFloatingRightXChange(it.roundToInt()) },
                            valueRange = 0f..safeMaxX.toFloat(),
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
                                text = strings.vertOffset,
                                color = p.textSecondary,
                                fontSize = 11.sp
                            )
                            Text(
                                text = "\u200E${floatingTopY.coerceIn(0, safeMaxY)} px",
                                color = p.primary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Slider(
                            value = floatingTopY.coerceIn(0, safeMaxY).toFloat(),
                            onValueChange = { onFloatingTopYChange(it.roundToInt()) },
                            valueRange = 0f..safeMaxY.toFloat(),
                            colors = SliderDefaults.colors(
                                thumbColor = p.primary,
                                activeTrackColor = p.primary,
                                inactiveTrackColor = p.glassSurfaceStrong
                            )
                        )
                    }
                }

                Text(
                    text = strings.floatingFontSize,
                    color = p.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                    text = strings.barColorLabel,
                    color = p.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    StatusBarColor.entries.forEach { col ->
                        val selected = statusBarColor == col
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(13.dp))
                                .background(if (selected) p.primary.copy(alpha = 0.28f) else p.glassSurface)
                                .border(
                                    1.1.dp,
                                    if (selected) p.primary else p.glassBorder.copy(alpha = 0.4f),
                                    RoundedCornerShape(13.dp)
                                )
                                .clickable { onStatusBarColorChange(col) }
                                .padding(vertical = 7.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(Color(col.argb))
                                    .border(1.dp, Color.Gray, CircleShape)
                            )
                            Spacer(modifier = Modifier.size(4.dp))
                            Text(
                                text = DisplayConfigManager.colorLabel(col, lang),
                                color = p.textPrimary,
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Text(
                    text = strings.refreshIntervalLabel,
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

        // ۴- تنظیمات ویجت صفحه اصلی
        GlassCard(accentColor = p.success) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(
                    text = strings.widgetSection,
                    color = p.success,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = strings.widgetPeriodLabel,
                    color = p.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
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
                    title = strings.widgetShowManualTitle,
                    subtitle = strings.widgetShowManualSub,
                    checked = widgetShowManual,
                    onCheckedChange = onWidgetShowManualChange
                )
            }
        }

        // ۵- آلارم سقف مصرف اینترنت
        GlassCard(accentColor = p.warning) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(strings.alarmSection, color = p.warning, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                SettingSwitchRow(
                    title = strings.alarmEnableLabel,
                    subtitle = strings.alarmSub,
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
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    GlassChip(strings.scopeDaily, alarmConfig.scope == 0, { onAlarmConfigChange(alarmConfig.copy(scope = 0)) }, Modifier.weight(1f))
                    GlassChip(strings.scopeMonthly, alarmConfig.scope == 1, { onAlarmConfigChange(alarmConfig.copy(scope = 1)) }, Modifier.weight(1f))
                    GlassChip(strings.scopeManual, alarmConfig.scope == 2, { onAlarmConfigChange(alarmConfig.copy(scope = 2)) }, Modifier.weight(1f))
                }
            }
        }

        // ۶- مدیریت دسترسی‌ها (مخفی کردن گزینه‌های نامربوط اندروید ۱۳/۶ روی اندروید ۵ برای تجربه کاربری تمیز)
        GlassCard(accentColor = p.secondary) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(strings.permissionsSection, color = p.secondary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    PermissionRow(
                        title = strings.permRestricted,
                        granted = hasRestrictedUnlocked,
                        strings = strings,
                        onClick = onOpenRestrictedSettings
                    )
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    PermissionRow(strings.permUsage, hasUsagePerm, strings, onOpenUsage)
                    PermissionRow(
                        title = strings.permOverlay,
                        granted = hasOverlayPerm,
                        strings = strings,
                        onClick = onOpenOverlayPerm
                    )
                    PermissionRow(strings.permBattery, hasBatteryExemption, strings, onOpenBattery)
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    PermissionRow(
                        title = strings.permKeepAlive,
                        granted = hasKeepAlive,
                        strings = strings,
                        onClick = onOpenKeepAlive
                    )
                }
                PermissionRow(
                    title = strings.permAutoStart,
                    granted = true,
                    strings = strings,
                    onClick = onOpenAutoStart,
                    forceButtonText = strings.openSettings
                )
                PermissionRow(strings.permLocation, hasLocationPerm, strings, onRequestRuntimePerms)
                PermissionRow(strings.permPhone, hasPhonePerm, strings, onRequestRuntimePerms)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PermissionRow(strings.permNotif, hasNotifPerm, strings, onOpenNotif)
                }
            }
        }

        GlassCard(accentColor = p.success) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = strings.securityNote,
                    color = p.textSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
                Text(
                    text = "${strings.currentVersionPrefix} \u200E$appVersionLabel",
                    color = p.primary,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
fun InitialSetupDialog(
    lang: AppLanguage,
    strings: AppStrings,
    hasRestrictedUnlocked: Boolean,
    hasUsagePerm: Boolean,
    hasBatteryExemption: Boolean,
    hasKeepAlive: Boolean,
    onOpenRestrictedSettings: () -> Unit,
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
                text = strings.setupTitle,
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
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    SetupStepBox(
                        stepTitle = strings.permRestricted,
                        desc = if (isFa) {
                            "\u200Fوارد اطلاعات برنامه شوید ← به انتهای پایین (یا سه‌نقطه بالا) بروید و «اجازه به تنظیمات محدودشده» را فعال کنید؛ سپس برگردید"
                        } else {
                            "Open App Info -> scroll to bottom (or top 3-dots) -> allow restricted settings, then return"
                        },
                        done = hasRestrictedUnlocked,
                        btnText = strings.openSettings,
                        doneText = strings.granted,
                        onClick = onOpenRestrictedSettings
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    SetupStepBox(
                        stepTitle = strings.permUsage,
                        desc = strings.noUsageAccess,
                        done = hasUsagePerm,
                        btnText = strings.grantPermission,
                        doneText = strings.granted,
                        onClick = onOpenUsage
                    )

                    SetupStepBox(
                        stepTitle = strings.permBattery,
                        desc = if (isFa) "\u200Fگزینه بدون محدودیت را انتخاب کنید تا سیستم‌عامل برنامه را نبندد" else "Select 'No restrictions' for uninterrupted monitoring",
                        done = hasBatteryExemption,
                        btnText = strings.openSettings,
                        doneText = strings.granted,
                        onClick = onOpenBattery
                    )
                }

                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    SetupStepBox(
                        stepTitle = strings.permKeepAlive,
                        desc = if (isFa) "\u200Fگزینه توقف در زمان بیکاری را خاموش کنید" else "Disable 'Pause app activity if unused'",
                        done = hasKeepAlive,
                        btnText = strings.openSettings,
                        doneText = strings.granted,
                        onClick = onOpenKeepAlive
                    )
                }

                GlassButton(
                    text = strings.permAutoStart,
                    onClick = onOpenAutoStart,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            GlassButton(
                text = strings.doneContinue,
                onClick = onDismiss,
                isPrimary = true
            )
        }
    )
}

@Composable
fun UserGuideDialog(
    lang: AppLanguage,
    strings: AppStrings,
    onDismiss: () -> Unit
) {
    val p = LocalGlassPalette.current
    val isFa = lang == AppLanguage.FA

    val sections = if (isFa) {
        listOf(
            "\u200F۱- دکمه‌های خروج کامل و حالت هیبریدی فوق‌کم‌مصرف" to "\u200Fدر بالای تب‌های هسته، شمارنده و برنامه‌ها دو دکمه روی هم قرار دارند: دکمه بالایی با نماد پاور برنامه و تمام سرویس‌ها را به‌طور کامل می‌بندد؛ دکمه پایینی برنامه را به حالت هیبریدی پس‌زمینه می‌برد که با حداقل مصرف باتری فقط مصرف هسته و شمارنده دستی را رصد کرده و بقیه بخش‌ها را به خواب می‌برد.",
            "\u200F۲- تب هسته و شمارنده دستی با گراف ۶۰ ثانیه‌ای" to "\u200Fدر هر دو بخش هسته و شمارنده دستی، آمار مستقیماً از کارت شبکه فیزیکی هسته و بدون خطای فیلترشکن و بدون نوسان ثبت می‌شود.",
            "\u200F۳- تست سرعت با نمایش آی‌پی و درجه رنگی آنالوگ" to "\u200Fبا دکمه بالای کارت تست سرعت یا شروع تست، آی‌پی، کشور، شهر و پرچم شما نمایش داده می‌شود. هنگام دانلود درجه سبز و هنگام آپلود نارنجی با عقربه مشکی خواهد بود.",
            "\u200F۴- رادار هوشمند خواب‌رو" to "\u200Fبخش جستجوی وای‌فای و آنتن موبایل تا زمان ورود به تب رادار کاملاً در خواب است و با خروج از تب بلافاصله غیرفعال می‌شود تا هیچ مصرف باتری اضافه نداشته باشد.",
            "\u200F۵- پشتیبانی از ۸ زبان و حریم خصوصی کامل" to "\u200Fتمامی داده‌ها صددرصد روی گوشی شما می‌مانند و در بخش تنظیمات می‌توانید میان ۸ زبان جابه‌جا شوید."
        )
    } else {
        listOf(
            "1. Full Exit & Hybrid Low-Power Buttons" to "Core, Counter, and Apps headers feature two stacked buttons: the top Power button exits completely, while the bottom Hybrid button sends the app to ultra-low-power background mode tracking only Core & Manual usage.",
            "2. Kernel-Exact Core & Manual Counters" to "Both counters read directly from physical network counters with automatic VPN deduplication and zero bounce.",
            "3. Analog Speed Test with IP & Location" to "Tap the IP bar or Start Test to view your IP, country, city, and flag. The analog dial turns green for Download and orange for Upload with a black needle.",
            "4. Auto-Sleeping Wi-Fi & Cellular Radar" to "The Radar engine stays completely dormant until you open the Radar tab and sleeps immediately when you leave it.",
            "5. 8 Languages & 100% Offline Privacy" to "Switch among English, Persian, Arabic, Hindi, Chinese, French, German, and Spanish in Settings. All data stays strictly on your device."
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = p.bgMid,
        title = {
            Text(
                text = strings.guideTitle,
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
                        Text(text = title, color = p.primary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                        Text(text = body, color = p.textSecondary, fontSize = 11.5.sp, lineHeight = 18.sp)
                    }
                }
            }
        },
        confirmButton = {
            GlassButton(
                text = strings.gotIt,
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
            Text(text = title, color = p.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            Text(text = subtitle, color = p.textSecondary, fontSize = 10.5.sp, lineHeight = 14.sp)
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
            .clip(RoundedCornerShape(13.dp))
            .background(p.glassSurface)
            .padding(horizontal = 9.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
            Text(text = title, color = p.textPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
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
            .clip(RoundedCornerShape(13.dp))
            .background(p.glassSurface)
            .border(1.dp, if (done) p.success.copy(alpha = 0.6f) else p.warning.copy(alpha = 0.6f), RoundedCornerShape(13.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(text = stepTitle, color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            GlassBadge(text = if (done) doneText else "!", color = if (done) p.success else p.warning)
        }
        Text(text = desc, color = p.textSecondary, fontSize = 11.sp, lineHeight = 15.sp)
        if (!done) {
            GlassButton(text = btnText, onClick = onClick, isPrimary = true, modifier = Modifier.fillMaxWidth())
        }
    }
}
