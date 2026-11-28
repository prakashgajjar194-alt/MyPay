package com.MyPay.pos.ui.localization

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Ensures ALL numeric digits displayed anywhere in the app are strictly English ASCII digits ('0'..'9'),
 * regardless of system locale or selected Indian language.
 */
fun String.toEnglishDigits(): String {
    if (this.isEmpty()) return this
    var changed = false
    val sb = StringBuilder(this.length)
    for (ch in this) {
        if (ch in '0'..'9') {
            sb.append(ch)
        } else if (Character.isDigit(ch)) {
            val digitVal = Character.digit(ch, 10)
            if (digitVal in 0..9) {
                sb.append(('0'.code + digitVal).toChar())
                changed = true
            } else {
                sb.append(ch)
            }
        } else {
            sb.append(ch)
        }
    }
    return if (changed) sb.toString() else this
}

object EnglishFormatters {
    fun intAmount(amount: Double): String = "₹${amount.toInt()}".toEnglishDigits()

    fun decimalAmount(amount: Double): String =
        "₹${String.format(Locale.US, "%.2f", amount)}".toEnglishDigits()

    fun dateTime(timestamp: Long): String {
        val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH)
        return sdf.format(Date(timestamp)).toEnglishDigits()
    }

    fun fullDateTime(timestamp: Long): String {
        val sdf = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
        return sdf.format(Date(timestamp)).toEnglishDigits()
    }

    fun dayDate(date: Date): String {
        val sdf = SimpleDateFormat("dd MMM yyyy (EEE)", Locale.ENGLISH)
        return sdf.format(date).toEnglishDigits()
    }

    fun dayMonthYear(timestamp: Long): String {
        val sdf = SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH)
        return sdf.format(Date(timestamp)).toEnglishDigits()
    }

    fun formatDate(pattern: String, timestamp: Long): String {
        val sdf = SimpleDateFormat(pattern, Locale.ENGLISH)
        return sdf.format(Date(timestamp)).toEnglishDigits()
    }

    fun format(formatStr: String, vararg args: Any?): String {
        return String.format(Locale.US, formatStr, *args).toEnglishDigits()
    }
}
