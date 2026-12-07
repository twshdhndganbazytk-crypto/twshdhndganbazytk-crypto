package com.example.domain.support

import com.example.BuildConfig
import com.example.domain.assistant.SecretRedactor
import com.example.utilities.PersianTextUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.TimeUnit

enum class SupportDeliveryStatus(
    val code: String,
    val persianLabel: String
) {
    LOCAL_SAVED("LOCAL_SAVED", "ذخیره محلی روی دستگاه"),
    PENDING_DELIVERY("PENDING_DELIVERY", "در انتظار ارسال به سرور"),
    SENT("SENT", "ارسال‌شده به پشتیبانی"),
    DELIVERED("DELIVERED", "تحویل‌شده به سرور"),
    READ("READ", "خوانده‌شده توسط پشتیبانی"),
    FAILED("FAILED", "خطا در ارسال");

    companion object {
        fun fromCode(code: String?): SupportDeliveryStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: LOCAL_SAVED
    }
}

enum class SupportConversationStatus(
    val code: String,
    val persianLabel: String
) {
    NEW("new", "جدید"),
    IN_PROGRESS("in_progress", "در حال بررسی"),
    WAITING_FOR_CUSTOMER("waiting_for_customer", "در انتظار پاسخ شما"),
    ANSWERED("answered", "پاسخ داده‌شده"),
    CLOSED("closed", "بسته‌شده"),
    LOCAL_ONLY("local_only", "ذخیره محلی");

    val isClosed: Boolean
        get() = this == CLOSED

    companion object {
        fun fromCode(code: String?): SupportConversationStatus {
            val normalized = code?.trim()?.lowercase(Locale.US).orEmpty()
            return when (normalized) {
                "new", "connected" -> NEW
                "in_progress" -> IN_PROGRESS
                "waiting_for_customer" -> WAITING_FOR_CUSTOMER
                "answered" -> ANSWERED
                "closed" -> CLOSED
                else -> LOCAL_ONLY
            }
        }
    }
}

enum class SupportRealtimeState(
    val persianLabel: String
) {
    UNCONFIGURED("ذخیره محلی"),
    OFFLINE("آفلاین"),
    CONNECTING("در حال اتصال زنده..."),
    CONNECTED("متصل · همگام‌سازی زنده"),
    RECONNECTING("در حال اتصال مجدد..."),
    DISCONNECTED("اتصال زنده برقرار نیست")
}

enum class SupportBackendStatus(
    val code: String,
    val persianLabel: String
) {
    NO_BACKEND_CONFIGURED("NO_BACKEND_CONFIGURED", "ذخیره محلی · سرور پشتیبانی پیکربندی نشده"),
    CONNECTED("CONNECTED", "متصل به سرویس پشتیبانی"),
    UNAVAILABLE("UNAVAILABLE", "سرور پشتیبانی در دسترس نیست");

    companion object {
        fun fromCode(code: String?): SupportBackendStatus =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: NO_BACKEND_CONFIGURED
    }
}

data class SupportCustomerIdentity(
    val customerId: String,
    val customerSecret: String
)

data class SupportRemoteReply(
    val remoteMessageId: String,
    val text: String,
    val timestamp: Long,
    val deliveredAt: Long? = null,
    val readAt: Long? = null
)

data class SupportRemoteConversation(
    val remoteId: String,
    val customerId: String,
    val fullName: String,
    val contactPhone: String,
    val initialProblem: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long,
    val closedAt: Long?
)

data class SupportRemoteMessage(
    val remoteMessageId: String,
    val conversationId: String,
    val senderType: String,
    val clientMessageId: String,
    val text: String,
    val timestamp: Long,
    val deliveredAt: Long? = null,
    val readAt: Long? = null
)

sealed interface SupportSendOutcome {
    data class Delivered(
        val remoteTicketId: String? = null,
        val remoteMessageId: String? = null,
        val conversationStatus: String? = null,
        val deliveredAt: Long? = null,
        val readAt: Long? = null,
        val realtimeJwt: String? = null
    ) : SupportSendOutcome

    data class BackendNotConfigured(val infoMessage: String) : SupportSendOutcome
    data class ConversationClosed(val infoMessage: String) : SupportSendOutcome
    data class Failure(val errorMessage: String) : SupportSendOutcome
}

sealed interface SupportFetchRepliesOutcome {
    data class Success(
        val replies: List<SupportRemoteReply>,
        val conversationStatus: String? = null,
        val closedAt: Long? = null,
        val syncedMessages: List<SupportRemoteMessage> = emptyList(),
        val realtimeJwt: String? = null
    ) : SupportFetchRepliesOutcome

    data object NotConfigured : SupportFetchRepliesOutcome
    data class Failure(val errorMessage: String) : SupportFetchRepliesOutcome
}

sealed interface SupportSessionRefreshOutcome {
    data class Success(
        val conversations: List<SupportRemoteConversation>,
        val messages: List<SupportRemoteMessage>,
        val realtimeJwt: String? = null
    ) : SupportSessionRefreshOutcome

    data object NotConfigured : SupportSessionRefreshOutcome
    data class Failure(val errorMessage: String) : SupportSessionRefreshOutcome
}

interface SupportMessagingGateway {
    fun inspectBackendStatus(): SupportBackendStatus

    suspend fun createConversationAndSend(
        fullName: String,
        contactPhone: String,
        initialMessage: String,
        clientMessageId: String
    ): SupportSendOutcome

    suspend fun createConversationAndSend(
        fullName: String,
        contactPhone: String,
        initialMessage: String,
        clientMessageId: String,
        identity: SupportCustomerIdentity?,
        clientCreationKey: String
    ): SupportSendOutcome = createConversationAndSend(
        fullName = fullName,
        contactPhone = contactPhone,
        initialMessage = initialMessage,
        clientMessageId = clientMessageId
    )

    suspend fun sendFollowUpMessage(
        remoteTicketId: String?,
        messageText: String,
        clientMessageId: String
    ): SupportSendOutcome

    suspend fun sendFollowUpMessage(
        remoteTicketId: String?,
        messageText: String,
        clientMessageId: String,
        identity: SupportCustomerIdentity?
    ): SupportSendOutcome = sendFollowUpMessage(
        remoteTicketId = remoteTicketId,
        messageText = messageText,
        clientMessageId = clientMessageId
    )

    suspend fun fetchReplies(
        remoteTicketId: String,
        sinceTimestamp: Long
    ): SupportFetchRepliesOutcome

    suspend fun fetchReplies(
        remoteTicketId: String,
        sinceTimestamp: Long,
        identity: SupportCustomerIdentity?
    ): SupportFetchRepliesOutcome = fetchReplies(
        remoteTicketId = remoteTicketId,
        sinceTimestamp = sinceTimestamp
    )

    suspend fun refreshCustomerSession(
        identity: SupportCustomerIdentity,
        activeRemoteConversationId: String? = null
    ): SupportSessionRefreshOutcome = SupportSessionRefreshOutcome.NotConfigured

    suspend fun markRepliesAsRead(
        remoteConversationId: String,
        identity: SupportCustomerIdentity
    ): Boolean = false

    fun currentRealtimeJwt(): String? = null
}

object SupportTimestampParser {
    private val patterns = listOf(
        "yyyy-MM-dd'T'HH:mm:ss.SSS'Z'",
        "yyyy-MM-dd'T'HH:mm:ss'Z'",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ssXXX"
    )

    fun parseIsoToMillis(raw: String?): Long? {
        val clean = raw?.trim().orEmpty()
        if (clean.isEmpty() || clean.equals("null", ignoreCase = true)) return null
        val normalized = clean
            .replace(Regex("\\.(\\d{3})\\d+"), ".$1")
            .replace("+00:00", "Z")
        for (pattern in patterns) {
            val parsed = runCatching {
                SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                }.parse(normalized)?.time
            }.getOrNull()
            if (parsed != null) return parsed
        }
        return null
    }

    fun formatMillisToIso(millis: Long): String {
        return SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(java.util.Date(millis))
    }
}

object SupportInputValidator {
    const val MAX_NAME_LENGTH = 80
    const val MAX_PROBLEM_LENGTH = 240
    const val MAX_CHAT_MESSAGE_LENGTH = 1000

    data class PhoneValidation(
        val isValid: Boolean,
        val normalizedPhone: String = "",
        val errorMessage: String? = null
    )

    data class FormValidation(
        val isValid: Boolean,
        val normalizedName: String = "",
        val normalizedPhone: String = "",
        val normalizedProblem: String = "",
        val nameError: String? = null,
        val phoneError: String? = null,
        val problemError: String? = null
    )

    fun normalizeDigits(input: String): String =
        PersianTextUtils.toEnglishDigits(input)

    fun validatePhone(rawPhone: String): PhoneValidation {
        val english = normalizeDigits(rawPhone).trim()
        if (english.isEmpty()) {
            return PhoneValidation(
                isValid = false,
                errorMessage = "لطفاً شماره تماس خود را وارد کنید."
            )
        }
        val stripped = english
            .replace(" ", "")
            .replace("-", "")
            .replace("(", "")
            .replace(")", "")
            .let { if (it.startsWith("0098")) "+98${it.removePrefix("0098")}" else it }

        val validPattern = Regex("^(09\\d{9}|\\+989\\d{9}|989\\d{9}|0[1-8]\\d{9}|\\+[1-9]\\d{8,14})$")
        if (!validPattern.matches(stripped)) {
            return PhoneValidation(
                isValid = false,
                errorMessage = "شماره تماس معتبر نیست (نمونه معتبر: ۰۹۱۲۳۴۵۶۷۸۹)."
            )
        }
        val digitsOnly = stripped.removePrefix("+")
        if (digitsOnly.toSet().size <= 1) {
            return PhoneValidation(
                isValid = false,
                errorMessage = "شماره تماس واردشده معتبر به نظر نمی‌رسد."
            )
        }
        return PhoneValidation(
            isValid = true,
            normalizedPhone = stripped
        )
    }

    fun validateStartForm(
        fullName: String,
        contactPhone: String,
        shortProblem: String
    ): FormValidation {
        val cleanName = fullName.trim()
        val nameError = when {
            cleanName.isEmpty() -> "نام و نام خانوادگی الزامی است."
            cleanName.length < 2 -> "نام و نام خانوادگی باید حداقل ۲ کاراکتر باشد."
            cleanName.length > MAX_NAME_LENGTH -> "حداکثر طول نام و نام خانوادگی $MAX_NAME_LENGTH کاراکتر است."
            else -> null
        }

        val phoneResult = validatePhone(contactPhone)
        val cleanProblem = shortProblem.trim()
        val problemError = when {
            cleanProblem.isEmpty() -> "لطفاً شرح کوتاه مشکل را بنویسید."
            cleanProblem.length < 5 -> "شرح مشکل بسیار کوتاه است (حداقل ۵ کاراکتر بنویسید)."
            cleanProblem.length > MAX_PROBLEM_LENGTH ->
                "شرح کوتاه مشکل نباید بیش از $MAX_PROBLEM_LENGTH کاراکتر باشد."
            else -> null
        }

        return FormValidation(
            isValid = nameError == null && phoneResult.isValid && problemError == null,
            normalizedName = cleanName,
            normalizedPhone = phoneResult.normalizedPhone,
            normalizedProblem = cleanProblem,
            nameError = nameError,
            phoneError = phoneResult.errorMessage,
            problemError = problemError
        )
    }

    fun maskPhoneForDisplay(phone: String, usePersianDigits: Boolean = true): String {
        val clean = normalizeDigits(phone).trim()
        if (clean.length <= 4) return "****"
        val prefix = clean.take(4)
        val suffix = clean.takeLast(2)
        val masked = "$prefix*****$suffix"
        return PersianTextUtils.toPersianDigits(masked, usePersianDigits)
    }
}

class HttpSupportMessagingGateway(
    private val backendBaseUrl: String = BuildConfig.TAK1_BACKEND_URL,
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .build()
) : SupportMessagingGateway {

    private fun cleanConfiguredBaseUrl(): String? {
        val trimmed = backendBaseUrl.trim().trimEnd('/')
        if (trimmed.isBlank() || trimmed.equals("unconfigured", ignoreCase = true)) {
            return null
        }
        return if (trimmed.startsWith("https://") || trimmed.startsWith("http://")) trimmed else null
    }

    override fun inspectBackendStatus(): SupportBackendStatus =
        if (cleanConfiguredBaseUrl() != null) {
            SupportBackendStatus.CONNECTED
        } else {
            SupportBackendStatus.NO_BACKEND_CONFIGURED
        }

    override suspend fun createConversationAndSend(
        fullName: String,
        contactPhone: String,
        initialMessage: String,
        clientMessageId: String
    ): SupportSendOutcome {
        val baseUrl = cleanConfiguredBaseUrl()
            ?: return SupportSendOutcome.BackendNotConfigured(
                "سرور پشتیبانی آنلاین پیکربندی نشده است؛ گفتگوی شما به‌صورت امن روی دستگاه ذخیره شد."
            )

        return withContext(Dispatchers.IO) {
            runCatching {
                val json = JSONObject().apply {
                    put("fullName", fullName)
                    put("contactPhone", contactPhone)
                    put("initialMessage", initialMessage)
                    put("clientMessageId", clientMessageId)
                }
                val request = Request.Builder()
                    .url("$baseUrl/v1/support/conversations")
                    .post(json.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        SupportSendOutcome.Failure(
                            "ارسال به سرور پشتیبانی با خطای HTTP ${response.code} مواجه شد."
                        )
                    } else {
                        val ticketId = runCatching {
                            JSONObject(rawBody).optString("ticketId").ifBlank { null }
                        }.getOrNull()
                        SupportSendOutcome.Delivered(remoteTicketId = ticketId)
                    }
                }
            }.getOrElse { err ->
                SupportSendOutcome.Failure(
                    "عدم موفقیت در ارسال به سرور پشتیبانی: ${SecretRedactor.redact(err.localizedMessage ?: "خطای شبکه")}"
                )
            }
        }
    }

    override suspend fun sendFollowUpMessage(
        remoteTicketId: String?,
        messageText: String,
        clientMessageId: String
    ): SupportSendOutcome {
        val baseUrl = cleanConfiguredBaseUrl()
            ?: return SupportSendOutcome.BackendNotConfigured(
                "سرور پشتیبانی آنلاین پیکربندی نشده است؛ پیام شما روی دستگاه ذخیره شد."
            )
        val ticket = remoteTicketId?.trim().takeIf { !it.isNullOrBlank() }
            ?: return SupportSendOutcome.Failure("شناسه تیکت سرور برای این گفتگو هنوز ثبت نشده است.")

        return withContext(Dispatchers.IO) {
            runCatching {
                val json = JSONObject().apply {
                    put("text", messageText)
                    put("clientMessageId", clientMessageId)
                }
                val request = Request.Builder()
                    .url("$baseUrl/v1/support/conversations/$ticket/messages")
                    .post(json.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        SupportSendOutcome.Failure(
                            "ارسال پیام به پشتیبانی با خطای HTTP ${response.code} مواجه شد."
                        )
                    } else {
                        SupportSendOutcome.Delivered(remoteTicketId = ticket)
                    }
                }
            }.getOrElse { err ->
                SupportSendOutcome.Failure(
                    "خطا در ارتباط با سرور پشتیبانی: ${SecretRedactor.redact(err.localizedMessage ?: "خطای شبکه")}"
                )
            }
        }
    }

    override suspend fun fetchReplies(
        remoteTicketId: String,
        sinceTimestamp: Long
    ): SupportFetchRepliesOutcome {
        val baseUrl = cleanConfiguredBaseUrl() ?: return SupportFetchRepliesOutcome.NotConfigured
        if (remoteTicketId.isBlank()) return SupportFetchRepliesOutcome.Success(emptyList())

        return withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("$baseUrl/v1/support/conversations/${remoteTicketId.trim()}/messages?since=$sinceTimestamp")
                    .get()
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    val rawBody = response.body?.string().orEmpty()
                    if (!response.isSuccessful) {
                        SupportFetchRepliesOutcome.Failure("خطا در دریافت پاسخ پشتیبانی (HTTP ${response.code}).")
                    } else {
                        val root = JSONObject(rawBody)
                        val arr: JSONArray = root.optJSONArray("messages") ?: JSONArray()
                        val replies = buildList {
                            for (i in 0 until arr.length()) {
                                val item = arr.optJSONObject(i) ?: continue
                                val fromUser = item.optBoolean("isFromUser", false)
                                val text = item.optString("text", "").trim()
                                val msgId = item.optString("id", "").trim()
                                val ts = item.optLong("timestamp", System.currentTimeMillis())
                                if (!fromUser && text.isNotEmpty() && msgId.isNotEmpty()) {
                                    add(SupportRemoteReply(remoteMessageId = msgId, text = text, timestamp = ts))
                                }
                            }
                        }
                        SupportFetchRepliesOutcome.Success(replies)
                    }
                }
            }.getOrElse { err ->
                SupportFetchRepliesOutcome.Failure(
                    "خطا در دریافت پاسخ از سرور پشتیبانی: ${SecretRedactor.redact(err.localizedMessage ?: "خطای شبکه")}"
                )
            }
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
