package com.example.domain.support

import com.example.BuildConfig

class SupabaseConfig(
    private val rawUrl: String = BuildConfig.SUPABASE_URL,
    private val rawPublishableKey: String = BuildConfig.SUPABASE_PUBLISHABLE_KEY
) {
    fun cleanUrl(): String? {
        val trimmed = rawUrl.trim().trimEnd('/')
        if (trimmed.isBlank() || trimmed.equals("unconfigured", ignoreCase = true)) {
            return null
        }
        return if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) {
            trimmed
        } else {
            null
        }
    }

    fun cleanPublishableKey(): String? {
        val trimmed = rawPublishableKey.trim()
        if (trimmed.isBlank() || trimmed.equals("unconfigured", ignoreCase = true)) {
            return null
        }
        return trimmed
    }

    fun isConfigured(): Boolean = cleanUrl() != null && cleanPublishableKey() != null

    fun edgeFunctionUrl(functionName: String): String? {
        val base = cleanUrl() ?: return null
        if (cleanPublishableKey() == null) return null
        return "$base/functions/v1/${functionName.trimStart('/')}"
    }

    fun realtimeWebSocketUrl(): String? {
        val base = cleanUrl() ?: return null
        val key = cleanPublishableKey() ?: return null
        val wsBase = when {
            base.startsWith("https://") -> "wss://${base.removePrefix("https://")}"
            base.startsWith("http://") -> "ws://${base.removePrefix("http://")}"
            else -> return null
        }
        return "$wsBase/realtime/v1/websocket?apikey=$key&vsn=1.0.0"
    }
}
