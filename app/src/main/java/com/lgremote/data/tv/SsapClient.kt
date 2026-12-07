package com.lgremote.data.tv

import com.lgremote.domain.ConnectionState
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class SsapClient(private val host: String, private val secure: Boolean) {
    val connectionState = MutableStateFlow<ConnectionState>(ConnectionState.Idle)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val pending = ConcurrentHashMap<String, CompletableDeferred<JsonObject?>>()
    private var socket: WebSocket? = null
    private val json = Json { ignoreUnknownKeys = true }
    private var requestCounter = 0

    suspend fun connect(
        clientKey: String?,
        onPinRequired: () -> Unit,
        onRegistered: (String?) -> Unit
    ): Boolean {
        connectionState.value = ConnectionState.Connecting

        val trust = TvTrustManager(host)
        val client = OkHttpClient.Builder()
            .pingInterval(15, TimeUnit.SECONDS)
            .apply {
                if (secure) {
                    sslSocketFactory(trust.sslContext().socketFactory, trust)
                    hostnameVerifier(trust.hostnameVerifier())
                }
            }
            .build()
        val scheme = if (secure) "wss" else "ws"
        val port = if (secure) 3001 else 3000
        val request = Request.Builder().url("$scheme://$host:$port").build()

        var open = false
        val ready = CompletableDeferred<Boolean>()
        val pinChallenge = CompletableDeferred<Unit>()
        socket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                open = true
                val payload = buildJsonObject {
                    put("forcePairing", JsonPrimitive(false))
                    if (clientKey.isNullOrBlank()) {
                        put("pairingType", JsonPrimitive("PIN"))
                    } else {
                        put("client-key", JsonPrimitive(clientKey))
                    }
                    put("manifest", buildJsonObject {
                        put("manifestVersion", JsonPrimitive(1))
                        put("appVersion", JsonPrimitive("1.0"))
                        put("permissions", kotlinx.serialization.json.buildJsonArray {
                            listOf("LAUNCH", "LAUNCH_WEBAPP", "APP_TO_APP", "CONTROL_AUDIO",
                                "CONTROL_DISPLAY", "CONTROL_INPUT_JOYSTICK",
                                "CONTROL_INPUT_MEDIA_PLAYBACK", "CONTROL_INPUT_TV",
                                "CONTROL_INPUT_TEXT", "CONTROL_MOUSE_AND_KEYBOARD",
                                "CONTROL_POWER", "READ_INSTALLED_APPS", "READ_RUNNING_APPS",
                                "READ_INPUT_DEVICE_LIST", "READ_NETWORK_STATE",
                                "READ_POWER_STATE", "READ_CURRENT_CHANNEL",
                                "WRITE_NOTIFICATION_TOAST").forEach { add(JsonPrimitive(it)) }
                        })
                    })
                }
                val register = buildJsonObject {
                    put("type", JsonPrimitive("register"))
                    put("id", JsonPrimitive("register_${UUID.randomUUID()}"))
                    put("payload", payload)
                }
                webSocket.send(register.toString())
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                val obj = try { json.parseToJsonElement(text).jsonObject } catch (_: Exception) { null } ?: return
                val type = obj["type"]?.jsonPrimitive?.contentOrNull
                val id = obj["id"]?.jsonPrimitive?.contentOrNull
                val payload = obj["payload"]?.jsonObject
                if (type == "registered") {
                    val key = payload?.get("client-key")?.jsonPrimitive?.contentOrNull
                    onRegistered(key)
                    connectionState.value = ConnectionState.Connected
                    ready.complete(true)
                } else if (type == "response" &&
                    payload?.get("pairingType")?.jsonPrimitive?.contentOrNull == "PIN"
                ) {
                    connectionState.value = ConnectionState.AwaitingPin
                    onPinRequired()
                    pinChallenge.complete(Unit)
                } else if (id != null && pending.containsKey(id)) {
                    pending.remove(id)?.complete(payload ?: obj)
                } else if (type == "error") {
                    val error = payload?.get("error")?.jsonPrimitive?.contentOrNull
                        ?: obj["error"]?.jsonPrimitive?.contentOrNull
                        ?: "TV rejected the command"
                    connectionState.value = ConnectionState.Failed(error)
                    ready.complete(false)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                connectionState.value = ConnectionState.Failed(
                    t.message?.takeIf { it.isNotBlank() } ?: "TV unreachable"
                )
                ready.complete(false)
            }

            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                webSocket.close(code, reason)
                connectionState.value = ConnectionState.Reconnecting
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                connectionState.value = ConnectionState.Reconnecting
            }
        })
        return try {
            val registrationReady = withTimeout(15_000) {
                select {
                    ready.onAwait { it }
                    pinChallenge.onAwait { true }
                }
            }
            if (!registrationReady) return false
            withTimeout(120_000) { ready.await() }
        } catch (_: TimeoutCancellationException) {
            connectionState.value = ConnectionState.Failed(
                if (pinChallenge.isCompleted) "PIN pairing timed out" else "TV registration timed out"
            )
            false
        } catch (_: Exception) {
            false
        }
    }

    suspend fun submitPin(pin: String): JsonObject? = request(
        "ssap://pairing/setPin",
        buildJsonObject { put("pin", JsonPrimitive(pin)) }
    )

    suspend fun request(uri: String, payload: JsonObject? = null): JsonObject? {
        val webSocket = socket ?: return null
        val id = "req_${++requestCounter}_${UUID.randomUUID()}"
        val result = CompletableDeferred<JsonObject?>()
        pending[id] = result
        val body = buildJsonObject {
            put("type", JsonPrimitive("request"))
            put("id", JsonPrimitive(id))
            put("uri", JsonPrimitive(uri))
            if (payload != null) put("payload", payload)
        }
        if (!webSocket.send(body.toString())) {
            pending.remove(id)
            return null
        }
        return try { withTimeout(5_000) { result.await() } } catch (_: Exception) { pending.remove(id); null }
    }

    fun close() {
        socket?.close(1000, "Disconnected")
        socket = null
        connectionState.value = ConnectionState.Idle
    }
}
