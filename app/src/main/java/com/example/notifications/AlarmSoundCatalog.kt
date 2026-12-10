package com.example.notifications

import android.content.Context
import android.media.RingtoneManager
import android.net.Uri

enum class AlarmSoundOption(
    val key: String,
    val persianLabel: String,
    val description: String
) {
    DEFAULT_ALARM(
        key = "DEFAULT_ALARM",
        persianLabel = "زنگ هشدار پیش‌فرض گوشی",
        description = "صدای زنگ بیدارباش استاندارد سیستم با پخش پیوسته"
    ),
    RINGTONE(
        key = "RINGTONE",
        persianLabel = "زنگ تماس سیستم",
        description = "استفاده از زنگ تماس پیش‌فرض گوشی برای جلب توجه بیشتر"
    ),
    NOTIFICATION(
        key = "NOTIFICATION",
        persianLabel = "نوای اعلان سیستم",
        description = "پخش نوای اعلان پیش‌فرض گوشی به‌صورت زنگ هشدار"
    ),
    CUSTOM_URI(
        key = "CUSTOM_URI",
        persianLabel = "آهنگ سفارشی انتخابی",
        description = "انتخاب مستقیم زنگ یا صدای دلخواه از تنظیمات سیستم"
    );

    companion object {
        fun fromKey(key: String?): AlarmSoundOption =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: DEFAULT_ALARM
    }
}

object AlarmSoundCatalog {
    fun resolveLabel(
        context: Context,
        soundKey: String?,
        soundUri: String?
    ): String {
        val option = AlarmSoundOption.fromKey(soundKey)
        if (option == AlarmSoundOption.CUSTOM_URI && !soundUri.isNullOrBlank()) {
            val resolvedTitle = runCatching {
                val uri = Uri.parse(soundUri)
                RingtoneManager.getRingtone(context, uri)?.getTitle(context)?.takeIf { it.isNotBlank() }
            }.getOrNull()
            return resolvedTitle ?: option.persianLabel
        }
        return option.persianLabel
    }

    fun resolvePlayableUri(
        context: Context,
        soundKey: String?,
        soundUri: String?
    ): Uri? {
        val option = AlarmSoundOption.fromKey(soundKey)
        val candidate = when (option) {
            AlarmSoundOption.CUSTOM_URI -> soundUri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            AlarmSoundOption.DEFAULT_ALARM -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            AlarmSoundOption.RINGTONE -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            AlarmSoundOption.NOTIFICATION -> RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }
        return candidate
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
    }

    fun buildRingtonePickerIntent(
        existingUri: String?,
        title: String = "انتخاب صدای زنگ هشدار تک۱"
    ): android.content.Intent {
        return android.content.Intent(RingtoneManager.ACTION_RINGTONE_PICKER).apply {
            putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALL)
            putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, title)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
            putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
            val parsed = existingUri?.takeIf { it.isNotBlank() }?.let { runCatching { Uri.parse(it) }.getOrNull() }
            putExtra(
                RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                parsed ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            )
        }
    }
}
