// BitRadar v2.6
package com.bitradar.app.ui.screens

import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface as AndroidTypeface
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitradar.app.core.SpeedTestEngine
import com.bitradar.app.data.AppLanguage
import com.bitradar.app.data.AppStrings
import com.bitradar.app.data.AppUsageItem
import com.bitradar.app.data.DisplayConfigManager
import com.bitradar.app.data.DisplayUnit
import com.bitradar.app.data.NetworkFilter
import com.bitradar.app.data.SpeedTestConfig
import com.bitradar.app.data.SpeedTestMode
import com.bitradar.app.data.SpeedTestPhase
import com.bitradar.app.data.SpeedTestState
import com.bitradar.app.data.TestServer
import com.bitradar.app.data.TimeRange
import com.bitradar.app.data.UnitFormatter
import com.bitradar.app.data.UserIpInfo
import com.bitradar.app.ui.theme.ExitAndHybridButtons
import com.bitradar.app.ui.theme.GlassBadge
import com.bitradar.app.ui.theme.GlassButton
import com.bitradar.app.ui.theme.GlassCard
import com.bitradar.app.ui.theme.GlassChip
import com.bitradar.app.ui.theme.GlassSectionTitle
import com.bitradar.app.ui.theme.LocalGlassPalette
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun AppsUsageScreen(
    strings: AppStrings,
    lang: AppLanguage,
    volumeUnit: DisplayUnit,
    speedUnit: DisplayUnit,
    apps: List<AppUsageItem>,
    isLoading: Boolean,
    selectedRange: TimeRange,
    onRangeChange: (TimeRange) -> Unit,
    selectedFilter: NetworkFilter,
    onFilterChange: (NetworkFilter) -> Unit,
    hasUsagePermission: Boolean,
    onRequestUsagePermission: () -> Unit,
    onFullExit: () -> Unit,
    onEnterHybridMode: () -> Unit
) {
    val p = LocalGlassPalette.current
    var query by remember { mutableStateOf("") }

    val filteredApps = remember(apps, query, selectedFilter) {
        apps.filter { item ->
            item.totalFor(selectedFilter) > 0L && (
                query.isBlank() ||
                    item.appName.contains(query, ignoreCase = true) ||
                    item.packageName.contains(query, ignoreCase = true)
                )
        }.sortedByDescending { it.totalFor(selectedFilter) }
    }
    val maxBytes = filteredApps.firstOrNull()?.totalFor(selectedFilter)?.coerceAtLeast(1L) ?: 1L

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GlassSectionTitle(
            title = strings.appsTitle,
            subtitle = "${strings.liveBadge}  •  ${strings.appsSubtitle}",
            trailing = {
                ExitAndHybridButtons(
                    exitLabel = strings.btnFullExit,
                    hybridLabel = strings.btnHybridBg,
                    onFullExit = onFullExit,
                    onEnterHybrid = onEnterHybridMode
                )
            }
        )

        if (!hasUsagePermission) {
            GlassCard(accentColor = p.warning) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(strings.noUsageAccess, color = p.textPrimary, fontSize = 12.sp)
                    GlassButton(
                        text = strings.grantPermission,
                        onClick = onRequestUsagePermission,
                        isPrimary = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        GlassCard(accentColor = p.secondary) {
            Text(
                text = strings.vpnAppNote,
                color = p.textSecondary,
                fontSize = 11.sp,
                lineHeight = 15.sp
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GlassChip(strings.todayMidnight, selectedRange == TimeRange.TODAY, { onRangeChange(TimeRange.TODAY) })
            GlassChip(strings.hourly, selectedRange == TimeRange.HOURLY, { onRangeChange(TimeRange.HOURLY) })
            GlassChip(strings.daily24h, selectedRange == TimeRange.DAILY, { onRangeChange(TimeRange.DAILY) })
            GlassChip(strings.weekly, selectedRange == TimeRange.WEEKLY, { onRangeChange(TimeRange.WEEKLY) })
            GlassChip(strings.monthly, selectedRange == TimeRange.MONTHLY, { onRangeChange(TimeRange.MONTHLY) })
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GlassChip(strings.both, selectedFilter == NetworkFilter.ALL, { onFilterChange(NetworkFilter.ALL) }, Modifier.weight(1f))
            GlassChip(strings.wifi, selectedFilter == NetworkFilter.WIFI, { onFilterChange(NetworkFilter.WIFI) }, Modifier.weight(1f))
            GlassChip(strings.mobile, selectedFilter == NetworkFilter.MOBILE, { onFilterChange(NetworkFilter.MOBILE) }, Modifier.weight(1f))
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(strings.searchApps, color = p.textSecondary, fontSize = 12.5.sp) },
            singleLine = true,
            shape = RoundedCornerShape(15.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = p.textPrimary,
                unfocusedTextColor = p.textPrimary,
                focusedBorderColor = p.primary,
                unfocusedBorderColor = p.glassBorder,
                focusedContainerColor = p.glassSurface,
                unfocusedContainerColor = p.glassSurface
            ),
            modifier = Modifier.fillMaxWidth()
        )

        if (isLoading && filteredApps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = p.primary)
            }
        } else if (filteredApps.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = strings.noAppTraffic,
                    color = p.textSecondary,
                    fontSize = 12.5.sp
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(
                    items = filteredApps,
                    key = { idx, item -> "${item.uid}_${item.packageName}_$idx" }
                ) { _, item ->
                    val rx = item.rxFor(selectedFilter)
                    val tx = item.txFor(selectedFilter)
                    val total = rx + tx
                    val fraction = (total.toFloat() / maxBytes.toFloat()).coerceIn(0.02f, 1f)

                    GlassCard(
                        accentColor = when {
                            item.liveSpeedBps > 0L -> p.success
                            item.isVpnApp -> p.primary
                            else -> null
                        }
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f).padding(end = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.appName,
                                        color = p.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (item.isVpnApp) {
                                        GlassBadge(text = "VPN", color = p.success)
                                    }
                                    if (item.liveSpeedBps > 0L) {
                                        GlassBadge(
                                            text = UnitFormatter.formatBytes(item.liveSpeedBps, speedUnit, lang, isSpeed = true),
                                            color = p.success
                                        )
                                    }
                                }
                                Text(
                                    text = UnitFormatter.formatBytes(total, volumeUnit, lang, false),
                                    color = p.primary,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 12.5.sp
                                )
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(p.glassSurface)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(fraction)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(
                                            Brush.horizontalGradient(listOf(Color(0xFFA855F7), Color(0xFF10B981)))
                                        )
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "↓ ${UnitFormatter.formatBytes(rx, volumeUnit, lang, false)}",
                                    color = p.textSecondary,
                                    fontSize = 10.5.sp
                                )
                                Text(
                                    text = "↑ ${UnitFormatter.formatBytes(tx, volumeUnit, lang, false)}",
                                    color = p.textSecondary,
                                    fontSize = 10.5.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SpeedTestScreen(
    strings: AppStrings,
    lang: AppLanguage,
    speedUnit: DisplayUnit,
    servers: List<TestServer>,
    config: SpeedTestConfig,
    onConfigChange: (SpeedTestConfig) -> Unit,
    state: SpeedTestState,
    userIpInfo: UserIpInfo,
    onFetchUserIp: () -> Unit,
    isVpnCurrentlyActive: Boolean,
    onStartSpeedTest: () -> Unit,
    onStopTest: () -> Unit,
    onRunCustomPing: (String) -> Unit
) {
    val p = LocalGlassPalette.current
    val isFa = lang == AppLanguage.FA
    val iranList = remember(servers) { servers.filter { it.isIran } }
    val globalList = remember(servers) { servers.filter { !it.isIran } }

    val activeUnit = config.testUnit ?: speedUnit

    val gaugeSpeedBps = when {
        state.isRunning -> state.currentBytesPerSec
        state.downloadBytesPerSec > 0L -> state.downloadBytesPerSec
        else -> state.uploadBytesPerSec
    }

    val shownIp = state.userIp.ifBlank { userIpInfo.ip }
    val shownFlag = state.userFlagEmoji.ifBlank { userIpInfo.flagEmoji }
    val shownCode = state.userCountryCode.ifBlank { userIpInfo.countryCode }
    val shownCountry = state.userCountryName.ifBlank { userIpInfo.countryName }
    val shownCity = state.userCity.ifBlank { userIpInfo.city }
    val hasIpResult = shownIp.isNotBlank()

    val minLbl = if (isFa) "حداقل" else "Min"
    val avgLbl = if (isFa) "میانگین" else "Avg"
    val maxLbl = if (isFa) "حداکثر" else "Max"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        GlassSectionTitle(
            title = strings.speedTestTitle,
            trailing = {
                GlassBadge(
                    text = if (isVpnCurrentlyActive) strings.vpnActive else strings.directConnection,
                    color = if (isVpnCurrentlyActive) p.success else p.primary
                )
            }
        )

        // کارت ۱: تست سرعت اصلی با نمایش دقیق حداقل/میانگین/حداکثر برای پینگ، دانلود و آپلود
        GlassCard(accentColor = p.primary) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                IpLocationTopBar(
                    strings = strings,
                    ip = shownIp,
                    countryCode = shownCode,
                    country = shownCountry,
                    city = shownCity,
                    flagEmoji = shownFlag,
                    isLoading = userIpInfo.isLoading || (state.isRunning && !hasIpResult),
                    error = userIpInfo.error,
                    onClickFetch = onFetchUserIp
                )

                if (state.stageLabel.isNotBlank()) {
                    Text(
                        text = state.stageLabel,
                        color = when (state.activePhase) {
                            SpeedTestPhase.DOWNLOAD -> Color(0xFF22C55E)
                            SpeedTestPhase.UPLOAD -> Color(0xFFF97316)
                            else -> p.primary
                        },
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                ModernAnalogSpeedometer(
                    speedBytesPerSec = gaugeSpeedBps,
                    displayUnit = activeUnit,
                    lang = lang,
                    phase = state.activePhase
                )

                if (state.isRunning) {
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        color = if (state.activePhase == SpeedTestPhase.UPLOAD) Color(0xFFF97316) else Color(0xFF22C55E),
                        trackColor = p.glassSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )
                }

                if (state.activeServerName.isNotBlank() || state.userIsp.isNotBlank() || state.distanceKm != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(13.dp))
                            .background(p.glassSurfaceStrong)
                            .border(1.dp, p.glassBorder.copy(alpha = 0.45f), RoundedCornerShape(13.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        if (state.activeServerName.isNotBlank()) {
                            ServerMetaRow(
                                label = strings.connectedServer,
                                value = state.activeServerName,
                                valueColor = p.primary
                            )
                        }
                        if (state.serverCountry.isNotBlank() || state.serverCity.isNotBlank()) {
                            val locVal = when {
                                state.serverCountry.isNotBlank() && state.serverCity.isNotBlank() &&
                                    !state.serverCountry.equals(state.serverCity, ignoreCase = true) ->
                                    "${state.serverCountry} (${state.serverCity})"
                                state.serverCountry.isNotBlank() -> state.serverCountry
                                else -> state.serverCity
                            }
                            ServerMetaRow(
                                label = strings.serverCountryCity,
                                value = locVal,
                                valueColor = p.textPrimary
                            )
                        }
                        if (state.userIsp.isNotBlank()) {
                            val ispText = if (state.userLocation.isNotBlank()) {
                                "${state.userIsp} (${state.userLocation})"
                            } else {
                                state.userIsp
                            }
                            ServerMetaRow(
                                label = strings.yourIsp,
                                value = ispText,
                                valueColor = p.textPrimary
                            )
                        }
                        if (state.distanceKm != null) {
                            val distStr = if (isFa) {
                                "حدود \u200E${state.distanceKm} کیلومتر"
                            } else {
                                "~${state.distanceKm} km"
                            }
                            ServerMetaRow(
                                label = strings.distanceToServer,
                                value = distStr,
                                valueColor = p.success
                            )
                        }
                    }
                }

                // ردیف پینگ با تفکیک دقیق حداقل / میانگین / حداکثر + جیتر و پکت لاست
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ResultPill(
                        label = "${strings.ping} ($avgLbl)",
                        value = "\u200E${UnitFormatter.formatNumber(state.pingMs, isFa)} ms",
                        subLine = "$minLbl: \u200E${UnitFormatter.formatNumber(state.pingMinMs, isFa)}  •  $maxLbl: \u200E${UnitFormatter.formatNumber(state.pingMaxMs, isFa)}",
                        color = p.success,
                        modifier = Modifier.weight(1.45f)
                    )
                    ResultPill(
                        label = strings.jitter,
                        value = "\u200E${UnitFormatter.formatNumber(state.jitterMs, isFa)} ms",
                        color = p.warning,
                        modifier = Modifier.weight(0.85f)
                    )
                    ResultPill(
                        label = strings.packetLoss,
                        value = "\u200E${UnitFormatter.formatNumber(state.packetLossPercent, isFa)}%",
                        color = p.danger,
                        modifier = Modifier.weight(0.75f)
                    )
                }

                // ردیف دانلود و آپلود با تفکیک دقیق میانگین + حداقل و حداکثر
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ResultPill(
                        label = "↓ ${strings.download} ($avgLbl)",
                        value = UnitFormatter.formatBytes(state.downloadBytesPerSec, activeUnit, lang, isSpeed = true),
                        subLine = "$minLbl: ${UnitFormatter.formatBytes(state.downloadMinBps, activeUnit, lang, isSpeed = true)}\n$maxLbl: ${UnitFormatter.formatBytes(state.downloadMaxBps, activeUnit, lang, isSpeed = true)}",
                        color = Color(0xFF22C55E),
                        modifier = Modifier.weight(1f)
                    )
                    ResultPill(
                        label = "↑ ${strings.upload} ($avgLbl)",
                        value = UnitFormatter.formatBytes(state.uploadBytesPerSec, activeUnit, lang, isSpeed = true),
                        subLine = "$minLbl: ${UnitFormatter.formatBytes(state.uploadMinBps, activeUnit, lang, isSpeed = true)}\n$maxLbl: ${UnitFormatter.formatBytes(state.uploadMaxBps, activeUnit, lang, isSpeed = true)}",
                        color = Color(0xFFF97316),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Text(
                        text = state.errorMessage,
                        color = p.danger,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                GlassButton(
                    text = if (state.isRunning) strings.stopTest else strings.startSpeedTest,
                    onClick = { if (state.isRunning) onStopTest() else onStartSpeedTest() },
                    isPrimary = !state.isRunning,
                    isDanger = state.isRunning,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // کارت ۲: تست پینگ دلخواه (منتقل شده به بلافاصله زیر تست سرعت طبق درخواست)
        GlassCard(accentColor = p.secondary) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(strings.customPingTitle, color = p.textPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = config.customHost,
                    onValueChange = { onConfigChange(config.copy(customHost = it)) },
                    placeholder = { Text(strings.customPingHint, color = p.textSecondary, fontSize = 12.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = p.textPrimary,
                        unfocusedTextColor = p.textPrimary,
                        focusedBorderColor = p.secondary,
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
                    listOf("8.8.8.8", "1.1.1.1", "4.2.2.4", "178.22.122.100", "9.9.9.9").forEach { dns ->
                        GlassChip(
                            text = dns,
                            selected = config.customHost.trim() == dns,
                            onClick = { onConfigChange(config.copy(customHost = dns)) }
                        )
                    }
                }
                GlassButton(
                    text = strings.runCustomPing,
                    onClick = { onRunCustomPing(config.customHost) },
                    isPrimary = true,
                    enabled = !state.isRunning,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // کارت ۳: انتخاب سرور تست
        GlassCard(accentColor = p.success) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(strings.selectServer, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassChip(
                        text = strings.autoIran,
                        selected = config.serverId == SpeedTestEngine.AUTO_IRAN_ID,
                        onClick = { onConfigChange(config.copy(serverId = SpeedTestEngine.AUTO_IRAN_ID)) },
                        modifier = Modifier.weight(1f)
                    )
                    GlassChip(
                        text = strings.autoGlobal,
                        selected = config.serverId == SpeedTestEngine.AUTO_GLOBAL_ID,
                        onClick = { onConfigChange(config.copy(serverId = SpeedTestEngine.AUTO_GLOBAL_ID)) },
                        modifier = Modifier.weight(1f)
                    )
                }

                Text(strings.iranServers, color = p.success, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    iranList.forEach { srv ->
                        GlassChip(
                            text = if (isFa) srv.nameFa else srv.nameEn,
                            selected = config.serverId == srv.id,
                            onClick = { onConfigChange(config.copy(serverId = srv.id)) }
                        )
                    }
                }

                Text(strings.globalServers, color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    globalList.forEach { srv ->
                        GlassChip(
                            text = if (isFa) srv.nameFa else srv.nameEn,
                            selected = config.serverId == srv.id,
                            onClick = { onConfigChange(config.copy(serverId = srv.id)) }
                        )
                    }
                }
            }
        }

        // کارت ۴: تنظیمات واحد، حالت، حجم (شامل ۲۰ مگ) و تعداد کانکشن واقعی (۱، ۴، ۸، ۱۶، ۳۲)
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(
                    text = strings.speedTestUnitLabel,
                    color = p.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val unitOptions = listOf(
                        null to strings.autoUnit,
                        DisplayUnit.KILOBYTE to DisplayConfigManager.unitLabel(DisplayUnit.KILOBYTE, lang),
                        DisplayUnit.KILOBIT to DisplayConfigManager.unitLabel(DisplayUnit.KILOBIT, lang),
                        DisplayUnit.MEGABYTE to DisplayConfigManager.unitLabel(DisplayUnit.MEGABYTE, lang),
                        DisplayUnit.MEGABIT to DisplayConfigManager.unitLabel(DisplayUnit.MEGABIT, lang)
                    )
                    unitOptions.forEach { (unitOpt, lbl) ->
                        GlassChip(
                            text = lbl,
                            selected = config.testUnit == unitOpt,
                            onClick = { onConfigChange(config.copy(testUnit = unitOpt)) }
                        )
                    }
                }

                Text(
                    text = strings.testModeLabel,
                    color = p.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassChip(
                        strings.modeDownload,
                        config.mode == SpeedTestMode.DOWNLOAD,
                        { onConfigChange(config.copy(mode = SpeedTestMode.DOWNLOAD)) },
                        Modifier.weight(1f)
                    )
                    GlassChip(
                        strings.modeUpload,
                        config.mode == SpeedTestMode.UPLOAD,
                        { onConfigChange(config.copy(mode = SpeedTestMode.UPLOAD)) },
                        Modifier.weight(1f)
                    )
                    GlassChip(
                        strings.modeBoth,
                        config.mode == SpeedTestMode.BOTH,
                        { onConfigChange(config.copy(mode = SpeedTestMode.BOTH)) },
                        Modifier.weight(1f)
                    )
                }

                Text(
                    text = strings.testSize,
                    color = p.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(10, 20, 50, 100, 200).forEach { mb ->
                        val label = if (isFa) "\u200E$mb مگ" else "$mb MB"
                        GlassChip(
                            text = label,
                            selected = config.sizeMb == mb,
                            onClick = { onConfigChange(config.copy(sizeMb = mb)) }
                        )
                    }
                }

                Text(
                    text = strings.connectionType,
                    color = p.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(1, 4, 8, 16, 32).forEach { conn ->
                        val label = when {
                            conn == 1 -> strings.singleConn
                            isFa -> "\u200E$conn کانکشن"
                            else -> "$conn Conns"
                        }
                        GlassChip(
                            text = label,
                            selected = config.connections == conn,
                            onClick = { onConfigChange(config.copy(connections = conn)) }
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun IpLocationTopBar(
    strings: AppStrings,
    ip: String,
    countryCode: String,
    country: String,
    city: String,
    flagEmoji: String,
    isLoading: Boolean,
    error: String?,
    onClickFetch: () -> Unit
) {
    val p = LocalGlassPalette.current
    val shape = RoundedCornerShape(14.dp)

    if (ip.isBlank() && !isLoading) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                p.primary.copy(alpha = if (p.isDark) 0.28f else 0.18f),
                                p.secondary.copy(alpha = if (p.isDark) 0.18f else 0.12f)
                            )
                        )
                    )
                    .border(1.1.dp, p.primary.copy(alpha = 0.72f), shape)
                    .clickable(onClick = onClickFetch)
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.showIpBtn,
                    color = p.textPrimary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!error.isNullOrBlank()) {
                Text(
                    text = error,
                    color = p.danger,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(p.glassSurfaceStrong)
                .border(1.1.dp, p.primary.copy(alpha = 0.65f), shape)
                .clickable(enabled = !isLoading, onClick = onClickFetch)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isLoading && ip.isBlank()) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(
                        color = p.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = strings.detectingIp,
                        color = p.textSecondary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            } else {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && flagEmoji.isNotBlank()) {
                        Text(
                            text = flagEmoji,
                            fontSize = 23.sp
                        )
                    } else {
                        GlassBadge(
                            text = countryCode.ifBlank { "IP" },
                            color = p.primary
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "\u200E$ip",
                            color = p.primary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val locationText = buildString {
                            if (country.isNotBlank()) append(country)
                            if (city.isNotBlank()) {
                                if (isNotEmpty()) append(" • ")
                                append(city)
                            }
                        }.ifBlank { strings.unknownLoc }
                        Text(
                            text = locationText,
                            color = p.textPrimary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (isLoading) {
                    CircularProgressIndicator(
                        color = p.primary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(16.dp)
                    )
                } else {
                    Text(
                        text = "↻",
                        color = p.primary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun ServerMetaRow(
    label: String,
    value: String,
    valueColor: Color
) {
    val p = LocalGlassPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = p.textSecondary,
            fontSize = 10.5.sp,
            modifier = Modifier.padding(end = 8.dp)
        )
        Text(
            text = value,
            color = valueColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ModernAnalogSpeedometer(
    speedBytesPerSec: Long,
    displayUnit: DisplayUnit,
    lang: AppLanguage,
    phase: SpeedTestPhase
) {
    val p = LocalGlassPalette.current

    val (valueInScale, stops, labels, scaleLabel) = remember(speedBytesPerSec, displayUnit) {
        val safe = speedBytesPerSec.coerceAtLeast(0L).toDouble()
        when (displayUnit) {
            DisplayUnit.KILOBYTE -> Quad(
                safe / 1024.0,
                listOf(0.0, 50.0, 200.0, 500.0, 1024.0, 2560.0, 5120.0, 10240.0, 25600.0),
                listOf("0", "50", "200", "500", "1K", "2.5K", "5K", "10K", "25K"),
                "KB/s"
            )
            DisplayUnit.KILOBIT -> Quad(
                (safe * 8.0) / 1000.0,
                listOf(0.0, 500.0, 2000.0, 5000.0, 10000.0, 25000.0, 50000.0, 100000.0, 250000.0),
                listOf("0", "500", "2K", "5K", "10K", "25K", "50K", "100K", "250K"),
                "Kbps"
            )
            DisplayUnit.MEGABYTE, DisplayUnit.AUTO_BYTE, DisplayUnit.GIGABYTE -> Quad(
                safe / (1024.0 * 1024.0),
                listOf(0.0, 0.25, 1.0, 2.5, 5.0, 10.0, 25.0, 50.0, 100.0),
                listOf("0", "0.2", "1", "2.5", "5", "10", "25", "50", "100"),
                "MB/s"
            )
            DisplayUnit.MEGABIT, DisplayUnit.AUTO_BIT, DisplayUnit.GIGABIT -> Quad(
                (safe * 8.0) / 1_000_000.0,
                listOf(0.0, 1.0, 5.0, 10.0, 25.0, 50.0, 100.0, 250.0, 500.0),
                listOf("0", "1", "5", "10", "25", "50", "100", "250", "500"),
                "Mbps"
            )
        }
    }

    val targetFraction = remember(valueInScale, stops) {
        when {
            valueInScale <= 0.0 -> 0f
            valueInScale >= stops.last() -> 1f
            else -> {
                var idx = 0
                while (idx < stops.size - 2 && valueInScale > stops[idx + 1]) {
                    idx++
                }
                val segStart = stops[idx]
                val segEnd = stops[idx + 1]
                val segFrac = ((valueInScale - segStart) / (segEnd - segStart)).coerceIn(0.0, 1.0)
                ((idx.toDouble() + segFrac) / (stops.size - 1).toDouble()).toFloat()
            }
        }
    }

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 280),
        label = "modern_analog_needle"
    )

    val isDownloadMode = phase == SpeedTestPhase.DOWNLOAD
    val isUploadMode = phase == SpeedTestPhase.UPLOAD
    val isColoredDial = isDownloadMode || isUploadMode

    val targetDialCenter = when {
        isDownloadMode -> Color(0xFF4ADE80)
        isUploadMode -> Color(0xFFFB923C)
        else -> if (p.isDark) Color(0x36FFFFFF) else Color(0x70FFFFFF)
    }
    val targetDialEdge = when {
        isDownloadMode -> Color(0xFF15803D)
        isUploadMode -> Color(0xFFC2410C)
        else -> if (p.isDark) Color(0x44000000) else Color(0x55FFFFFF)
    }
    val targetArcColor = when {
        isDownloadMode -> Color(0xFFBBF7D0)
        isUploadMode -> Color(0xFFFED7AA)
        else -> p.primary
    }

    val dialCenterColor by animateColorAsState(targetDialCenter, tween(350), label = "dial_center")
    val dialEdgeColor by animateColorAsState(targetDialEdge, tween(350), label = "dial_edge")
    val arcColor by animateColorAsState(targetArcColor, tween(350), label = "arc_color")

    val needleColor = if (isColoredDial) Color(0xFF0A0A0A) else Color(0xFF111827)
    val tickTextColor = if (isColoredDial) Color.White.toArgb() else p.textPrimary.copy(alpha = 0.82f).toArgb()
    val scaleSubColor = if (isColoredDial) Color(0xFFF8FAFC).toArgb() else p.textSecondary.toArgb()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Canvas(modifier = Modifier.size(236.dp, 206.dp)) {
            val centerX = size.width / 2f
            val centerY = size.height * 0.47f
            val radius = minOf(size.width * 0.41f, size.height * 0.42f)
            val startAngle = 145f
            val sweepTotal = 250f
            val arcTopLeft = Offset(centerX - radius, centerY - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(dialCenterColor, dialEdgeColor),
                    center = Offset(centerX, centerY - radius * 0.15f),
                    radius = radius * 1.08f
                ),
                radius = radius * 1.04f,
                center = Offset(centerX, centerY)
            )

            drawCircle(
                color = if (isColoredDial) Color.White.copy(alpha = 0.55f) else p.glassRimTop.copy(alpha = if (p.isDark) 0.28f else 0.58f),
                radius = radius * 1.04f,
                center = Offset(centerX, centerY),
                style = Stroke(width = 1.4.dp.toPx())
            )

            drawArc(
                color = if (isColoredDial) Color.Black.copy(alpha = 0.25f) else p.glassSurfaceStrong,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
            )

            val activeSweep = sweepTotal * animatedFraction
            if (activeSweep > 0.5f) {
                drawArc(
                    color = arcColor.copy(alpha = 0.35f),
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 14.dp.toPx(), cap = StrokeCap.Round)
                )
                drawArc(
                    color = arcColor,
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 9.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            val numPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                color = tickTextColor
                textSize = 9.5.sp.toPx()
                textAlign = AndroidPaint.Align.CENTER
                typeface = AndroidTypeface.create(AndroidTypeface.SANS_SERIF, AndroidTypeface.BOLD)
            }

            val totalMinor = (stops.size - 1) * 4
            for (t in 0..totalMinor) {
                val deg = startAngle + (t.toFloat() / totalMinor.toFloat()) * sweepTotal
                val rad = deg * PI / 180.0
                val isMajor = t % 4 == 0
                val outerR = radius - 8.dp.toPx()
                val innerR = if (isMajor) outerR - 9.dp.toPx() else outerR - 4.5.dp.toPx()

                val majorTickCol = if (isColoredDial) Color.White.copy(alpha = 0.95f) else p.textPrimary.copy(alpha = 0.88f)
                val minorTickCol = if (isColoredDial) Color.White.copy(alpha = 0.52f) else p.textSecondary.copy(alpha = 0.42f)

                drawLine(
                    color = if (isMajor) majorTickCol else minorTickCol,
                    start = Offset(
                        centerX + (cos(rad) * innerR).toFloat(),
                        centerY + (sin(rad) * innerR).toFloat()
                    ),
                    end = Offset(
                        centerX + (cos(rad) * outerR).toFloat(),
                        centerY + (sin(rad) * outerR).toFloat()
                    ),
                    strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )

                if (isMajor) {
                    val labelR = innerR - 12.dp.toPx()
                    val lx = centerX + (cos(rad) * labelR).toFloat()
                    val ly = centerY + (sin(rad) * labelR).toFloat() + 3.2.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText(labels[t / 4], lx, ly, numPaint)
                }
            }

            val unitPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                color = scaleSubColor
                textSize = 10.sp.toPx()
                textAlign = AndroidPaint.Align.CENTER
                typeface = AndroidTypeface.create(AndroidTypeface.SANS_SERIF, AndroidTypeface.BOLD)
            }
            drawContext.canvas.nativeCanvas.drawText(
                scaleLabel,
                centerX,
                centerY + radius * 0.56f,
                unitPaint
            )

            val needleDeg = startAngle + activeSweep
            val needleRad = needleDeg * PI / 180.0
            val perpRad = needleRad + PI / 2.0
            val tipLen = radius - 17.dp.toPx()
            val tailLen = 13.dp.toPx()
            val baseHalfW = 4.5.dp.toPx()

            val tip = Offset(
                centerX + (cos(needleRad) * tipLen).toFloat(),
                centerY + (sin(needleRad) * tipLen).toFloat()
            )
            val tailLeft = Offset(
                centerX - (cos(needleRad) * tailLen).toFloat() + (cos(perpRad) * baseHalfW).toFloat(),
                centerY - (sin(needleRad) * tailLen).toFloat() + (sin(perpRad) * baseHalfW).toFloat()
            )
            val tailRight = Offset(
                centerX - (cos(needleRad) * tailLen).toFloat() - (cos(perpRad) * baseHalfW).toFloat(),
                centerY - (sin(needleRad) * tailLen).toFloat() - (sin(perpRad) * baseHalfW).toFloat()
            )

            val needlePath = Path().apply {
                moveTo(tip.x, tip.y)
                lineTo(tailLeft.x, tailLeft.y)
                lineTo(tailRight.x, tailRight.y)
                close()
            }

            drawPath(
                path = needlePath,
                color = Color.White.copy(alpha = if (isColoredDial) 0.45f else 0.70f),
                style = Stroke(width = 1.6.dp.toPx())
            )
            drawPath(path = needlePath, color = needleColor)

            drawCircle(color = Color.White.copy(alpha = 0.85f), radius = 8.dp.toPx(), center = Offset(centerX, centerY))
            drawCircle(color = needleColor, radius = 6.dp.toPx(), center = Offset(centerX, centerY))
            drawCircle(color = Color.White.copy(alpha = 0.9f), radius = 1.8.dp.toPx(), center = Offset(centerX, centerY))
        }

        Text(
            text = UnitFormatter.formatBytes(speedBytesPerSec, displayUnit, lang, isSpeed = true),
            color = p.textPrimary,
            fontSize = 22.sp,
            fontWeight = FontWeight.ExtraBold
        )
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun ResultPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
    subLine: String? = null
) {
    val p = LocalGlassPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(13.dp))
            .background(color.copy(alpha = if (p.isDark) 0.16f else 0.12f))
            .border(1.dp, color.copy(alpha = 0.38f), RoundedCornerShape(13.dp))
            .padding(vertical = 7.dp, horizontal = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            color = color,
            fontSize = 9.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            color = p.textPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (!subLine.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = subLine,
                color = p.textSecondary,
                fontSize = 9.sp,
                lineHeight = 12.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
