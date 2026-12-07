package com.example.domain.support

import com.example.domain.assistant.SecretRedactor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class SupabaseSupportGateway(
    private val config: SupabaseConfig = SupabaseConfig(),
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()
) : SupportMessagingGateway {

    private val authMutex = Mutex()

    @Volatile
    private var cachedSessionToken: String? = null

    @Volatile
    private var cachedSessionExpiresAtMs: Long = 0L

    @Volatile
    private var cachedRealtimeJwt: String? = null

    override fun inspectBackendStatus(): SupportBackendStatus =
        if (config.isConfigured()) SupportBackendStatus.CONNECTED else SupportBackendStatus.NO_BACKEND_CONFIGURED

    override fun currentRealtimeJwt(): String? = cachedRealtimeJwt

    override suspend fun createConversationAndSend(
        fullName: String,
        contactPhone: String,
        initialMessage: String,
        clientMessageId: String
    ): SupportSendOutcome = createConversationAndSend(
        fullName = fullName,
        contactPhone = contactPhone,
        initialMessage = initialMessage,
        clientMessageId = clientMessageId,
        identity = null,
        clientCreationKey = clientMessageId
    )

    override suspend fun createConversationAndSend(
        fullName: String,
        contactPhone: String,
        initialMessage: String,
        clientMessageId: String,
        identity: SupportCustomerIdentity?,
        clientCreationKey: String
    ): SupportSendOutcome {
        val fnUrl = config.edgeFunctionUrl("support-session")
        val apiKey = config.cleanPublishableKey()
        if (fnUrl == null || apiKey == null) {
            return SupportSendOutcome.BackendNotConfigured(
                "سرور پشتیبانی آنلاین پیکربندی نشده است؛ گفتگوی شما به‌صورت امن روی دستگاه ذخیره شد."
            )
        }
        val customer = identity ?: return SupportSendOutcome.Failure(
            "شناسه جلسه پشتیبانی در دسترس نیست."
        )

        return withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().apply {
                    put("action", "start")
                    put("customerId", customer.customerId)
                    put("customerSecret", customer.customerSecret)
                    put("clientCreationKey", clientCreationKey)
                    put("fullName", fullName)
                    put("contactPhone", contactPhone)
                    put("shortProblem", initialMessage)
                    put("clientMessageId", clientMessageId)
                }
                val req = Request.Builder()
                    .url(fnUrl)
                    .addHeader("apikey", apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        SupportSendOutcome.Failure(parseErrorMessage(raw, res.code))
                    } else {
                        val json = JSONObject(raw)
                        cacheTokens(json)
                        val convJson = json.optJSONObject("conversation")
                        val remoteConvId = convJson?.optString("id")?.ifBlank { null }
                        val convStatus = convJson?.optString("status")?.ifBlank { null }
                        val msgs = json.optJSONArray("messages")
                        val firstMsg = msgs?.optJSONObject(0)
                        val remoteMsgId = firstMsg?.optString("id")?.ifBlank { null }
                        val deliveredAt = SupportTimestampParser.parseIsoToMillis(firstMsg?.optString("delivered_at"))
                        val readAt = SupportTimestampParser.parseIsoToMillis(firstMsg?.optString("read_at"))

                        SupportSendOutcome.Delivered(
                            remoteTicketId = remoteConvId,
                            remoteMessageId = remoteMsgId,
                            conversationStatus = convStatus,
                            deliveredAt = deliveredAt ?: System.currentTimeMillis(),
                            readAt = readAt,
                            realtimeJwt = cachedRealtimeJwt
                        )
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
    ): SupportSendOutcome = sendFollowUpMessage(
        remoteTicketId = remoteTicketId,
        messageText = messageText,
        clientMessageId = clientMessageId,
        identity = null
    )

    override suspend fun sendFollowUpMessage(
        remoteTicketId: String?,
        messageText: String,
        clientMessageId: String,
        identity: SupportCustomerIdentity?
    ): SupportSendOutcome {
        val fnUrl = config.edgeFunctionUrl("support-messages")
        val apiKey = config.cleanPublishableKey()
        if (fnUrl == null || apiKey == null) {
            return SupportSendOutcome.BackendNotConfigured(
                "سرور پشتیبانی آنلاین پیکربندی نشده است؛ پیام شما روی دستگاه ذخیره شد."
            )
        }
        val convId = remoteTicketId?.trim().takeIf { !it.isNullOrBlank() }
            ?: return SupportSendOutcome.Failure("شناسه گفتگوی سرور هنوز ثبت نشده است.")
        val customer = identity ?: return SupportSendOutcome.Failure(
            "شناسه جلسه پشتیبانی در دسترس نیست."
        )

        return withContext(Dispatchers.IO) {
            var token = ensureSessionToken(customer, convId)
                ?: return@withContext SupportSendOutcome.Failure("امکان دریافت توکن جلسه پشتیبانی وجود ندارد.")

            repeat(2) { attempt ->
                val result = runCatching {
                    val payload = JSONObject().apply {
                        put("action", "send")
                        put("conversationId", convId)
                        put("messageText", messageText)
                        put("clientMessageId", clientMessageId)
                    }
                    val req = Request.Builder()
                        .url(fnUrl)
                        .addHeader("apikey", apiKey)
                        .addHeader("Authorization", "Bearer $token")
                        .addHeader("Content-Type", "application/json")
                        .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                        .build()

                    httpClient.newCall(req).execute().use { res ->
                        val raw = res.body?.string().orEmpty()
                        when {
                            res.code == 401 && attempt == 0 -> null
                            res.code == 409 -> SupportSendOutcome.ConversationClosed(
                                parseErrorMessage(raw, res.code)
                            )
                            !res.isSuccessful -> SupportSendOutcome.Failure(
                                parseErrorMessage(raw, res.code)
                            )
                            else -> {
                                val msgObj = JSONObject(raw).optJSONObject("message")
                                SupportSendOutcome.Delivered(
                                    remoteTicketId = convId,
                                    remoteMessageId = msgObj?.optString("id")?.ifBlank { null },
                                    deliveredAt = SupportTimestampParser.parseIsoToMillis(
                                        msgObj?.optString("delivered_at")
                                    ) ?: System.currentTimeMillis(),
                                    readAt = SupportTimestampParser.parseIsoToMillis(msgObj?.optString("read_at")),
                                    realtimeJwt = cachedRealtimeJwt
                                )
                            }
                        }
                    }
                }.getOrElse { err ->
                    SupportSendOutcome.Failure(
                        "خطا در ارتباط با سرور پشتیبانی: ${SecretRedactor.redact(err.localizedMessage ?: "خطای شبکه")}"
                    )
                }

                if (result != null) return@withContext result
                invalidateSessionToken()
                token = ensureSessionToken(customer, convId)
                    ?: return@withContext SupportSendOutcome.Failure("نشست پشتیبانی منقضی شد؛ لطفاً دوباره تلاش کنید.")
            }

            SupportSendOutcome.Failure("خطا در احراز هویت نشست پشتیبانی.")
        }
    }

    override suspend fun fetchReplies(
        remoteTicketId: String,
        sinceTimestamp: Long
    ): SupportFetchRepliesOutcome = SupportFetchRepliesOutcome.NotConfigured

    override suspend fun fetchReplies(
        remoteTicketId: String,
        sinceTimestamp: Long,
        identity: SupportCustomerIdentity?
    ): SupportFetchRepliesOutcome {
        val fnUrl = config.edgeFunctionUrl("support-messages")
        val apiKey = config.cleanPublishableKey()
        if (fnUrl == null || apiKey == null) return SupportFetchRepliesOutcome.NotConfigured
        val convId = remoteTicketId.trim()
        if (convId.isEmpty()) return SupportFetchRepliesOutcome.Success(emptyList())
        val customer = identity ?: return SupportFetchRepliesOutcome.Failure("شناسه مشتری موجود نیست.")

        return withContext(Dispatchers.IO) {
            val token = ensureSessionToken(customer, convId)
                ?: return@withContext SupportFetchRepliesOutcome.Failure("عدم دسترسی به نشست پشتیبانی.")

            runCatching {
                val querySince = if (sinceTimestamp > 0L) {
                    val safeSince = (sinceTimestamp - 60_000L).coerceAtLeast(0L)
                    "&since=${SupportTimestampParser.formatMillisToIso(safeSince)}"
                } else {
                    ""
                }
                val req = Request.Builder()
                    .url("$fnUrl?conversationId=$convId$querySince")
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer $token")
                    .get()
                    .build()

                httpClient.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        if (res.code == 401) invalidateSessionToken()
                        SupportFetchRepliesOutcome.Failure(parseErrorMessage(raw, res.code))
                    } else {
                        val root = JSONObject(raw)
                        val conv = root.optJSONObject("conversation")
                        val status = conv?.optString("status")?.ifBlank { null }
                        val closedAt = SupportTimestampParser.parseIsoToMillis(conv?.optString("closed_at"))
                        val arr = root.optJSONArray("messages") ?: JSONArray()
                        val synced = parseMessages(arr, convId)
                        val replies = synced
                            .filter { it.senderType == "admin" }
                            .map {
                                SupportRemoteReply(
                                    remoteMessageId = it.remoteMessageId,
                                    text = it.text,
                                    timestamp = it.timestamp,
                                    deliveredAt = it.deliveredAt,
                                    readAt = it.readAt
                                )
                            }
                        SupportFetchRepliesOutcome.Success(
                            replies = replies,
                            conversationStatus = status,
                            closedAt = closedAt,
                            syncedMessages = synced,
                            realtimeJwt = cachedRealtimeJwt
                        )
                    }
                }
            }.getOrElse { err ->
                SupportFetchRepliesOutcome.Failure(
                    "خطا در دریافت پیام‌ها از سرور: ${SecretRedactor.redact(err.localizedMessage ?: "خطای شبکه")}"
                )
            }
        }
    }

    override suspend fun refreshCustomerSession(
        identity: SupportCustomerIdentity,
        activeRemoteConversationId: String?
    ): SupportSessionRefreshOutcome {
        val fnUrl = config.edgeFunctionUrl("support-session")
        val apiKey = config.cleanPublishableKey()
        if (fnUrl == null || apiKey == null) return SupportSessionRefreshOutcome.NotConfigured

        return withContext(Dispatchers.IO) {
            runCatching {
                val payload = JSONObject().apply {
                    put("action", "refresh")
                    put("customerId", identity.customerId)
                    put("customerSecret", identity.customerSecret)
                    if (!activeRemoteConversationId.isNullOrBlank()) {
                        put("conversationId", activeRemoteConversationId)
                    }
                }
                val req = Request.Builder()
                    .url(fnUrl)
                    .addHeader("apikey", apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()

                httpClient.newCall(req).execute().use { res ->
                    val raw = res.body?.string().orEmpty()
                    if (!res.isSuccessful) {
                        SupportSessionRefreshOutcome.Failure(parseErrorMessage(raw, res.code))
                    } else {
                        val root = JSONObject(raw)
                        cacheTokens(root)
                        val convArr = root.optJSONArray("conversations") ?: JSONArray()
                        val conversations = buildList {
                            for (i in 0 until convArr.length()) {
                                val c = convArr.optJSONObject(i) ?: continue
                                val id = c.optString("id", "").trim()
                                if (id.isEmpty()) continue
                                add(
                                    SupportRemoteConversation(
                                        remoteId = id,
                                        customerId = c.optString("customer_id", identity.customerId),
                                        fullName = c.optString("customer_name", ""),
                                        contactPhone = c.optString("customer_phone", ""),
                                        initialProblem = c.optString("initial_problem", ""),
                                        status = c.optString("status", "new"),
                                        createdAt = SupportTimestampParser.parseIsoToMillis(c.optString("created_at"))
                                            ?: System.currentTimeMillis(),
                                        updatedAt = SupportTimestampParser.parseIsoToMillis(c.optString("updated_at"))
                                            ?: System.currentTimeMillis(),
                                        closedAt = SupportTimestampParser.parseIsoToMillis(c.optString("closed_at"))
                                    )
                                )
                            }
                        }
                        val msgArr = root.optJSONArray("messages") ?: JSONArray()
                        val messages = parseMessages(msgArr, activeRemoteConversationId.orEmpty())
                        SupportSessionRefreshOutcome.Success(
                            conversations = conversations,
                            messages = messages,
                            realtimeJwt = cachedRealtimeJwt
                        )
                    }
                }
            }.getOrElse { err ->
                SupportSessionRefreshOutcome.Failure(
                    "خطا در همگام‌سازی جلسه پشتیبانی: ${SecretRedactor.redact(err.localizedMessage ?: "خطای شبکه")}"
                )
            }
        }
    }

    override suspend fun markRepliesAsRead(
        remoteConversationId: String,
        identity: SupportCustomerIdentity
    ): Boolean {
        val fnUrl = config.edgeFunctionUrl("support-messages") ?: return false
        val apiKey = config.cleanPublishableKey() ?: return false
        val convId = remoteConversationId.trim()
        if (convId.isEmpty()) return false

        return withContext(Dispatchers.IO) {
            val token = ensureSessionToken(identity, convId) ?: return@withContext false
            runCatching {
                val payload = JSONObject().apply {
                    put("action", "mark_read")
                    put("conversationId", convId)
                }
                val req = Request.Builder()
                    .url(fnUrl)
                    .addHeader("apikey", apiKey)
                    .addHeader("Authorization", "Bearer $token")
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                httpClient.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
        }
    }

    private suspend fun ensureSessionToken(
        identity: SupportCustomerIdentity,
        conversationId: String?
    ): String? {
        val now = System.currentTimeMillis()
        val current = cachedSessionToken
        if (!current.isNullOrBlank() && cachedSessionExpiresAtMs > now + 30_000L) {
            return current
        }

        return authMutex.withLock {
            val recheck = cachedSessionToken
            if (!recheck.isNullOrBlank() && cachedSessionExpiresAtMs > System.currentTimeMillis() + 30_000L) {
                return@withLock recheck
            }
            val fnUrl = config.edgeFunctionUrl("support-session") ?: return@withLock null
            val apiKey = config.cleanPublishableKey() ?: return@withLock null

            runCatching {
                val payload = JSONObject().apply {
                    put("action", "refresh")
                    put("customerId", identity.customerId)
                    put("customerSecret", identity.customerSecret)
                    if (!conversationId.isNullOrBlank()) {
                        put("conversationId", conversationId)
                    }
                }
                val req = Request.Builder()
                    .url(fnUrl)
                    .addHeader("apikey", apiKey)
                    .addHeader("Content-Type", "application/json")
                    .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
                    .build()
                httpClient.newCall(req).execute().use { res ->
                    if (!res.isSuccessful) return@withLock null
                    val raw = res.body?.string().orEmpty()
                    val json = JSONObject(raw)
                    cacheTokens(json)
                    cachedSessionToken
                }
            }.getOrNull()
        }
    }

    private fun cacheTokens(json: JSONObject) {
        val session = json.optString("sessionToken", "").ifBlank { null }
        val realtime = json.optString("realtimeJwt", "").ifBlank { null }
        val expiresIn = json.optLong("expiresInSeconds", 3600L)
        if (session != null) {
            cachedSessionToken = session
            cachedSessionExpiresAtMs = System.currentTimeMillis() + (expiresIn * 1000L)
        }
        if (realtime != null) {
            cachedRealtimeJwt = realtime
        }
    }

    private fun invalidateSessionToken() {
        cachedSessionToken = null
        cachedSessionExpiresAtMs = 0L
    }

    private fun parseMessages(arr: JSONArray, fallbackConversationId: String): List<SupportRemoteMessage> =
        buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val id = item.optString("id", "").trim()
                val text = item.optString("message_text", "").trim()
                if (id.isEmpty() || text.isEmpty()) continue
                val convId = item.optString("conversation_id", fallbackConversationId).trim()
                val senderType = item.optString("sender_type", "admin").trim()
                val clientMsgId = item.optString("client_message_id", "").ifBlank { id }
                val createdAt = SupportTimestampParser.parseIsoToMillis(item.optString("created_at"))
                    ?: System.currentTimeMillis()
                val deliveredAt = SupportTimestampParser.parseIsoToMillis(item.optString("delivered_at"))
                val readAt = SupportTimestampParser.parseIsoToMillis(item.optString("read_at"))

                add(
                    SupportRemoteMessage(
                        remoteMessageId = id,
                        conversationId = convId,
                        senderType = senderType,
                        clientMessageId = clientMsgId,
                        text = text,
                        timestamp = createdAt,
                        deliveredAt = deliveredAt,
                        readAt = readAt
                    )
                )
            }
        }

    private fun parseErrorMessage(raw: String, code: Int): String {
        val serverMsg = runCatching {
            JSONObject(raw).optString("error").trim()
        }.getOrNull().orEmpty()
        return if (serverMsg.isNotEmpty()) {
            SecretRedactor.redact(serverMsg)
        } else {
            "ارسال به سرور پشتیبانی با خطای HTTP $code مواجه شد."
        }
    }

    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
    }
}
