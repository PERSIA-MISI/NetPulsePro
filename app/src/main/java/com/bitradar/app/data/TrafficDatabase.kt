package com.bitradar.app.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.util.Calendar

class TrafficDatabase(context: Context) : SQLiteOpenHelper(
    context.applicationContext,
    "bitradar_traffic.db",
    null,
    1
) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS core_hourly (
                hour_key INTEGER PRIMARY KEY,
                wifi_rx INTEGER NOT NULL DEFAULT 0,
                wifi_tx INTEGER NOT NULL DEFAULT 0,
                mobile_rx INTEGER NOT NULL DEFAULT 0,
                mobile_tx INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS manual_hourly (
                hour_key INTEGER PRIMARY KEY,
                wifi_rx INTEGER NOT NULL DEFAULT 0,
                wifi_tx INTEGER NOT NULL DEFAULT 0,
                mobile_rx INTEGER NOT NULL DEFAULT 0,
                mobile_tx INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    @Synchronized
    fun addTrafficDelta(
        wifiRxDelta: Long,
        wifiTxDelta: Long,
        mobileRxDelta: Long,
        mobileTxDelta: Long,
        nowMillis: Long = System.currentTimeMillis()
    ) {
        if (wifiRxDelta <= 0L && wifiTxDelta <= 0L && mobileRxDelta <= 0L && mobileTxDelta <= 0L) {
            return
        }
        val hourKey = alignToHour(nowMillis)
        val db = writableDatabase
        db.beginTransaction()
        try {
            upsertDelta(db, "core_hourly", hourKey, wifiRxDelta, wifiTxDelta, mobileRxDelta, mobileTxDelta)
            upsertDelta(db, "manual_hourly", hourKey, wifiRxDelta, wifiTxDelta, mobileRxDelta, mobileTxDelta)
            val cutoff = nowMillis - 45L * 24L * 3600L * 1000L
            db.delete("core_hourly", "hour_key < ?", arrayOf(cutoff.toString()))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun upsertDelta(
        db: SQLiteDatabase,
        table: String,
        hourKey: Long,
        wRx: Long,
        wTx: Long,
        mRx: Long,
        mTx: Long
    ) {
        var curWRx = 0L
        var curWTx = 0L
        var curMRx = 0L
        var curMTx = 0L
        var exists = false

        db.rawQuery(
            "SELECT wifi_rx, wifi_tx, mobile_rx, mobile_tx FROM $table WHERE hour_key = ?",
            arrayOf(hourKey.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                exists = true
                curWRx = c.getLong(0)
                curWTx = c.getLong(1)
                curMRx = c.getLong(2)
                curMTx = c.getLong(3)
            }
        }

        val values = ContentValues().apply {
            put("hour_key", hourKey)
            put("wifi_rx", curWRx + wRx.coerceAtLeast(0L))
            put("wifi_tx", curWTx + wTx.coerceAtLeast(0L))
            put("mobile_rx", curMRx + mRx.coerceAtLeast(0L))
            put("mobile_tx", curMTx + mTx.coerceAtLeast(0L))
        }

        if (exists) {
            db.update(table, values, "hour_key = ?", arrayOf(hourKey.toString()))
        } else {
            db.insert(table, null, values)
        }
    }

    @Synchronized
    fun queryRange(table: String, startMillis: Long, endMillis: Long): CombinedTraffic {
        val startKey = alignToHour(startMillis)
        val endKey = alignToHour(endMillis)
        var wRx = 0L
        var wTx = 0L
        var mRx = 0L
        var mTx = 0L

        readableDatabase.rawQuery(
            """
            SELECT SUM(wifi_rx), SUM(wifi_tx), SUM(mobile_rx), SUM(mobile_tx)
            FROM $table WHERE hour_key >= ? AND hour_key <= ?
            """.trimIndent(),
            arrayOf(startKey.toString(), endKey.toString())
        ).use { c ->
            if (c.moveToFirst()) {
                wRx = c.getLong(0)
                wTx = c.getLong(1)
                mRx = c.getLong(2)
                mTx = c.getLong(3)
            }
        }
        return CombinedTraffic(
            wifi = TrafficBytes(wRx, wTx),
            mobile = TrafficBytes(mRx, mTx)
        )
    }

    @Synchronized
    fun queryLast24HoursLocal(nowMillis: Long = System.currentTimeMillis()): List<HourlyPoint> {
        val currentHour = alignToHour(nowMillis)
        val startHour = currentHour - 23L * 3600L * 1000L
        val map = mutableMapOf<Long, LongArray>()

        readableDatabase.rawQuery(
            """
            SELECT hour_key, wifi_rx, wifi_tx, mobile_rx, mobile_tx
            FROM core_hourly WHERE hour_key >= ? AND hour_key <= ?
            """.trimIndent(),
            arrayOf(startHour.toString(), currentHour.toString())
        ).use { c ->
            while (c.moveToNext()) {
                map[c.getLong(0)] = longArrayOf(
                    c.getLong(1),
                    c.getLong(2),
                    c.getLong(3),
                    c.getLong(4)
                )
            }
        }

        val cal = Calendar.getInstance()
        val result = ArrayList<HourlyPoint>(24)
        for (i in 0 until 24) {
            val h = startHour + i * 3600L * 1000L
            cal.timeInMillis = h
            val label = String.format("%02d", cal.get(Calendar.HOUR_OF_DAY))
            val row = map[h]
            result.add(
                HourlyPoint(
                    hourStartMillis = h,
                    hourLabel = label,
                    wifiRx = row?.get(0) ?: 0L,
                    wifiTx = row?.get(1) ?: 0L,
                    mobileRx = row?.get(2) ?: 0L,
                    mobileTx = row?.get(3) ?: 0L
                )
            )
        }
        return result
    }

    @Synchronized
    fun resetManual(filter: NetworkFilter) {
        val db = writableDatabase
        when (filter) {
            NetworkFilter.ALL -> db.delete("manual_hourly", null, null)
            NetworkFilter.WIFI -> {
                val cv = ContentValues().apply {
                    put("wifi_rx", 0L)
                    put("wifi_tx", 0L)
                }
                db.update("manual_hourly", cv, null, null)
            }
            NetworkFilter.MOBILE -> {
                val cv = ContentValues().apply {
                    put("mobile_rx", 0L)
                    put("mobile_tx", 0L)
                }
                db.update("manual_hourly", cv, null, null)
            }
        }
    }

    companion object {
        fun alignToHour(millis: Long): Long {
            val hourMs = 3600L * 1000L
            return (millis / hourMs) * hourMs
        }
    }
}
