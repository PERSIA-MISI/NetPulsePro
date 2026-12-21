package com.bitradar.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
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
    hourlyPoints: List<HourlyPoint>,
    hasUsagePermission: Boolean,
    onRequestUsagePermission: () -> Unit,
    onRefresh: () -> Unit,
    onOpenGuide: () -> Unit
) {
    val p = LocalGlassPalette.current
    val isFa = lang == AppLanguage.FA

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // نوار عنوان بالا با دکمه راهنما و بروزرسانی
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

        // کارت سرعت لحظه ای شبکه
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
                        accent = p.primary,
                        modifier = Modifier.weight(1f)
                    )
                    SpeedMetricBox(
                        title = "↑ ${strings.upload}",
                        value = UnitFormatter.formatBytes(liveSnapshot.txBytesPerSec, speedUnit, lang, isSpeed = true),
                        accent = p.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // انتخاب بازه زمانی هسته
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

        // انتخاب شبکه (همه، وای فای، دیتا)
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

        // کارت مجموع اصلی انتخاب شده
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

        // تفکیک همزمان وای فای و دیتا در کنار هم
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

        // نمودار میله ای ۲۴ ساعته برای شکار مصرف پس زمینه
        HourlyBarChartCard(
            title = strings.chart24hTitle,
            points = hourlyPoints,
            filter = selectedFilter,
            volumeUnit = volumeUnit,
            lang = lang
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
    val isFa = lang == AppLanguage.FA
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

        // بازه زمانی شمارنده دستی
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

        // فیلتر شبکه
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

        // زمان آخرین ریست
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
                    Text(formatTimestamp(wifiResetAt, isFa), color = p.textPrimary, fontSize = 12.sp)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(strings.mobile, color = p.secondary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(formatTimestamp(mobileResetAt, isFa), color = p.textPrimary, fontSize = 12.sp)
                }
            }
        }

        // دکمه های ریست مجزا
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
            .background(accent.copy(alpha = if (p.isDark) 0.14f else 0.10f))
            .padding(vertical = 12.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text = title, color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            color = p.textPrimary,
            fontSize = 16.sp,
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
                        .background(p.glassSurface)
                        .padding(10.dp)
                ) {
                    Text("↓ ${strings.download}", color = p.primary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
                        .background(p.glassSurface)
                        .padding(10.dp)
                ) {
                    Text("↑ ${strings.upload}", color = p.secondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
private fun HourlyBarChartCard(
    title: String,
    points: List<HourlyPoint>,
    filter: NetworkFilter,
    volumeUnit: DisplayUnit,
    lang: AppLanguage
) {
    val p = LocalGlassPalette.current
    val isFa = lang == AppLanguage.FA
    var selectedIdx by remember(points) { mutableIntStateOf((points.size - 1).coerceAtLeast(0)) }

    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                if (points.isNotEmpty() && selectedIdx in points.indices) {
                    val pt = points[selectedIdx]
                    val hourTxt = if (isFa) UnitFormatter.toPersianDigits(pt.hourLabel) else pt.hourLabel
                    val amtTxt = UnitFormatter.formatBytes(pt.totalFor(filter), volumeUnit, lang, false)
                    GlassBadge(
                        text = "$hourTxt:00 • $amtTxt",
                        color = p.primary
                    )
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
                val maxVal = points.maxOf { it.totalFor(filter) }.coerceAtLeast(1L).toFloat()
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(115.dp)
                ) {
                    val barCount = points.size
                    val slotWidth = size.width / barCount
                    val barWidth = (slotWidth * 0.62f).coerceAtLeast(4f)
                    val topPad = 8f
                    val availH = size.height - topPad

                    points.forEachIndexed { idx, pt ->
                        val ratio = (pt.totalFor(filter).toFloat() / maxVal).coerceIn(0.03f, 1f)
                        val barH = availH * ratio
                        val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                        val top = size.height - barH
                        val isSel = idx == selectedIdx
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = if (isSel) {
                                    listOf(p.secondary, p.primary)
                                } else {
                                    listOf(p.primary.copy(alpha = 0.85f), p.primary.copy(alpha = 0.28f))
                                }
                            ),
                            topLeft = Offset(left, top),
                            size = Size(barWidth, barH),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                    }
                }

                // ردیف انتخاب ساعت روی نمودار
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    points.forEachIndexed { idx, pt ->
                        val lbl = if (isFa) UnitFormatter.toPersianDigits(pt.hourLabel) else pt.hourLabel
                        val active = idx == selectedIdx
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (active) p.primary.copy(alpha = 0.30f) else p.glassSurface
                                )
                                .clickable { selectedIdx = idx }
                                .padding(horizontal = 7.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = lbl,
                                color = if (active) p.primary else p.textSecondary,
                                fontSize = 10.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatTimestamp(millis: Long, isFa: Boolean): String {
    val sdf = SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.US)
    val str = sdf.format(Date(millis))
    return if (isFa) UnitFormatter.toPersianDigits(str) else str
}
