package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ChatLankaApp
import com.example.data.remote.SocketEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.SurfaceViewRenderer

enum class ActiveCallPhase {
    IDLE,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTED,
}

data class ActiveCallState(
    val phase: ActiveCallPhase = ActiveCallPhase.IDLE,
    val callId: String = "",
    val peerUserId: String = "",
    val peerName: String = "",
    val isVideo: Boolean = false,
    val elapsedSeconds: Int = 0,
    val pendingRemoteOfferSdp: String? = null,
    val pendingIceServers: JSONArray? = null,
)

class CallViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ChatLankaApp
    private val socketManager = app.socketManager
    private val networkClient = app.networkClient
    val webRtc = app.webRtcCallManager

    private val _callState = MutableStateFlow(ActiveCallState())
    val callState: StateFlow<ActiveCallState> = _callState

    val isMuted: StateFlow<Boolean> = webRtc.isMuted
    val isVideoEnabled: StateFlow<Boolean> = webRtc.isVideoEnabled

    private var timerJob: Job? = null

    init {
        viewModelScope.launch {
            socketManager.events.collect { event ->
                when (event) {
                    is SocketEvent.IncomingCall -> {
                        if (_callState.value.phase == ActiveCallPhase.IDLE) {
                            _callState.value = ActiveCallState(
                                phase = ActiveCallPhase.INCOMING_RINGING,
                                callId = event.callId,
                                peerUserId = event.callerId,
                                peerName = event.callerName,
                                isVideo = event.callType == "video",
                                pendingRemoteOfferSdp = event.sdpOffer,
                                pendingIceServers = event.iceServersJson,
                            )
                        }
                    }
                    is SocketEvent.CallAccepted -> {
                        if (event.callId == _callState.value.callId) {
                            event.sdpAnswer?.let { webRtc.setRemoteAnswer(it) }
                            _callState.value = _callState.value.copy(phase = ActiveCallPhase.CONNECTED)
                            startTimer()
                        }
                    }
                    is SocketEvent.CallRejected, is SocketEvent.CallEnded -> {
                        if (event is SocketEvent.CallRejected && event.callId == _callState.value.callId ||
                            event is SocketEvent.CallEnded && event.callId == _callState.value.callId
                        ) {
                            cleanupCall()
                        }
                    }
                    is SocketEvent.IceCandidate -> {
                        if (event.callId == _callState.value.callId) {
                            webRtc.addRemoteIceCandidate(event.candidate)
                        }
                    }
                    else -> Unit
                }
            }
        }
    }

    fun attachVideoRenderers(local: SurfaceViewRenderer?, remote: SurfaceViewRenderer?) {
        webRtc.attachRenderers(local, remote)
    }

    fun startOutgoingCall(peerUserId: String, peerName: String, conversationId: String?, isVideo: Boolean) {
        viewModelScope.launch {
            val iceDtos = runCatching {
                withContext(Dispatchers.IO) { networkClient.api().getIceServers().data?.iceServers.orEmpty() }
            }.getOrDefault(emptyList())

            val iceServers = webRtc.parseIceServers(null, iceDtos)
            _callState.value = ActiveCallState(
                phase = ActiveCallPhase.OUTGOING_RINGING,
                peerUserId = peerUserId,
                peerName = peerName,
                isVideo = isVideo,
            )

            webRtc.startSession(isVideo, iceServers) { candidateJson ->
                val activeId = _callState.value.callId
                if (activeId.isNotBlank()) {
                    socketManager.emitIceCandidate(activeId, peerUserId, candidateJson)
                }
            }

            webRtc.createOffer(isVideo) { sdpOffer ->
                socketManager.emitIncomingCall(
                    targetUserId = peerUserId,
                    conversationId = conversationId,
                    callType = if (isVideo) "video" else "voice",
                    sdpOffer = sdpOffer,
                ) { ok, callId, _ ->
                    if (ok && !callId.isNullOrBlank()) {
                        _callState.value = _callState.value.copy(callId = callId)
                    } else {
                        cleanupCall()
                    }
                }
            }
        }
    }

    fun acceptIncomingCall() {
        val state = _callState.value
        if (state.phase != ActiveCallPhase.INCOMING_RINGING) return

        val iceServers = webRtc.parseIceServers(state.pendingIceServers)
        webRtc.startSession(state.isVideo, iceServers) { candidateJson ->
            socketManager.emitIceCandidate(state.callId, state.peerUserId, candidateJson)
        }

        val offerSdp = state.pendingRemoteOfferSdp
        if (!offerSdp.isNullOrBlank()) {
            webRtc.answerOffer(offerSdp, state.isVideo) { answerSdp ->
                socketManager.emitCallAccepted(state.callId, state.peerUserId, answerSdp)
                _callState.value = _callState.value.copy(phase = ActiveCallPhase.CONNECTED)
                startTimer()
            }
        } else {
            socketManager.emitCallAccepted(state.callId, state.peerUserId, null)
            _callState.value = _callState.value.copy(phase = ActiveCallPhase.CONNECTED)
            startTimer()
        }
    }

    fun rejectIncomingCall() {
        val state = _callState.value
        if (state.callId.isNotBlank()) {
            socketManager.emitCallRejected(state.callId, state.peerUserId)
        }
        cleanupCall()
    }

    fun endActiveCall() {
        val state = _callState.value
        if (state.callId.isNotBlank()) {
            val missed = state.phase == ActiveCallPhase.OUTGOING_RINGING
            socketManager.emitCallEnded(state.callId, state.peerUserId, missed)
        }
        cleanupCall()
    }

    fun toggleMute() = webRtc.toggleMute()
    fun toggleCamera() = webRtc.toggleCamera()
    fun switchCamera() = webRtc.switchCamera()

    private fun startTimer() {
        timerJob?.cancel()
        timerJob = viewModelScope.launch {
            while (true) {
                delay(1000)
                _callState.value = _callState.value.copy(elapsedSeconds = _callState.value.elapsedSeconds + 1)
            }
        }
    }

    private fun cleanupCall() {
        timerJob?.cancel()
        timerJob = null
        webRtc.closeSession()
        _callState.value = ActiveCallState(phase = ActiveCallPhase.IDLE)
    }

    override fun onCleared() {
        super.onCleared()
        cleanupCall()
    }
}
