package com.lgremote.data.tv

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

class PointerClient(private val host: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var socket: WebSocket? = null
    private var url: String? = null
    @Volatile private var closedByUser = false

    fun open(socketPath: String) {
        closedByUser = false
        url = socketPath
        val resolved = if (socketPath.startsWith("ws://") || socketPath.startsWith("wss://"))
            socketPath else "wss://$host:3001$socketPath"
        val trust = TvTrustManager(host)
        val client = OkHttpClient.Builder()
            .pingInterval(15, TimeUnit.SECONDS)
            .apply {
                if (resolved.startsWith("wss://")) {
                    sslSocketFactory(trust.sslContext().socketFactory, trust)
                    hostnameVerifier(trust.hostnameVerifier())
                }
            }
            .build()
        socket = client.newWebSocket(Request.Builder().url(resolved).build(), object : WebSocketListener() {
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!closedByUser) reopenAfterDelay()
            }
            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (!closedByUser) reopenAfterDelay()
            }
        })
    }

    private fun reopenAfterDelay() {
        scope.launch {
            delay(1000)
            url?.let { open(it) }
        }
    }

    fun button(name: String) = send("type:button\nname:$name\n\n")
    fun move(dx: Int, dy: Int, down: Boolean = false) =
        send("type:move\ndx:$dx\ndy:$dy\ndown:${if (down) 1 else 0}\n\n")
    fun click() = send("type:click\n\n")
    fun scroll(dx: Int, dy: Int) = send("type:scroll\ndx:$dx\ndy:$dy\n\n")

    private fun send(message: String) {
        val sent = socket?.send(message) == true
        if (!sent && !closedByUser) reopenAfterDelay()
    }

    fun close() {
        closedByUser = true
        socket?.close(1000, "Disconnected")
        socket = null
    }
}
