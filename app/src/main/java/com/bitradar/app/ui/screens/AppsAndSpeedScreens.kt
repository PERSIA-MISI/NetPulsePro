package com.bitradar.app.ui.screens

import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface as AndroidTypeface
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import com.bitradar.app.data.DisplayUnit
import com.bitradar.app.data.NetworkFilter
import com.bitradar.app.data.SpeedTestConfig
import com.bitradar.app.data.SpeedTestMode
import com.bitradar.app.data.SpeedTestState
import com.bitradar.app.data.TestServer
import com.bitradar.app.data.TimeRange
import com.bitradar.app.data.UnitFormatter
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
    apps: List<AppUsageItem>,
    isLoading: Boolean,
    selectedRange: TimeRange,
    onRangeChange: (TimeRange) -> Unit,
    selectedFilter: NetworkFilter,
    onFilterChange: (NetworkFilter) -> Unit,
    hasUsagePermission: Boolean,
    onRequestUsagePermission: () -> Unit,
    onRefresh: () -> Unit
) {
    val p = LocalGlassPalette.current
    val isFa = lang == AppLanguage.FA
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
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        GlassSectionTitle(
            title = strings.appsTitle,
            trailing = { GlassChip(text = "↻", selected = true, onClick = onRefresh) }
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
                fontSize = 11.sp
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassChip(strings.todayMidnight, selectedRange == TimeRange.TODAY, { onRangeChange(TimeRange.TODAY) })
            GlassChip(strings.hourly, selectedRange == TimeRange.HOURLY, { onRangeChange(TimeRange.HOURLY) })
            GlassChip(strings.daily24h, selectedRange == TimeRange.DAILY, { onRangeChange(TimeRange.DAILY) })
            GlassChip(strings.weekly, selectedRange == TimeRange.WEEKLY, { onRangeChange(TimeRange.WEEKLY) })
            GlassChip(strings.monthly, selectedRange == TimeRange.MONTHLY, { onRangeChange(TimeRange.MONTHLY) })
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassChip(strings.both, selectedFilter == NetworkFilter.ALL, { onFilterChange(NetworkFilter.ALL) }, Modifier.weight(1f))
            GlassChip(strings.wifi, selectedFilter == NetworkFilter.WIFI, { onFilterChange(NetworkFilter.WIFI) }, Modifier.weight(1f))
            GlassChip(strings.mobile, selectedFilter == NetworkFilter.MOBILE, { onFilterChange(NetworkFilter.MOBILE) }, Modifier.weight(1f))
        }

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(strings.searchApps, color = p.textSecondary, fontSize = 13.sp) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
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
                    text = if (isFa) "مصرفی در این بازه ثبت نشده است" else "No app traffic recorded in this period",
                    color = p.textSecondary,
                    fontSize = 13.sp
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

                    GlassCard(accentColor = if (item.isVpnApp) p.success else null) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = item.appName,
                                        color = p.textPrimary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    if (item.isVpnApp) {
                                        GlassBadge(text = "VPN", color = p.success)
                                    }
                                }
                                Text(
                                    text = UnitFormatter.formatBytes(total, volumeUnit, lang, false),
                                    color = p.primary,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp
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
                                    fontSize = 11.sp
                                )
                                Text(
                                    text = "↑ ${UnitFormatter.formatBytes(tx, volumeUnit, lang, false)}",
                                    color = p.textSecondary,
                                    fontSize = 11.sp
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
    isVpnCurrentlyActive: Boolean,
    onStartSpeedTest: () -> Unit,
    onStopTest: () -> Unit,
    onRunCustomPing: (String) -> Unit
) {
    val p = LocalGlassPalette.current
    val isFa = lang == AppLanguage.FA
    val iranList = remember(servers) { servers.filter { it.isIran } }
    val globalList = remember(servers) { servers.filter { !it.isIran } }

    val gaugeSpeedBps = when {
        state.isRunning -> state.currentBytesPerSec
        state.downloadBytesPerSec > 0L -> state.downloadBytesPerSec
        else -> state.uploadBytesPerSec
    }
    val isUploadStage = state.isRunning && (
        state.stageLabel.contains("آپلود") || state.stageLabel.contains("Upload", ignoreCase = true)
        )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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

        // کارت اصلی تست سرعت به همراه درجه آنالوگ مدرن بدون تداخل
        GlassCard(accentColor = p.primary) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = state.stageLabel.ifBlank {
                        if (isFa) "آماده برای شروع تست" else "Ready to test"
                    },
                    color = p.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                )

                // درجه آنالوگ مدرن و بدون هیچ تداخلی با عدد پایینش
                ModernAnalogSpeedometer(
                    speedBytesPerSec = gaugeSpeedBps,
                    speedUnit = speedUnit,
                    lang = lang,
                    isUploadPhase = isUploadStage
                )

                // کارت نمایش نام سرور متصل، کشور، شهر، آی اس پی و فاصله کیلومتری
                if (state.activeServerName.isNotBlank()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(p.glassSurfaceStrong)
                            .border(1.dp, p.glassBorder.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        ServerDetailRow(
                            label = if (isFa) "سرور متصل" else "Connected Server",
                            value = state.activeServerName,
                            accent = p.primary
                        )
                        if (state.serverCountry.isNotBlank()) {
                            val locVal = if (state.serverCity.isNotBlank()) {
                                "${state.serverCountry} (${state.serverCity})"
                            } else {
                                state.serverCountry
                            }
                            ServerDetailRow(
                                label = if (isFa) "کشور و شهر سرور" else "Server Location",
                                value = locVal,
                                accent = p.textPrimary
                            )
                        }
                        if (state.userIsp.isNotBlank()) {
                            val ispVal = if (state.userLocation.isNotBlank()) {
                                "${state.userIsp} • ${state.userLocation}"
                            } else {
                                state.userIsp
                            }
                            ServerDetailRow(
                                label = if (isFa) "سرویس‌دهنده (ISP)" else "Your ISP",
                                value = ispVal,
                                accent = p.textSecondary
                            )
                        }
                        if (state.distanceKm != null) {
                            val distText = if (isFa) {
                                "حدود \u200E${state.distanceKm} کیلومتر"
                            } else {
                                "~${state.distanceKm} km"
                            }
                            ServerDetailRow(
                                label = if (isFa) "فاصله تا سرور" else "Distance to Server",
                                value = distText,
                                accent = p.success
                            )
                        }
                    }
                }

                if (state.isRunning) {
                    LinearProgressIndicator(
                        progress = { state.progress.coerceIn(0f, 1f) },
                        color = if (isUploadStage) Color(0xFFF97316) else Color(0xFF22C55E),
                        trackColor = p.glassSurface,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ResultPill(
                        label = strings.ping,
                        value = "\u200E${UnitFormatter.formatNumber(state.pingMs, isFa)} ms",
                        color = p.success,
                        modifier = Modifier.weight(1f)
                    )
                    ResultPill(
                        label = strings.jitter,
                        value = "\u200E${UnitFormatter.formatNumber(state.jitterMs, isFa)} ms",
                        color = p.warning,
                        modifier = Modifier.weight(1f)
                    )
                    ResultPill(
                        label = strings.packetLoss,
                        value = "\u200E${UnitFormatter.formatNumber(state.packetLossPercent, isFa)}%",
                        color = p.danger,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ResultPill(
                        label = "↓ ${strings.download}",
                        value = UnitFormatter.formatBytes(state.downloadBytesPerSec, speedUnit, lang, isSpeed = true),
                        color = Color(0xFF22C55E),
                        modifier = Modifier.weight(1f)
                    )
                    ResultPill(
                        label = "↑ ${strings.upload}",
                        value = UnitFormatter.formatBytes(state.uploadBytesPerSec, speedUnit, lang, isSpeed = true),
                        color = Color(0xFFF97316),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (!state.errorMessage.isNullOrBlank()) {
                    Text(
                        text = state.errorMessage,
                        color = p.danger,
                        fontSize = 12.sp,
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

        // انتخاب سرور: دکمه های هوشمند ایران و خارج + انتخاب دستی
        GlassCard(accentColor = p.success) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(strings.selectServer, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassChip(
                        text = if (isFa) "هوشمند • نزدیک‌ترین ایران" else "Auto • Nearest Iran",
                        selected = config.serverId == SpeedTestEngine.AUTO_IRAN_ID,
                        onClick = { onConfigChange(config.copy(serverId = SpeedTestEngine.AUTO_IRAN_ID)) },
                        modifier = Modifier.weight(1f)
                    )
                    GlassChip(
                        text = if (isFa) "هوشمند • نزدیک‌ترین خارج" else "Auto • Nearest Global",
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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

        // تنظیمات حالت تست، حجم فایل و تعداد کانکشن
        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isFa) "حالت تست سرعت" else "Test Mode",
                    color = p.textPrimary,
                    fontSize = 13.sp,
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
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(10, 50, 100, 200).forEach { mb ->
                        val label = if (isFa) "\u200E$mb مگ" else "$mb MB"
                        GlassChip(
                            text = label,
                            selected = config.sizeMb == mb,
                            onClick = { onConfigChange(config.copy(sizeMb = mb)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text(
                    text = strings.connectionType,
                    color = p.textPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GlassChip(
                        strings.singleConn,
                        config.connections == 1,
                        { onConfigChange(config.copy(connections = 1)) },
                        Modifier.weight(1f)
                    )
                    GlassChip(
                        strings.multiConn4,
                        config.connections == 4,
                        { onConfigChange(config.copy(connections = 4)) },
                        Modifier.weight(1f)
                    )
                    GlassChip(
                        strings.multiConn8,
                        config.connections == 8,
                        { onConfigChange(config.copy(connections = 8)) },
                        Modifier.weight(1f)
                    )
                }
            }
        }

        // تست پینگ و جیتر آی پی یا دی ان اس دلخواه
        GlassCard(accentColor = p.secondary) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(strings.customPingTitle, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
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

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun ServerDetailRow(
    label: String,
    value: String,
    accent: Color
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
            fontSize = 11.sp
        )
        Text(
            text = value,
            color = accent,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 8.dp)
        )
    }
}

/**
 * درجه تست سرعت آنالوگ مدرن و شیشه ای با صفحه عقربه ای کامل و کادر عددی مجزا در پایین (بدون هیچ تداخل)
 */
@Composable
private fun ModernAnalogSpeedometer(
    speedBytesPerSec: Long,
    speedUnit: DisplayUnit,
    lang: AppLanguage,
    isUploadPhase: Boolean
) {
    val p = LocalGlassPalette.current
    val stops = remember { listOf(0.0, 1.0, 5.0, 10.0, 25.0, 50.0, 100.0, 250.0, 500.0) }
    val mbps = (speedBytesPerSec.coerceAtLeast(0L) * 8.0) / 1_000_000.0

    val targetFraction = remember(mbps) {
        when {
            mbps <= 0.0 -> 0f
            mbps >= stops.last() -> 1f
            else -> {
                var idx = 0
                while (idx < stops.size - 2 && mbps > stops[idx + 1]) {
                    idx++
                }
                val segStart = stops[idx]
                val segEnd = stops[idx + 1]
                val segFrac = ((mbps - segStart) / (segEnd - segStart)).coerceIn(0.0, 1.0)
                ((idx.toDouble() + segFrac) / (stops.size - 1).toDouble()).toFloat()
            }
        }
    }

    val animatedFraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = tween(durationMillis = 280),
        label = "modern_analog_needle"
    )

    val activeColor = if (isUploadPhase) Color(0xFFF97316) else Color(0xFF22C55E)
    val labelTextColor = p.textPrimary.copy(alpha = 0.85f).toArgb()

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // بخش بالایی: صفحه دایره ای عقربه آنالوگ (کاملاً جدا از کادر عدد پایین)
        Box(
            modifier = Modifier.size(248.dp, 188.dp),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val cy = size.height * 0.60f
                val radius = minOf(size.width * 0.43f, size.height * 0.56f)
                val startAngle = 150f
                val sweepTotal = 240f
                val arcTopLeft = Offset(cx - radius, cy - radius)
                val arcSize = Size(radius * 2f, radius * 2f)

                // حلقه خارجی فلزی-شیشه ای
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            activeColor.copy(alpha = if (p.isDark) 0.16f else 0.10f),
                            if (p.isDark) Color(0x44030712) else Color(0x66FFFFFF)
                        ),
                        center = Offset(cx, cy),
                        radius = radius * 1.10f
                    ),
                    radius = radius * 1.08f,
                    center = Offset(cx, cy)
                )
                drawCircle(
                    brush = Brush.linearGradient(
                        listOf(p.glassRimTop.copy(alpha = 0.7f), p.glassBorder.copy(alpha = 0.35f), activeColor.copy(alpha = 0.5f))
                    ),
                    radius = radius * 1.08f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 1.6.dp.toPx())
                )

                // مسیر پس زمینه کمان
                drawArc(
                    color = if (p.isDark) Color(0x33FFFFFF) else Color(0x280F172A),
                    startAngle = startAngle,
                    sweepAngle = sweepTotal,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 12.dp.toPx(), cap = StrokeCap.Round)
                )

                // کمان درخشان فعال
                val activeSweep = sweepTotal * animatedFraction
                if (activeSweep > 0.5f) {
                    drawArc(
                        color = activeColor.copy(alpha = 0.28f),
                        startAngle = startAngle,
                        sweepAngle = activeSweep,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 18.dp.toPx(), cap = StrokeCap.Round)
                    )
                    drawArc(
                        brush = Brush.sweepGradient(
                            colors = listOf(p.primary, activeColor, activeColor),
                            center = Offset(cx, cy)
                        ),
                        startAngle = startAngle,
                        sweepAngle = activeSweep,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
                    )
                }

                // خط کشی درجات و اعداد مقیاس Mbps
                val textPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    color = labelTextColor
                    textSize = 9.5.sp.toPx()
                    textAlign = AndroidPaint.Align.CENTER
                    typeface = AndroidTypeface.create(AndroidTypeface.SANS_SERIF, AndroidTypeface.BOLD)
                }

                val totalTicks = (stops.size - 1) * 4
                for (t in 0..totalTicks) {
                    val deg = startAngle + (t.toFloat() / totalTicks.toFloat()) * sweepTotal
                    val rad = deg * PI / 180.0
                    val isMajor = t % 4 == 0
                    val outerR = radius - 10.dp.toPx()
                    val innerR = if (isMajor) outerR - 9.dp.toPx() else outerR - 4.5.dp.toPx()
                    val tickRatio = t.toFloat() / totalTicks.toFloat()
                    val tickLit = tickRatio <= animatedFraction + 0.01f

                    drawLine(
                        color = when {
                            tickLit -> activeColor
                            isMajor -> p.textPrimary.copy(alpha = 0.72f)
                            else -> p.textSecondary.copy(alpha = 0.42f)
                        },
                        start = Offset(cx + (cos(rad) * innerR).toFloat(), cy + (sin(rad) * innerR).toFloat()),
                        end = Offset(cx + (cos(rad) * outerR).toFloat(), cy + (sin(rad) * outerR).toFloat()),
                        strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.1.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    if (isMajor) {
                        val stopVal = stops[t / 4].toInt().toString()
                        val labelR = innerR - 13.dp.toPx()
                        val lx = cx + (cos(rad) * labelR).toFloat()
                        val ly = cy + (sin(rad) * labelR).toFloat() + 3.5.dp.toPx()
                        drawContext.canvas.nativeCanvas.drawText(stopVal, lx, ly, textPaint)
                    }
                }

                // رسم عقربه مدرن مثلثی نوک تیز با هاله نورانی
                val needleDeg = startAngle + activeSweep
                val needleRad = needleDeg * PI / 180.0
                val perpRad = needleRad + PI / 2.0
                val needleLen = radius - 22.dp.toPx()
                val tailLen = 14.dp.toPx()
                val baseHalfW = 4.2.dp.toPx()

                val tip = Offset(cx + (cos(needleRad) * needleLen).toFloat(), cy + (sin(needleRad) * needleLen).toFloat())
                val tail = Offset(cx - (cos(needleRad) * tailLen).toFloat(), cy - (sin(needleRad) * tailLen).toFloat())
                val sideL = Offset(cx + (cos(perpRad) * baseHalfW).toFloat(), cy + (sin(perpRad) * baseHalfW).toFloat())
                val sideR = Offset(cx - (cos(perpRad) * baseHalfW).toFloat(), cy - (sin(perpRad) * baseHalfW).toFloat())

                drawLine(
                    color = activeColor.copy(alpha = 0.32f),
                    start = tail,
                    end = tip,
                    strokeWidth = 8.dp.toPx(),
                    cap = StrokeCap.Round
                )

                val needlePath = Path().apply {
                    moveTo(tip.x, tip.y)
                    lineTo(sideL.x, sideL.y)
                    lineTo(tail.x, tail.y)
                    lineTo(sideR.x, sideR.y)
                    close()
                }
                drawPath(path = needlePath, color = activeColor)

                // محور مرکزی دو لایه مدرن
                drawCircle(color = p.textPrimary, radius = 8.dp.toPx(), center = Offset(cx, cy))
                drawCircle(color = p.bgTop, radius = 5.dp.toPx(), center = Offset(cx, cy))
                drawCircle(color = activeColor, radius = 3.dp.toPx(), center = Offset(cx, cy))

                // برچسب کوچک مقیاس داخل بخش خالی زیر محور
                val unitPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    color = p.textSecondary.toArgb()
                    textSize = 9.sp.toPx()
                    textAlign = AndroidPaint.Align.CENTER
                    typeface = AndroidTypeface.create(AndroidTypeface.SANS_SERIF, AndroidTypeface.BOLD)
                }
                drawContext.canvas.nativeCanvas.drawText("Mbps", cx, cy + 28.dp.toPx(), unitPaint)
            }
        }

        // کادر عددی شیشه ای کاملاً مجزا زیر صفحه عقربه (بدون هیچ تداخلی با عقربه یا اعداد)
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .background(activeColor.copy(alpha = if (p.isDark) 0.16f else 0.12f))
                .border(1.2.dp, activeColor.copy(alpha = 0.65f), RoundedCornerShape(16.dp))
                .padding(horizontal = 22.dp, vertical = 7.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = UnitFormatter.formatBytes(speedBytesPerSec, speedUnit, lang, isSpeed = true),
                color = p.textPrimary,
                fontSize = 19.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
    }
}

@Composable
private fun ResultPill(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    val p = LocalGlassPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color.copy(alpha = if (p.isDark) 0.16f else 0.12f))
            .border(1.dp, color.copy(alpha = 0.38f), RoundedCornerShape(14.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            color = p.textPrimary,
            fontSize = 13.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}
