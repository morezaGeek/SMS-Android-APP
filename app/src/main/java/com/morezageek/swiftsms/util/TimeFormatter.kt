package com.morezageek.swiftsms.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object TimeFormatter {

    private val timeFormat = ThreadLocal.withInitial { SimpleDateFormat("HH:mm", Locale.US) }
    private val monthDayFormat = ThreadLocal.withInitial { SimpleDateFormat("MMM d", Locale.US) }
    private val fullDateFormat = ThreadLocal.withInitial { SimpleDateFormat("yyyy/MM/dd", Locale.US) }
    private val persianMonths = arrayOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )

    private fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (c in input) {
            if (c in '0'..'9') {
                sb.append(('۰'.code + (c.code - '0'.code)).toChar())
            } else {
                sb.append(c)
            }
        }
        return sb.toString()
    }

    fun formatMessageTime(timestamp: Long, isPersian: Boolean): String {
        val raw = timeFormat.get()!!.format(Date(timestamp))
        return if (isPersian) toPersianDigits(raw) else raw
    }

    fun formatConversationDate(timestamp: Long, isPersian: Boolean): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = timestamp }

        val sameDay = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)

        if (sameDay) {
            return formatMessageTime(timestamp, isPersian)
        }

        now.add(Calendar.DAY_OF_YEAR, -1)
        val isYesterday = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)

        if (isYesterday) {
            return if (isPersian) "دیروز" else "Yesterday"
        }

        now.add(Calendar.DAY_OF_YEAR, 1)
        val sameYear = now.get(Calendar.YEAR) == target.get(Calendar.YEAR)
        return if (isPersian) {
            val jalali = gregorianToJalali(
                target.get(Calendar.YEAR),
                target.get(Calendar.MONTH) + 1,
                target.get(Calendar.DAY_OF_MONTH)
            )
            val monthName = persianMonths[(jalali.month - 1).coerceIn(0, 11)]
            val text = if (sameYear) {
                "${jalali.day} $monthName"
            } else {
                "${jalali.year}/${jalali.month.toString().padStart(2, '0')}/${jalali.day.toString().padStart(2, '0')}"
            }
            toPersianDigits(text)
        } else {
            val fmt = if (sameYear) monthDayFormat.get()!! else fullDateFormat.get()!!
            fmt.format(Date(timestamp))
        }
    }

    fun formatDayDivider(timestamp: Long, isPersian: Boolean): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = timestamp }
        val sameDay = now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
        if (sameDay) return if (isPersian) "امروز" else "Today"

        val yesterday = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -1) }
        val isYesterday = yesterday.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
            yesterday.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR)
        if (isYesterday) return if (isPersian) "دیروز" else "Yesterday"

        return formatConversationDate(timestamp, isPersian)
    }

    fun isSameCalendarDay(ts1: Long, ts2: Long): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = ts1 }
        val c2 = Calendar.getInstance().apply { timeInMillis = ts2 }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    data class JalaliDate(val year: Int, val month: Int, val day: Int)

    /**
     * Exact Gregorian to Jalali (Persian Solar Hijri) date conversion.
     */
    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        val gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) +
            ((gy2 + 399) / 400) + gd + gdm[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + (days / 31)
            jd = 1 + (days % 31)
        } else {
            jm = 7 + ((days - 186) / 30)
            jd = 1 + ((days - 186) % 30)
        }
        return JalaliDate(jy, jm, jd)
    }
}
