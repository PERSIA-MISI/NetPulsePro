package com.bitradar.app.data

import android.content.Context
import android.graphics.Color

enum class StatusBarSpeedMode {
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

enum class RefreshInterval(val seconds: Int) {
    INSTANT_1S(1),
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

    var statusBarMode: StatusBarSpeedMode
        get() = runCatching {
            StatusBarSpeedMode.valueOf(
                prefs.getString("sb_mode", StatusBarSpeedMode.BOTH.name) ?: StatusBarSpeedMode.BOTH.name
            )
        }.getOrDefault(StatusBarSpeedMode.BOTH)
        set(value) = prefs.edit().putString("sb_mode", value.name).apply()

    var statusBarColor: StatusBarColor
        get() = runCatching {
            StatusBarColor.valueOf(
                prefs.getString("sb_color", StatusBarColor.WHITE.name) ?: StatusBarColor.WHITE.name
            )
        }.getOrDefault(StatusBarColor.WHITE)
        set(value) = prefs.edit().putString("sb_color", value.name).apply()

    var refreshInterval: RefreshInterval
        get() = runCatching {
            RefreshInterval.valueOf(
                prefs.getString("refresh_int", RefreshInterval.INSTANT_1S.name) ?: RefreshInterval.INSTANT_1S.name
            )
        }.getOrDefault(RefreshInterval.INSTANT_1S)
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
        fun modeLabel(mode: StatusBarSpeedMode, lang: AppLanguage): String {
            val fa = lang == AppLanguage.FA
            return when (mode) {
                StatusBarSpeedMode.BOTH -> if (fa) "دانلود و آپلود با هم" else "Download + Upload"
                StatusBarSpeedMode.DOWNLOAD_ONLY -> if (fa) "فقط دانلود" else "Download Only"
                StatusBarSpeedMode.UPLOAD_ONLY -> if (fa) "فقط آپلود" else "Upload Only"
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

        fun intervalLabel(interval: RefreshInterval, lang: AppLanguage): String {
            val fa = lang == AppLanguage.FA
            return when (interval) {
                RefreshInterval.INSTANT_1S -> if (fa) "آنی (1 ثانیه)" else "Instant (1s)"
                RefreshInterval.SEC_3 -> if (fa) "3 ثانیه" else "3 Seconds"
                RefreshInterval.SEC_5 -> if (fa) "5 ثانیه" else "5 Seconds"
                RefreshInterval.SEC_30 -> if (fa) "30 ثانیه" else "30 Seconds"
                RefreshInterval.MIN_1 -> if (fa) "1 دقیقه" else "1 Minute"
                RefreshInterval.MIN_5 -> if (fa) "5 دقیقه" else "5 Minutes"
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
