// BitRadar v2.5
package com.bitradar.app.ui.screens

import android.graphics.Paint as AndroidPaint
import android.graphics.Typeface as AndroidTypeface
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
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.bitradar.app.ui.theme.ExitAndHybridButtons
import com.bitradar.app.ui.theme.GlassBadge
import com.bitradar.app.ui.theme.GlassButton
import com.bitradar.app.ui.theme.GlassCard
import com.bitradar.app.ui.theme.GlassChip
import com.bitradar.app.ui.theme.GlassSectionTitle
import com.bitradar.app.ui.theme.LocalGlassPalette
import kotlinx.coroutines.flow.StateFlow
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
    liveSnapshotFlow: StateFlow<LiveSpeedSnapshot>,
    selectedRange: TimeRange,
    onRangeChange: (TimeRange) -> Unit,
    selectedFilter: NetworkFilter,
    onFilterChange: (NetworkFilter) -> Unit,
    coreTraffic: CombinedTraffic,
    chartPoints: List<HourlyPoint>,
    hasUsagePermission: Boolean,
    onRequestUsagePermission: () -> Unit,
    onFullExit: () -> Unit,
    onEnterHybridMode: () -> Unit,
    onOpenGuide: () -> Unit
) {
    val p = LocalGlassPalette.current

    val chartTitle = when (selectedRange) {
        TimeRange.HOURLY, TimeRange.TODAY -> strings.chartTodayTitle
        TimeRange.DAILY -> strings.chart24hFullTitle
        TimeRange.WEEKLY -> strings.chart7dTitle
        TimeRange.MONTHLY -> strings.chart30dTitle
    }
    val isHourlyChart = selectedRange == TimeRange.HOURLY ||
        selectedRange == TimeRange.TODAY ||
        selectedRange == TimeRange.DAILY

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = strings.coreTitle,
                        color = p.textPrimary,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    GlassBadge(
                        text = strings.guideBtn,
                        color = p.primary,
                        modifier = Modifier.clickable(onClick = onOpenGuide)
                    )
                }
                Text(
                    text = strings.coreSubtitle,
                    color = p.textSecondary,
                    fontSize = 10.5.sp,
                    lineHeight = 14.sp,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            ExitAndHybridButtons(
                exitLabel = strings.btnFullExit,
                hybridLabel = strings.btnHybridBg,
                onFullExit = onFullExit,
                onEnterHybrid = onEnterHybridMode
            )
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

        LiveSpeedPulseCard(
            strings = strings,
            lang = lang,
            speedUnit = speedUnit,
            liveSnapshotFlow = liveSnapshotFlow
        )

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
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
fun ManualCounterScreen(
    strings: AppStrings,
    lang: AppLanguage,
    volumeUnit: DisplayUnit,
    speedUnit: DisplayUnit,
    liveSnapshotFlow: StateFlow<LiveSpeedSnapshot>,
    selectedPeriod: ManualPeriod,
    onPeriodChange: (ManualPeriod) -> Unit,
    selectedFilter: NetworkFilter,
    onFilterChange: (NetworkFilter) -> Unit,
    manualTraffic: CombinedTraffic,
    wifiResetAt: Long,
    mobileResetAt: Long,
    onReset: (NetworkFilter) -> Unit,
    onFullExit: () -> Unit,
    onEnterHybridMode: () -> Unit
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
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp)
    ) {
        GlassSectionTitle(
            title = strings.manualTitle,
            subtitle = strings.manualSubtitle,
            trailing = {
                ExitAndHybridButtons(
                    exitLabel = strings.btnFullExit,
                    hybridLabel = strings.btnHybridBg,
                    onFullExit = onFullExit,
                    onEnterHybrid = onEnterHybridMode
                )
            }
        )

        LiveSpeedPulseCard(
            strings = strings,
            lang = lang,
            speedUnit = speedUnit,
            liveSnapshotFlow = liveSnapshotFlow
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GlassChip(strings.sinceReset, selectedPeriod == ManualPeriod.SINCE_RESET, { onPeriodChange(ManualPeriod.SINCE_RESET) })
            GlassChip(strings.last1Hour, selectedPeriod == ManualPeriod.ONE_HOUR, { onPeriodChange(ManualPeriod.ONE_HOUR) })
            GlassChip(strings.last24Hours, selectedPeriod == ManualPeriod.ONE_DAY, { onPeriodChange(ManualPeriod.ONE_DAY) })
            GlassChip(strings.last7Days, selectedPeriod == ManualPeriod.ONE_WEEK, { onPeriodChange(ManualPeriod.ONE_WEEK) })
            GlassChip(strings.last30Days, selectedPeriod == ManualPeriod.ONE_MONTH, { onPeriodChange(ManualPeriod.ONE_MONTH) })
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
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
            horizontalArrangement = Arrangement.spacedBy(8.dp)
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
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

        Spacer(modifier = Modifier.height(10.dp))
    }
}

@Composable
private fun LiveSpeedPulseCard(
    strings: AppStrings,
    lang: AppLanguage,
    speedUnit: DisplayUnit,
    liveSnapshotFlow: StateFlow<LiveSpeedSnapshot>
) {
    val liveSnapshot by liveSnapshotFlow.collectAsState()
    val p = LocalGlassPalette.current
    GlassCard(accentColor = p.primary) {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.liveSpeed,
                    color = p.textSecondary,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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

            EcgLivePulseChart(
                rxHistory = liveSnapshot.rxHistory,
                txHistory = liveSnapshot.txHistory,
                speedUnit = speedUnit,
                lang = lang,
                strings = strings
            )
        }
    }
}

@Composable
private fun EcgLivePulseChart(
    rxHistory: List<Long>,
    txHistory: List<Long>,
    speedUnit: DisplayUnit,
    lang: AppLanguage,
    strings: AppStrings
) {
    val p = LocalGlassPalette.current
    val windowSize = 60

    val rxList = remember(rxHistory) {
        val cleaned = rxHistory.map { it.coerceAtLeast(0L) }
        if (cleaned.size >= windowSize) {
            cleaned.takeLast(windowSize)
        } else {
            List(windowSize - cleaned.size) { 0L } + cleaned
        }
    }
    val txList = remember(txHistory) {
        val cleaned = txHistory.map { it.coerceAtLeast(0L) }
        if (cleaned.size >= windowSize) {
            cleaned.takeLast(windowSize)
        } else {
            List(windowSize - cleaned.size) { 0L } + cleaned
        }
    }

    val rxPeakIdx = remember(rxList) {
        (rxList.indices.maxByOrNull { rxList[it] } ?: (windowSize - 1)).coerceIn(0, windowSize - 1)
    }
    val rxPeakVal = rxList[rxPeakIdx]
    val txPeakIdx = remember(txList) {
        (txList.indices.maxByOrNull { txList[it] } ?: (windowSize - 1)).coerceIn(0, windowSize - 1)
    }
    val txPeakVal = txList[txPeakIdx]

    val scaleMaxBytes = remember(rxPeakVal, txPeakVal) {
        maxOf(rxPeakVal, txPeakVal, 2048L)
    }

    val axisColorArgb = p.textSecondary.toArgb()
    val dlPeakColorArgb = PulseDownloadGreen.toArgb()
    val ulPeakColorArgb = PulseUploadOrange.toArgb()
    val nowLabel = strings.pulseNowLabel

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (p.isDark) Color(0x660A030B) else Color(0x70FFFFFF))
            .border(1.dp, p.glassBorder.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendDot(color = PulseDownloadGreen, label = "↓ ${strings.download}")
                LegendDot(color = PulseUploadOrange, label = "↑ ${strings.upload}")
            }
            Text(
                text = strings.pulseWindowLabel,
                color = p.textSecondary,
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }

        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                if (size.width <= 40f || size.height <= 40f) return@Canvas

                val leftPad = 50.dp.toPx().coerceAtMost(size.width * 0.28f)
                val rightPad = 8.dp.toPx()
                val topPad = 18.dp.toPx()
                val bottomPad = 18.dp.toPx()

                val plotW = (size.width - leftPad - rightPad).coerceAtLeast(24f)
                val plotH = (size.height - topPad - bottomPad).coerceAtLeast(20f)
                val plotRight = leftPad + plotW
                val plotBottom = topPad + plotH

                val axisPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    color = axisColorArgb
                    textSize = 8.5.sp.toPx()
                    typeface = AndroidTypeface.create(AndroidTypeface.SANS_SERIF, AndroidTypeface.BOLD)
                }

                val yTicks = listOf(
                    0f to formatCompactGraphSpeed(scaleMaxBytes, speedUnit, lang),
                    0.5f to formatCompactGraphSpeed(scaleMaxBytes / 2L, speedUnit, lang),
                    1f to "0"
                )
                axisPaint.textAlign = AndroidPaint.Align.RIGHT
                for ((frac, lbl) in yTicks) {
                    val y = topPad + plotH * frac
                    drawLine(
                        color = p.glassBorder.copy(alpha = if (frac == 1f) 0.45f else 0.22f),
                        start = Offset(leftPad, y),
                        end = Offset(plotRight, y),
                        strokeWidth = if (frac == 1f) 1.3f else 1f
                    )
                    drawContext.canvas.nativeCanvas.drawText(
                        lbl,
                        (leftPad - 5.dp.toPx()).coerceAtLeast(2f),
                        y + 3.dp.toPx(),
                        axisPaint
                    )
                }

                drawLine(
                    color = p.glassBorder.copy(alpha = 0.45f),
                    start = Offset(leftPad, topPad),
                    end = Offset(leftPad, plotBottom),
                    strokeWidth = 1.3f
                )

                val xTicks = listOf(
                    0f to "-60s",
                    0.25f to "-45s",
                    0.50f to "-30s",
                    0.75f to "-15s",
                    1f to nowLabel
                )
                for ((frac, lbl) in xTicks) {
                    val x = leftPad + plotW * frac
                    if (frac > 0f && frac < 1f) {
                        drawLine(
                            color = p.glassBorder.copy(alpha = 0.16f),
                            start = Offset(x, topPad),
                            end = Offset(x, plotBottom),
                            strokeWidth = 1f
                        )
                    }
                    axisPaint.textAlign = when {
                        frac == 0f -> AndroidPaint.Align.LEFT
                        frac == 1f -> AndroidPaint.Align.RIGHT
                        else -> AndroidPaint.Align.CENTER
                    }
                    drawContext.canvas.nativeCanvas.drawText(
                        lbl,
                        x,
                        size.height - 3.dp.toPx(),
                        axisPaint
                    )
                }

                val maxFloat = scaleMaxBytes.toFloat().coerceAtLeast(1f)
                val stepX = plotW / (windowSize - 1).coerceAtLeast(1)

                fun pointXY(idx: Int, value: Long): Offset {
                    val x = leftPad + idx * stepX
                    val norm = (value.toFloat() / maxFloat).coerceIn(0f, 1f)
                    val y = plotBottom - norm * plotH
                    return Offset(x, y)
                }

                fun drawPulseWave(values: List<Long>, color: Color) {
                    if (values.size < 2) return
                    val linePath = Path()
                    val fillPath = Path()
                    var lastPt = Offset(leftPad, plotBottom)

                    values.forEachIndexed { i, v ->
                        val pt = pointXY(i, v)
                        if (i == 0) {
                            linePath.moveTo(pt.x, pt.y)
                            fillPath.moveTo(pt.x, plotBottom)
                            fillPath.lineTo(pt.x, pt.y)
                        } else {
                            val prev = pointXY(i - 1, values[i - 1])
                            val midX = (prev.x + pt.x) / 2f
                            linePath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                            fillPath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                        }
                        lastPt = pt
                    }
                    fillPath.lineTo(lastPt.x, plotBottom)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(color.copy(alpha = 0.24f), Color.Transparent),
                            startY = topPad,
                            endY = plotBottom
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = color,
                        style = Stroke(
                            width = 2.0.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round
                        )
                    )
                    drawCircle(color = color.copy(alpha = 0.35f), radius = 4.6.dp.toPx(), center = lastPt)
                    drawCircle(color = color, radius = 2.4.dp.toPx(), center = lastPt)
                }

                drawPulseWave(rxList, PulseDownloadGreen)
                drawPulseWave(txList, PulseUploadOrange)

                val peakPaint = AndroidPaint(AndroidPaint.ANTI_ALIAS_FLAG).apply {
                    textSize = 9.sp.toPx()
                    textAlign = AndroidPaint.Align.CENTER
                    typeface = AndroidTypeface.create(AndroidTypeface.SANS_SERIF, AndroidTypeface.BOLD)
                }

                val rxPeakPt = if (rxPeakVal > 0L) pointXY(rxPeakIdx, rxPeakVal) else null
                val txPeakPt = if (txPeakVal > 0L) pointXY(txPeakIdx, txPeakVal) else null

                if (rxPeakPt != null) {
                    drawCircle(color = PulseDownloadGreen.copy(alpha = 0.35f), radius = 5.5.dp.toPx(), center = rxPeakPt)
                    drawCircle(color = Color.White, radius = 2.4.dp.toPx(), center = rxPeakPt)
                    val txt = "↓${formatCompactGraphSpeed(rxPeakVal, speedUnit, lang)}"
                    val halfW = peakPaint.measureText(txt) / 2f + 3.dp.toPx()
                    val clampedX = safeCoerceIn(rxPeakPt.x, leftPad + halfW, plotRight - halfW)
                    val labelY = safeCoerceIn(rxPeakPt.y - 6.dp.toPx(), 10.dp.toPx(), plotBottom - 3.dp.toPx())
                    peakPaint.color = dlPeakColorArgb
                    drawContext.canvas.nativeCanvas.drawText(txt, clampedX, labelY, peakPaint)
                }

                if (txPeakPt != null) {
                    drawCircle(color = PulseUploadOrange.copy(alpha = 0.35f), radius = 5.5.dp.toPx(), center = txPeakPt)
                    drawCircle(color = Color.White, radius = 2.4.dp.toPx(), center = txPeakPt)
                    val txt = "↑${formatCompactGraphSpeed(txPeakVal, speedUnit, lang)}"
                    val halfW = peakPaint.measureText(txt) / 2f + 3.dp.toPx()
                    val clampedX = safeCoerceIn(txPeakPt.x, leftPad + halfW, plotRight - halfW)
                    val tooClose = rxPeakPt != null &&
                        abs(rxPeakPt.x - txPeakPt.x) < 62.dp.toPx() &&
                        abs(rxPeakPt.y - txPeakPt.y) < 15.dp.toPx()
                    val rawY = if (tooClose) txPeakPt.y + 13.dp.toPx() else txPeakPt.y - 6.dp.toPx()
                    val labelY = safeCoerceIn(rawY, 10.dp.toPx(), plotBottom - 3.dp.toPx())
                    peakPaint.color = ulPeakColorArgb
                    drawContext.canvas.nativeCanvas.drawText(txt, clampedX, labelY, peakPaint)
                }
            }
        }
    }
}

private fun safeCoerceIn(value: Float, minVal: Float, maxVal: Float): Float {
    return if (minVal >= maxVal) (minVal + maxVal) / 2f else value.coerceIn(minVal, maxVal)
}

private fun formatCompactGraphSpeed(bps: Long, unit: DisplayUnit, lang: AppLanguage): String {
    val safe = bps.coerceAtLeast(0L).toDouble()
    val fa = lang == AppLanguage.FA
    val (v, suffix) = when (unit) {
        DisplayUnit.KILOBIT -> Pair((safe * 8.0) / 1000.0, if (fa) "ک.بت" else "Kb")
        DisplayUnit.KILOBYTE -> Pair(safe / 1024.0, if (fa) "ک.ب" else "KB")
        DisplayUnit.MEGABIT -> Pair((safe * 8.0) / 1_000_000.0, if (fa) "م.بت" else "Mb")
        DisplayUnit.MEGABYTE -> Pair(safe / (1024.0 * 1024.0), if (fa) "م.ب" else "MB")
        DisplayUnit.GIGABIT -> Pair((safe * 8.0) / 1_000_000_000.0, if (fa) "گ.بت" else "Gb")
        DisplayUnit.GIGABYTE -> Pair(safe / (1024.0 * 1024.0 * 1024.0), if (fa) "گ.ب" else "GB")
        DisplayUnit.AUTO_BIT -> {
            val bits = safe * 8.0
            when {
                bits >= 1_000_000_000.0 -> Pair(bits / 1_000_000_000.0, if (fa) "گ.بت" else "Gb")
                bits >= 1_000_000.0 -> Pair(bits / 1_000_000.0, if (fa) "م.بت" else "Mb")
                else -> Pair(bits / 1000.0, if (fa) "ک.بت" else "Kb")
            }
        }
        DisplayUnit.AUTO_BYTE -> {
            when {
                safe >= 1024.0 * 1024.0 * 1024.0 -> Pair(safe / (1024.0 * 1024.0 * 1024.0), if (fa) "گ.ب" else "GB")
                safe >= 1024.0 * 1024.0 -> Pair(safe / (1024.0 * 1024.0), if (fa) "م.ب" else "MB")
                else -> Pair(safe / 1024.0, if (fa) "ک.ب" else "KB")
            }
        }
    }
    val num = when {
        v >= 100.0 -> String.format(Locale.US, "%.0f", v)
        v >= 10.0 -> String.format(Locale.US, "%.1f", v)
        v >= 0.05 -> String.format(Locale.US, "%.1f", v)
        else -> "0"
    }
    return "$num $suffix"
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
            .clip(RoundedCornerShape(13.dp))
            .background(accent.copy(alpha = if (p.isDark) 0.14f else 0.10f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(13.dp))
            .padding(vertical = 8.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = title, color = accent, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            color = p.textPrimary,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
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
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Text(text = title, color = p.textSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(
                text = UnitFormatter.formatBytes(total, volumeUnit, lang, isSpeed = false),
                color = p.textPrimary,
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(13.dp))
                        .background(ChartDownloadPurple.copy(alpha = if (p.isDark) 0.14f else 0.10f))
                        .border(1.dp, ChartDownloadPurple.copy(alpha = 0.40f), RoundedCornerShape(13.dp))
                        .padding(9.dp)
                ) {
                    Text("↓ ${strings.download}", color = ChartDownloadPurple, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = UnitFormatter.formatBytes(rxBytes, volumeUnit, lang, isSpeed = false),
                        color = p.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(13.dp))
                        .background(ChartUploadGreen.copy(alpha = if (p.isDark) 0.14f else 0.10f))
                        .border(1.dp, ChartUploadGreen.copy(alpha = 0.40f), RoundedCornerShape(13.dp))
                        .padding(9.dp)
                ) {
                    Text("↑ ${strings.upload}", color = ChartUploadGreen, fontSize = 10.5.sp, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = UnitFormatter.formatBytes(txBytes, volumeUnit, lang, isSpeed = false),
                        color = p.textPrimary,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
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
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(text = title, color = accent, fontSize = 11.5.sp, fontWeight = FontWeight.Bold)
            Text(
                text = UnitFormatter.formatBytes(rxBytes + txBytes, volumeUnit, lang, false),
                color = p.textPrimary,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "↓ ${UnitFormatter.formatBytes(rxBytes, volumeUnit, lang, false)}",
                color = p.textSecondary,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "↑ ${UnitFormatter.formatBytes(txBytes, volumeUnit, lang, false)}",
                color = p.textSecondary,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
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
                val now = System.currentTimeMillis()
                val lastPast = points.indexOfLast { it.hourStartMillis <= now }
                if (lastPast >= 0) lastPast else points.lastIndex
            }
        }
    }

    GlassCard(accentColor = ChartDownloadPurple) {
        Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = p.textPrimary,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 6.dp)
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    LegendDot(color = ChartDownloadPurple, label = strings.download)
                    LegendDot(color = ChartUploadGreen, label = strings.upload)
                }
            }

            if (points.isEmpty()) {
                Text(
                    text = strings.chartNoData,
                    color = p.textSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 18.dp)
                )
            } else {
                val sel = points[safeIdx]
                val selRx = sel.rxFor(filter)
                val selTx = sel.txFor(filter)
                val selTotal = selRx + selTx
                val timeHeader = if (isHourly) {
                    val nextH = ((sel.hourLabel.toIntOrNull() ?: 0) + 1) % 24
                    val nextLbl = String.format(Locale.US, "%02d", nextH)
                    if (isFa) "ساعت \u200E${sel.hourLabel}:00 تا $nextLbl:00" else "\u200E${sel.hourLabel}:00 - $nextLbl:00"
                } else {
                    val sdf = SimpleDateFormat("yyyy/MM/dd", Locale.US)
                    val dateStr = sdf.format(Date(sel.hourStartMillis))
                    if (isFa) "تاریخ \u200E$dateStr" else "\u200E$dateStr"
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(13.dp))
                        .background(p.glassSurfaceStrong)
                        .border(1.dp, p.glassBorder.copy(alpha = 0.55f), RoundedCornerShape(13.dp))
                        .padding(9.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = timeHeader,
                            color = p.textPrimary,
                            fontSize = 11.5.sp,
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
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "↑ ${strings.upload}: ${UnitFormatter.formatBytes(selTx, volumeUnit, lang, false)}",
                            color = ChartUploadGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    val maxVal = points.maxOf { it.totalFor(filter) }.coerceAtLeast(1L).toFloat()
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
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
                        if (size.width <= 1f || size.height <= 1f || points.isEmpty()) return@Canvas
                        val barCount = points.size
                        val slotWidth = size.width / barCount
                        val barWidth = (slotWidth * 0.68f).coerceIn(5f, 34f)
                        val topPad = 10f
                        val availH = (size.height - topPad).coerceAtLeast(10f)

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
                                        color = if (p.isDark) Color.White else p.primary,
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
                    text = strings.chartHint,
                    color = p.textSecondary,
                    fontSize = 10.sp,
                    lineHeight = 14.sp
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
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text = label, color = p.textSecondary, fontSize = 9.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun formatTimestamp(millis: Long): String {
    val sdf = SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.US)
    return sdf.format(Date(millis))
}
