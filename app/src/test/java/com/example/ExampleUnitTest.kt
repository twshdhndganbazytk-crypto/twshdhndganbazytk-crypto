package com.example

import com.example.utilities.JalaliCalendar
import com.example.utilities.JalaliDate
import com.example.utilities.PersianTextUtils
import org.junit.Assert.assertEquals
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun gregorianToJalali_andBack_isAccurate() {
        val jalali = JalaliCalendar.gregorianToJalali(2024, 3, 20)
        assertEquals(JalaliDate(1403, 1, 1), jalali)

        val back = JalaliCalendar.jalaliToGregorian(1403, 1, 1)
        assertEquals(Triple(2024, 3, 20), back)
    }

    @Test
    fun jalaliMonthDays_areCorrect() {
        assertEquals(31, JalaliCalendar.daysInJalaliMonth(1403, 1))
        assertEquals(30, JalaliCalendar.daysInJalaliMonth(1403, 7))
        assertEquals(29, JalaliCalendar.daysInJalaliMonth(1403, 12))
    }

    @Test
    fun epochDay_roundTrip_withJalali() {
        val sample = JalaliDate(1404, 5, 14)
        val epochDay = JalaliCalendar.jalaliToEpochDay(sample)
        val converted = JalaliCalendar.epochDayToJalali(epochDay)
        assertEquals(sample, converted)
    }

    @Test
    fun persianTextUtils_formatsDigitsAndTimes() {
        assertEquals("۱۴۰۴/۰۵/۰۶", PersianTextUtils.toPersianDigits("1404/05/06", true))
        assertEquals("1404/05/06", PersianTextUtils.toPersianDigits("1404/05/06", false))
        assertEquals("18:30", PersianTextUtils.toEnglishDigits("۱۸:۳۰"))
        assertEquals("۰۹:۰۵", PersianTextUtils.formatTime(9, 5, true))
        assertEquals("۱۷:۳۰", PersianTextUtils.formatTimeFromMinutes(17 * 60 + 30, true))
    }
}
