package com.example.domain

enum class GoalStatus(val key: String, val persianTitle: String) {
    ACTIVE("ACTIVE", "فعال"),
    NOT_STARTED("NOT_STARTED", "شروع نشده"),
    COMPLETED("COMPLETED", "تکمیل شده"),
    ARCHIVED("ARCHIVED", "بایگانی شده");

    companion object {
        fun fromKey(key: String): GoalStatus = entries.firstOrNull { it.key == key } ?: ACTIVE
    }
}

enum class HabitStatus(val key: String, val persianTitle: String) {
    ACTIVE("ACTIVE", "فعال"),
    NOT_STARTED("NOT_STARTED", "شروع نشده"),
    ARCHIVED("ARCHIVED", "بایگانی شده");

    companion object {
        fun fromKey(key: String): HabitStatus = entries.firstOrNull { it.key == key } ?: ACTIVE
    }
}

enum class PriorityLevel(val value: Int, val persianLabel: String) {
    LOW(1, "کم"),
    MEDIUM(2, "متوسط"),
    HIGH(3, "بالا");

    companion object {
        fun fromValue(value: Int): PriorityLevel =
            entries.firstOrNull { it.value == value } ?: MEDIUM
    }
}

enum class HabitFrequency(val key: String, val persianLabel: String) {
    DAILY("DAILY", "روزانه"),
    WEEKLY("WEEKLY", "هفتگی"),
    CUSTOM("CUSTOM", "چند روز در هفته");

    companion object {
        fun fromKey(key: String): HabitFrequency =
            entries.firstOrNull { it.key == key } ?: DAILY
    }
}

enum class ReminderTargetType(val key: String) {
    GOAL("GOAL"),
    HABIT("HABIT"),
    ACTIVITY("ACTIVITY"),
    ROUTINE("ROUTINE");

    companion object {
        fun fromKey(key: String): ReminderTargetType =
            entries.firstOrNull { it.key == key } ?: ACTIVITY
    }
}

enum class StatsPeriod(val persianLabel: String) {
    DAILY("روزانه"),
    WEEKLY("هفتگی"),
    MONTHLY("ماهانه")
}
