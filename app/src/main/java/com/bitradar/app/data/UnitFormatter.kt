package com.bitradar.app.data

import java.util.Locale

object UnitFormatter {

    fun formatBytes(
        bytes: Long,
        unit: DisplayUnit,
        lang: AppLanguage,
        isSpeed: Boolean = false
    ): String {
        val safeBytes = if (bytes < 0L) 0.0 else bytes.toDouble()
        val isFa = lang == AppLanguage.FA

        val (value, label) = when (unit) {
            DisplayUnit.AUTO_BYTE -> autoByte(safeBytes, isFa, isSpeed)
            DisplayUnit.AUTO_BIT -> autoBit(safeBytes * 8.0, isFa, isSpeed)
            DisplayUnit.KILOBIT -> Pair(
                (safeBytes * 8.0) / 1000.0,
                unitLabel("Kb", "Kbps", "کیلوبیت", "کیلوبیت/ث", isFa, isSpeed)
            )
            DisplayUnit.KILOBYTE -> Pair(
                safeBytes / 1024.0,
                unitLabel("KB", "KB/s", "کیلوبایت", "کیلوبایت/ث", isFa, isSpeed)
            )
            DisplayUnit.MEGABIT -> Pair(
                (safeBytes * 8.0) / 1_000_000.0,
                unitLabel("Mb", "Mbps", "مگابیت", "مگابیت/ث", isFa, isSpeed)
            )
            DisplayUnit.MEGABYTE -> Pair(
                safeBytes / (1024.0 * 1024.0),
                unitLabel("MB", "MB/s", "مگابایت", "مگابایت/ث", isFa, isSpeed)
            )
            DisplayUnit.GIGABIT -> Pair(
                (safeBytes * 8.0) / 1_000_000_000.0,
                unitLabel("Gb", "Gbps", "گیگابیت", "گیگابیت/ث", isFa, isSpeed)
            )
            DisplayUnit.GIGABYTE -> Pair(
                safeBytes / (1024.0 * 1024.0 * 1024.0),
                unitLabel("GB", "GB/s", "گیگابایت", "گیگابایت/ث", isFa, isSpeed)
            )
        }

        val formatted = formatNumber(value, isFa)
        return "$formatted $label"
    }

    private fun autoByte(bytes: Double, isFa: Boolean, isSpeed: Boolean): Pair<Double, String> {
        return when {
            bytes >= 1024.0 * 1024.0 * 1024.0 -> Pair(
                bytes / (1024.0 * 1024.0 * 1024.0),
                unitLabel("GB", "GB/s", "گیگابایت", "گیگابایت/ث", isFa, isSpeed)
            )
            bytes >= 1024.0 * 1024.0 -> Pair(
                bytes / (1024.0 * 1024.0),
                unitLabel("MB", "MB/s", "مگابایت", "مگابایت/ث", isFa, isSpeed)
            )
            bytes >= 1024.0 -> Pair(
                bytes / 1024.0,
                unitLabel("KB", "KB/s", "کیلوبایت", "کیلوبایت/ث", isFa, isSpeed)
            )
            else -> Pair(
                bytes,
                unitLabel("B", "B/s", "بایت", "بایت/ث", isFa, isSpeed)
            )
        }
    }

    private fun autoBit(bits: Double, isFa: Boolean, isSpeed: Boolean): Pair<Double, String> {
        return when {
            bits >= 1_000_000_000.0 -> Pair(
                bits / 1_000_000_000.0,
                unitLabel("Gb", "Gbps", "گیگابیت", "گیگابیت/ث", isFa, isSpeed)
            )
            bits >= 1_000_000.0 -> Pair(
                bits / 1_000_000.0,
                unitLabel("Mb", "Mbps", "مگابیت", "مگابیت/ث", isFa, isSpeed)
            )
            bits >= 1000.0 -> Pair(
                bits / 1000.0,
                unitLabel("Kb", "Kbps", "کیلوبیت", "کیلوبیت/ث", isFa, isSpeed)
            )
            else -> Pair(
                bits,
                unitLabel("b", "bps", "بیت", "بیت/ث", isFa, isSpeed)
            )
        }
    }

    private fun unitLabel(
        enVol: String,
        enSpd: String,
        faVol: String,
        faSpd: String,
        isFa: Boolean,
        isSpeed: Boolean
    ): String {
        return if (isFa) {
            if (isSpeed) faSpd else faVol
        } else {
            if (isSpeed) enSpd else enVol
        }
    }

    fun formatNumber(value: Double, isFa: Boolean): String {
        val raw = when {
            value == 0.0 -> "0"
            value < 0.01 -> String.format(Locale.US, "%.4f", value)
            value < 1.0 -> String.format(Locale.US, "%.3f", value)
            value < 100.0 -> String.format(Locale.US, "%.2f", value)
            else -> String.format(Locale.US, "%.1f", value)
        }
        return if (isFa) toPersianDigits(raw) else raw
    }

    fun toPersianDigits(input: String): String {
        val faDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
        val sb = StringBuilder(input.length)
        for (ch in input) {
            if (ch in '0'..'9') {
                sb.append(faDigits[ch - '0'])
            } else {
                sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun unitDisplayName(unit: DisplayUnit, lang: AppLanguage): String {
        val isFa = lang == AppLanguage.FA
        return when (unit) {
            DisplayUnit.AUTO_BYTE -> if (isFa) "خودکار (بایت)" else "Auto (Bytes)"
            DisplayUnit.AUTO_BIT -> if (isFa) "خودکار (بیت)" else "Auto (Bits)"
            DisplayUnit.KILOBIT -> if (isFa) "کیلوبیت (Kb)" else "Kilobit (Kb)"
            DisplayUnit.KILOBYTE -> if (isFa) "کیلوبایت (KB)" else "Kilobyte (KB)"
            DisplayUnit.MEGABIT -> if (isFa) "مگابیت (Mb)" else "Megabit (Mb)"
            DisplayUnit.MEGABYTE -> if (isFa) "مگابایت (MB)" else "Megabyte (MB)"
            DisplayUnit.GIGABIT -> if (isFa) "گیگابیت (Gb)" else "Gigabit (Gb)"
            DisplayUnit.GIGABYTE -> if (isFa) "گیگابایت (GB)" else "Gigabyte (GB)"
        }
    }
}
