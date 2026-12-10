package com.example.utilities

import java.util.Calendar
import java.util.TimeZone

data class JalaliDate(
    val year: Int,
    val month: Int, // 1..12
    val day: Int    // 1..31
) : Comparable<JalaliDate> {
    override fun compareTo(other: JalaliDate): Int {
        if (year != other.year) return year.compareTo(other.year)
        if (month != other.month) return month.compareTo(other.month)
        return day.compareTo(other.day)
    }

    fun formatShort(persianDigits: Boolean = true): String {
        val monthName = JalaliCalendar.monthName(month)
        return PersianTextUtils.toPersianDigits("$day $monthName", persianDigits)
    }

    fun formatFull(persianDigits: Boolean = true): String {
        val monthName = JalaliCalendar.monthName(month)
        return PersianTextUtils.toPersianDigits("$day $monthName $year", persianDigits)
    }

    fun formatNumeric(persianDigits: Boolean = true): String {
        val raw = "%04d/%02d/%02d".format(year, month, day)
        return PersianTextUtils.toPersianDigits(raw, persianDigits)
    }
}

object JalaliCalendar {
    private val monthNames = listOf(
        "فروردین", "اردیبهشت", "خرداد",
        "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر",
        "دی", "بهمن", "اسفند"
    )

    private val weekdayNames = listOf(
        "شنبه", "یکشنبه", "دوشنبه", "سه‌شنبه", "چهارشنبه", "پنج‌شنبه", "جمعه"
    )

    private val weekdayShortChars = listOf(
        "ش", "ی", "د", "س", "چ", "پ", "ج"
    )

    fun monthName(month: Int): String = monthNames.getOrElse(month - 1) { "" }

    fun weekdayNameFromIndex(persianDayIndex: Int): String =
        weekdayNames.getOrElse(persianDayIndex.mod(7)) { "" }

    fun weekdayShortFromIndex(persianDayIndex: Int): String =
        weekdayShortChars.getOrElse(persianDayIndex.mod(7)) { "" }

    fun isJalaliLeapYear(jy: Int): Boolean {
        val a = jy - if (jy > 0) 474 else 473
        val b = (a % 2820 + 2820) % 2820 + 474
        return ((b + 38) * 682) % 2816 < 682
    }

    fun daysInJalaliMonth(jy: Int, jm: Int): Int = when {
        jm in 1..6 -> 31
        jm in 7..11 -> 30
        jm == 12 -> if (isJalaliLeapYear(jy)) 30 else 29
        else -> 30
    }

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

    fun jalaliToGregorian(jy: Int, jm: Int, jd: Int): Triple<Int, Int, Int> {
        val jy1 = jy + 1595
        var days = -355668 + (365 * jy1) + ((jy1 / 33) * 8) + (((jy1 % 33) + 3) / 4) + jd +
            if (jm < 7) (jm - 1) * 31 else ((jm - 7) * 30) + 186
        var gy = 400 * (days / 146097)
        days %= 146097
        if (days > 36524) {
            gy += 100 * (--days / 36524)
            days %= 36524
            if (days >= 365) days++
        }
        gy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            gy += (days - 1) / 365
            days = (days - 1) % 365
        }
        var gd = days + 1
        val salA = intArrayOf(
            0, 31,
            if ((gy % 4 == 0 && gy % 100 != 0) || (gy % 400 == 0)) 29 else 28,
            31, 30, 31, 30, 31, 31, 30, 31, 30, 31
        )
        var gm = 1
        while (gm <= 12 && gd > salA[gm]) {
            gd -= salA[gm]
            gm++
        }
        return Triple(gy, gm, gd)
    }

    fun todayEpochDay(): Long {
        val cal = Calendar.getInstance()
        return calendarToEpochDay(cal)
    }

    fun calendarToEpochDay(cal: Calendar): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        utc.clear()
        utc.set(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        return utc.timeInMillis / 86_400_000L
    }

    fun epochDayToCalendar(epochDay: Long): Calendar {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        utc.timeInMillis = epochDay * 86_400_000L
        val local = Calendar.getInstance()
        local.clear()
        local.set(
            utc.get(Calendar.YEAR),
            utc.get(Calendar.MONTH),
            utc.get(Calendar.DAY_OF_MONTH),
            0, 0, 0
        )
        return local
    }

    fun epochDayToJalali(epochDay: Long): JalaliDate {
        val cal = epochDayToCalendar(epochDay)
        return gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun jalaliToEpochDay(date: JalaliDate): Long {
        val (gy, gm, gd) = jalaliToGregorian(date.year, date.month, date.day)
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        utc.clear()
        utc.set(gy, gm - 1, gd, 0, 0, 0)
        return utc.timeInMillis / 86_400_000L
    }

    fun epochDayToPersianWeekdayIndex(epochDay: Long): Int {
        val cal = epochDayToCalendar(epochDay)
        // Calendar.SATURDAY = 7 -> 0, SUNDAY = 1 -> 1, ..., FRIDAY = 6 -> 6
        return cal.get(Calendar.DAY_OF_WEEK) % 7
    }

    fun formatEpochDayLabel(epochDay: Long, persianDigits: Boolean = true): String {
        val today = todayEpochDay()
        return when (epochDay) {
            today -> "امروز"
            today + 1 -> "فردا"
            today - 1 -> "دیروز"
            else -> epochDayToJalali(epochDay).formatShort(persianDigits)
        }
    }

    fun formatEpochDayWithWeekday(epochDay: Long, persianDigits: Boolean = true): String {
        val weekday = weekdayNameFromIndex(epochDayToPersianWeekdayIndex(epochDay))
        val jalali = epochDayToJalali(epochDay).formatFull(persianDigits)
        return "$weekday، $jalali"
    }

    fun millisAtDateAndTime(epochDay: Long, hour: Int, minute: Int, second: Int = 0): Long {
        val cal = epochDayToCalendar(epochDay)
        cal.set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
        cal.set(Calendar.MINUTE, minute.coerceIn(0, 59))
        cal.set(Calendar.SECOND, second.coerceIn(0, 59))
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }
}
