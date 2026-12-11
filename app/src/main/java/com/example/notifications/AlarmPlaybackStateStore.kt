package com.example.notifications

import android.content.Context
import org.json.JSONObject

/**
 * Process-persistent runtime state store for active (ringing) and dismissed alarm instances.
 * Uses synchronous SharedPreferences commits so notification taps, service restarts,
 * and closed-process launches never race or replay an already-stopped alarm.
 */
object AlarmPlaybackStateStore {
    private const val PREFS_NAME = "tak1_alarm_runtime_state"
    private const val KEY_RINGING_MAP = "ringing_alarms_json"
    private const val KEY_DISMISSED_MAP = "dismissed_alarms_json"
    private const val DISMISSED_TTL_MS = 24 * 60 * 60 * 1000L
    private const val MAX_DISMISSED_ENTRIES = 100
    private val lock = Any()

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun markRinging(context: Context, notificationId: Int, triggerInstanceId: String) {
        if (triggerInstanceId.isBlank()) return
        synchronized(lock) {
            val sp = prefs(context)
            val ringing = parseJson(sp.getString(KEY_RINGING_MAP, null))
            ringing.put(notificationId.toString(), triggerInstanceId)
            sp.edit().putString(KEY_RINGING_MAP, ringing.toString()).commit()
        }
    }

    fun markDismissed(context: Context, notificationId: Int, triggerInstanceId: String?) {
        synchronized(lock) {
            val sp = prefs(context)
            val now = System.currentTimeMillis()
            val ringing = parseJson(sp.getString(KEY_RINGING_MAP, null))
            val storedInstance = ringing.optString(notificationId.toString(), "")
            ringing.remove(notificationId.toString())

            val dismissed = pruneDismissed(parseJson(sp.getString(KEY_DISMISSED_MAP, null)), now)
            if (!triggerInstanceId.isNullOrBlank()) {
                dismissed.put(triggerInstanceId, now)
            }
            if (storedInstance.isNotBlank()) {
                dismissed.put(storedInstance, now)
            }

            sp.edit()
                .putString(KEY_RINGING_MAP, ringing.toString())
                .putString(KEY_DISMISSED_MAP, dismissed.toString())
                .commit()
        }
    }

    fun isDismissed(context: Context, triggerInstanceId: String?): Boolean {
        if (triggerInstanceId.isNullOrBlank()) return false
        synchronized(lock) {
            val sp = prefs(context)
            val dismissed = parseJson(sp.getString(KEY_DISMISSED_MAP, null))
            if (!dismissed.has(triggerInstanceId)) return false
            val ts = dismissed.optLong(triggerInstanceId, 0L)
            return System.currentTimeMillis() - ts <= DISMISSED_TTL_MS
        }
    }

    fun getRingingTriggerInstanceId(context: Context, notificationId: Int): String? {
        synchronized(lock) {
            val sp = prefs(context)
            val ringing = parseJson(sp.getString(KEY_RINGING_MAP, null))
            return ringing.optString(notificationId.toString(), "").takeIf { it.isNotBlank() }
        }
    }

    fun hasOtherRingingAlarms(context: Context, excludingNotificationId: Int): Boolean {
        synchronized(lock) {
            val sp = prefs(context)
            val ringing = parseJson(sp.getString(KEY_RINGING_MAP, null))
            val keys = ringing.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                if (k != excludingNotificationId.toString() && ringing.optString(k).isNotBlank()) {
                    return true
                }
            }
            return false
        }
    }

    fun clearAllForTesting(context: Context) {
        synchronized(lock) {
            prefs(context).edit().clear().commit()
        }
    }

    private fun parseJson(raw: String?): JSONObject {
        if (raw.isNullOrBlank()) return JSONObject()
        return runCatching { JSONObject(raw) }.getOrElse { JSONObject() }
    }

    private fun pruneDismissed(json: JSONObject, now: Long): JSONObject {
        val entries = mutableListOf<Pair<String, Long>>()
        val keys = json.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val ts = json.optLong(k, 0L)
            if (now - ts <= DISMISSED_TTL_MS) {
                entries.add(k to ts)
            }
        }
        val sorted = entries.sortedByDescending { it.second }.take(MAX_DISMISSED_ENTRIES)
        return JSONObject().apply {
            sorted.forEach { (k, ts) -> put(k, ts) }
        }
    }
}
