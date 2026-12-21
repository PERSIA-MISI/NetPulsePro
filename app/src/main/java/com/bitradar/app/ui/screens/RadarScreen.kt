package com.bitradar.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitradar.app.core.SignalRadarEngine
import com.bitradar.app.data.AppLanguage
import com.bitradar.app.data.AppStrings
import com.bitradar.app.data.CellularSignalState
import com.bitradar.app.data.WifiSignalState
import com.bitradar.app.ui.theme.GlassBadge
import com.bitradar.app.ui.theme.GlassButton
import com.bitradar.app.ui.theme.GlassCard
import com.bitradar.app.ui.theme.GlassChip
import com.bitradar.app.ui.theme.GlassSectionTitle
import com.bitradar.app.ui.theme.LocalGlassPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

@Composable
fun RadarScreen(
    strings: AppStrings,
    lang: AppLanguage,
    radarEngine: SignalRadarEngine,
    hasLocationPermission: Boolean,
    hasPhonePermission: Boolean,
    onRequestPermissions: () -> Unit
) {
    val p = LocalGlassPalette.current
    val isFa = lang == AppLanguage.FA

    var selectedSubTab by remember { mutableIntStateOf(0) }
    var wifiState by remember { mutableStateOf(WifiSignalState()) }
    var cellState by remember { mutableStateOf(CellularSignalState()) }
    var audioSonarEnabled by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (isActive) {
            wifiState = radarEngine.readWifiSignal(wifiState.history)
            cellState = radarEngine.readCellularSignal(cellState.history)
            delay(900L)
        }
    }

    LaunchedEffect(audioSonarEnabled, selectedSubTab) {
        if (audioSonarEnabled && selectedSubTab == 0) {
            withContext(Dispatchers.IO) {
                while (isActive && audioSonarEnabled) {
                    val q = wifiState.qualityPercent
                    if (wifiState.isConnected && q > 0) {
                        radarEngine.playRadarBeep(q)
                        delay(radarEngine.radarBeepDelayMs(q))
                    } else {
                        delay(900L)
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        GlassSectionTitle(title = strings.radarTitle)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            GlassChip(
                text = strings.wifiRadarTab,
                selected = selectedSubTab == 0,
                onClick = { selectedSubTab = 0 },
                modifier = Modifier.weight(1f)
            )
            GlassChip(
                text = strings.cellularTab,
                selected = selectedSubTab == 1,
                onClick = {
                    audioSonarEnabled = false
                    selectedSubTab = 1
                },
                modifier = Modifier.weight(1f)
            )
        }

        if (!hasLocationPermission || !hasPhonePermission) {
            GlassCard(accentColor = p.warning) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isFa) {
                            "برای نمایش دقیق نام وای‌فای، کانال، باند فرکانسی و اطلاعات دکل آنتن موبایل، دسترسی موقعیت و وضعیت تلفن را تایید کنید (و لوکیشن گوشی روشن باشد)."
                        } else {
                            "Grant Location & Phone permissions (and enable GPS) for full Wi-Fi channel and Cellular tower metrics."
                        },
                        color = p.textPrimary,
                        fontSize = 12.sp
                    )
                    GlassButton(
                        text = strings.grantPermission,
                        onClick = onRequestPermissions,
                        isPrimary = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        if (selectedSubTab == 0) {
            WifiRadarSection(
                strings = strings,
                isFa = isFa,
                state = wifiState,
                audioEnabled = audioSonarEnabled,
                onToggleAudio = { audioSonarEnabled = it }
            )
        } else {
            CellularRadarSection(
                strings = strings,
                isFa = isFa,
                state = cellState
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun WifiRadarSection(
    strings: AppStrings,
    isFa: Boolean,
    state: WifiSignalState,
    audioEnabled: Boolean,
    onToggleAudio: (Boolean) -> Unit
) {
    val p = LocalGlassPalette.current
    val qualityColor = signalQualityColor(state.qualityPercent, p.success, p.primary, p.warning, p.danger)
    val qualityLabel = signalQualityLabel(state.qualityPercent, strings)

    GlassCard(accentColor = qualityColor) {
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
                    text = if (state.isConnected) state.ssid else strings.notConnected,
                    color = p.textPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold
                )
                GlassBadge(
                    text = if (state.isConnected) qualityLabel else strings.notConnected,
                    color = if (state.isConnected) qualityColor else p.textSecondary
                )
            }

            SignalGaugeRing(
                qualityPercent = if (state.isConnected) state.qualityPercent else 0,
                dbmText = if (state.isConnected) "\u200E${state.rssiDbm} dBm" else "-- dBm",
                ringColor = qualityColor
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(p.glassSurface)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = strings.audioRadar,
                        color = p.textPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = strings.audioRadarDesc,
                        color = p.textSecondary,
                        fontSize = 11.sp
                    )
                }
                Switch(
                    checked = audioEnabled,
                    onCheckedChange = onToggleAudio,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = p.primary
                    )
                )
            }
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val bandText = when {
            state.frequencyMhz >= 5900 -> "6 GHz"
            state.frequencyMhz >= 4900 -> "5 GHz"
            state.frequencyMhz >= 2400 -> "2.4 GHz"
            else -> "--"
        }
        MetricInfoCard(strings.band, "\u200E$bandText", p.primary, Modifier.weight(1f))
        MetricInfoCard(
            strings.channel,
            if (state.channel > 0) "\u200E${state.channel}" else "--",
            p.secondary,
            Modifier.weight(1f)
        )
        MetricInfoCard(
            strings.linkSpeed,
            if (state.linkSpeedMbps > 0) "\u200E${state.linkSpeedMbps} Mbps" else "--",
            p.success,
            Modifier.weight(1f)
        )
    }

    SignalLiveWaveCard(
        title = if (isFa) "نمودار زنده نوسان سیگنال وای‌فای" else "Live Wi-Fi Signal Waveform",
        history = state.history,
        currentPercent = if (state.isConnected) state.qualityPercent else 0,
        lineColor = qualityColor
    )
}

@Composable
private fun CellularRadarSection(
    strings: AppStrings,
    isFa: Boolean,
    state: CellularSignalState
) {
    val p = LocalGlassPalette.current
    val qualityColor = signalQualityColor(state.qualityPercent, p.success, p.primary, p.warning, p.danger)
    val qualityLabel = signalQualityLabel(state.qualityPercent, strings)

    GlassCard(accentColor = qualityColor) {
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
                Column {
                    Text(
                        text = state.operatorName.ifBlank { strings.operator },
                        color = p.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold
                    )
                    val sub = buildString {
                        append("${strings.networkGen}: \u200E${state.networkType}")
                        if (state.bandName.isNotBlank()) {
                            append("  •  \u200E${state.bandName}")
                        }
                    }
                    Text(
                        text = sub,
                        color = p.textSecondary,
                        fontSize = 11.sp
                    )
                }
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    GlassBadge(
                        text = if (state.isAvailable) qualityLabel else strings.notConnected,
                        color = if (state.isAvailable) qualityColor else p.textSecondary
                    )
                    if (state.isAvailable) {
                        Text(
                            text = if (isFa) "سطح آنتن: \u200E${state.signalBars}/4" else "Bars: ${state.signalBars}/4",
                            color = p.textSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            SignalGaugeRing(
                qualityPercent = if (state.isAvailable) state.qualityPercent else 0,
                dbmText = if (state.isAvailable) "\u200E${state.rsrpDbm} dBm" else "-- dBm",
                ringColor = qualityColor
            )
        }
    }

    // شاخص های تخصصی کیفیت سیگنال موبایل (6 شاخص کامل)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MetricInfoCard("RSRP", if (state.isAvailable) "\u200E${state.rsrpDbm} dBm" else "--", p.primary, Modifier.weight(1f))
        MetricInfoCard("RSRQ", state.rsrqDb?.let { "\u200E$it dB" } ?: "--", p.secondary, Modifier.weight(1f))
        MetricInfoCard("SINR", state.sinrDb?.let { "\u200E$it dB" } ?: "--", p.success, Modifier.weight(1f))
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MetricInfoCard("RSSI", state.rssiDbm?.let { "\u200E$it dBm" } ?: "--", p.primary, Modifier.weight(1f))
        MetricInfoCard("ASU", if (state.isAvailable) "\u200E${state.asuLevel}" else "--", p.warning, Modifier.weight(1f))
        MetricInfoCard("CQI", state.cqi?.let { "\u200E$it" } ?: "--", p.secondary, Modifier.weight(1f))
    }

    // اطلاعات مهندسی دکل مخابراتی
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (isFa) "اطلاعات فنی دکل و فرکانس متصل" else "Connected Cell Tower Info",
                color = p.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            TowerInfoRow(
                label = if (isFa) "باند فرکانسی" else "Band",
                value = state.bandName.ifBlank { "--" }
            )
            TowerInfoRow("PCI / PSC", state.pci?.toString() ?: "--")
            TowerInfoRow("TAC / LAC", state.tac?.toString() ?: "--")
            TowerInfoRow("Cell ID (CI)", state.cellId?.toString() ?: "--")
            TowerInfoRow("EARFCN / ARFCN", state.earfcn?.toString() ?: "--")

            if (state.pci == null && state.cellId == null) {
                Text(
                    text = if (isFa) {
                        "نکته: برای نمایش شناسه دکل، PCI و باند فرکانسی در اندروید، روشن بودن لوکیشن (GPS) گوشی الزامی است."
                    } else {
                        "Note: Android requires device Location (GPS) to be turned ON to expose Cell ID, PCI, and Band."
                    },
                    color = p.textSecondary,
                    fontSize = 10.5.sp
                )
            }
        }
    }

    SignalLiveWaveCard(
        title = if (isFa) "نمودار زنده کیفیت آنتن دیتای موبایل" else "Live Mobile Signal Waveform",
        history = state.history,
        currentPercent = if (state.isAvailable) state.qualityPercent else 0,
        lineColor = qualityColor
    )
}

@Composable
private fun TowerInfoRow(label: String, value: String) {
    val p = LocalGlassPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, color = p.textSecondary, fontSize = 11.5.sp)
        Text(text = "\u200E$value", color = p.textPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SignalGaugeRing(
    qualityPercent: Int,
    dbmText: String,
    ringColor: Color
) {
    val p = LocalGlassPalette.current

    Box(
        modifier = Modifier.size(175.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokeW = 14.dp.toPx()
            val inset = strokeW / 2f + 8f
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)

            drawCircle(
                color = ringColor.copy(alpha = 0.16f),
                radius = size.minDimension * 0.34f,
                style = Stroke(width = 1.5f)
            )
            drawCircle(
                color = ringColor.copy(alpha = 0.12f),
                radius = size.minDimension * 0.22f,
                style = Stroke(width = 1.5f)
            )

            drawArc(
                color = p.glassSurfaceStrong,
                startAngle = 135f,
                sweepAngle = 270f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )

            val sweep = 270f * (qualityPercent.coerceIn(0, 100) / 100f)
            drawArc(
                brush = Brush.sweepGradient(listOf(ringColor.copy(alpha = 0.6f), ringColor)),
                startAngle = 135f,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Round)
            )
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "\u200E$qualityPercent%",
                color = p.textPrimary,
                fontSize = 32.sp,
                fontWeight = FontWeight.ExtraBold
            )
            Text(
                text = dbmText,
                color = ringColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun MetricInfoCard(
    title: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val p = LocalGlassPalette.current
    GlassCard(modifier = modifier, accentColor = accent) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = title, color = p.textSecondary, fontSize = 10.5.sp)
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                color = accent,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun SignalLiveWaveCard(
    title: String,
    history: List<Int>,
    currentPercent: Int,
    lineColor: Color
) {
    val p = LocalGlassPalette.current
    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = title, color = p.textPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                GlassBadge(text = "\u200E$currentPercent%", color = lineColor)
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                for (i in 0..3) {
                    val y = size.height * (i / 3f)
                    drawLine(
                        color = p.glassBorder.copy(alpha = 0.25f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1f
                    )
                }

                if (history.size >= 2) {
                    val stepX = size.width / (history.size - 1).coerceAtLeast(1)
                    val linePath = Path()
                    val fillPath = Path()
                    history.forEachIndexed { idx, value ->
                        val x = idx * stepX
                        val y = (size.height - (value.coerceIn(0, 100) / 100f) * size.height)
                            .coerceIn(6f, size.height - 6f)
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, size.height)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(size.width, size.height)
                    fillPath.close()

                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(lineColor.copy(alpha = 0.34f), Color.Transparent)
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = lineColor,
                        style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

private fun signalQualityColor(
    percent: Int,
    excellent: Color,
    good: Color,
    fair: Color,
    weak: Color
): Color = when {
    percent >= 75 -> excellent
    percent >= 50 -> good
    percent >= 30 -> fair
    else -> weak
}

private fun signalQualityLabel(percent: Int, strings: AppStrings): String = when {
    percent >= 75 -> strings.excellent
    percent >= 50 -> strings.good
    percent >= 30 -> strings.fair
    else -> strings.weak
}
