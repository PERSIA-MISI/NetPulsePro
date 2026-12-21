package com.bitradar.app.data

import android.content.Context

class PrefsManager(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(
        "bitradar_secure_prefs",
        Context.MODE_PRIVATE
    )

    var language: AppLanguage
        get() = runCatching {
            AppLanguage.valueOf(prefs.getString("lang", AppLanguage.FA.name) ?: AppLanguage.FA.name)
        }.getOrDefault(AppLanguage.FA)
        set(value) = prefs.edit().putString("lang", value.name).apply()

    var themeStyle: ThemeStyle
        get() = runCatching {
            ThemeStyle.valueOf(prefs.getString("theme_style", ThemeStyle.NEON_GLASS.name) ?: ThemeStyle.NEON_GLASS.name)
        }.getOrDefault(ThemeStyle.NEON_GLASS)
        set(value) = prefs.edit().putString("theme_style", value.name).apply()

    var isDarkMode: Boolean
        get() = prefs.getBoolean("dark_mode", true)
        set(value) = prefs.edit().putBoolean("dark_mode", value).apply()

    var volumeUnit: DisplayUnit
        get() = runCatching {
            DisplayUnit.valueOf(prefs.getString("vol_unit", DisplayUnit.AUTO_BYTE.name) ?: DisplayUnit.AUTO_BYTE.name)
        }.getOrDefault(DisplayUnit.AUTO_BYTE)
        set(value) = prefs.edit().putString("vol_unit", value.name).apply()

    var speedUnit: DisplayUnit
        get() = runCatching {
            DisplayUnit.valueOf(prefs.getString("spd_unit", DisplayUnit.AUTO_BYTE.name) ?: DisplayUnit.AUTO_BYTE.name)
        }.getOrDefault(DisplayUnit.AUTO_BYTE)
        set(value) = prefs.edit().putString("spd_unit", value.name).apply()

    var vpnSmartFilter: Boolean
        get() = prefs.getBoolean("vpn_filter", true)
        set(value) = prefs.edit().putBoolean("vpn_filter", value).apply()

    var liveNotificationEnabled: Boolean
        get() = prefs.getBoolean("live_notif", true)
        set(value) = prefs.edit().putBoolean("live_notif", value).apply()

    var alarmConfig: AlarmConfig
        get() = AlarmConfig(
            enabled = prefs.getBoolean("alarm_enabled", false),
            limitMb = prefs.getLong("alarm_limit_mb", 2048L),
            network = runCatching {
                NetworkFilter.valueOf(prefs.getString("alarm_net", NetworkFilter.MOBILE.name) ?: NetworkFilter.MOBILE.name)
            }.getOrDefault(NetworkFilter.MOBILE),
            scope = prefs.getInt("alarm_scope", 0)
        )
        set(value) {
            prefs.edit()
                .putBoolean("alarm_enabled", value.enabled)
                .putLong("alarm_limit_mb", value.limitMb)
                .putString("alarm_net", value.network.name)
                .putInt("alarm_scope", value.scope)
                .apply()
        }

    var lastAlarmAlertDay: Long
        get() = prefs.getLong("alarm_last_day", 0L)
        set(value) = prefs.edit().putLong("alarm_last_day", value).apply()

    var manualResetWifiAt: Long
        get() = prefs.getLong("manual_reset_wifi", System.currentTimeMillis())
        set(value) = prefs.edit().putLong("manual_reset_wifi", value).apply()

    var manualResetMobileAt: Long
        get() = prefs.getLong("manual_reset_mobile", System.currentTimeMillis())
        set(value) = prefs.edit().putLong("manual_reset_mobile", value).apply()

    var firstLaunchDone: Boolean
        get() = prefs.getBoolean("first_launch_done", false)
        set(value) = prefs.edit().putBoolean("first_launch_done", value).apply()

    // ذخیره آخرین وضعیت زنده برای نمایش سریع در ویجت صفحه اصلی
    fun saveWidgetSnapshot(
        rxSpd: Long,
        txSpd: Long,
        todayWifiTotal: Long,
        todayMobileTotal: Long,
        activeNet: NetworkFilter,
        vpnActive: Boolean
    ) {
        prefs.edit()
            .putLong("w_rx_spd", rxSpd)
            .putLong("w_tx_spd", txSpd)
            .putLong("w_wifi_today", todayWifiTotal)
            .putLong("w_mob_today", todayMobileTotal)
            .putString("w_active_net", activeNet.name)
            .putBoolean("w_vpn", vpnActive)
            .apply()
    }

    fun readWidgetRxSpeed(): Long = prefs.getLong("w_rx_spd", 0L)
    fun readWidgetTxSpeed(): Long = prefs.getLong("w_tx_spd", 0L)
    fun readWidgetWifiToday(): Long = prefs.getLong("w_wifi_today", 0L)
    fun readWidgetMobileToday(): Long = prefs.getLong("w_mob_today", 0L)
    fun readWidgetVpn(): Boolean = prefs.getBoolean("w_vpn", false)
    fun readWidgetActiveNet(): NetworkFilter = runCatching {
        NetworkFilter.valueOf(prefs.getString("w_active_net", NetworkFilter.ALL.name) ?: NetworkFilter.ALL.name)
    }.getOrDefault(NetworkFilter.ALL)
}
