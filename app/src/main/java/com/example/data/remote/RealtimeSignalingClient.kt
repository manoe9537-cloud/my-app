package com.example.data.remote

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import java.util.concurrent.TimeUnit

sealed interface SignalingConnectionState {
    data object LocalOnly : SignalingConnectionState
    data object Connecting : SignalingConnectionState
    data object Connected : SignalingConnectionState
    data class Error(val message: String) : SignalingConnectionState
}

data class IncomingSignalEvent(
    val type: String,
    val conversationId: String = "",
    val callId: String = "",
    val payload: String = "",
)

class RealtimeSignalingClient {
    private val client = OkHttpClient.Builder()
        .pingInterval(25, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .build()

    private var webSocket: WebSocket? = null

    private val _connectionState =
        MutableStateFlow<SignalingConnectionState>(SignalingConnectionState.LocalOnly)
    val connectionState: StateFlow<SignalingConnectionState> = _connectionState.asStateFlow()

    private val _events = MutableSharedFlow<IncomingSignalEvent>(extraBufferCapacity = 32)
    val events: SharedFlow<IncomingSignalEvent> = _events.asSharedFlow()

    fun connect(serverBaseUrl: String, userId: String) {
        disconnect()
        val trimmed = serverBaseUrl.trim()
        if (trimmed.isBlank()) {
            _connectionState.value = SignalingConnectionState.LocalOnly
            return
        }
        val wsUrl = when {
            trimmed.startsWith("https://") -> trimmed.replaceFirst("https://", "wss://")
            trimmed.startsWith("http://") -> trimmed.replaceFirst("http://", "ws://")
            trimmed.startsWith("wss://") || trimmed.startsWith("ws://") -> trimmed
            else -> {
                _connectionState.value = SignalingConnectionState.Error("Invalid server URL scheme")
                return
            }
        }.trimEnd('/') + "/ws?uid=$userId"

        _connectionState.value = SignalingConnectionState.Connecting
        val request = Request.Builder().url(wsUrl).build()
        webSocket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) {
                    _connectionState.value = SignalingConnectionState.Connected
                }

                override fun onMessage(webSocket: WebSocket, text: String) {
                    runCatching {
                        val json = JSONObject(text)
                        _events.tryEmit(
                            IncomingSignalEvent(
                                type = json.optString("type", ""),
                                conversationId = json.optString("conversationId", ""),
                                callId = json.optString("callId", ""),
                                payload = json.optString("payload", ""),
                            )
                        )
                    }
                }

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                    _connectionState.value =
                        SignalingConnectionState.Error(t.localizedMessage ?: "Signaling disconnected")
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                    _connectionState.value = SignalingConnectionState.LocalOnly
                }
            }
        )
    }

    fun sendJsonEvent(type: String, fields: Map<String, Any>) {
        val ws = webSocket ?: return
        val json = JSONObject()
        json.put("type", type)
        fields.forEach { (k, v) -> json.put(k, v) }
        ws.send(json.toString())
    }

    fun disconnect() {
        webSocket?.close(1000, "Client closed")
        webSocket = null
        _connectionState.value = SignalingConnectionState.LocalOnly
    }
}
