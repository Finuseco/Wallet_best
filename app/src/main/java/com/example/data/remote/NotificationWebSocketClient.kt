package com.example.data.remote

import android.util.Log
import com.example.data.model.NotificationDto
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.TimeUnit

class NotificationWebSocketClient(
    private val onNotificationReceived: (NotificationDto) -> Unit
) {
    private var webSocket: WebSocket? = null
    @Volatile private var wantedToken: String? = null
    @Volatile private var retryDelaySec = 3L
    private val reconnectExecutor = java.util.concurrent.Executors.newSingleThreadScheduledExecutor()

    private fun scheduleReconnect() {
        val token = wantedToken ?: return
        val delay = retryDelaySec
        retryDelaySec = (retryDelaySec * 2).coerceAtMost(60L)
        reconnectExecutor.schedule({
            if (wantedToken != null && webSocket == null) connect(token)
        }, delay, TimeUnit.SECONDS)
    }
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .pingInterval(30, TimeUnit.SECONDS)
        .build()

    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val adapter = moshi.adapter(NotificationDto::class.java)

    fun connect(tokenOverride: String? = null) {
        val token = tokenOverride ?: com.example.data.remote.ApiClient.sessionToken
        if (token.isNullOrBlank()) {
            Log.d("NotificationWS", "Pas de token de session actif, connexion WebSocket ignorée.")
            return
        }

        wantedToken = token
        if (webSocket != null) return

        val request = Request.Builder()
            .url("wss://app.cashpay-all.com/ws")
            .addHeader("Cookie", "cashpay-token=$token")
            .addHeader("cashpay-token", token)
            .addHeader("Authorization", "Bearer $token")
            .build()

        webSocket = client.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                Log.d("NotificationWS", "WebSocket connecté avec succès")
                retryDelaySec = 3L
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                try {
                    val notif = adapter.fromJson(text)
                    if (notif != null && notif.id > 0L) {
                        onNotificationReceived(notif)
                    }
                } catch (e: Exception) {
                    Log.w("NotificationWS", "Erreur de parsing du message WebSocket: ${e.message}")
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                Log.w("NotificationWS", "Notification WebSocket indisponible ou fermé: ${t.message}")
                this@NotificationWebSocketClient.webSocket = null
                scheduleReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                Log.d("NotificationWS", "WebSocket fermé: $reason")
                this@NotificationWebSocketClient.webSocket = null
                scheduleReconnect()
            }
        })
    }

    fun disconnect() {
        wantedToken = null
        webSocket?.close(1000, "User disconnected")
        webSocket = null
    }
}
