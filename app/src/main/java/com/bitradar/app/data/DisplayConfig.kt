// BitRadar v2.5
package com.bitradar.app.data

import android.content.Context
import android.graphics.Color
import java.util.Locale
import kotlin.math.roundToLong

enum class StatusBarSpeedMode {
    TOTAL_FACTORY,
    BOTH,
    DOWNLOAD_ONLY,
    UPLOAD_ONLY
}

enum class StatusBarColor(val argb: Int) {
    WHITE(Color.WHITE),
    YELLOW(0xFFFFD600.toInt()),
    RED(0xFFFF5252.toInt()),
    BLUE(0xFF38BDF8.toInt())
}

enum class FloatingSpeedSize(val sp: Float) {
    FACTORY(11.5f),
    MEDIUM(13.5f),
    LARGE(15.5f),
    XLARGE(18.0f)
}

enum class RefreshInterval(val seconds: Int) {
    INSTANT_1S(1),
    SEC_2(2),
    SEC_3(3),
    SEC_5(5),
    SEC_30(30),
    MIN_1(60),
    MIN_5(300)
}

enum class WidgetCoreScope {
    HOURLY,
    DAILY,
    WEEKLY,
    MONTHLY
}

class DisplayConfigManager(context: Context) {

    private val appCtx = context.applicationContext
    private val prefs = appCtx.getSharedPreferences(
        "bitradar_display_config",
        Context.MODE_PRIVATE
    )

    private val density: Float
        get() = appCtx.resources.displayMetrics.density.coerceAtLeast(1f)

    private val screenWidthPx: Int
        get() = appCtx.resources.displayMetrics.widthPixels.coerceAtLeast(480)

    private val defaultRightXPx: Int
        get() = (70f * density).toInt().coerceIn(36, (screenWidthPx * 0.45f).toInt())

    private val defaultTopYPx: Int
        get() = (2f * density).toInt().coerceIn(0, 18)

    init {
        if (prefs.getInt("overlay_pos_ver", 0) < 3) {
            prefs.edit()
                .putInt("overlay_pos_ver", 3)
                .putInt("overlay_right_x", defaultRightXPx)
                .putInt("overlay_top_y", defaultTopYPx)
                .apply()
        }
    }

    var statusBarSpeedEnabled: Boolean
        get() = prefs.getBoolean("status_bar_speed_enabled", false)
        set(value) = prefs.edit().putBoolean("status_bar_speed_enabled", value).apply()

    var pendingStatusBarEnable: Boolean
        get() = prefs.getBoolean("pending_status_bar_enable", false)
        set(value) = prefs.edit().putBoolean("pending_status_bar_enable", value).apply()

    // حالت هیبریدی فوق‌کم‌مصرف پس‌زمینه (فقط رصد هسته و شمارنده دستی؛ بقیه بخش‌ها در خواب مطلق)
    var hybridModeActive: Boolean
        get() = prefs.getBoolean("hybrid_mode_active", false)
        set(value) = prefs.edit().putBoolean("hybrid_mode_active", value).apply()

    var v23DefaultsInitialized: Boolean
        get() = prefs.getBoolean("v23_defaults_init", false)
        set(value) = prefs.edit().putBoolean("v23_defaults_init", value).apply()

    var manualBaseWifiAnchorMs: Long
        get() = prefs.getLong("m_base_wifi_anchor", 0L)
        set(value) = prefs.edit().putLong("m_base_wifi_anchor", value).apply()

    var manualBaseWifiRx: Long
        get() = prefs.getLong("m_base_wifi_rx", 0L)
        set(value) = prefs.edit().putLong("m_base_wifi_rx", value).apply()

    var manualBaseWifiTx: Long
        get() = prefs.getLong("m_base_wifi_tx", 0L)
        set(value) = prefs.edit().putLong("m_base_wifi_tx", value).apply()

    var manualCarryWifiRx: Long
        get() = prefs.getLong("m_carry_wifi_rx", 0L)
        set(value) = prefs.edit().putLong("m_carry_wifi_rx", value).apply()

    var manualCarryWifiTx: Long
        get() = prefs.getLong("m_carry_wifi_tx", 0L)
        set(value) = prefs.edit().putLong("m_carry_wifi_tx", value).apply()

    var manualBaseMobAnchorMs: Long
        get() = prefs.getLong("m_base_mob_anchor", 0L)
        set(value) = prefs.edit().putLong("m_base_mob_anchor", value).apply()

    var manualBaseMobRx: Long
        get() = prefs.getLong("m_base_mob_rx", 0L)
        set(value) = prefs.edit().putLong("m_base_mob_rx", value).apply()

    var manualBaseMobTx: Long
        get() = prefs.getLong("m_base_mob_tx", 0L)
        set(value) = prefs.edit().putLong("m_base_mob_tx", value).apply()

    var manualCarryMobRx: Long
        get() = prefs.getLong("m_carry_mob_rx", 0L)
        set(value) = prefs.edit().putLong("m_carry_mob_rx", value).apply()

    var manualCarryMobTx: Long
        get() = prefs.getLong("m_carry_mob_tx", 0L)
        set(value) = prefs.edit().putLong("m_carry_mob_tx", value).apply()

    fun saveManualWifiBaseline(anchorMs: Long, rx: Long, tx: Long, carryRx: Long = 0L, carryTx: Long = 0L) {
        prefs.edit()
            .putLong("m_base_wifi_anchor", anchorMs)
            .putLong("m_base_wifi_rx", rx.coerceAtLeast(0L))
            .putLong("m_base_wifi_tx", tx.coerceAtLeast(0L))
            .putLong("m_carry_wifi_rx", carryRx.coerceAtLeast(0L))
            .putLong("m_carry_wifi_tx", carryTx.coerceAtLeast(0L))
            .apply()
    }

    fun saveManualMobBaseline(anchorMs: Long, rx: Long, tx: Long, carryRx: Long = 0L, carryTx: Long = 0L) {
        prefs.edit()
            .putLong("m_base_mob_anchor", anchorMs)
            .putLong("m_base_mob_rx", rx.coerceAtLeast(0L))
            .putLong("m_base_mob_tx", tx.coerceAtLeast(0L))
            .putLong("m_carry_mob_rx", carryRx.coerceAtLeast(0L))
            .putLong("m_carry_mob_tx", carryTx.coerceAtLeast(0L))
            .apply()
    }

    var statusBarMode: StatusBarSpeedMode
        get() = runCatching {
            StatusBarSpeedMode.valueOf(
                prefs.getString("sb_mode", StatusBarSpeedMode.TOTAL_FACTORY.name)
                    ?: StatusBarSpeedMode.TOTAL_FACTORY.name
            )
        }.getOrDefault(StatusBarSpeedMode.TOTAL_FACTORY)
        set(value) = prefs.edit().putString("sb_mode", value.name).apply()

    var statusBarColor: StatusBarColor
        get() = runCatching {
            StatusBarColor.valueOf(
                prefs.getString("sb_color", StatusBarColor.WHITE.name) ?: StatusBarColor.WHITE.name
            )
        }.getOrDefault(StatusBarColor.WHITE)
        set(value) = prefs.edit().putString("sb_color", value.name).apply()

    var floatingSpeedSize: FloatingSpeedSize
        get() = runCatching {
            FloatingSpeedSize.valueOf(
                prefs.getString("floating_size", FloatingSpeedSize.FACTORY.name)
                    ?: FloatingSpeedSize.FACTORY.name
            )
        }.getOrDefault(FloatingSpeedSize.FACTORY)
        set(value) = prefs.edit().putString("floating_size", value.name).apply()

    fun maxOverlayRightX(): Int = (screenWidthPx - (52f * density).toInt()).coerceAtLeast(200)
    fun maxOverlayTopY(): Int = (180f * density).toInt().coerceAtLeast(240)

    var floatingRightX: Int
        get() = prefs.getInt("overlay_right_x", defaultRightXPx).coerceIn(0, maxOverlayRightX())
        set(value) = prefs.edit().putInt("overlay_right_x", value.coerceIn(0, maxOverlayRightX())).apply()

    var floatingTopY: Int
        get() = prefs.getInt("overlay_top_y", defaultTopYPx).coerceIn(0, maxOverlayTopY())
        set(value) = prefs.edit().putInt("overlay_top_y", value.coerceIn(0, maxOverlayTopY())).apply()

    var autoShiftNearCamera: Boolean
        get() = prefs.getBoolean("auto_shift_near_camera", true)
        set(value) = prefs.edit().putBoolean("auto_shift_near_camera", value).apply()

    fun resetFloatingToClockSide() {
        floatingRightX = defaultRightXPx
        floatingTopY = defaultTopYPx
    }

    fun setFloatingBelowClock() {
        floatingRightX = (54f * density).toInt().coerceIn(20, maxOverlayRightX())
        floatingTopY = (30f * density).toInt().coerceIn(24, maxOverlayTopY())
    }

    var autoVpnWifiRxRatio: Float
        get() = prefs.getFloat("auto_vpn_wifi_rx_ratio", 2.0f).coerceIn(1.0f, 4.0f)
        set(value) = prefs.edit().putFloat("auto_vpn_wifi_rx_ratio", value.coerceIn(1.0f, 4.0f)).apply()

    var autoVpnWifiTxRatio: Float
        get() = prefs.getFloat("auto_vpn_wifi_tx_ratio", 2.0f).coerceIn(1.0f, 4.0f)
        set(value) = prefs.edit().putFloat("auto_vpn_wifi_tx_ratio", value.coerceIn(1.0f, 4.0f)).apply()

    var refreshInterval: RefreshInterval
        get() = runCatching {
            RefreshInterval.valueOf(
                prefs.getString("refresh_int", RefreshInterval.SEC_2.name) ?: RefreshInterval.SEC_2.name
            )
        }.getOrDefault(RefreshInterval.SEC_2)
        set(value) = prefs.edit().putString("refresh_int", value.name).apply()

    var widgetCoreScope: WidgetCoreScope
        get() = runCatching {
            WidgetCoreScope.valueOf(
                prefs.getString("widget_core_scope", WidgetCoreScope.DAILY.name) ?: WidgetCoreScope.DAILY.name
            )
        }.getOrDefault(WidgetCoreScope.DAILY)
        set(value) = prefs.edit().putString("widget_core_scope", value.name).apply()

    var widgetShowManual: Boolean
        get() = prefs.getBoolean("widget_show_manual", true)
        set(value) = prefs.edit().putBoolean("widget_show_manual", value).apply()

    var batterySettingsVisited: Boolean
        get() = prefs.getBoolean("battery_settings_visited", false)
        set(value) = prefs.edit().putBoolean("battery_settings_visited", value).apply()

    var restrictedSettingsVisited: Boolean
        get() = prefs.getBoolean("restricted_settings_visited", false)
        set(value) = prefs.edit().putBoolean("restricted_settings_visited", value).apply()

    fun saveWidgetExtendedStats(
        coreTotalBytes: Long,
        coreWifiBytes: Long,
        coreMobileBytes: Long,
        manualTotalBytes: Long,
        manualWifiBytes: Long,
        manualMobileBytes: Long
    ) {
        prefs.edit()
            .putLong("w_core_total", coreTotalBytes)
            .putLong("w_core_wifi", coreWifiBytes)
            .putLong("w_core_mobile", coreMobileBytes)
            .putLong("w_manual_total", manualTotalBytes)
            .putLong("w_manual_wifi", manualWifiBytes)
            .putLong("w_manual_mobile", manualMobileBytes)
            .apply()
    }

    fun readWidgetCoreTotal(): Long = prefs.getLong("w_core_total", 0L)
    fun readWidgetCoreWifi(): Long = prefs.getLong("w_core_wifi", 0L)
    fun readWidgetCoreMobile(): Long = prefs.getLong("w_core_mobile", 0L)
    fun readWidgetManualTotal(): Long = prefs.getLong("w_manual_total", 0L)
    fun readWidgetManualWifi(): Long = prefs.getLong("w_manual_wifi", 0L)
    fun readWidgetManualMobile(): Long = prefs.getLong("w_manual_mobile", 0L)

    companion object {
        const val DEFAULT_OVERLAY_RIGHT_X = 225
        const val DEFAULT_OVERLAY_TOP_Y = 8

        fun formatSpeedNumberAndUnit(
            bps: Long,
            unit: DisplayUnit,
            lang: AppLanguage,
            allowDecimalAboveTen: Boolean = false
        ): Pair<String, String> {
            val safe = bps.coerceAtLeast(0L).toDouble()
            val isFa = lang == AppLanguage.FA
            val isBitMode = unit == DisplayUnit.AUTO_BIT ||
                unit == DisplayUnit.KILOBIT ||
                unit == DisplayUnit.MEGABIT ||
                unit == DisplayUnit.GIGABIT

            var isLargeUnit = false
            val (v, faUnit, enUnit) = if (isBitMode) {
                val bits = safe * 8.0
                when {
                    unit == DisplayUnit.GIGABIT || bits >= 1_000_000_000.0 -> {
                        isLargeUnit = true
                        Triple(bits / 1_000_000_000.0, "گ بیت", "Gb/s")
                    }
                    unit == DisplayUnit.MEGABIT || bits >= 1_000_000.0 -> {
                        isLargeUnit = true
                        Triple(bits / 1_000_000.0, "م بیت", "Mb/s")
                    }
                    else ->
                        Triple(bits / 1000.0, "ک بیت", "Kb/s")
                }
            } else {
                when {
                    unit == DisplayUnit.GIGABYTE || safe >= 1024.0 * 1024.0 * 1024.0 -> {
                        isLargeUnit = true
                        Triple(safe / (1024.0 * 1024.0 * 1024.0), "گ بایت", "GB/s")
                    }
                    unit == DisplayUnit.MEGABYTE || safe >= 1024.0 * 1024.0 -> {
                        isLargeUnit = true
                        Triple(safe / (1024.0 * 1024.0), "م بایت", "MB/s")
                    }
                    else ->
                        Triple(safe / 1024.0, "ک بایت", "KB/s")
                }
            }

            val numStr = if (isLargeUnit) {
                when {
                    v >= 100.0 -> String.format(Locale.US, "%.0f", v)
                    v >= 10.0 -> if (allowDecimalAboveTen) String.format(Locale.US, "%.1f", v) else String.format(Locale.US, "%.0f", v)
                    v >= 0.05 -> String.format(Locale.US, "%.1f", v)
                    else -> "0"
                }
            } else {
                if (v < 0.5) "0" else v.roundToLong().toString()
            }
            return Pair(numStr, if (isFa) faUnit else enUnit)
        }

        fun unitLabel(unit: DisplayUnit, lang: AppLanguage): String = when (lang) {
            AppLanguage.FA -> when (unit) {
                DisplayUnit.AUTO_BYTE -> "خودکار (بایت)"
                DisplayUnit.AUTO_BIT -> "خودکار (بیت)"
                DisplayUnit.KILOBIT -> "کیلوبیت (Kb)"
                DisplayUnit.KILOBYTE -> "کیلوبایت (KB)"
                DisplayUnit.MEGABIT -> "مگابیت (Mb)"
                DisplayUnit.MEGABYTE -> "مگابایت (MB)"
                DisplayUnit.GIGABIT -> "گیگابیت (Gb)"
                DisplayUnit.GIGABYTE -> "گیگابایت (GB)"
            }
            AppLanguage.AR -> when (unit) {
                DisplayUnit.AUTO_BYTE -> "تلقائي (بايت)"
                DisplayUnit.AUTO_BIT -> "تلقائي (بت)"
                DisplayUnit.KILOBIT -> "كيلوبت (Kb)"
                DisplayUnit.KILOBYTE -> "كيلوبايت (KB)"
                DisplayUnit.MEGABIT -> "ميجابت (Mb)"
                DisplayUnit.MEGABYTE -> "ميجابايت (MB)"
                DisplayUnit.GIGABIT -> "جيجابت (Gb)"
                DisplayUnit.GIGABYTE -> "جيجابايت (GB)"
            }
            AppLanguage.ZH -> when (unit) {
                DisplayUnit.AUTO_BYTE -> "自动 (字节)"
                DisplayUnit.AUTO_BIT -> "自动 (比特)"
                DisplayUnit.KILOBIT -> "千比特 (Kb)"
                DisplayUnit.KILOBYTE -> "千字节 (KB)"
                DisplayUnit.MEGABIT -> "兆比特 (Mb)"
                DisplayUnit.MEGABYTE -> "兆字节 (MB)"
                DisplayUnit.GIGABIT -> "吉比特 (Gb)"
                DisplayUnit.GIGABYTE -> "吉字节 (GB)"
            }
            AppLanguage.HI -> when (unit) {
                DisplayUnit.AUTO_BYTE -> "ऑटो (बाइट)"
                DisplayUnit.AUTO_BIT -> "ऑटो (बिट)"
                DisplayUnit.KILOBIT -> "किलोबिट (Kb)"
                DisplayUnit.KILOBYTE -> "किलोबाइट (KB)"
                DisplayUnit.MEGABIT -> "मेगाबिट (Mb)"
                DisplayUnit.MEGABYTE -> "मेगाबाइट (MB)"
                DisplayUnit.GIGABIT -> "गीगाबिट (Gb)"
                DisplayUnit.GIGABYTE -> "गीगाबाइट (GB)"
            }
            AppLanguage.FR -> when (unit) {
                DisplayUnit.AUTO_BYTE -> "Auto (Octet)"
                DisplayUnit.AUTO_BIT -> "Auto (Bit)"
                DisplayUnit.KILOBIT -> "Kb"
                DisplayUnit.KILOBYTE -> "Ko (KB)"
                DisplayUnit.MEGABIT -> "Mb"
                DisplayUnit.MEGABYTE -> "Mo (MB)"
                DisplayUnit.GIGABIT -> "Gb"
                DisplayUnit.GIGABYTE -> "Go (GB)"
            }
            AppLanguage.DE -> when (unit) {
                DisplayUnit.AUTO_BYTE -> "Auto (Byte)"
                DisplayUnit.AUTO_BIT -> "Auto (Bit)"
                DisplayUnit.KILOBIT -> "Kilobit (Kb)"
                DisplayUnit.KILOBYTE -> "Kilobyte (KB)"
                DisplayUnit.MEGABIT -> "Megabit (Mb)"
                DisplayUnit.MEGABYTE -> "Megabyte (MB)"
                DisplayUnit.GIGABIT -> "Gigabit (Gb)"
                DisplayUnit.GIGABYTE -> "Gigabyte (GB)"
            }
            AppLanguage.ES -> when (unit) {
                DisplayUnit.AUTO_BYTE -> "Auto (Byte)"
                DisplayUnit.AUTO_BIT -> "Auto (Bit)"
                DisplayUnit.KILOBIT -> "Kilobit (Kb)"
                DisplayUnit.KILOBYTE -> "Kilobyte (KB)"
                DisplayUnit.MEGABIT -> "Megabit (Mb)"
                DisplayUnit.MEGABYTE -> "Megabyte (MB)"
                DisplayUnit.GIGABIT -> "Gigabit (Gb)"
                DisplayUnit.GIGABYTE -> "Gigabyte (GB)"
            }
            AppLanguage.EN -> when (unit) {
                DisplayUnit.AUTO_BYTE -> "Auto (Byte)"
                DisplayUnit.AUTO_BIT -> "Auto (Bit)"
                DisplayUnit.KILOBIT -> "Kilobit (Kb)"
                DisplayUnit.KILOBYTE -> "Kilobyte (KB)"
                DisplayUnit.MEGABIT -> "Megabit (Mb)"
                DisplayUnit.MEGABYTE -> "Megabyte (MB)"
                DisplayUnit.GIGABIT -> "Gigabit (Gb)"
                DisplayUnit.GIGABYTE -> "Gigabyte (GB)"
            }
        }

        fun modeLabel(mode: StatusBarSpeedMode, lang: AppLanguage): String = when (lang) {
            AppLanguage.FA -> when (mode) {
                StatusBarSpeedMode.TOTAL_FACTORY -> "مجموع (فابریک)"
                StatusBarSpeedMode.BOTH -> "دانلود و آپلود"
                StatusBarSpeedMode.DOWNLOAD_ONLY -> "فقط دانلود"
                StatusBarSpeedMode.UPLOAD_ONLY -> "فقط آپلود"
            }
            AppLanguage.AR -> when (mode) {
                StatusBarSpeedMode.TOTAL_FACTORY -> "الإجمالي (كبير)"
                StatusBarSpeedMode.BOTH -> "تنزيل + رفع"
                StatusBarSpeedMode.DOWNLOAD_ONLY -> "تنزيل فقط"
                StatusBarSpeedMode.UPLOAD_ONLY -> "رفع فقط"
            }
            AppLanguage.ZH -> when (mode) {
                StatusBarSpeedMode.TOTAL_FACTORY -> "总网速 (大字)"
                StatusBarSpeedMode.BOTH -> "下载 + 上传"
                StatusBarSpeedMode.DOWNLOAD_ONLY -> "仅下载"
                StatusBarSpeedMode.UPLOAD_ONLY -> "仅上传"
            }
            AppLanguage.HI -> when (mode) {
                StatusBarSpeedMode.TOTAL_FACTORY -> "कुल (बड़ा)"
                StatusBarSpeedMode.BOTH -> "डाउन + अप"
                StatusBarSpeedMode.DOWNLOAD_ONLY -> "केवल डाउनलोड"
                StatusBarSpeedMode.UPLOAD_ONLY -> "केवल अपलोड"
            }
            AppLanguage.FR -> when (mode) {
                StatusBarSpeedMode.TOTAL_FACTORY -> "Total (Grand)"
                StatusBarSpeedMode.BOTH -> "Téléch. + Envoi"
                StatusBarSpeedMode.DOWNLOAD_ONLY -> "Téléch. seul"
                StatusBarSpeedMode.UPLOAD_ONLY -> "Envoi seul"
            }
            AppLanguage.DE -> when (mode) {
                StatusBarSpeedMode.TOTAL_FACTORY -> "Gesamt (Groß)"
                StatusBarSpeedMode.BOTH -> "Down + Up"
                StatusBarSpeedMode.DOWNLOAD_ONLY -> "Nur Down"
                StatusBarSpeedMode.UPLOAD_ONLY -> "Nur Up"
            }
            AppLanguage.ES -> when (mode) {
                StatusBarSpeedMode.TOTAL_FACTORY -> "Total (Grande)"
                StatusBarSpeedMode.BOTH -> "Bajada + Subida"
                StatusBarSpeedMode.DOWNLOAD_ONLY -> "Solo bajada"
                StatusBarSpeedMode.UPLOAD_ONLY -> "Solo subida"
            }
            AppLanguage.EN -> when (mode) {
                StatusBarSpeedMode.TOTAL_FACTORY -> "Total (Large)"
                StatusBarSpeedMode.BOTH -> "Down + Up"
                StatusBarSpeedMode.DOWNLOAD_ONLY -> "Download Only"
                StatusBarSpeedMode.UPLOAD_ONLY -> "Upload Only"
            }
        }

        fun colorLabel(color: StatusBarColor, lang: AppLanguage): String = when (lang) {
            AppLanguage.FA -> when (color) {
                StatusBarColor.WHITE -> "سفید"
                StatusBarColor.YELLOW -> "زرد"
                StatusBarColor.RED -> "قرمز"
                StatusBarColor.BLUE -> "آبی"
            }
            AppLanguage.AR -> when (color) {
                StatusBarColor.WHITE -> "أبيض"
                StatusBarColor.YELLOW -> "أصفر"
                StatusBarColor.RED -> "أحمر"
                StatusBarColor.BLUE -> "أزرق"
            }
            AppLanguage.ZH -> when (color) {
                StatusBarColor.WHITE -> "白色"
                StatusBarColor.YELLOW -> "黄色"
                StatusBarColor.RED -> "红色"
                StatusBarColor.BLUE -> "蓝色"
            }
            AppLanguage.HI -> when (color) {
                StatusBarColor.WHITE -> "सफ़ेद"
                StatusBarColor.YELLOW -> "पीला"
                StatusBarColor.RED -> "लाल"
                StatusBarColor.BLUE -> "नीला"
            }
            AppLanguage.FR -> when (color) {
                StatusBarColor.WHITE -> "Blanc"
                StatusBarColor.YELLOW -> "Jaune"
                StatusBarColor.RED -> "Rouge"
                StatusBarColor.BLUE -> "Bleu"
            }
            AppLanguage.DE -> when (color) {
                StatusBarColor.WHITE -> "Weiß"
                StatusBarColor.YELLOW -> "Gelb"
                StatusBarColor.RED -> "Rot"
                StatusBarColor.BLUE -> "Blau"
            }
            AppLanguage.ES -> when (color) {
                StatusBarColor.WHITE -> "Blanco"
                StatusBarColor.YELLOW -> "Amarillo"
                StatusBarColor.RED -> "Rojo"
                StatusBarColor.BLUE -> "Azul"
            }
            AppLanguage.EN -> when (color) {
                StatusBarColor.WHITE -> "White"
                StatusBarColor.YELLOW -> "Yellow"
                StatusBarColor.RED -> "Red"
                StatusBarColor.BLUE -> "Blue"
            }
        }

        fun floatingSizeLabel(size: FloatingSpeedSize, lang: AppLanguage): String = when (lang) {
            AppLanguage.FA -> when (size) {
                FloatingSpeedSize.FACTORY -> "فابریک"
                FloatingSpeedSize.MEDIUM -> "متوسط"
                FloatingSpeedSize.LARGE -> "درشت"
                FloatingSpeedSize.XLARGE -> "خیلی درشت"
            }
            AppLanguage.AR -> when (size) {
                FloatingSpeedSize.FACTORY -> "صغير"
                FloatingSpeedSize.MEDIUM -> "متوسط"
                FloatingSpeedSize.LARGE -> "كبير"
                FloatingSpeedSize.XLARGE -> "كبير جداً"
            }
            AppLanguage.ZH -> when (size) {
                FloatingSpeedSize.FACTORY -> "标准"
                FloatingSpeedSize.MEDIUM -> "中等"
                FloatingSpeedSize.LARGE -> "大号"
                FloatingSpeedSize.XLARGE -> "特大"
            }
            AppLanguage.HI -> when (size) {
                FloatingSpeedSize.FACTORY -> "छोटा"
                FloatingSpeedSize.MEDIUM -> "मध्यम"
                FloatingSpeedSize.LARGE -> "बड़ा"
                FloatingSpeedSize.XLARGE -> "बहुत बड़ा"
            }
            AppLanguage.FR -> when (size) {
                FloatingSpeedSize.FACTORY -> "Compact"
                FloatingSpeedSize.MEDIUM -> "Moyen"
                FloatingSpeedSize.LARGE -> "Grand"
                FloatingSpeedSize.XLARGE -> "Très grand"
            }
            AppLanguage.DE -> when (size) {
                FloatingSpeedSize.FACTORY -> "Klein"
                FloatingSpeedSize.MEDIUM -> "Mittel"
                FloatingSpeedSize.LARGE -> "Groß"
                FloatingSpeedSize.XLARGE -> "Sehr groß"
            }
            AppLanguage.ES -> when (size) {
                FloatingSpeedSize.FACTORY -> "Compacto"
                FloatingSpeedSize.MEDIUM -> "Medio"
                FloatingSpeedSize.LARGE -> "Grande"
                FloatingSpeedSize.XLARGE -> "Extra"
            }
            AppLanguage.EN -> when (size) {
                FloatingSpeedSize.FACTORY -> "Compact"
                FloatingSpeedSize.MEDIUM -> "Medium"
                FloatingSpeedSize.LARGE -> "Large"
                FloatingSpeedSize.XLARGE -> "XL"
            }
        }

        fun intervalLabel(interval: RefreshInterval, lang: AppLanguage): String = when (lang) {
            AppLanguage.FA -> when (interval) {
                RefreshInterval.INSTANT_1S -> "آنی (۱ ث)"
                RefreshInterval.SEC_2 -> "بهینه (۲ ث)"
                RefreshInterval.SEC_3 -> "۳ ثانیه"
                RefreshInterval.SEC_5 -> "۵ ثانیه"
                RefreshInterval.SEC_30 -> "۳۰ ثانیه"
                RefreshInterval.MIN_1 -> "۱ دقیقه"
                RefreshInterval.MIN_5 -> "۵ دقیقه"
            }
            AppLanguage.AR -> when (interval) {
                RefreshInterval.INSTANT_1S -> "فوري (1ث)"
                RefreshInterval.SEC_2 -> "متوازن (2ث)"
                RefreshInterval.SEC_3 -> "3 ثوانٍ"
                RefreshInterval.SEC_5 -> "5 ثوانٍ"
                RefreshInterval.SEC_30 -> "30 ثانية"
                RefreshInterval.MIN_1 -> "دقيقة"
                RefreshInterval.MIN_5 -> "5 دقائق"
            }
            AppLanguage.ZH -> when (interval) {
                RefreshInterval.INSTANT_1S -> "实时 (1秒)"
                RefreshInterval.SEC_2 -> "省电 (2秒)"
                RefreshInterval.SEC_3 -> "3 秒"
                RefreshInterval.SEC_5 -> "5 秒"
                RefreshInterval.SEC_30 -> "30 秒"
                RefreshInterval.MIN_1 -> "1 分钟"
                RefreshInterval.MIN_5 -> "5 分钟"
            }
            AppLanguage.HI -> when (interval) {
                RefreshInterval.INSTANT_1S -> "1 सेकंड"
                RefreshInterval.SEC_2 -> "2 सेकंड"
                RefreshInterval.SEC_3 -> "3 सेकंड"
                RefreshInterval.SEC_5 -> "5 सेकंड"
                RefreshInterval.SEC_30 -> "30 सेकंड"
                RefreshInterval.MIN_1 -> "1 मिनट"
                RefreshInterval.MIN_5 -> "5 मिनट"
            }
            AppLanguage.FR -> when (interval) {
                RefreshInterval.INSTANT_1S -> "1 s"
                RefreshInterval.SEC_2 -> "Éco (2 s)"
                RefreshInterval.SEC_3 -> "3 s"
                RefreshInterval.SEC_5 -> "5 s"
                RefreshInterval.SEC_30 -> "30 s"
                RefreshInterval.MIN_1 -> "1 min"
                RefreshInterval.MIN_5 -> "5 min"
            }
            AppLanguage.DE -> when (interval) {
                RefreshInterval.INSTANT_1S -> "1 Sek."
                RefreshInterval.SEC_2 -> "Öko (2s)"
                RefreshInterval.SEC_3 -> "3 Sek."
                RefreshInterval.SEC_5 -> "5 Sek."
                RefreshInterval.SEC_30 -> "30 Sek."
                RefreshInterval.MIN_1 -> "1 Min."
                RefreshInterval.MIN_5 -> "5 Min."
            }
            AppLanguage.ES -> when (interval) {
                RefreshInterval.INSTANT_1S -> "1 s"
                RefreshInterval.SEC_2 -> "Eco (2 s)"
                RefreshInterval.SEC_3 -> "3 s"
                RefreshInterval.SEC_5 -> "5 s"
                RefreshInterval.SEC_30 -> "30 s"
                RefreshInterval.MIN_1 -> "1 min"
                RefreshInterval.MIN_5 -> "5 min"
            }
            AppLanguage.EN -> when (interval) {
                RefreshInterval.INSTANT_1S -> "1s"
                RefreshInterval.SEC_2 -> "Eco (2s)"
                RefreshInterval.SEC_3 -> "3s"
                RefreshInterval.SEC_5 -> "5s"
                RefreshInterval.SEC_30 -> "30s"
                RefreshInterval.MIN_1 -> "1m"
                RefreshInterval.MIN_5 -> "5m"
            }
        }

        fun widgetScopeLabel(scope: WidgetCoreScope, lang: AppLanguage): String {
            val s = getAppStrings(lang)
            return when (scope) {
                WidgetCoreScope.HOURLY -> s.hourly
                WidgetCoreScope.DAILY -> s.todayMidnight.substringBefore(" ")
                WidgetCoreScope.WEEKLY -> s.weekly
                WidgetCoreScope.MONTHLY -> s.monthly
            }
        }
    }
}
