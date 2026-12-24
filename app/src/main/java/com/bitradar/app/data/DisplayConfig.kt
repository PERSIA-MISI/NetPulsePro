// BitRadar v2.4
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

    private val prefs = context.applicationContext.getSharedPreferences(
        "bitradar_display_config",
        Context.MODE_PRIVATE
    )

    init {
        if (prefs.getInt("overlay_pos_ver", 0) < 2) {
            prefs.edit()
                .putInt("overlay_pos_ver", 2)
                .putInt("overlay_right_x", DEFAULT_OVERLAY_RIGHT_X)
                .putInt("overlay_top_y", DEFAULT_OVERLAY_TOP_Y)
                .apply()
        }
    }

    var statusBarSpeedEnabled: Boolean
        get() = prefs.getBoolean("status_bar_speed_enabled", false)
        set(value) = prefs.edit().putBoolean("status_bar_speed_enabled", value).apply()

    var pendingStatusBarEnable: Boolean
        get() = prefs.getBoolean("pending_status_bar_enable", false)
        set(value) = prefs.edit().putBoolean("pending_status_bar_enable", value).apply()

    var v23DefaultsInitialized: Boolean
        get() = prefs.getBoolean("v23_defaults_init", false)
        set(value) = prefs.edit().putBoolean("v23_defaults_init", value).apply()

    // مبنای دقیق هسته اندروید برای شمارنده دستی (بدون نیاز به تخمین و بدون هیچ نوسان کم و زیاد)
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

    var floatingRightX: Int
        get() = prefs.getInt("overlay_right_x", DEFAULT_OVERLAY_RIGHT_X)
        set(value) = prefs.edit().putInt("overlay_right_x", value.coerceIn(0, 900)).apply()

    var floatingTopY: Int
        get() = prefs.getInt("overlay_top_y", DEFAULT_OVERLAY_TOP_Y)
        set(value) = prefs.edit().putInt("overlay_top_y", value.coerceIn(0, 450)).apply()

    var autoShiftNearCamera: Boolean
        get() = prefs.getBoolean("auto_shift_near_camera", true)
        set(value) = prefs.edit().putBoolean("auto_shift_near_camera", value).apply()

    fun resetFloatingToClockSide() {
        floatingRightX = DEFAULT_OVERLAY_RIGHT_X
        floatingTopY = DEFAULT_OVERLAY_TOP_Y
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

        /**
         * فرمت بهینه‌شده برای کاهش ۹۰ درصدی بازرسمی‌های بی‌مورد ناشی از نویز ۰.۱ کیلوبایت فیلترشکن:
         * - برای واحد کیلوبایت و کیلوبیت، عدد صحیح نمایش داده می‌شود (زیر ۵۱۲ بایت = ۰) تا در حالت بیکاری هیچ آیکون و اعلانی بازسازی نشود.
         * - به محض عبور از ۱۰۲۴ کیلوبایت (۱ مگابایت) فوراً با یک رقم اعشار به «م بایت» تبدیل می‌گردد.
         */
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
                // حذف نویز زیر ۰.۵ کیلوبایت/کیلوبیت برای جلوگیری از بازرسمی مداوم در بیکاری
                if (v < 0.5) "0" else v.roundToLong().toString()
            }
            return Pair(numStr, if (isFa) faUnit else enUnit)
        }

        fun modeLabel(mode: StatusBarSpeedMode, lang: AppLanguage): String {
            val fa = lang == AppLanguage.FA
            return when (mode) {
                StatusBarSpeedMode.TOTAL_FACTORY -> if (fa) "\u200Fمجموع (درشت مثل فابریک)" else "Total (Factory Size)"
                StatusBarSpeedMode.BOTH -> if (fa) "\u200Fدانلود و آپلود با هم" else "Download + Upload"
                StatusBarSpeedMode.DOWNLOAD_ONLY -> if (fa) "\u200Fفقط دانلود (درشت)" else "Download Only (Large)"
                StatusBarSpeedMode.UPLOAD_ONLY -> if (fa) "\u200Fفقط آپلود (درشت)" else "Upload Only (Large)"
            }
        }

        fun colorLabel(color: StatusBarColor, lang: AppLanguage): String {
            val fa = lang == AppLanguage.FA
            return when (color) {
                StatusBarColor.WHITE -> if (fa) "سفید" else "White"
                StatusBarColor.YELLOW -> if (fa) "زرد" else "Yellow"
                StatusBarColor.RED -> if (fa) "قرمز" else "Red"
                StatusBarColor.BLUE -> if (fa) "آبی" else "Blue"
            }
        }

        fun floatingSizeLabel(size: FloatingSpeedSize, lang: AppLanguage): String {
            val fa = lang == AppLanguage.FA
            return when (size) {
                FloatingSpeedSize.FACTORY -> if (fa) "فابریک" else "Compact"
                FloatingSpeedSize.MEDIUM -> if (fa) "متوسط" else "Medium"
                FloatingSpeedSize.LARGE -> if (fa) "درشت" else "Large"
                FloatingSpeedSize.XLARGE -> if (fa) "خیلی درشت" else "Extra Large"
            }
        }

        fun intervalLabel(interval: RefreshInterval, lang: AppLanguage): String {
            val fa = lang == AppLanguage.FA
            return when (interval) {
                RefreshInterval.INSTANT_1S -> if (fa) "\u200Fآنی (۱ ثانیه)" else "Instant (1s)"
                RefreshInterval.SEC_2 -> if (fa) "\u200Fبهینه (۲ ثانیه)" else "Balanced (2s)"
                RefreshInterval.SEC_3 -> if (fa) "\u200F۳ ثانیه" else "3 Seconds"
                RefreshInterval.SEC_5 -> if (fa) "\u200F۵ ثانیه" else "5 Seconds"
                RefreshInterval.SEC_30 -> if (fa) "\u200F۳۰ ثانیه" else "30 Seconds"
                RefreshInterval.MIN_1 -> if (fa) "\u200F۱ دقیقه" else "1 Minute"
                RefreshInterval.MIN_5 -> if (fa) "\u200F۵ دقیقه" else "5 Minutes"
            }
        }

        fun widgetScopeLabel(scope: WidgetCoreScope, lang: AppLanguage): String {
            val fa = lang == AppLanguage.FA
            return when (scope) {
                WidgetCoreScope.HOURLY -> if (fa) "ساعتی" else "Hourly"
                WidgetCoreScope.DAILY -> if (fa) "روزانه" else "Daily"
                WidgetCoreScope.WEEKLY -> if (fa) "هفتگی" else "Weekly"
                WidgetCoreScope.MONTHLY -> if (fa) "ماهانه" else "Monthly"
            }
        }
    }
}
