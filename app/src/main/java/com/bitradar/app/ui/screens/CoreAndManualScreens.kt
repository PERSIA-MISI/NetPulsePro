package com.bitradar.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.Color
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

private val ChartDownloadPurple = Color(0xFFA855F7)
private val ChartUploadGreen = Color(0xFF10B981)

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
        TimeRange.HOURLY, TimeRange.DAILY -> if (isFa) "نمودار مصرف 24 ساعت گذشته" else "Last 24 Hours Usage"
        TimeRange.WEEKLY -> if (isFa) "نمودار مصرف 7 روز گذشته" else "Last 7 Days Usage"
        TimeRange.MONTHLY -> if (isFa) "نمودار مصرف 30 روز گذشته" else "Last 30 Days Usage"
    }
    val isHourlyChart = selectedRange == TimeRange.HOURLY || selectedRange == TimeRange.DAILY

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
                        accent = ChartDownloadPurple,
                        modifier = Modifier.weight(1f)
                    )
                    SpeedMetricBox(
                        title = "↑ ${strings.upload}",
                        value = UnitFormatter.formatBytes(liveSnapshot.txBytesPerSec, speedUnit, lang, isSpeed = true),
                        accent = ChartUploadGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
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
            .clip(RoundedCornerShape(16.dp))
            .background(accent.copy(alpha = if (p.isDark) 0.16f else 0.12f))
            .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
            .padding(vertical = 12.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = title, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = p.textPrimary,
            fontSize = 15.sp,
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
    points: List<HourlyPoint>,
    filter: NetworkFilter,
    volumeUnit: DisplayUnit,
    lang: AppLanguage,
    strings: AppStrings
) {
    val p = LocalGlassPalette.current
    val isFa = lang == AppLanguage.FA

    // ذخیره انتخاب بر اساس زمان واقعی هر میله تا با بروزرسانی 3 ثانیه ای هرگز نپرد
    var selectedSlotMillis by remember(isHourly) { mutableStateOf<Long?>(null) }
    val latestPoints by rememberUpdatedState(points)

    val safeIdx = remember(points, selectedSlotMillis) {
        if (points.isEmpty()) {
            0
        } else {
            val target = selectedSlotMillis
            val found = if (target != null) points.indexOfFirst { it.hourStartMillis == target } else -1
            if (found >= 0) found else points.lastIndex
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
                    if (isFa) "ساعت \u200E${sel.hourLabel}:00" else "Hour ${sel.hourLabel}:00"
                } else {
                    val sdf = SimpleDateFormat("yyyy/MM/dd", Locale.US)
                    val dateStr = sdf.format(Date(sel.hourStartMillis))
                    if (isFa) "تاریخ \u200E$dateStr" else "Date $dateStr"
                }

                // کارت نمایش جزئیات میله انتخاب شده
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
                            fontSize = 12.5.sp,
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

                // هم جهت کردن کامل میله های نمودار و برچسب ساعت ها (قدیمی تر در چپ تا جدیدتر در راست)
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    val maxVal = points.maxOf { it.totalFor(filter) }.coerceAtLeast(1L).toFloat()
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = { offset ->
                                        val list = latestPoints
                                        if (list.isNotEmpty() && size.width > 0) {
                                            val idx = ((offset.x / size.width.toFloat()) * list.size)
                                                .toInt()
                                                .coerceIn(0, list.lastIndex)
                                            selectedSlotMillis = list[idx].hourStartMillis
                                        }
                                        tryAwaitRelease()
                                    }
                                )
                            }
                            .pointerInput(Unit) {
                                detectHorizontalDragGestures { change, _ ->
                                    val list = latestPoints
                                    if (list.isNotEmpty() && size.width > 0) {
                                        val idx = ((change.position.x / size.width.toFloat()) * list.size)
                                            .toInt()
                                            .coerceIn(0, list.lastIndex)
                                        selectedSlotMillis = list[idx].hourStartMillis
                                    }
                                }
                            }
                    ) {
                        val barCount = points.size
                        val slotWidth = size.width / barCount
                        val barWidth = (slotWidth * 0.66f).coerceIn(5f, 34f)
                        val topPad = 10f
                        val availH = size.height - topPad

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
                                        if (active) ChartDownloadPurple.copy(alpha = 0.40f) else p.glassSurface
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
                    text = if (isFa) "میله‌ها از چپ (قدیمی‌تر) به راست (جدیدتر) هستند؛ روی هر میله بزنید یا انگشت بکشید تا ثابت بماند" else "Bars go Left (oldest) to Right (newest); tap or drag any bar to lock details",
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
