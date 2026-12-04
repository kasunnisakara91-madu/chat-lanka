package com.example.data.remote

import io.socket.client.Ack
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

sealed class SocketEvent {
    data class NewMessage(val json: JSONObject) : SocketEvent()
    data class MessageDelivered(val messageId: String, val conversationId: String) : SocketEvent()
    data class MessageSeen(val messageId: String?, val conversationId: String) : SocketEvent()
    data class MessageDeleted(val messageId: String, val conversationId: String) : SocketEvent()
    data class MessageReaction(val messageId: String) : SocketEvent()
    data class Typing(val conversationId: String, val userId: String, val isTyping: Boolean) : SocketEvent()
    data class Presence(val userId: String, val isOnline: Boolean, val lastSeen: String?) : SocketEvent()
    data class IncomingCall(
        val callId: String,
        val callerId: String,
        val callerName: String,
        val callType: String,
        val sdpOffer: String?,
        val iceServersJson: JSONArray?,
    ) : SocketEvent()
    data class CallAccepted(val callId: String, val sdpAnswer: String?) : SocketEvent()
    data class CallRejected(val callId: String) : SocketEvent()
    data class CallEnded(val callId: String) : SocketEvent()
    data class IceCandidate(val callId: String, val candidate: JSONObject) : SocketEvent()
}

class SocketManager {
    private var socket: Socket? = null

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected

    private val _events = MutableSharedFlow<SocketEvent>(extraBufferCapacity = 64)
    val events: SharedFlow<SocketEvent> = _events

    @Synchronized
    fun connect(serverUrl: String, accessToken: String) {
        if (serverUrl.isBlank() || accessToken.isBlank()) return
        disconnect()

        val options = IO.Options.builder()
            .setAuth(mapOf("token" to accessToken))
            .setReconnection(true)
            .setReconnectionAttempts(Int.MAX_VALUE)
            .setReconnectionDelay(1500)
            .setReconnectionDelayMax(15000)
            .setTransports(arrayOf("websocket", "polling"))
            .build()

        val client = IO.socket(URI.create(serverUrl.trimEnd('/')), options)
        client.on(Socket.EVENT_CONNECT) { _connected.value = true }
        client.on(Socket.EVENT_DISCONNECT) { _connected.value = false }
        client.on(Socket.EVENT_CONNECT_ERROR) { _connected.value = false }

        client.on("new_message") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(SocketEvent.NewMessage(obj))
        }
        client.on("message_delivered") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(
                SocketEvent.MessageDelivered(
                    obj.optString("messageId"),
                    obj.optString("conversationId"),
                )
            )
        }
        client.on("message_seen") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(
                SocketEvent.MessageSeen(
                    obj.optString("messageId").takeIf { it.isNotBlank() },
                    obj.optString("conversationId"),
                )
            )
        }
        client.on("message_deleted") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(
                SocketEvent.MessageDeleted(obj.optString("messageId"), obj.optString("conversationId"))
            )
        }
        client.on("message_reaction") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(SocketEvent.MessageReaction(obj.optString("messageId")))
        }
        client.on("typing_start") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(SocketEvent.Typing(obj.optString("conversationId"), obj.optString("userId"), true))
        }
        client.on("typing_stop") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(SocketEvent.Typing(obj.optString("conversationId"), obj.optString("userId"), false))
        }
        client.on("user_online") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(SocketEvent.Presence(obj.optString("userId"), true, null))
        }
        client.on("user_offline") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(SocketEvent.Presence(obj.optString("userId"), false, obj.optString("lastSeen")))
        }
        client.on("incoming_call") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            val caller = obj.optJSONObject("caller")
            _events.tryEmit(
                SocketEvent.IncomingCall(
                    callId = obj.optString("callId"),
                    callerId = caller?.optString("id").orEmpty(),
                    callerName = caller?.optString("displayName").orEmpty().ifBlank { "CHAT LANKA User" },
                    callType = obj.optString("callType", "voice"),
                    sdpOffer = obj.optString("sdpOffer").takeIf { it.isNotBlank() },
                    iceServersJson = obj.optJSONArray("iceServers"),
                )
            )
        }
        client.on("call_accepted") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(
                SocketEvent.CallAccepted(
                    obj.optString("callId"),
                    obj.optString("sdpAnswer").takeIf { it.isNotBlank() },
                )
            )
        }
        client.on("call_rejected") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(SocketEvent.CallRejected(obj.optString("callId")))
        }
        client.on("call_ended") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            _events.tryEmit(SocketEvent.CallEnded(obj.optString("callId")))
        }
        client.on("call_ice_candidate") { args ->
            val obj = args.firstOrNull() as? JSONObject ?: return@on
            val cand = obj.optJSONObject("candidate") ?: return@on
            _events.tryEmit(SocketEvent.IceCandidate(obj.optString("callId"), cand))
        }

        client.connect()
        socket = client
    }

    fun joinConversations(ids: List<String>) {
        if (ids.isEmpty()) return
        val payload = JSONObject().put("conversationIds", JSONArray(ids))
        socket?.emit("join_conversations", payload)
    }

    fun sendMessage(payload: JSONObject, onAck: (Boolean, JSONObject?) -> Unit) {
        val active = socket
        if (active == null || !active.connected()) {
            onAck(false, null)
            return
        }
        active.emit("send_message", payload, Ack { args ->
            val res = args.firstOrNull() as? JSONObject
            onAck(res?.optBoolean("success") == true, res)
        })
    }

    fun emitTyping(conversationId: String, isTyping: Boolean) {
        val event = if (isTyping) "typing_start" else "typing_stop"
        socket?.emit(event, JSONObject().put("conversationId", conversationId))
    }

    fun emitMessageDelivered(messageId: String, conversationId: String) {
        socket?.emit(
            "message_delivered",
            JSONObject().put("messageId", messageId).put("conversationId", conversationId)
        )
    }

    fun emitMessageSeen(conversationId: String, messageId: String? = null) {
        val obj = JSONObject().put("conversationId", conversationId)
        if (!messageId.isNullOrBlank()) obj.put("messageId", messageId)
        socket?.emit("message_seen", obj)
    }

    fun emitIncomingCall(
        targetUserId: String,
        conversationId: String?,
        callType: String,
        sdpOffer: String?,
        onAck: (Boolean, String?, JSONArray?) -> Unit,
    ) {
        val active = socket
        if (active == null || !active.connected()) {
            onAck(false, null, null)
            return
        }
        val payload = JSONObject()
            .put("targetUserId", targetUserId)
            .put("callType", callType)
        if (!conversationId.isNullOrBlank()) payload.put("conversationId", conversationId)
        if (!sdpOffer.isNullOrBlank()) payload.put("sdpOffer", sdpOffer)

        active.emit("incoming_call", payload, Ack { args ->
            val res = args.firstOrNull() as? JSONObject
            if (res?.optBoolean("success") == true) {
                onAck(true, res.optString("callId"), res.optJSONArray("iceServers"))
            } else {
                onAck(false, null, null)
            }
        })
    }

    fun emitCallAccepted(callId: String, targetUserId: String, sdpAnswer: String?) {
        val payload = JSONObject()
            .put("callId", callId)
            .put("targetUserId", targetUserId)
        if (!sdpAnswer.isNullOrBlank()) payload.put("sdpAnswer", sdpAnswer)
        socket?.emit("call_accepted", payload)
    }

    fun emitCallRejected(callId: String, targetUserId: String) {
        socket?.emit("call_rejected", JSONObject().put("callId", callId).put("targetUserId", targetUserId))
    }

    fun emitCallEnded(callId: String, targetUserId: String, missed: Boolean = false) {
        socket?.emit(
            "call_ended",
            JSONObject().put("callId", callId).put("targetUserId", targetUserId).put("missed", missed)
        )
    }

    fun emitIceCandidate(callId: String, targetUserId: String, candidate: JSONObject) {
        socket?.emit(
            "call_ice_candidate",
            JSONObject().put("callId", callId).put("targetUserId", targetUserId).put("candidate", candidate)
        )
    }

    @Synchronized
    fun disconnect() {
        socket?.off()
        socket?.disconnect()
        socket = null
        _connected.value = false
    }
}
