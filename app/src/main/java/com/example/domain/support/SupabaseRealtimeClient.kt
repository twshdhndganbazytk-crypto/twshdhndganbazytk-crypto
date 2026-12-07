package com.example.domain.support

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

sealed interface SupportRealtimeEvent {
    data class MessageUpserted(val message: SupportRemoteMessage) : SupportRealtimeEvent
    data class ConversationUpdated(
        val remoteId: String,
        val status: String,
        val closedAt: Long?,
        val updatedAt: Long
    ) : SupportRealtimeEvent
}

class SupabaseRealtimeClient(
    private val config: SupabaseConfig = SupabaseConfig(),
    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(0, TimeUnit.SECONDS)
        .pingInterval(25, TimeUnit.SECONDS)
        .build()
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val refCounter = AtomicInteger(1)

    private val _connectionState = MutableStateFlow(
        if (config.isConfigured()) SupportRealtimeState.DISCONNECTED else SupportRealtimeState.UNCONFIGURED
    )
    val connectionState: StateFlow<SupportRealtimeState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<SupportRealtimeEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<SupportRealtimeEvent> = _events.asSharedFlow()

    private var webSocket: WebSocket? = null
    private var heartbeatJob: Job? = null
    private var reconnectJob: Job? = null

    @Volatile
    private var activeConversationId: String? = null

    @Volatile
    private var activeRealtimeJwt: String? = null

    @Volatile
    private var activeTopic: String? = null

    @Volatile
    private var reconnectAttempts: Int = 0

    @Volatile
    private var shouldStayConnected: Boolean = false

    fun connect(remoteConversationId: String, realtimeJwt: String?) {
        val cleanConvId = remoteConversationId.trim()
        if (cleanConvId.isEmpty() || !config.isConfigured()) {
            _connectionState.value = if (config.isConfigured()) {
                SupportRealtimeState.DISCONNECTED
            } else {
                SupportRealtimeState.UNCONFIGURED
            }
            return
        }

        val tokenChanged = activeRealtimeJwt != realtimeJwt
        val convChanged = activeConversationId != cleanConvId
        activeConversationId = cleanConvId
        activeRealtimeJwt = realtimeJwt
        shouldStayConnected = true

        if (!convChanged && !tokenChanged &&
            webSocket != null &&
            (_connectionState.value == SupportRealtimeState.CONNECTED ||
                _connectionState.value == SupportRealtimeState.CONNECTING)
        ) {
            return
        }

        openSocket()
    }

    fun notifyNetworkOffline() {
        shouldStayConnected = false
        closeInternal(SupportRealtimeState.OFFLINE)
    }

    fun disconnect() {
        shouldStayConnected = false
        activeConversationId = null
        closeInternal(
            if (config.isConfigured()) SupportRealtimeState.DISCONNECTED else SupportRealtimeState.UNCONFIGURED
        )
    }

    private fun closeInternal(targetState: SupportRealtimeState) {
        reconnectJob?.cancel()
        reconnectJob = null
        heartbeatJob?.cancel()
        heartbeatJob = null
        webSocket?.close(1000, "closed")
        webSocket = null
        activeTopic = null
        _connectionState.value = targetState
    }

    private fun openSocket() {
        val wsUrl = config.realtimeWebSocketUrl() ?: run {
            _connectionState.value = SupportRealtimeState.UNCONFIGURED
            return
        }
        val convId = activeConversationId ?: return

        reconnectJob?.cancel()
        heartbeatJob?.cancel()
        webSocket?.cancel()
        webSocket = null

        _connectionState.value = if (reconnectAttempts > 0) {
            SupportRealtimeState.RECONNECTING
        } else {
            SupportRealtimeState.CONNECTING
        }

        val topic = "realtime:support_conv_$convId"
        activeTopic = topic

        val request = Request.Builder().url(wsUrl).build()
        webSocket = httpClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                reconnectAttempts = 0
                sendJoinFrame(webSocket, topic, convId, activeRealtimeJwt)
                startHeartbeat(webSocket)
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                ingestServerPayload(text)
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                heartbeatJob?.cancel()
                if (shouldStayConnected) {
                    scheduleReconnect()
                } else {
                    _connectionState.value = SupportRealtimeState.DISCONNECTED
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                heartbeatJob?.cancel()
                if (shouldStayConnected) {
                    scheduleReconnect()
                } else {
                    _connectionState.value = SupportRealtimeState.DISCONNECTED
                }
            }
        })
    }

    private fun startHeartbeat(socket: WebSocket) {
        heartbeatJob?.cancel()
        heartbeatJob = scope.launch {
            while (shouldStayConnected) {
                delay(25_000L)
                val frame = JSONObject().apply {
                    put("topic", "phoenix")
                    put("event", "heartbeat")
                    put("payload", JSONObject())
                    put("ref", "hb_${refCounter.getAndIncrement()}")
                }
                socket.send(frame.toString())
            }
        }
    }

    private fun scheduleReconnect() {
        if (!shouldStayConnected || activeConversationId == null) return
        reconnectJob?.cancel()
        val attempt = reconnectAttempts++
        val delayMs = (2_000L shl attempt.coerceAtMost(4)).coerceAtMost(30_000L)
        _connectionState.value = SupportRealtimeState.RECONNECTING
        reconnectJob = scope.launch {
            delay(delayMs)
            if (shouldStayConnected) {
                openSocket()
            }
        }
    }

    private fun sendJoinFrame(
        socket: WebSocket,
        topic: String,
        conversationId: String,
        realtimeJwt: String?
    ) {
        val postgresChanges = JSONArray().apply {
            put(
                JSONObject().apply {
                    put("event", "*")
                    put("schema", "public")
                    put("table", "support_messages")
                    put("filter", "conversation_id=eq.$conversationId")
                }
            )
            put(
                JSONObject().apply {
                    put("event", "UPDATE")
                    put("schema", "public")
                    put("table", "support_conversations")
                    put("filter", "id=eq.$conversationId")
                }
            )
        }
        val configJson = JSONObject().apply {
            put("broadcast", JSONObject().apply { put("self", false) })
            put("presence", JSONObject().apply { put("key", "") })
            put("postgres_changes", postgresChanges)
        }
        val payload = JSONObject().apply {
            put("config", configJson)
            if (!realtimeJwt.isNullOrBlank()) {
                put("access_token", realtimeJwt)
            }
        }
        val joinFrame = JSONObject().apply {
            put("topic", topic)
            put("event", "phx_join")
            put("payload", payload)
            put("ref", "join_${refCounter.getAndIncrement()}")
        }
        socket.send(joinFrame.toString())
    }

    /**
     * Parses Phoenix Realtime server payloads cleanly. Exposed for direct deterministic unit tests.
     */
    fun ingestServerPayload(rawJson: String, targetConversationIdOverride: String? = null) {
        val root = runCatching { JSONObject(rawJson) }.getOrNull() ?: return
        val event = root.optString("event", "")
        val payload = root.optJSONObject("payload") ?: return

        if (event == "phx_reply") {
            val status = payload.optString("status", "")
            val topic = root.optString("topic", "")
            if (topic != "phoenix" && status == "ok") {
                _connectionState.value = SupportRealtimeState.CONNECTED
            } else if (topic != "phoenix" && status == "error") {
                _connectionState.value = SupportRealtimeState.DISCONNECTED
            }
            return
        }

        if (event != "postgres_changes") return

        val dataObj = payload.optJSONObject("data") ?: payload
        val table = dataObj.optString("table", "")
        val record = dataObj.optJSONObject("record") ?: return
        val activeConv = targetConversationIdOverride ?: activeConversationId

        when (table) {
            "support_messages" -> {
                val convId = record.optString("conversation_id", "").trim()
                if (!activeConv.isNullOrBlank() && convId != activeConv) {
                    return
                }
                val id = record.optString("id", "").trim()
                val text = record.optString("message_text", "").trim()
                val senderType = record.optString("sender_type", "").trim()
                val clientMsgId = record.optString("client_message_id", "").ifBlank { id }
                val createdAt = SupportTimestampParser.parseIsoToMillis(record.optString("created_at", ""))
                    ?: System.currentTimeMillis()
                val deliveredAt = SupportTimestampParser.parseIsoToMillis(record.optString("delivered_at", ""))
                val readAt = SupportTimestampParser.parseIsoToMillis(record.optString("read_at", ""))

                if (convId.isNotEmpty() && id.isNotEmpty() && text.isNotEmpty()) {
                    _events.tryEmit(
                        SupportRealtimeEvent.MessageUpserted(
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
                    )
                }
            }

            "support_conversations" -> {
                val id = record.optString("id", "").trim()
                if (!activeConv.isNullOrBlank() && id != activeConv) {
                    return
                }
                val status = record.optString("status", "").trim()
                val closedAt = SupportTimestampParser.parseIsoToMillis(record.optString("closed_at", ""))
                val updatedAt = SupportTimestampParser.parseIsoToMillis(record.optString("updated_at", ""))
                    ?: System.currentTimeMillis()

                if (id.isNotEmpty() && status.isNotEmpty()) {
                    _events.tryEmit(
                        SupportRealtimeEvent.ConversationUpdated(
                            remoteId = id,
                            status = status,
                            closedAt = closedAt,
                            updatedAt = updatedAt
                        )
                    )
                }
            }
        }
    }
}
