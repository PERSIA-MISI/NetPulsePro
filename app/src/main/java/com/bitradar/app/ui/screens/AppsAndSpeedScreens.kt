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

    // سرعت نمایشی روی عقربه آنالوگ (در حین تست سرعت لحظه ای و در پایان سرعت نتیجه)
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

        // کارت اصلی تست سرعت به همراه درجه آنالوگ عقربه ای در وسط صفحه
        GlassCard(accentColor = p.primary) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = state.stageLabel.ifBlank {
                            if (isFa) "آماده برای شروع تست" else "Ready to test"
                        },
                        color = p.primary,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (state.activeServerName.isNotBlank()) {
                        GlassBadge(text = state.activeServerName, color = p.secondary)
                    }
                }

                // درجه آنالوگ سرعت سنج وسط صفحه
                AnalogSpeedometerGauge(
                    speedBytesPerSec = gaugeSpeedBps,
                    speedUnit = speedUnit,
                    lang = lang,
                    isUploadPhase = isUploadStage
                )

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

        // انتخاب سرور: دکمه های اتوماتیک نزدیک ترین سرور ایران و خارج + انتخاب دستی
        GlassCard(accentColor = p.success) {
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(strings.selectServer, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)

                // دو گزینه اتوماتیک انتخاب سریع ترین و نزدیک ترین سرور
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassChip(
                        text = if (isFa) "اتوماتیک • نزدیک‌ترین ایران" else "Auto • Nearest Iran",
                        selected = config.serverId == SpeedTestEngine.AUTO_IRAN_ID,
                        onClick = { onConfigChange(config.copy(serverId = SpeedTestEngine.AUTO_IRAN_ID)) },
                        modifier = Modifier.weight(1f)
                    )
                    GlassChip(
                        text = if (isFa) "اتوماتیک • نزدیک‌ترین خارج" else "Auto • Nearest Global",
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

/**
 * درجه تست سرعت آنالوگ عقربه ای با مقیاس غیرخطی دقیق (مناسب برای سرعت های 1 تا 500 مگابیت)
 */
@Composable
private fun AnalogSpeedometerGauge(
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
        animationSpec = tween(durationMillis = 320),
        label = "analog_speed_needle"
    )

    val activeColor = if (isUploadPhase) Color(0xFFF97316) else Color(0xFF22C55E)
    val labelTextColor = p.textSecondary.toArgb()

    Box(
        modifier = Modifier.size(230.dp, 185.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerX = size.width / 2f
            val centerY = size.height * 0.62f
            val radius = minOf(size.width * 0.43f, size.height * 0.56f)
            val startAngle = 150f
            val sweepTotal = 240f
            val arcRectTopLeft = Offset(centerX - radius, centerY - radius)
            val arcSize = Size(radius * 2f, radius * 2f)

            // صفحه پس زمینه شیشه ای عقربه
            drawCircle(
                color = if (p.isDark) Color(0x33000000) else Color(0x44FFFFFF),
                radius = radius * 1.04f,
                center = Offset(centerX, centerY)
            )

            // کمان پس زمینه
            drawArc(
                color = p.glassSurfaceStrong,
                startAngle = startAngle,
                sweepAngle = sweepTotal,
                useCenter = false,
                topLeft = arcRectTopLeft,
                size = arcSize,
                style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
            )

            // کمان روشن فعال تا موقعیت عقربه
            val activeSweep = sweepTotal * animatedFraction
            if (activeSweep > 0.5f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        colors = listOf(p.primary, activeColor, activeColor),
                        center = Offset(centerX, centerY)
                    ),
                    startAngle = startAngle,
                    sweepAngle = activeSweep,
                    useCenter = false,
                    topLeft = arcRectTopLeft,
                    size = arcSize,
                    style = Stroke(width = 11.dp.toPx(), cap = StrokeCap.Round)
                )
            }

            // رسم خط کشی درجات (اصلی و فرعی) و اعداد مقیاس Mbps
            val textPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                color = labelTextColor
                textSize = 10.sp.toPx()
                textAlign = AndroidPaint.Align.CENTER
                typeface = AndroidTypeface.create(AndroidTypeface.SANS_SERIF, AndroidTypeface.BOLD)
            }

            val totalMinorTicks = (stops.size - 1) * 4
            for (t in 0..totalMinorTicks) {
                val deg = startAngle + (t.toFloat() / totalMinorTicks.toFloat()) * sweepTotal
                val rad = deg * PI / 180.0
                val isMajor = t % 4 == 0
                val outerR = radius - 9.dp.toPx()
                val innerR = if (isMajor) outerR - 10.dp.toPx() else outerR - 5.dp.toPx()
                val startPt = Offset(
                    centerX + (cos(rad) * innerR).toFloat(),
                    centerY + (sin(rad) * innerR).toFloat()
                )
                val endPt = Offset(
                    centerX + (cos(rad) * outerR).toFloat(),
                    centerY + (sin(rad) * outerR).toFloat()
                )
                drawLine(
                    color = if (isMajor) p.textPrimary.copy(alpha = 0.85f) else p.textSecondary.copy(alpha = 0.45f),
                    start = startPt,
                    end = endPt,
                    strokeWidth = if (isMajor) 2.2.dp.toPx() else 1.1.dp.toPx(),
                    cap = StrokeCap.Round
                )

                if (isMajor) {
                    val stopVal = stops[t / 4].toInt().toString()
                    val labelR = innerR - 12.dp.toPx()
                    val lx = centerX + (cos(rad) * labelR).toFloat()
                    val ly = centerY + (sin(rad) * labelR).toFloat() + 3.5.dp.toPx()
                    drawContext.canvas.nativeCanvas.drawText(stopVal, lx, ly, textPaint)
                }
            }

            // رسم عقربه آنالوگ با هاله درخشان
            val needleDeg = startAngle + activeSweep
            val needleRad = needleDeg * PI / 180.0
            val needleLen = radius - 20.dp.toPx()
            val tailLen = 14.dp.toPx()
            val tip = Offset(
                centerX + (cos(needleRad) * needleLen).toFloat(),
                centerY + (sin(needleRad) * needleLen).toFloat()
            )
            val tail = Offset(
                centerX - (cos(needleRad) * tailLen).toFloat(),
                centerY - (sin(needleRad) * tailLen).toFloat()
            )

            // سایه و درخشش عقربه
            drawLine(
                color = activeColor.copy(alpha = 0.35f),
                start = tail,
                end = tip,
                strokeWidth = 7.dp.toPx(),
                cap = StrokeCap.Round
            )
            // بدنه اصلی عقربه
            drawLine(
                color = activeColor,
                start = tail,
                end = tip,
                strokeWidth = 3.2.dp.toPx(),
                cap = StrokeCap.Round
            )

            // محور مرکزی فلزی عقربه
            drawCircle(
                color = p.textPrimary,
                radius = 7.dp.toPx(),
                center = Offset(centerX, centerY)
            )
            drawCircle(
                color = activeColor,
                radius = 3.5.dp.toPx(),
                center = Offset(centerX, centerY)
            )
        }

        // نمایش عددی دقیق سرعت زیر محور عقربه
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 2.dp)
        ) {
            Text(
                text = UnitFormatter.formatBytes(speedBytesPerSec, speedUnit, lang, isSpeed = true),
                color = p.textPrimary,
                fontSize = 18.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = "Mbps Scale",
                color = p.textSecondary,
                fontSize = 9.5.sp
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
