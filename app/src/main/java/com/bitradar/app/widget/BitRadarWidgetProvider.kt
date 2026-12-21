package com.bitradar.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.view.View
import android.widget.RemoteViews
import com.bitradar.app.MainActivity
import com.bitradar.app.R
import com.bitradar.app.data.AppLanguage
import com.bitradar.app.data.DisplayConfigManager
import com.bitradar.app.data.NetworkFilter
import com.bitradar.app.data.PrefsManager
import com.bitradar.app.data.StatusBarColor
import com.bitradar.app.data.StatusBarSpeedMode
import com.bitradar.app.data.UnitFormatter
import com.bitradar.app.service.TrafficMonitorService

class BitRadarWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (widgetId in appWidgetIds) {
            updateSingleWidget(context, appWidgetManager, widgetId)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == TrafficMonitorService.ACTION_UPDATE_WIDGET || action == ACTION_WIDGET_REFRESH) {
            if (action == ACTION_WIDGET_REFRESH) {
                TrafficMonitorService.start(context)
            }
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, BitRadarWidgetProvider::class.java))
            if (ids.isNotEmpty()) {
                onUpdate(context, manager, ids)
            }
        }
    }

    companion object {
        const val ACTION_WIDGET_REFRESH = "com.bitradar.app.ACTION_WIDGET_REFRESH"

        fun requestUpdate(context: Context) {
            val intent = Intent(TrafficMonitorService.ACTION_UPDATE_WIDGET).apply {
                setPackage(context.packageName)
            }
            context.sendBroadcast(intent)
        }

        fun updateSingleWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = PrefsManager(context)
            val displayCfg = DisplayConfigManager(context)
            val lang = prefs.language
            val isFa = lang == AppLanguage.FA
            val spdUnit = prefs.speedUnit
            val volUnit = prefs.volumeUnit

            val views = RemoteViews(context.packageName, R.layout.widget_bitradar)

            views.setTextViewText(R.id.widget_title, if (isFa) "بیت‌رادار" else "BitRadar")

            val activeNet = prefs.readWidgetActiveNet()
            val vpn = prefs.readWidgetVpn()
            val netLabel = when (activeNet) {
                NetworkFilter.WIFI -> if (isFa) "وای‌فای" else "Wi-Fi"
                NetworkFilter.MOBILE -> if (isFa) "دیتا" else "Mobile"
                NetworkFilter.ALL -> if (isFa) "شبکه" else "Net"
            }
            val badgeText = if (vpn) "$netLabel • VPN" else netLabel
            views.setTextViewText(R.id.widget_badge, badgeText)
            views.setTextColor(
                R.id.widget_badge,
                if (vpn) 0xFF34D399.toInt() else 0xFF38BDF8.toInt()
            )

            val rxSpeed = UnitFormatter.formatBytes(prefs.readWidgetRxSpeed(), spdUnit, lang, isSpeed = true)
            val txSpeed = UnitFormatter.formatBytes(prefs.readWidgetTxSpeed(), spdUnit, lang, isSpeed = true)

            val chosenColor = displayCfg.statusBarColor
            val dlColor = if (chosenColor == StatusBarColor.WHITE) 0xFF22D3EE.toInt() else chosenColor.argb
            val ulColor = if (chosenColor == StatusBarColor.WHITE) 0xFFC084FC.toInt() else chosenColor.argb

            when (displayCfg.statusBarMode) {
                StatusBarSpeedMode.DOWNLOAD_ONLY -> {
                    views.setViewVisibility(R.id.widget_speed_dl, View.VISIBLE)
                    views.setViewVisibility(R.id.widget_speed_ul, View.GONE)
                }
                StatusBarSpeedMode.UPLOAD_ONLY -> {
                    views.setViewVisibility(R.id.widget_speed_dl, View.GONE)
                    views.setViewVisibility(R.id.widget_speed_ul, View.VISIBLE)
                }
                StatusBarSpeedMode.BOTH -> {
                    views.setViewVisibility(R.id.widget_speed_dl, View.VISIBLE)
                    views.setViewVisibility(R.id.widget_speed_ul, View.VISIBLE)
                }
            }

            views.setTextViewText(R.id.widget_speed_dl, "↓ $rxSpeed")
            views.setTextViewText(R.id.widget_speed_ul, "↑ $txSpeed")
            views.setTextColor(R.id.widget_speed_dl, dlColor)
            views.setTextColor(R.id.widget_speed_ul, ulColor)

            // بخش آمار هسته اندروید در ویجت
            val scopeName = DisplayConfigManager.widgetScopeLabel(displayCfg.widgetCoreScope, lang)
            val coreTitle = if (isFa) "هسته ($scopeName)" else "Core ($scopeName)"
            val coreTotal = UnitFormatter.formatBytes(displayCfg.readWidgetCoreTotal(), volUnit, lang, false)
            val coreW = UnitFormatter.formatBytes(displayCfg.readWidgetCoreWifi(), volUnit, lang, false)
            val coreM = UnitFormatter.formatBytes(displayCfg.readWidgetCoreMobile(), volUnit, lang, false)
            views.setTextViewText(R.id.widget_core_title, coreTitle)
            views.setTextViewText(R.id.widget_core_total, coreTotal)
            views.setTextColor(R.id.widget_core_total, Color.WHITE)
            views.setTextViewText(
                R.id.widget_core_sub,
                if (isFa) "و: $coreW | د: $coreM" else "W: $coreW | M: $coreM"
            )

            // بخش شمارنده دستی قابل ریست در ویجت
            if (displayCfg.widgetShowManual) {
                views.setViewVisibility(R.id.widget_manual_box, View.VISIBLE)
                val manTotal = UnitFormatter.formatBytes(displayCfg.readWidgetManualTotal(), volUnit, lang, false)
                val manW = UnitFormatter.formatBytes(displayCfg.readWidgetManualWifi(), volUnit, lang, false)
                val manM = UnitFormatter.formatBytes(displayCfg.readWidgetManualMobile(), volUnit, lang, false)
                views.setTextViewText(
                    R.id.widget_manual_title,
                    if (isFa) "شمارنده دستی" else "Manual Counter"
                )
                views.setTextViewText(R.id.widget_manual_total, manTotal)
                views.setTextViewText(
                    R.id.widget_manual_sub,
                    if (isFa) "و: $manW | د: $manM" else "W: $manW | M: $manM"
                )
            } else {
                views.setViewVisibility(R.id.widget_manual_box, View.GONE)
            }

            // لمس ویجت برای باز کردن برنامه
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val openIntent = Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val openPi = PendingIntent.getActivity(context, 101, openIntent, flags)
            views.setOnClickPendingIntent(R.id.widget_root, openPi)

            // لمس دکمه بروزرسانی روی ویجت
            val refreshIntent = Intent(context, BitRadarWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_REFRESH
            }
            val refreshPi = PendingIntent.getBroadcast(context, 102, refreshIntent, flags)
            views.setOnClickPendingIntent(R.id.widget_btn_refresh, refreshPi)

            appWidgetManager.updateAppWidget(appWidgetId, views)
        }
    }
}
