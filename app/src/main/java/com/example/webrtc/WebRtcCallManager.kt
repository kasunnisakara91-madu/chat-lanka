package com.example.webrtc

import android.content.Context
import android.media.AudioManager
import com.example.data.remote.IceServerDto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraEnumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpReceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.SurfaceViewRenderer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack

class WebRtcCallManager(private val context: Context) {
    val eglBase: EglBase = EglBase.create()

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var audioSource: AudioSource? = null
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrack: VideoTrack? = null
    private var videoCapturer: CameraVideoCapturer? = null
    private var surfaceTextureHelper: SurfaceTextureHelper? = null

    private var localRenderer: SurfaceViewRenderer? = null
    private var remoteRenderer: SurfaceViewRenderer? = null

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted

    private val _isVideoEnabled = MutableStateFlow(true)
    val isVideoEnabled: StateFlow<Boolean> = _isVideoEnabled

    private val _connectionState = MutableStateFlow("IDLE")
    val connectionState: StateFlow<Boolean> = MutableStateFlow(false)

    private val _peerState = MutableStateFlow("IDLE")
    val peerState: StateFlow<String> = _peerState

    private fun ensureFactory() {
        if (factory != null) return
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context.applicationContext)
                .createInitializationOptions()
        )
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(eglBase.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(eglBase.eglBaseContext))
            .createPeerConnectionFactory()
    }

    fun attachRenderers(local: SurfaceViewRenderer?, remote: SurfaceViewRenderer?) {
        localRenderer = local
        remoteRenderer = remote
        local?.let {
            it.init(eglBase.eglBaseContext, null)
            it.setMirror(true)
            it.setZOrderMediaOverlay(true)
            localVideoTrack?.addSink(it)
        }
        remote?.let {
            it.init(eglBase.eglBaseContext, null)
            it.setMirror(false)
        }
    }

    fun parseIceServers(iceArray: JSONArray?, fallbackDtos: List<IceServerDto> = emptyList()): List<PeerConnection.IceServer> {
        val list = mutableListOf<PeerConnection.IceServer>()
        if (iceArray != null) {
            for (i in 0 until iceArray.length()) {
                val obj = iceArray.optJSONObject(i) ?: continue
                val url = obj.optString("urls")
                if (url.isBlank()) continue
                val builder = PeerConnection.IceServer.builder(url)
                val user = obj.optString("username")
                val cred = obj.optString("credential")
                if (user.isNotBlank()) builder.setUsername(user)
                if (cred.isNotBlank()) builder.setPassword(cred)
                list.add(builder.createIceServer())
            }
        } else {
            for (dto in fallbackDtos) {
                if (dto.urls.isBlank()) continue
                val builder = PeerConnection.IceServer.builder(dto.urls)
                if (!dto.username.isNullOrBlank()) builder.setUsername(dto.username)
                if (!dto.credential.isNullOrBlank()) builder.setPassword(dto.credential)
                list.add(builder.createIceServer())
            }
        }
        if (list.isEmpty()) {
            list.add(PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer())
        }
        return list
    }

    fun startSession(
        isVideo: Boolean,
        iceServers: List<PeerConnection.IceServer>,
        onIceCandidateGenerated: (JSONObject) -> Unit,
    ) {
        ensureFactory()
        closeSession()

        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager.isSpeakerphoneOn = isVideo

        val rtcConfig = PeerConnection.RTCConfiguration(iceServers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
        }

        val pc = factory!!.createPeerConnection(rtcConfig, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) {}
            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                _peerState.value = state?.name ?: "UNKNOWN"
            }
            override fun onIceConnectionReceivingChange(receiving: Boolean) {}
            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) {}
            override fun onIceCandidate(candidate: IceCandidate?) {
                if (candidate != null) {
                    val json = JSONObject()
                        .put("sdpMid", candidate.sdpMid)
                        .put("sdpMLineIndex", candidate.sdpMLineIndex)
                        .put("candidate", candidate.sdp)
                    onIceCandidateGenerated(json)
                }
            }
            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) {}
            override fun onAddStream(stream: MediaStream?) {
                stream?.videoTracks?.firstOrNull()?.let { track ->
                    remoteRenderer?.let { track.addSink(it) }
                }
            }
            override fun onRemoveStream(stream: MediaStream?) {}
            override fun onDataChannel(channel: DataChannel?) {}
            override fun onRenegotiationNeeded() {}
            override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                val track = receiver?.track() as? VideoTrack
                if (track != null) {
                    remoteRenderer?.let { track.addSink(it) }
                }
            }
        })
        peerConnection = pc

        val audioConstraints = MediaConstraints()
        audioSource = factory!!.createAudioSource(audioConstraints)
        localAudioTrack = factory!!.createAudioTrack("ARDAMSa0", audioSource).apply { setEnabled(true) }
        pc?.addTrack(localAudioTrack, listOf("ARDAMS"))

        _isMuted.value = false
        _isVideoEnabled.value = isVideo

        if (isVideo) {
            startCameraCapture(pc)
        }
    }

    private fun startCameraCapture(pc: PeerConnection?) {
        val enumerator: CameraEnumerator = Camera2Enumerator(context)
        val deviceNames = enumerator.deviceNames
        val frontCamera = deviceNames.firstOrNull { enumerator.isFrontFacing(it) } ?: deviceNames.firstOrNull()
        if (frontCamera != null) {
            val capturer = enumerator.createCapturer(frontCamera, null)
            videoCapturer = capturer
            surfaceTextureHelper = SurfaceTextureHelper.create("CaptureThread", eglBase.eglBaseContext)
            videoSource = factory!!.createVideoSource(capturer.isScreencast)
            capturer.initialize(surfaceTextureHelper, context, videoSource!!.capturerObserver)
            capturer.startCapture(640, 480, 24)
            localVideoTrack = factory!!.createVideoTrack("ARDAMSv0", videoSource).apply {
                setEnabled(true)
                localRenderer?.let { addSink(it) }
            }
            pc?.addTrack(localVideoTrack, listOf("ARDAMS"))
        }
    }

    fun createOffer(isVideo: Boolean, onSdpCreated: (String) -> Unit) {
        val constraints = MediaConstraints().apply {
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
            mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"))
        }
        peerConnection?.createOffer(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {
                if (desc != null) {
                    peerConnection?.setLocalDescription(SimpleSdpObserver(), desc)
                    onSdpCreated(desc.description)
                }
            }
            override fun onSetSuccess() {}
            override fun onCreateFailure(error: String?) {}
            override fun onSetFailure(error: String?) {}
        }, constraints)
    }

    fun answerOffer(remoteSdp: String, isVideo: Boolean, onAnswerCreated: (String) -> Unit) {
        val offer = SessionDescription(SessionDescription.Type.OFFER, remoteSdp)
        peerConnection?.setRemoteDescription(object : SdpObserver {
            override fun onCreateSuccess(desc: SessionDescription?) {}
            override fun onSetSuccess() {
                val constraints = MediaConstraints().apply {
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "true"))
                    mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", if (isVideo) "true" else "false"))
                }
                peerConnection?.createAnswer(object : SdpObserver {
                    override fun onCreateSuccess(answer: SessionDescription?) {
                        if (answer != null) {
                            peerConnection?.setLocalDescription(SimpleSdpObserver(), answer)
                            onAnswerCreated(answer.description)
                        }
                    }
                    override fun onSetSuccess() {}
                    override fun onCreateFailure(error: String?) {}
                    override fun onSetFailure(error: String?) {}
                }, constraints)
            }
            override fun onCreateFailure(error: String?) {}
            override fun onSetFailure(error: String?) {}
        }, offer)
    }

    fun setRemoteAnswer(sdpAnswer: String) {
        val answer = SessionDescription(SessionDescription.Type.ANSWER, sdpAnswer)
        peerConnection?.setRemoteDescription(SimpleSdpObserver(), answer)
    }

    fun addRemoteIceCandidate(candidateJson: JSONObject) {
        val sdpMid = candidateJson.optString("sdpMid")
        val idx = candidateJson.optInt("sdpMLineIndex")
        val sdp = candidateJson.optString("candidate")
        if (sdp.isNotBlank()) {
            peerConnection?.addIceCandidate(IceCandidate(sdpMid, idx, sdp))
        }
    }

    fun toggleMute(): Boolean {
        val next = !_isMuted.value
        _isMuted.value = next
        localAudioTrack?.setEnabled(!next)
        return next
    }

    fun toggleCamera(): Boolean {
        val next = !_isVideoEnabled.value
        _isVideoEnabled.value = next
        localVideoTrack?.setEnabled(next)
        return next
    }

    fun switchCamera() {
        videoCapturer?.switchCamera(null)
    }

    fun closeSession() {
        try {
            videoCapturer?.stopCapture()
        } catch (_: Exception) {
        }
        try {
            videoCapturer?.dispose()
        } catch (_: Exception) {
        }
        videoCapturer = null
        surfaceTextureHelper?.dispose()
        surfaceTextureHelper = null
        localVideoTrack?.dispose()
        localVideoTrack = null
        videoSource?.dispose()
        videoSource = null
        localAudioTrack?.dispose()
        localAudioTrack = null
        audioSource?.dispose()
        audioSource = null
        peerConnection?.close()
        peerConnection?.dispose()
        peerConnection = null
        localRenderer?.release()
        remoteRenderer?.release()
        localRenderer = null
        remoteRenderer = null
        _peerState.value = "IDLE"
    }

    private class SimpleSdpObserver : SdpObserver {
        override fun onCreateSuccess(desc: SessionDescription?) {}
        override fun onSetSuccess() {}
        override fun onCreateFailure(error: String?) {}
        override fun onSetFailure(error: String?) {}
    }
}
