package com.bitradar.app.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.bitradar.app.core.SignalRadarEngine
import com.bitradar.app.data.AppLanguage
import com.bitradar.app.data.AppStrings
import com.bitradar.app.data.CellularSignalState
import com.bitradar.app.data.NearbyWifiItem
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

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
    val scope = rememberCoroutineScope()

    // 0 = رادار وای فای متصل، 1 = اسکنر وای فای اطراف، 2 = آنتن دو سیم کارت
    var selectedSubTab by remember { mutableIntStateOf(0) }
    var wifiState by remember { mutableStateOf(WifiSignalState()) }
    var nearbyWifis by remember { mutableStateOf<List<NearbyWifiItem>>(emptyList()) }
    var isScanningNearby by remember { mutableStateOf(false) }
    var scanStatusMsg by remember { mutableStateOf("") }
    var simList by remember { mutableStateOf<List<CellularSignalState>>(emptyList()) }
    var selectedSimSlot by remember { mutableIntStateOf(1) }
    var audioSonarEnabled by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (isActive) {
            wifiState = radarEngine.readWifiSignal(wifiState.history)
            val prevHistoryMap = simList.associate { it.simSlot to it.history }
            val updatedSims = radarEngine.readAllCellularSignals(prevHistoryMap)
            simList = updatedSims
            if (updatedSims.isNotEmpty() && updatedSims.none { it.simSlot == selectedSimSlot }) {
                selectedSimSlot = updatedSims.first().simSlot
            }
            delay(900L)
        }
    }

    // اسکن خودکار و بروزرسانی فهرست هنگام ورود به تب وای فای اطراف
    LaunchedEffect(selectedSubTab, hasLocationPermission) {
        if (selectedSubTab == 1 && hasLocationPermission) {
            isScanningNearby = true
            withContext(Dispatchers.IO) {
                radarEngine.triggerNearbyWifiScan()
                nearbyWifis = radarEngine.readNearbyWifiNetworks()
            }
            delay(1500L)
            withContext(Dispatchers.IO) {
                nearbyWifis = radarEngine.readNearbyWifiNetworks()
            }
            isScanningNearby = false

            while (isActive && selectedSubTab == 1) {
                delay(4000L)
                nearbyWifis = withContext(Dispatchers.IO) {
                    radarEngine.readNearbyWifiNetworks()
                }
            }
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
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GlassChip(
                text = strings.wifiRadarTab,
                selected = selectedSubTab == 0,
                onClick = { selectedSubTab = 0 },
                modifier = Modifier.weight(1f)
            )
            GlassChip(
                text = if (isFa) "وای‌فای اطراف" else "Nearby Wi-Fi",
                selected = selectedSubTab == 1,
                onClick = {
                    audioSonarEnabled = false
                    selectedSubTab = 1
                },
                modifier = Modifier.weight(1f)
            )
            GlassChip(
                text = strings.cellularTab,
                selected = selectedSubTab == 2,
                onClick = {
                    audioSonarEnabled = false
                    selectedSubTab = 2
                },
                modifier = Modifier.weight(1f)
            )
        }

        if (!hasLocationPermission || !hasPhonePermission) {
            GlassCard(accentColor = p.warning) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isFa) {
                            "برای اسکن وای‌فای‌های اطراف، نمایش کانال‌ها و مشخصات هر دو سیم‌کارت، دسترسی موقعیت و تلفن را تایید کنید (و لوکیشن گوشی روشن باشد)."
                        } else {
                            "Grant Location & Phone permissions (and enable GPS) for Nearby Wi-Fi scanning, channels, and Dual-SIM details."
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

        when (selectedSubTab) {
            0 -> WifiRadarSection(
                strings = strings,
                isFa = isFa,
                state = wifiState,
                audioEnabled = audioSonarEnabled,
                onToggleAudio = { audioSonarEnabled = it }
            )

            1 -> NearbyWifiScannerSection(
                strings = strings,
                isFa = isFa,
                networks = nearbyWifis,
                isScanning = isScanningNearby,
                statusMsg = scanStatusMsg,
                onRescan = {
                    scope.launch {
                        isScanningNearby = true
                        scanStatusMsg = if (isFa) "در حال اسکن شبکه‌های اطراف..." else "Scanning nearby networks..."
                        val started = withContext(Dispatchers.IO) {
                            radarEngine.triggerNearbyWifiScan()
                        }
                        delay(1800L)
                        nearbyWifis = withContext(Dispatchers.IO) {
                            radarEngine.readNearbyWifiNetworks()
                        }
                        isScanningNearby = false
                        scanStatusMsg = if (started) {
                            if (isFa) "اسکن تازه کامل شد" else "Fresh scan completed"
                        } else {
                            if (isFa) "نتایج آخرین اسکن سیستم نمایش داده شد (محدودیت نرخ اسکن اندروید)" else "Showing latest system scan (Android scan throttle active)"
                        }
                    }
                }
            )

            else -> DualSimCellularSection(
                strings = strings,
                isFa = isFa,
                simList = simList,
                selectedSimSlot = selectedSimSlot,
                onSelectSim = { selectedSimSlot = it }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun NearbyWifiScannerSection(
    strings: AppStrings,
    isFa: Boolean,
    networks: List<NearbyWifiItem>,
    isScanning: Boolean,
    statusMsg: String,
    onRescan: () -> Unit
) {
    val p = LocalGlassPalette.current
    var bandFilter by remember { mutableIntStateOf(0) } // 0 = همه، 1 = 2.4G، 2 = 5G+

    val filtered = remember(networks, bandFilter) {
        when (bandFilter) {
            1 -> networks.filter { it.bandLabel == "2.4 GHz" }
            2 -> networks.filter { it.bandLabel == "5 GHz" || it.bandLabel == "6 GHz" }
            else -> networks
        }
    }

    val count24 = remember(networks) { networks.count { it.bandLabel == "2.4 GHz" } }
    val count5 = remember(networks) { networks.count { it.bandLabel == "5 GHz" || it.bandLabel == "6 GHz" } }

    // محاسبه خلوت ترین کانال استاندارد 2.4 گیگاهرتز (1، 6 یا 11)
    val best24Channel = remember(networks) {
        val ch24 = networks.filter { it.bandLabel == "2.4 GHz" && it.channel in 1..14 }
        listOf(1, 6, 11).minByOrNull { target ->
            ch24.count { kotlin.math.abs(it.channel - target) <= 2 }
        } ?: 1
    }

    GlassCard(accentColor = p.primary) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isFa) "اسکنر شبکه‌های وای‌فای اطراف" else "Nearby Wi-Fi Analyzer",
                        color = p.textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = if (isFa) {
                            "یافت‌شده: \u200E${networks.size} شبکه  •  2.4G: \u200E$count24  •  5G: \u200E$count5"
                        } else {
                            "Found: ${networks.size}  •  2.4G: $count24  •  5G: $count5"
                        },
                        color = p.textSecondary,
                        fontSize = 11.sp
                    )
                }
                GlassChip(
                    text = if (isScanning) (if (isFa) "اسکن..." else "Scan...") else (if (isFa) "اسکن مجدد ↻" else "Scan ↻"),
                    selected = true,
                    onClick = onRescan
                )
            }

            if (networks.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(p.success.copy(alpha = if (p.isDark) 0.14f else 0.12f))
                        .border(1.dp, p.success.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isFa) "خلوت‌ترین کانال پیشنهادی برای مودم (2.4 GHz)" else "Least crowded 2.4 GHz channel",
                        color = p.textPrimary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    GlassBadge(text = "CH $best24Channel", color = p.success)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                GlassChip(
                    text = if (isFa) "همه (${networks.size})" else "All (${networks.size})",
                    selected = bandFilter == 0,
                    onClick = { bandFilter = 0 },
                    modifier = Modifier.weight(1f)
                )
                GlassChip(
                    text = "2.4 GHz ($count24)",
                    selected = bandFilter == 1,
                    onClick = { bandFilter = 1 },
                    modifier = Modifier.weight(1f)
                )
                GlassChip(
                    text = "5/6 GHz ($count5)",
                    selected = bandFilter == 2,
                    onClick = { bandFilter = 2 },
                    modifier = Modifier.weight(1f)
                )
            }

            if (statusMsg.isNotBlank()) {
                Text(text = statusMsg, color = p.textSecondary, fontSize = 10.5.sp)
            }
        }
    }

    if (filtered.isEmpty()) {
        GlassCard {
            Text(
                text = if (isFa) {
                    "شبکه‌ای یافت نشد. مطمئن شوید وای‌فای و لوکیشن (GPS) گوشی روشن است و روی «اسکن مجدد» بزنید."
                } else {
                    "No networks found. Make sure Wi-Fi and GPS Location are ON, then tap Scan."
                },
                color = p.textSecondary,
                fontSize = 12.sp
            )
        }
    } else {
        filtered.forEach { net ->
            val qColor = signalQualityColor(net.qualityPercent, p.success, p.primary, p.warning, p.danger)
            val secColor = when {
                net.securityProtocol.startsWith("WPA3") || net.securityProtocol.contains("WPA3") -> p.success
                net.securityProtocol.startsWith("WPA2") -> p.primary
                net.securityProtocol.startsWith("Open") || net.securityProtocol.startsWith("WEP") -> p.danger
                else -> p.warning
            }
            val distText = String.format(Locale.US, "~%.1f", net.approxDistanceMeters)

            GlassCard(accentColor = if (net.isConnectedCurrent) p.success else qColor) {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (net.isHidden) {
                                        if (isFa) "شبکه مخفی (Hidden)" else "Hidden Network"
                                    } else net.ssid,
                                    color = p.textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (net.isConnectedCurrent) {
                                    GlassBadge(
                                        text = if (isFa) "متصل" else "Connected",
                                        color = p.success
                                    )
                                }
                            }
                            Text(
                                text = "\u200E${net.bssid}",
                                color = p.textSecondary,
                                fontSize = 10.5.sp
                            )
                        }

                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "\u200E${net.rssiDbm} dBm",
                                color = qColor,
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                text = "\u200E${net.qualityPercent}% • $distText ${if (isFa) "متر" else "m"}",
                                color = p.textSecondary,
                                fontSize = 10.5.sp
                            )
                        }
                    }

                    // نوار گرافیکی قدرت سیگنال
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(RoundedCornerShape(50))
                            .background(p.glassSurfaceStrong)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((net.qualityPercent / 100f).coerceIn(0.04f, 1f))
                                .height(5.dp)
                                .clip(RoundedCornerShape(50))
                                .background(qColor)
                        )
                    }

                    // برچسب های مشخصات فنی کانال، باند، پهنای باند و پروتکل رمزنگاری
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GlassBadge(
                            text = "\u200E${net.bandLabel} • CH ${net.channel}",
                            color = p.primary
                        )
                        GlassBadge(
                            text = "\u200E${net.channelWidthMhz} MHz",
                            color = p.secondary
                        )
                        GlassBadge(
                            text = "\u200E${net.securityProtocol}",
                            color = secColor
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "\u200E${net.wifiStandard}  •  ${net.frequencyMhz} MHz",
                            color = p.textSecondary,
                            fontSize = 10.5.sp
                        )
                        if (net.hasWps) {
                            Text(
                                text = "WPS",
                                color = p.warning,
                                fontSize = 10.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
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
private fun DualSimCellularSection(
    strings: AppStrings,
    isFa: Boolean,
    simList: List<CellularSignalState>,
    selectedSimSlot: Int,
    onSelectSim: (Int) -> Unit
) {
    val p = LocalGlassPalette.current
    val activeState = simList.firstOrNull { it.simSlot == selectedSimSlot }
        ?: simList.firstOrNull()
        ?: CellularSignalState()

    if (simList.size >= 2) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            simList.forEach { sim ->
                val isSel = sim.simSlot == activeState.simSlot
                val simColor = signalQualityColor(sim.qualityPercent, p.success, p.primary, p.warning, p.danger)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (isSel) simColor.copy(alpha = if (p.isDark) 0.24f else 0.16f) else p.glassSurface
                        )
                        .border(
                            width = if (isSel) 1.5.dp else 1.dp,
                            color = if (isSel) simColor else p.glassBorder.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(16.dp)
                        )
                        .clickable { onSelectSim(sim.simSlot) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isFa) "سیم‌کارت ${sim.simSlot}" else "SIM ${sim.simSlot}",
                            color = simColor,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (sim.isAvailable) "\u200E${sim.qualityPercent}%" else "--",
                            color = p.textPrimary,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = sim.operatorName.ifBlank { "SIM ${sim.simSlot}" },
                        color = p.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (sim.isAvailable) "\u200E${sim.networkType} • ${sim.rsrpDbm} dBm" else strings.notConnected,
                        color = p.textSecondary,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }

    val qualityColor = signalQualityColor(activeState.qualityPercent, p.success, p.primary, p.warning, p.danger)
    val qualityLabel = signalQualityLabel(activeState.qualityPercent, strings)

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
                Column(modifier = Modifier.weight(1f)) {
                    val simPrefix = if (isFa) "سیم‌کارت ${activeState.simSlot} • " else "SIM ${activeState.simSlot} • "
                    Text(
                        text = "$simPrefix${activeState.operatorName.ifBlank { strings.operator }}",
                        color = p.textPrimary,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val sub = buildString {
                        append("${strings.networkGen}: \u200E${activeState.networkType}")
                        if (activeState.bandName.isNotBlank()) {
                            append("  •  \u200E${activeState.bandName}")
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
                        text = if (activeState.isAvailable) qualityLabel else strings.notConnected,
                        color = if (activeState.isAvailable) qualityColor else p.textSecondary
                    )
                    if (activeState.isAvailable) {
                        Text(
                            text = if (isFa) "سطح آنتن: \u200E${activeState.signalBars}/4" else "Bars: ${activeState.signalBars}/4",
                            color = p.textSecondary,
                            fontSize = 10.sp
                        )
                    }
                }
            }

            SignalGaugeRing(
                qualityPercent = if (activeState.isAvailable) activeState.qualityPercent else 0,
                dbmText = if (activeState.isAvailable) "\u200E${activeState.rsrpDbm} dBm" else "-- dBm",
                ringColor = qualityColor
            )
        }
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MetricInfoCard("RSRP", if (activeState.isAvailable) "\u200E${activeState.rsrpDbm} dBm" else "--", p.primary, Modifier.weight(1f))
        MetricInfoCard("RSRQ", activeState.rsrqDb?.let { "\u200E$it dB" } ?: "--", p.secondary, Modifier.weight(1f))
        MetricInfoCard("SINR", activeState.sinrDb?.let { "\u200E$it dB" } ?: "--", p.success, Modifier.weight(1f))
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MetricInfoCard("RSSI", activeState.rssiDbm?.let { "\u200E$it dBm" } ?: "--", p.primary, Modifier.weight(1f))
        MetricInfoCard("ASU", if (activeState.isAvailable) "\u200E${activeState.asuLevel}" else "--", p.warning, Modifier.weight(1f))
        MetricInfoCard("CQI", activeState.cqi?.let { "\u200E$it" } ?: "--", p.secondary, Modifier.weight(1f))
    }

    GlassCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = if (isFa) "اطلاعات فنی دکل و فرکانس سیم‌کارت ${activeState.simSlot}" else "Cell Tower Info (SIM ${activeState.simSlot})",
                color = p.primary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            TowerInfoRow(
                label = if (isFa) "باند فرکانسی" else "Band",
                value = activeState.bandName.ifBlank { "--" }
            )
            TowerInfoRow("PCI / PSC", activeState.pci?.toString() ?: "--")
            TowerInfoRow("TAC / LAC", activeState.tac?.toString() ?: "--")
            TowerInfoRow("Cell ID (CI)", activeState.cellId?.toString() ?: "--")
            TowerInfoRow("EARFCN / ARFCN", activeState.earfcn?.toString() ?: "--")

            if (activeState.pci == null && activeState.cellId == null) {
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
        title = if (isFa) "نمودار زنده کیفیت آنتن سیم‌کارت ${activeState.simSlot}" else "Live Mobile Signal Waveform (SIM ${activeState.simSlot})",
        history = activeState.history,
        currentPercent = if (activeState.isAvailable) activeState.qualityPercent else 0,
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
