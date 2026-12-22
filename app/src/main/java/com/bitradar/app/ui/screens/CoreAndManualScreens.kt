package com.bitradar.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitradar.app.data.AppLanguage
import com.bitradar.app.data.AppStrings
import com.bitradar.app.data.CombinedTraffic
import com.bitradar.app.data.DisplayUnit
import com.bitradar.app.data.HourlyPoint
import com.bitradar.app.data.LiveSpeedSnapshot
import com.bitradar.app.data.ManualPeriod
import com.bitradar.app.data.NetworkFilter
import com.bitradar.app.data.TimeRange
import com.bitradar.app.data.UnitFormatter
import com.bitradar.app.ui.theme.GlassBadge
import com.bitradar.app.ui.theme.GlassButton
import com.bitradar.app.ui.theme.GlassCard
import com.bitradar.app.ui.theme.GlassChip
import com.bitradar.app.ui.theme.GlassSectionTitle
import com.bitradar.app.ui.theme.LocalGlassPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

private val ChartDownloadPurple = Color(0xFFA855F7)
private val ChartUploadGreen = Color(0xFF10B981)
private val PulseDownloadGreen = Color(0xFF22C55E)
private val PulseUploadOrange = Color(0xFFF97316)

@Composable
fun CoreMonitorScreen(
    strings: AppStrings,
    lang: AppLanguage,
    volumeUnit: DisplayUnit,
    speedUnit: DisplayUnit,
    liveSnapshot: LiveSpeedSnapshot,
    selectedRange: TimeRange,
    onRangeChange: (TimeRange) -> Unit,
    selectedFilter: NetworkFilter,
    onFilterChange: (NetworkFilter) -> Unit,
    coreTraffic: CombinedTraffic,
    chartPoints: List<HourlyPoint>,
    hasUsagePermission: Boolean,
    onRequestUsagePermission: () -> Unit,
    onRefresh: () -> Unit,
    onOpenGuide: () -> Unit
) {
    val p = LocalGlassPalette.current
    val isFa = lang == AppLanguage.FA

    val chartTitle = when (selectedRange) {
        TimeRange.HOURLY, TimeRange.TODAY -> if (isFa) "نمودار ساعتی امروز (از 00:00 تا 23:00)" else "Today Hourly Usage (00:00 - 23:00)"
        TimeRange.DAILY -> if (isFa) "نمودار مصرف 24 ساعت گذشته" else "Last 24 Hours Usage"
        TimeRange.WEEKLY -> if (isFa) "نمودار مصرف 7 روز گذشته" else "Last 7 Days Usage"
        TimeRange.MONTHLY -> if (isFa) "نمودار مصرف 30 روز گذشته" else "Last 30 Days Usage"
    }
    val isHourlyChart = selectedRange == TimeRange.HOURLY ||
        selectedRange == TimeRange.TODAY ||
        selectedRange == TimeRange.DAILY

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = strings.coreTitle,
                    color = p.textPrimary,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.ExtraBold
                )
                Text(
                    text = strings.coreSubtitle,
                    color = p.textSecondary,
                    fontSize = 11.sp
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassChip(
                    text = if (isFa) "راهنما" else "Guide",
                    selected = false,
                    onClick = onOpenGuide
                )
                GlassChip(
                    text = "↻",
                    selected = true,
                    onClick = onRefresh
                )
            }
        }

        if (!hasUsagePermission) {
            GlassCard(accentColor = p.warning) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = strings.noUsageAccess,
                        color = p.textPrimary,
                        fontSize = 12.sp
                    )
                    GlassButton(
                        text = strings.grantPermission,
                        onClick = onRequestUsagePermission,
                        isPrimary = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        // کارت سرعت لحظه ای شبکه به همراه نمودار نبض زنده (نوار قلب سبز دانلود و نارنجی آپلود)
        GlassCard(accentColor = p.primary) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = strings.liveSpeed,
                        color = p.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val netBadge = when (liveSnapshot.activeNetwork) {
                            NetworkFilter.WIFI -> strings.wifi
                            NetworkFilter.MOBILE -> strings.mobile
                            NetworkFilter.ALL -> strings.both
                        }
                        GlassBadge(text = netBadge, color = p.primary)
                        GlassBadge(
                            text = if (liveSnapshot.isVpnActive) strings.vpnActive else strings.directConnection,
                            color = if (liveSnapshot.isVpnActive) p.success else p.textSecondary
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    SpeedMetricBox(
                        title = "↓ ${strings.download}",
                        value = UnitFormatter.formatBytes(liveSnapshot.rxBytesPerSec, speedUnit, lang, isSpeed = true),
                        accent = PulseDownloadGreen,
                        modifier = Modifier.weight(1f)
                    )
                    SpeedMetricBox(
                        title = "↑ ${strings.upload}",
                        value = UnitFormatter.formatBytes(liveSnapshot.txBytesPerSec, speedUnit, lang, isSpeed = true),
                        accent = PulseUploadOrange,
                        modifier = Modifier.weight(1f)
                    )
                }

                // نمودار نبض زنده شبیه نوار قلب با ارتفاع جمع و جور (دانلود سبز، آپلود نارنجی)
                EcgLivePulseChart(
                    rxHistory = liveSnapshot.rxHistory,
                    txHistory = liveSnapshot.txHistory,
                    strings = strings
                )
            }
        }

        // انتخاب بازه زمانی هسته (شامل امروز از 00:00)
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
            GlassChip(
                text = strings.both,
                selected = selectedFilter == NetworkFilter.ALL,
                onClick = { onFilterChange(NetworkFilter.ALL) },
                modifier = Modifier.weight(1f)
            )
            GlassChip(
                text = strings.wifi,
                selected = selectedFilter == NetworkFilter.WIFI,
                onClick = { onFilterChange(NetworkFilter.WIFI) },
                modifier = Modifier.weight(1f)
            )
            GlassChip(
                text = strings.mobile,
                selected = selectedFilter == NetworkFilter.MOBILE,
                onClick = { onFilterChange(NetworkFilter.MOBILE) },
                modifier = Modifier.weight(1f)
            )
        }

        val filtered = coreTraffic.forFilter(selectedFilter)
        TrafficSummaryCard(
            title = when (selectedFilter) {
                NetworkFilter.ALL -> "${strings.total} (${strings.wifi} + ${strings.mobile})"
                NetworkFilter.WIFI -> strings.wifi
                NetworkFilter.MOBILE -> strings.mobile
            },
            rxBytes = filtered.rxBytes,
            txBytes = filtered.txBytes,
            volumeUnit = volumeUnit,
            lang = lang,
            strings = strings,
            accent = p.primary
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MiniNetworkCard(
                title = strings.wifi,
                rxBytes = coreTraffic.wifi.rxBytes,
                txBytes = coreTraffic.wifi.txBytes,
                volumeUnit = volumeUnit,
                lang = lang,
                strings = strings,
                accent = p.primary,
                modifier = Modifier.weight(1f)
            )
            MiniNetworkCard(
                title = strings.mobile,
                rxBytes = coreTraffic.mobile.rxBytes,
                txBytes = coreTraffic.mobile.txBytes,
                volumeUnit = volumeUnit,
                lang = lang,
                strings = strings,
                accent = p.secondary,
                modifier = Modifier.weight(1f)
            )
        }

        StackedUsageBarChartCard(
            title = chartTitle,
            isHourly = isHourlyChart,
            rangeKey = selectedRange,
            points = chartPoints,
            filter = selectedFilter,
            volumeUnit = volumeUnit,
            lang = lang,
            strings = strings
        )

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun EcgLivePulseChart(
    rxHistory: List<Long>,
    txHistory: List<Long>,
    strings: AppStrings
) {
    val p = LocalGlassPalette.current
    val rxList = remember(rxHistory) { if (rxHistory.size >= 2) rxHistory else List(24) { 0L } }
    val txList = remember(txHistory) { if (txHistory.size >= 2) txHistory else List(24) { 0L } }
    val maxPeak = remember(rxList, txList) {
        maxOf(
            rxList.maxOrNull() ?: 0L,
            txList.maxOrNull() ?: 0L,
            2048L
        ).toFloat()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (p.isDark) Color(0x66020610) else Color(0x55FFFFFF))
            .border(1.dp, p.glassBorder.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendDot(color = PulseDownloadGreen, label = "↓ ${strings.download}")
            LegendDot(color = PulseUploadOrange, label = "↑ ${strings.upload}")
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
        ) {
            val w = size.width
            val h = size.height
            val padTop = 6f
            val padBottom = 6f
            val usableH = (h - padTop - padBottom).coerceAtLeast(10f)

            // خطوط شبکه ای ظریف پس زمینه (شبیه مانیتور نوار قلب)
            for (r in 0..2) {
                val y = padTop + usableH * (r / 2f)
                drawLine(
                    color = p.glassBorder.copy(alpha = 0.22f),
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = 1f
                )
            }
            for (c in 1..5) {
                val x = w * (c / 6f)
                drawLine(
                    color = p.glassBorder.copy(alpha = 0.14f),
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = 1f
                )
            }

            fun drawPulse(values: List<Long>, color: Color) {
                if (values.size < 2) return
                val stepX = w / (values.size - 1).coerceAtLeast(1)
                val linePath = Path()
                val fillPath = Path()
                var lastX = 0f
                var lastY = h - padBottom

                values.forEachIndexed { i, v ->
                    val x = i * stepX
                    val norm = (v.toFloat() / maxPeak).coerceIn(0f, 1f)
                    val y = (h - padBottom) - norm * usableH
                    if (i == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, h - padBottom)
                        fillPath.lineTo(x, y)
                    } else {
                        val prevX = (i - 1) * stepX
                        val prevNorm = (values[i - 1].toFloat() / maxPeak).coerceIn(0f, 1f)
                        val prevY = (h - padBottom) - prevNorm * usableH
                        val midX = (prevX + x) / 2f
                        linePath.cubicTo(midX, prevY, midX, y, x, y)
                        fillPath.cubicTo(midX, prevY, midX, y, x, y)
                    }
                    lastX = x
                    lastY = y
                }
                fillPath.lineTo(lastX, h - padBottom)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(color.copy(alpha = 0.26f), Color.Transparent),
                        startY = padTop,
                        endY = h
                    )
                )
                drawPath(
                    path = linePath,
                    color = color,
                    style = Stroke(
                        width = 2.3.dp.toPx(),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
                // نقطه نبض درخشان در نوک موج
                drawCircle(
                    color = color.copy(alpha = 0.35f),
                    radius = 6.dp.toPx(),
                    center = Offset(lastX, lastY)
                )
                drawCircle(
                    color = color,
                    radius = 3.dp.toPx(),
                    center = Offset(lastX, lastY)
                )
            }

            // رسم موج دانلود (سبز) و موج آپلود (نارنجی)
            drawPulse(rxList, PulseDownloadGreen)
            drawPulse(txList, PulseUploadOrange)
        }
    }
}

@Composable
fun ManualCounterScreen(
    strings: AppStrings,
    lang: AppLanguage,
    volumeUnit: DisplayUnit,
    selectedPeriod: ManualPeriod,
    onPeriodChange: (ManualPeriod) -> Unit,
    selectedFilter: NetworkFilter,
    onFilterChange: (NetworkFilter) -> Unit,
    manualTraffic: CombinedTraffic,
    wifiResetAt: Long,
    mobileResetAt: Long,
    onReset: (NetworkFilter) -> Unit,
    onRefresh: () -> Unit
) {
    val p = LocalGlassPalette.current
    var pendingReset by remember { mutableStateOf<NetworkFilter?>(null) }

    if (pendingReset != null) {
        val target = pendingReset!!
        AlertDialog(
            onDismissRequest = { pendingReset = null },
            containerColor = p.bgMid,
            title = { Text(strings.resetConfirmTitle, color = p.textPrimary, fontWeight = FontWeight.Bold) },
            text = { Text(strings.resetConfirmDesc, color = p.textSecondary) },
            confirmButton = {
                GlassButton(
                    text = strings.confirm,
                    onClick = {
                        onReset(target)
                        pendingReset = null
                    },
                    isDanger = true
                )
            },
            dismissButton = {
                GlassButton(
                    text = strings.cancel,
                    onClick = { pendingReset = null }
                )
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassSectionTitle(
            title = strings.manualTitle,
            subtitle = strings.manualSubtitle,
            trailing = {
                GlassChip(text = "↻", selected = true, onClick = onRefresh)
            }
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassChip(strings.sinceReset, selectedPeriod == ManualPeriod.SINCE_RESET, { onPeriodChange(ManualPeriod.SINCE_RESET) })
            GlassChip(strings.last1Hour, selectedPeriod == ManualPeriod.ONE_HOUR, { onPeriodChange(ManualPeriod.ONE_HOUR) })
            GlassChip(strings.last24Hours, selectedPeriod == ManualPeriod.ONE_DAY, { onPeriodChange(ManualPeriod.ONE_DAY) })
            GlassChip(strings.last7Days, selectedPeriod == ManualPeriod.ONE_WEEK, { onPeriodChange(ManualPeriod.ONE_WEEK) })
            GlassChip(strings.last30Days, selectedPeriod == ManualPeriod.ONE_MONTH, { onPeriodChange(ManualPeriod.ONE_MONTH) })
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassChip(strings.both, selectedFilter == NetworkFilter.ALL, { onFilterChange(NetworkFilter.ALL) }, Modifier.weight(1f))
            GlassChip(strings.wifi, selectedFilter == NetworkFilter.WIFI, { onFilterChange(NetworkFilter.WIFI) }, Modifier.weight(1f))
            GlassChip(strings.mobile, selectedFilter == NetworkFilter.MOBILE, { onFilterChange(NetworkFilter.MOBILE) }, Modifier.weight(1f))
        }

        val filtered = manualTraffic.forFilter(selectedFilter)
        TrafficSummaryCard(
            title = when (selectedFilter) {
                NetworkFilter.ALL -> "${strings.total} (${strings.wifi} + ${strings.mobile})"
                NetworkFilter.WIFI -> strings.wifi
                NetworkFilter.MOBILE -> strings.mobile
            },
            rxBytes = filtered.rxBytes,
            txBytes = filtered.txBytes,
            volumeUnit = volumeUnit,
            lang = lang,
            strings = strings,
            accent = p.success
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MiniNetworkCard(
                title = strings.wifi,
                rxBytes = manualTraffic.wifi.rxBytes,
                txBytes = manualTraffic.wifi.txBytes,
                volumeUnit = volumeUnit,
                lang = lang,
                strings = strings,
                accent = p.primary,
                modifier = Modifier.weight(1f)
            )
            MiniNetworkCard(
                title = strings.mobile,
                rxBytes = manualTraffic.mobile.rxBytes,
                txBytes = manualTraffic.mobile.txBytes,
                volumeUnit = volumeUnit,
                lang = lang,
                strings = strings,
                accent = p.secondary,
                modifier = Modifier.weight(1f)
            )
        }

        GlassCard {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = strings.lastResetLabel,
                    color = p.textSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(strings.wifi, color = p.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("\u200E${formatTimestamp(wifiResetAt)}", color = p.textPrimary, fontSize = 12.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(strings.mobile, color = p.secondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text("\u200E${formatTimestamp(mobileResetAt)}", color = p.textPrimary, fontSize = 12.sp)
                }
            }
        }

        GlassCard(accentColor = p.danger) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                GlassButton(
                    text = strings.resetAll,
                    onClick = { pendingReset = NetworkFilter.ALL },
                    isDanger = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GlassButton(
                        text = strings.resetWifi,
                        onClick = { pendingReset = NetworkFilter.WIFI },
                        modifier = Modifier.weight(1f)
                    )
                    GlassButton(
                        text = strings.resetMobile,
                        onClick = { pendingReset = NetworkFilter.MOBILE },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun SpeedMetricBox(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val p = LocalGlassPalette.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(accent.copy(alpha = if (p.isDark) 0.14f else 0.10f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = title, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = value,
            color = p.textPrimary,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
    }
}

@Composable
private fun TrafficSummaryCard(
    title: String,
    rxBytes: Long,
    txBytes: Long,
    volumeUnit: DisplayUnit,
    lang: AppLanguage,
    strings: AppStrings,
    accent: Color
) {
    val p = LocalGlassPalette.current
    val total = rxBytes + txBytes
    GlassCard(accentColor = accent) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(text = title, color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = UnitFormatter.formatBytes(total, volumeUnit, lang, isSpeed = false),
                color = p.textPrimary,
                fontSize = 26.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ChartDownloadPurple.copy(alpha = if (p.isDark) 0.14f else 0.10f))
                        .border(1.dp, ChartDownloadPurple.copy(alpha = 0.40f), RoundedCornerShape(14.dp))
                        .padding(10.dp)
                ) {
                    Text("↓ ${strings.download}", color = ChartDownloadPurple, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = UnitFormatter.formatBytes(rxBytes, volumeUnit, lang, isSpeed = false),
                        color = p.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(ChartUploadGreen.copy(alpha = if (p.isDark) 0.14f else 0.10f))
                        .border(1.dp, ChartUploadGreen.copy(alpha = 0.40f), RoundedCornerShape(14.dp))
                        .padding(10.dp)
                ) {
                    Text("↑ ${strings.upload}", color = ChartUploadGreen, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = UnitFormatter.formatBytes(txBytes, volumeUnit, lang, isSpeed = false),
                        color = p.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun MiniNetworkCard(
    title: String,
    rxBytes: Long,
    txBytes: Long,
    volumeUnit: DisplayUnit,
    lang: AppLanguage,
    strings: AppStrings,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val p = LocalGlassPalette.current
    GlassCard(modifier = modifier, accentColor = accent) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(text = title, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(
                text = UnitFormatter.formatBytes(rxBytes + txBytes, volumeUnit, lang, false),
                color = p.textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
            Text(
                text = "↓ ${UnitFormatter.formatBytes(rxBytes, volumeUnit, lang, false)}",
                color = p.textSecondary,
                fontSize = 11.sp,
                maxLines = 1
            )
            Text(
                text = "↑ ${UnitFormatter.formatBytes(txBytes, volumeUnit, lang, false)}",
                color = p.textSecondary,
                fontSize = 11.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StackedUsageBarChartCard(
    title: String,
    isHourly: Boolean,
    rangeKey: TimeRange,
    points: List<HourlyPoint>,
    filter: NetworkFilter,
    volumeUnit: DisplayUnit,
    lang: AppLanguage,
    strings: AppStrings
) {
    val p = LocalGlassPalette.current
    val isFa = lang == AppLanguage.FA

    var selectedSlotMillis by remember(rangeKey) { mutableStateOf<Long?>(null) }
    val latestPoints by rememberUpdatedState(points)

    val safeIdx = remember(points, selectedSlotMillis) {
        if (points.isEmpty()) {
            0
        } else {
            val target = selectedSlotMillis
            val found = if (target != null) points.indexOfFirst { it.hourStartMillis == target } else -1
            if (found >= 0) {
                found
            } else {
                // انتخاب خودکار آخرین ساعت یا روز غیرصفر (یا آخرین ستون)
                val now = System.currentTimeMillis()
                val lastPast = points.indexOfLast { it.hourStartMillis <= now }
                if (lastPast >= 0) lastPast else points.lastIndex
            }
        }
    }

    GlassCard(accentColor = ChartDownloadPurple) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(color = ChartDownloadPurple, label = strings.download)
                    LegendDot(color = ChartUploadGreen, label = strings.upload)
                }
            }

            if (points.isEmpty()) {
                Text(
                    text = if (isFa) "داده‌ای ثبت نشده است" else "No data recorded yet",
                    color = p.textSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            } else {
                val sel = points[safeIdx]
                val selRx = sel.rxFor(filter)
                val selTx = sel.txFor(filter)
                val selTotal = selRx + selTx
                val timeHeader = if (isHourly) {
                    val nextH = ((sel.hourLabel.toIntOrNull() ?: 0) + 1) % 24
                    val nextLbl = String.format(Locale.US, "%02d", nextH)
                    if (isFa) "ساعت \u200E${sel.hourLabel}:00 تا $nextLbl:00" else "Hour ${sel.hourLabel}:00 - $nextLbl:00"
                } else {
                    val sdf = SimpleDateFormat("yyyy/MM/dd", Locale.US)
                    val dateStr = sdf.format(Date(sel.hourStartMillis))
                    if (isFa) "تاریخ \u200E$dateStr" else "Date $dateStr"
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(p.glassSurfaceStrong)
                        .border(1.dp, p.glassBorder.copy(alpha = 0.55f), RoundedCornerShape(14.dp))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = timeHeader,
                            color = p.textPrimary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                        GlassBadge(
                            text = "${strings.total}: ${UnitFormatter.formatBytes(selTotal, volumeUnit, lang, false)}",
                            color = p.primary
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "↓ ${strings.download}: ${UnitFormatter.formatBytes(selRx, volumeUnit, lang, false)}",
                            color = ChartDownloadPurple,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "↑ ${strings.upload}: ${UnitFormatter.formatBytes(selTx, volumeUnit, lang, false)}",
                            color = ChartUploadGreen,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    val maxVal = points.maxOf { it.totalFor(filter) }.coerceAtLeast(1L).toFloat()
                    // دریافت کننده لمس یکپارچه روی تمام ارتفاع نمودار (بدون تداخل با اسکرول عمودی)
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(145.dp)
                            .pointerInput(rangeKey) {
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val curList = latestPoints
                                    if (curList.isNotEmpty() && size.width > 0) {
                                        val idx = ((down.position.x / size.width.toFloat()) * curList.size)
                                            .toInt()
                                            .coerceIn(0, curList.lastIndex)
                                        selectedSlotMillis = curList[idx].hourStartMillis
                                    }
                                    val pointerId = down.id
                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                                        if (!change.pressed) break
                                        val dx = abs(change.position.x - down.position.x)
                                        val dy = abs(change.position.y - down.position.y)
                                        if (dx > dy && dx > 6f) {
                                            change.consume()
                                        }
                                        val listNow = latestPoints
                                        if (listNow.isNotEmpty() && size.width > 0) {
                                            val idx = ((change.position.x / size.width.toFloat()) * listNow.size)
                                                .toInt()
                                                .coerceIn(0, listNow.lastIndex)
                                            selectedSlotMillis = listNow[idx].hourStartMillis
                                        }
                                    }
                                }
                            }
                    ) {
                        val barCount = points.size
                        val slotWidth = size.width / barCount
                        val barWidth = (slotWidth * 0.68f).coerceIn(5f, 34f)
                        val topPad = 10f
                        val availH = size.height - topPad

                        // هایلایت ستون انتخاب شده از بالا تا پایین برای تشخیص راحت تر
                        val selLeft = safeIdx * slotWidth
                        drawRoundRect(
                            color = Color.White.copy(alpha = if (p.isDark) 0.08f else 0.25f),
                            topLeft = Offset(selLeft, 0f),
                            size = Size(slotWidth, size.height),
                            cornerRadius = CornerRadius(6f, 6f)
                        )

                        for (g in 0..2) {
                            val y = topPad + availH * (g / 2f)
                            drawLine(
                                color = p.glassBorder.copy(alpha = 0.22f),
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1f
                            )
                        }

                        points.forEachIndexed { idx, pt ->
                            val rx = pt.rxFor(filter).toFloat()
                            val tx = pt.txFor(filter).toFloat()
                            val tot = rx + tx
                            val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                            val isSel = idx == safeIdx

                            if (tot <= 0f) {
                                val minH = 5f
                                drawRoundRect(
                                    color = if (isSel) Color.White.copy(alpha = 0.85f) else p.glassSurfaceStrong,
                                    topLeft = Offset(left, size.height - minH),
                                    size = Size(barWidth, minH),
                                    cornerRadius = CornerRadius(4f, 4f)
                                )
                            } else {
                                val totalH = ((tot / maxVal) * availH).coerceAtLeast(10f)
                                val rxFraction = (rx / tot).coerceIn(0f, 1f)
                                var rxH = totalH * rxFraction
                                var txH = totalH - rxH

                                if (tx > 0f && txH < 6f) {
                                    txH = 6f
                                    rxH = (totalH - txH).coerceAtLeast(4f)
                                }

                                val alphaFactor = if (isSel) 1f else 0.78f
                                val topY = size.height - (rxH + txH)

                                if (rxH > 0f) {
                                    drawRoundRect(
                                        color = ChartDownloadPurple.copy(alpha = alphaFactor),
                                        topLeft = Offset(left, size.height - rxH),
                                        size = Size(barWidth, rxH),
                                        cornerRadius = CornerRadius(5f, 5f)
                                    )
                                }

                                if (txH > 0f) {
                                    drawRoundRect(
                                        color = ChartUploadGreen.copy(alpha = alphaFactor),
                                        topLeft = Offset(left, topY),
                                        size = Size(barWidth, txH),
                                        cornerRadius = CornerRadius(5f, 5f)
                                    )
                                }

                                if (isSel) {
                                    drawRoundRect(
                                        color = Color.White,
                                        topLeft = Offset(left - 1.5f, topY - 1.5f),
                                        size = Size(barWidth + 3f, rxH + txH + 3f),
                                        cornerRadius = CornerRadius(6f, 6f),
                                        style = Stroke(width = 2.4f)
                                    )
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        points.forEachIndexed { idx, pt ->
                            val active = idx == safeIdx
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (active) ChartDownloadPurple.copy(alpha = 0.42f) else p.glassSurface
                                    )
                                    .border(
                                        1.dp,
                                        if (active) Color.White.copy(alpha = 0.85f) else Color.Transparent,
                                        RoundedCornerShape(8.dp)
                                    )
                                    .clickable { selectedSlotMillis = pt.hourStartMillis }
                                    .padding(horizontal = 7.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = pt.hourLabel,
                                    color = if (active) Color.White else p.textSecondary,
                                    fontSize = 10.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }

                Text(
                    text = if (isFa) "روی هر میله مستقیم لمس کنید یا انگشت بکشید تا دانلود، آپلود و مجموع آن ثابت نمایش داده شود" else "Tap or drag directly on any bar to lock Download, Upload & Total",
                    color = p.textSecondary,
                    fontSize = 10.sp
                )
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    val p = LocalGlassPalette.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, color = p.textSecondary, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun formatTimestamp(millis: Long): String {
    val sdf = SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.US)
    return sdf.format(Date(millis))
}
