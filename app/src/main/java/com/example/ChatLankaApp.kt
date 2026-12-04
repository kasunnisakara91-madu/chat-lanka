package com.example

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.example.data.local.ChatLankaDatabase
import com.example.data.prefs.SessionStore
import com.example.data.remote.NetworkClient
import com.example.data.remote.SocketManager
import com.example.encryption.E2eeManager
import com.example.media.VoiceRecorderPlayer
import com.example.webrtc.WebRtcCallManager

class ChatLankaApp : Application() {
    lateinit var sessionStore: SessionStore
        private set
    lateinit var networkClient: NetworkClient
        private set
    lateinit var socketManager: SocketManager
        private set
    lateinit var e2eeManager: E2eeManager
        private set
    lateinit var database: ChatLankaDatabase
        private set
    lateinit var voiceRecorderPlayer: VoiceRecorderPlayer
        private set
    lateinit var webRtcCallManager: WebRtcCallManager
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        sessionStore = SessionStore(this)
        networkClient = NetworkClient(sessionStore)
        socketManager = SocketManager()
        e2eeManager = E2eeManager(this)
        database = ChatLankaDatabase.getInstance(this)
        voiceRecorderPlayer = VoiceRecorderPlayer(this)
        webRtcCallManager = WebRtcCallManager(this)
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val messagesChannel = NotificationChannel(
                CHANNEL_MESSAGES,
                "Messages & Groups",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Real-time private and group message notifications"
            }
            val callsChannel = NotificationChannel(
                CHANNEL_CALLS,
                "Voice & Video Calls",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Incoming CHAT LANKA call alerts"
            }
            manager?.createNotificationChannels(listOf(messagesChannel, callsChannel))
        }
    }

    companion object {
        const val CHANNEL_MESSAGES = "chat_lanka_messages"
        const val CHANNEL_CALLS = "chat_lanka_calls"

        lateinit var instance: ChatLankaApp
            private set
    }
}
