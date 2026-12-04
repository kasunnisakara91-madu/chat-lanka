package com.example.ui.viewmodel

import android.app.Application
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.ContactsContract
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.ChatLankaApp
import com.example.data.local.PendingMessageEntity
import com.example.data.local.PublicKeyEntity
import com.example.data.prefs.StoredSession
import com.example.data.remote.*
import com.example.encryption.E2eeCipherPayload
import com.example.media.VoiceRecorderPlayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class UiMessage(
    val id: String,
    val conversationId: String,
    val senderId: String,
    val senderName: String,
    val messageType: String,
    val body: String,
    val isDecrypted: Boolean,
    val mediaUrl: String,
    val mediaDurationMs: Long,
    val fileName: String,
    val reactions: List<ReactionDto>,
    val isDelivered: Boolean,
    val isSeen: Boolean,
    val editedAt: String?,
    val deletedForAll: Boolean,
    val createdAt: String,
    val isPendingOffline: Boolean = false,
)

data class CountryOption(
    val name: String,
    val isoCode: String,
    val callingCode: String,
)

val SUPPORTED_COUNTRIES = listOf(
    CountryOption("Sri Lanka", "LK", "+94"),
    CountryOption("India", "IN", "+91"),
    CountryOption("United Kingdom", "GB", "+44"),
    CountryOption("United States", "US", "+1"),
    CountryOption("Australia", "AU", "+61"),
    CountryOption("Singapore", "SG", "+65"),
    CountryOption("United Arab Emirates", "AE", "+971"),
    CountryOption("Canada", "CA", "+1"),
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as ChatLankaApp
    private val sessionStore = app.sessionStore
    private val networkClient = app.networkClient
    private val socketManager = app.socketManager
    private val e2eeManager = app.e2eeManager
    private val db = app.database

    val session: StateFlow<StoredSession> = sessionStore.sessionFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, StoredSession())

    val socketConnected: StateFlow<Boolean> = socketManager.connected
    val pendingQueueCount: StateFlow<Int> = db.pendingMessageDao().observePendingCount()
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    private val _authLoading = MutableStateFlow(false)
    val authLoading: StateFlow<Boolean> = _authLoading

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError

    private val _recoveryCodeModal = MutableStateFlow<String?>(null)
    val recoveryCodeModal: StateFlow<String?> = _recoveryCodeModal

    private val _serverTestMessage = MutableStateFlow<String?>(null)
    val serverTestMessage: StateFlow<String?> = _serverTestMessage

    private val _conversations = MutableStateFlow<List<ConversationDto>>(emptyList())
    val conversations: StateFlow<List<ConversationDto>> = _conversations

    private val _messages = MutableStateFlow<List<UiMessage>>(emptyList())
    val messages: StateFlow<List<UiMessage>> = _messages

    private val _typingUsers = MutableStateFlow<Set<String>>(emptySet())
    val typingUsers: StateFlow<Set<String>> = _typingUsers

    private val _groups = MutableStateFlow<List<GroupDto>>(emptyList())
    val groups: StateFlow<List<GroupDto>> = _groups

    private val _activeGroupDetail = MutableStateFlow<GroupDetailDto?>(null)
    val activeGroupDetail: StateFlow<GroupDetailDto?> = _activeGroupDetail

    private val _statuses = MutableStateFlow<List<StatusDto>>(emptyList())
    val statuses: StateFlow<List<StatusDto>> = _statuses

    private val _callHistory = MutableStateFlow<List<CallDto>>(emptyList())
    val callHistory: StateFlow<List<CallDto>> = _callHistory

    private val _searchResults = MutableStateFlow<List<UserDto>>(emptyList())
    val searchResults: StateFlow<List<UserDto>> = _searchResults

    private val _contacts = MutableStateFlow<List<ContactDto>>(emptyList())
    val contacts: StateFlow<List<ContactDto>> = _contacts

    private val _blockedUsers = MutableStateFlow<List<BlockedUserDto>>(emptyList())
    val blockedUsers: StateFlow<List<BlockedUserDto>> = _blockedUsers

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage

    private var activeConversationId: String? = null
    private var activeIsPrivate: Boolean = true
    private var activePeerUserId: String? = null

    init {
        viewModelScope.launch {
            sessionStore.sessionFlow.collectLatest { stored ->
                if (stored.serverUrl.isNotBlank()) {
                    networkClient.setBaseUrl(stored.serverUrl)
                }
                if (stored.accessToken.isNotBlank()) {
                    socketManager.connect(stored.serverUrl, stored.accessToken)
                    syncIdentityPublicKey()
                    refreshAllHomeData()
                }
            }
        }

        viewModelScope.launch {
            socketManager.connected.collect { isOnline ->
                if (isOnline) {
                    flushPendingOfflineMessages()
                }
            }
        }

        viewModelScope.launch {
            socketManager.events.collect { event ->
                handleSocketEvent(event)
            }
        }
    }

    fun clearBannerMessages() {
        _authError.value = null
        _statusMessage.value = null
        _serverTestMessage.value = null
    }

    fun dismissRecoveryCodeModal() {
        _recoveryCodeModal.value = null
    }

    fun updateServerUrl(url: String) {
        viewModelScope.launch {
            val clean = url.trim().trimEnd('/')
            if (!clean.startsWith("http://") && !clean.startsWith("https://")) {
                _serverTestMessage.value = "Server URL must start with https:// or http://"
                return@launch
            }
            sessionStore.saveServerUrl(clean)
            networkClient.setBaseUrl(clean)
            testServerConnection()
        }
    }

    fun testServerConnection() {
        viewModelScope.launch {
            _serverTestMessage.value = "Testing connection..."
            try {
                val res = withContext(Dispatchers.IO) { networkClient.api().health() }
                _serverTestMessage.value = if (res.success) "Connected to ${res.service}" else "Unexpected server response"
            } catch (e: Exception) {
                _serverTestMessage.value = "Connection failed: ${e.localizedMessage ?: "Server unreachable"}"
            }
        }
    }

    fun register(
        countryCode: String,
        phoneNumber: String,
        username: String,
        displayName: String,
        password: String,
        confirmPassword: String,
        avatarUri: Uri?,
    ) {
        if (phoneNumber.isBlank() || username.isBlank() || displayName.isBlank() || password.isBlank()) {
            _authError.value = "Please fill in all required fields."
            return
        }
        if (password != confirmPassword) {
            _authError.value = "Passwords do not match."
            return
        }
        if (password.length < 8) {
            _authError.value = "Password must be at least 8 characters."
            return
        }

        viewModelScope.launch {
            _authLoading.value = true
            _authError.value = null
            try {
                val deviceId = sessionStore.getOrCreateDeviceId()
                val pubKey = withContext(Dispatchers.Default) { e2eeManager.getPublicKeyBase64() }
                val res = withContext(Dispatchers.IO) {
                    networkClient.api().register(
                        RegisterRequest(
                            countryCode = countryCode,
                            phoneNumber = phoneNumber,
                            username = username.trim(),
                            displayName = displayName.trim(),
                            password = password,
                            deviceId = deviceId,
                            deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
                            identityPublicKey = pubKey,
                        )
                    )
                }
                val data = res.data
                if (res.success && data != null) {
                    sessionStore.saveAuthSession(
                        accessToken = data.accessToken,
                        refreshToken = data.refreshToken,
                        userId = data.user.resolvedId(),
                        username = data.user.username,
                        displayName = data.user.displayName,
                        phoneNumber = data.user.phoneNumber.orEmpty(),
                        profilePicture = data.user.profilePicture,
                        about = data.user.about,
                    )
                    if (avatarUri != null) {
                        uploadAvatar(avatarUri)
                    }
                    _recoveryCodeModal.value = data.recoveryCode
                } else {
                    _authError.value = res.message.ifBlank { "Registration failed." }
                }
            } catch (e: Exception) {
                _authError.value = extractErrorMessage(e, "Unable to register. Check backend server URL.")
            } finally {
                _authLoading.value = false
            }
        }
    }

    fun login(countryCode: String, phoneNumber: String, password: String) {
        if (phoneNumber.isBlank() || password.isBlank()) {
            _authError.value = "Enter your phone number and password."
            return
        }
        viewModelScope.launch {
            _authLoading.value = true
            _authError.value = null
            try {
                val deviceId = sessionStore.getOrCreateDeviceId()
                val res = withContext(Dispatchers.IO) {
                    networkClient.api().login(
                        LoginRequest(
                            countryCode = countryCode,
                            phoneNumber = phoneNumber,
                            password = password,
                            deviceId = deviceId,
                            deviceName = "${Build.MANUFACTURER} ${Build.MODEL}",
                        )
                    )
                }
                val data = res.data
                if (res.success && data != null) {
                    sessionStore.saveAuthSession(
                        accessToken = data.accessToken,
                        refreshToken = data.refreshToken,
                        userId = data.user.resolvedId(),
                        username = data.user.username,
                        displayName = data.user.displayName,
                        phoneNumber = data.user.phoneNumber.orEmpty(),
                        profilePicture = data.user.profilePicture,
                        about = data.user.about,
                    )
                } else {
                    _authError.value = res.message.ifBlank { "Login failed." }
                }
            } catch (e: Exception) {
                _authError.value = extractErrorMessage(e, "Unable to sign in. Verify your credentials and server URL.")
            } finally {
                _authLoading.value = false
            }
        }
    }

    fun resetPasswordWithRecoveryCode(
        countryCode: String,
        phoneNumber: String,
        recoveryCode: String,
        newPassword: String,
    ) {
        viewModelScope.launch {
            _authLoading.value = true
            _authError.value = null
            try {
                val res = withContext(Dispatchers.IO) {
                    networkClient.api().forgotPassword(
                        ForgotPasswordRequest(
                            countryCode = countryCode,
                            phoneNumber = phoneNumber,
                            recoveryCode = recoveryCode,
                            newPassword = newPassword,
                        )
                    )
                }
                if (res.success) {
                    _recoveryCodeModal.value = res.data?.newRecoveryCode
                    _statusMessage.value = "Password updated. Save your new recovery code."
                } else {
                    _authError.value = res.message
                }
            } catch (e: Exception) {
                _authError.value = extractErrorMessage(e, "Recovery verification failed.")
            } finally {
                _authLoading.value = false
            }
        }
    }

    fun logout() {
        viewModelScope.launch {
            try {
                val refresh = session.value.refreshToken
                withContext(Dispatchers.IO) {
                    networkClient.api().logout(mapOf("refreshToken" to refresh))
                }
            } catch (_: Exception) {
            }
            socketManager.disconnect()
            db.pendingMessageDao().clearAll()
            db.cachedMessageDao().clearAll()
            sessionStore.clearSession()
            _conversations.value = emptyList()
            _messages.value = emptyList()
        }
    }

    fun deleteAccount(password: String) {
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    networkClient.api().deleteAccount(mapOf("password" to password))
                }
                if (res.success) {
                    socketManager.disconnect()
                    db.pendingMessageDao().clearAll()
                    db.cachedMessageDao().clearAll()
                    sessionStore.clearSession()
                    _statusMessage.value = "Account permanently deleted."
                } else {
                    _statusMessage.value = res.message
                }
            } catch (e: Exception) {
                _statusMessage.value = extractErrorMessage(e, "Could not delete account.")
            }
        }
    }

    private suspend fun syncIdentityPublicKey() {
        try {
            val deviceId = sessionStore.getOrCreateDeviceId()
            val pub = withContext(Dispatchers.Default) { e2eeManager.getPublicKeyBase64() }
            withContext(Dispatchers.IO) {
                networkClient.api().upsertEncryptionKey(
                    mapOf("deviceId" to deviceId, "identityPublicKey" to pub, "keyVersion" to 1)
                )
            }
        } catch (_: Exception) {
        }
    }

    fun refreshAllHomeData() {
        viewModelScope.launch {
            loadConversations()
            loadGroups()
            loadStatuses()
            loadCallHistory()
            loadContacts()
        }
    }

    fun loadConversations(archived: Boolean = false) {
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) { networkClient.api().listConversations(1, archived) }
                if (res.success && res.data != null) {
                    _conversations.value = res.data
                    socketManager.joinConversations(res.data.map { it.id })
                }
            } catch (_: Exception) {
            }
        }
    }

    fun togglePin(convId: String) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { networkClient.api().togglePin(convId) } }
            loadConversations()
        }
    }

    fun toggleMute(convId: String) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { networkClient.api().toggleMute(convId) } }
            loadConversations()
        }
    }

    fun toggleArchive(convId: String) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { networkClient.api().toggleArchive(convId) } }
            loadConversations()
        }
    }

    fun clearConversation(convId: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { networkClient.api().clearConversation(convId) }
                db.cachedMessageDao().clearConversation(convId)
            }
            if (activeConversationId == convId) _messages.value = emptyList()
            loadConversations()
        }
    }

    fun openConversation(conv: ConversationDto) {
        activeConversationId = conv.id
        activeIsPrivate = conv.type == "private"
        activePeerUserId = if (activeIsPrivate) {
            conv.participants.firstOrNull { it.resolvedId() != session.value.userId }?.resolvedId()
        } else {
            null
        }
        loadMessages(conv.id)
        socketManager.emitMessageSeen(conv.id)
    }

    fun startPrivateChat(targetUser: UserDto, onReady: (ConversationDto) -> Unit) {
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    networkClient.api().createPrivateConversation(mapOf("targetUserId" to targetUser.resolvedId()))
                }
                val conv = res.data
                if (res.success && conv != null) {
                    loadConversations()
                    openConversation(conv)
                    onReady(conv)
                } else {
                    _statusMessage.value = res.message
                }
            } catch (e: Exception) {
                _statusMessage.value = extractErrorMessage(e, "Failed to open chat.")
            }
        }
    }

    fun loadMessages(conversationId: String, page: Int = 1, searchQuery: String = "") {
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    networkClient.api().listMessages(conversationId, page, 40, searchQuery)
                }
                if (res.success && res.data != null) {
                    val peerKey = activePeerUserId?.let { getOrFetchPeerPublicKey(it) }
                    val decrypted = res.data.map { dto -> dtoToUiMessage(dto, peerKey) }
                    _messages.value = decrypted
                }
            } catch (_: Exception) {
            }
        }
    }

    private suspend fun getOrFetchPeerPublicKey(userId: String): String? {
        db.publicKeyDao().getKey(userId)?.let { return it.identityPublicKey }
        return try {
            val res = withContext(Dispatchers.IO) { networkClient.api().getUserEncryptionKeys(userId) }
            val latest = res.data?.firstOrNull()
            if (latest != null && latest.identityPublicKey.isNotBlank()) {
                db.publicKeyDao().upsertKey(PublicKeyEntity(userId, latest.identityPublicKey, latest.keyVersion))
                latest.identityPublicKey
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun dtoToUiMessage(dto: MessageDto, peerKey: String?): UiMessage {
        val myId = session.value.userId
        val senderId = dto.resolvedSenderId()
        var body = dto.groupText
        var isDecrypted = true

        if (dto.deletedForAll) {
            body = "This message was deleted"
        } else if (dto.encryptedContent != null && dto.encryptedContent.ciphertext.isNotBlank()) {
            val enc = dto.encryptedContent
            val payload = E2eeCipherPayload(
                ciphertext = enc.ciphertext,
                iv = enc.iv,
                authTag = enc.authTag,
                senderPublicKey = enc.senderPublicKey,
                keyVersion = enc.keyVersion,
                algorithm = enc.algorithm,
            )
            // If I sent the message, decrypt using the peer's public key; otherwise use sender's public key
            val keyToUse = if (senderId == myId) peerKey else enc.senderPublicKey.ifBlank { peerKey }
            body = try {
                e2eeManager.decryptPayload(payload, keyToUse)
            } catch (_: Exception) {
                isDecrypted = false
                "Encrypted message (key mismatch or rotated device key)"
            }
        }

        return UiMessage(
            id = dto.resolvedId(),
            conversationId = dto.conversationId,
            senderId = senderId,
            senderName = dto.resolvedSenderName(),
            messageType = dto.messageType,
            body = body,
            isDecrypted = isDecrypted,
            mediaUrl = dto.mediaUrl,
            mediaDurationMs = dto.mediaDurationMs,
            fileName = dto.fileName,
            reactions = dto.reactions,
            isDelivered = dto.deliveredTo.isNotEmpty(),
            isSeen = dto.seenBy.isNotEmpty(),
            editedAt = dto.editedAt,
            deletedForAll = dto.deletedForAll,
            createdAt = dto.createdAt,
        )
    }

    fun sendTextMessage(plaintext: String, replyToId: String? = null) {
        val convId = activeConversationId ?: return
        val trimmed = plaintext.trim()
        if (trimmed.isEmpty()) return

        val clientMsgId = UUID.randomUUID().toString()
        val optimistic = UiMessage(
            id = clientMsgId,
            conversationId = convId,
            senderId = session.value.userId,
            senderName = session.value.displayName,
            messageType = "text",
            body = trimmed,
            isDecrypted = true,
            mediaUrl = "",
            mediaDurationMs = 0,
            fileName = "",
            reactions = emptyList(),
            isDelivered = false,
            isSeen = false,
            editedAt = null,
            deletedForAll = false,
            createdAt = "",
            isPendingOffline = !socketConnected.value,
        )
        _messages.value = _messages.value + optimistic

        viewModelScope.launch {
            val sent = dispatchMessagePayload(
                PendingMessageEntity(
                    clientMessageId = clientMsgId,
                    conversationId = convId,
                    isPrivateChat = activeIsPrivate,
                    recipientUserId = activePeerUserId,
                    messageType = "text",
                    plaintext = trimmed,
                    replyToId = replyToId,
                )
            )
            if (!sent) {
                db.pendingMessageDao().enqueue(
                    PendingMessageEntity(
                        clientMessageId = clientMsgId,
                        conversationId = convId,
                        isPrivateChat = activeIsPrivate,
                        recipientUserId = activePeerUserId,
                        messageType = "text",
                        plaintext = trimmed,
                        replyToId = replyToId,
                    )
                )
            }
        }
    }

    private suspend fun dispatchMessagePayload(item: PendingMessageEntity): Boolean {
        return try {
            var encryptedDto: EncryptedContentDto? = null
            if (item.isPrivateChat) {
                val peerKey = item.recipientUserId?.let { getOrFetchPeerPublicKey(it) }
                    ?: return false
                val encrypted = withContext(Dispatchers.Default) {
                    e2eeManager.encryptForRecipient(item.plaintext.ifBlank { "[Media]" }, peerKey)
                }
                encryptedDto = EncryptedContentDto(
                    ciphertext = encrypted.ciphertext,
                    iv = encrypted.iv,
                    authTag = encrypted.authTag,
                    senderPublicKey = encrypted.senderPublicKey,
                    keyVersion = encrypted.keyVersion,
                    algorithm = encrypted.algorithm,
                )
            }

            val req = SendMessageRequest(
                conversationId = item.conversationId,
                messageType = item.messageType,
                encryptedContent = encryptedDto,
                groupText = if (!item.isPrivateChat) item.plaintext else "",
                mediaUrl = item.mediaUrl,
                mediaPublicId = item.mediaPublicId,
                mediaMimeType = item.mediaMimeType,
                mediaSize = item.mediaSize,
                mediaDurationMs = item.mediaDurationMs,
                fileName = item.fileName,
                replyTo = item.replyToId,
                clientMessageId = item.clientMessageId,
            )

            val res = withContext(Dispatchers.IO) { networkClient.api().sendMessage(req) }
            if (res.success && res.data != null) {
                loadMessages(item.conversationId)
                loadConversations()
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    private suspend fun flushPendingOfflineMessages() {
        val pending = db.pendingMessageDao().getAllPending()
        for (item in pending) {
            if (dispatchMessagePayload(item)) {
                db.pendingMessageDao().remove(item.clientMessageId)
            }
        }
    }

    fun sendMediaFromUri(uri: Uri, messageType: String, mimeType: String, fileName: String) {
        val convId = activeConversationId ?: return
        viewModelScope.launch {
            try {
                val ctx = getApplication<Application>()
                val bytes = if (messageType == "image") {
                    withContext(Dispatchers.Default) { VoiceRecorderPlayer.compressImageUri(ctx, uri) }
                } else {
                    withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
                } ?: return@launch

                val part = MultipartBody.Part.createFormData(
                    "file",
                    fileName,
                    bytes.toRequestBody(mimeType.toMediaTypeOrNull())
                )
                val uploadRes = withContext(Dispatchers.IO) { networkClient.api().uploadMessageMedia(part) }
                val uploaded = uploadRes.data ?: return@launch

                dispatchMessagePayload(
                    PendingMessageEntity(
                        clientMessageId = UUID.randomUUID().toString(),
                        conversationId = convId,
                        isPrivateChat = activeIsPrivate,
                        recipientUserId = activePeerUserId,
                        messageType = messageType,
                        plaintext = fileName,
                        mediaUrl = uploaded.mediaUrl,
                        mediaPublicId = uploaded.mediaPublicId,
                        mediaMimeType = uploaded.mediaMimeType,
                        mediaSize = uploaded.mediaSize,
                        mediaDurationMs = uploaded.mediaDurationMs,
                        fileName = uploaded.fileName,
                    )
                )
            } catch (e: Exception) {
                _statusMessage.value = extractErrorMessage(e, "Media upload failed.")
            }
        }
    }

    fun sendVoiceFile(file: File, durationMs: Long) {
        val convId = activeConversationId ?: return
        viewModelScope.launch {
            try {
                val part = MultipartBody.Part.createFormData(
                    "file",
                    file.name,
                    file.asRequestBody("audio/mp4".toMediaTypeOrNull())
                )
                val uploadRes = withContext(Dispatchers.IO) { networkClient.api().uploadMessageMedia(part) }
                val uploaded = uploadRes.data ?: return@launch
                dispatchMessagePayload(
                    PendingMessageEntity(
                        clientMessageId = UUID.randomUUID().toString(),
                        conversationId = convId,
                        isPrivateChat = activeIsPrivate,
                        recipientUserId = activePeerUserId,
                        messageType = "voice",
                        plaintext = "Voice message",
                        mediaUrl = uploaded.mediaUrl,
                        mediaPublicId = uploaded.mediaPublicId,
                        mediaMimeType = uploaded.mediaMimeType,
                        mediaSize = uploaded.mediaSize,
                        mediaDurationMs = durationMs,
                        fileName = file.name,
                    )
                )
                file.delete()
            } catch (e: Exception) {
                _statusMessage.value = extractErrorMessage(e, "Voice upload failed.")
            }
        }
    }

    fun emitTyping(isTyping: Boolean) {
        activeConversationId?.let { socketManager.emitTyping(it, isTyping) }
    }

    fun reactToMessage(messageId: String, emoji: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { networkClient.api().reactMessage(messageId, mapOf("emoji" to emoji)) }
            }
            activeConversationId?.let { loadMessages(it) }
        }
    }

    fun editMessage(messageId: String, newPlaintext: String) {
        viewModelScope.launch {
            try {
                val body = mutableMapOf<String, Any>()
                if (activeIsPrivate) {
                    val peerKey = activePeerUserId?.let { getOrFetchPeerPublicKey(it) } ?: return@launch
                    val enc = e2eeManager.encryptForRecipient(newPlaintext, peerKey)
                    body["encryptedContent"] = EncryptedContentDto(
                        ciphertext = enc.ciphertext,
                        iv = enc.iv,
                        authTag = enc.authTag,
                        senderPublicKey = enc.senderPublicKey,
                    )
                } else {
                    body["groupText"] = newPlaintext
                }
                withContext(Dispatchers.IO) { networkClient.api().editMessage(messageId, body) }
                activeConversationId?.let { loadMessages(it) }
            } catch (_: Exception) {
            }
        }
    }

    fun deleteMessage(messageId: String, forEveryone: Boolean) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { networkClient.api().deleteMessage(messageId, forEveryone) }
            }
            activeConversationId?.let { loadMessages(it) }
        }
    }

    fun searchUsers(query: String, countryCode: String = "LK") {
        viewModelScope.launch {
            if (query.trim().length < 2) {
                _searchResults.value = emptyList()
                return@launch
            }
            try {
                val res = withContext(Dispatchers.IO) { networkClient.api().searchUsers(query.trim(), countryCode) }
                _searchResults.value = res.data.orEmpty()
            } catch (_: Exception) {
                _searchResults.value = emptyList()
            }
        }
    }

    fun loadContacts() {
        viewModelScope.launch {
            runCatching {
                val res = withContext(Dispatchers.IO) { networkClient.api().getContacts() }
                if (res.success && res.data != null) _contacts.value = res.data
            }
        }
    }

    fun syncDevicePhoneContacts(context: Context) {
        viewModelScope.launch {
            val numbers = withContext(Dispatchers.IO) {
                val list = mutableListOf<String>()
                val cursor = context.contentResolver.query(
                    ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                    arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                    null,
                    null,
                    null
                )
                cursor?.use {
                    val idx = it.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    while (it.moveToNext() && list.size < 150) {
                        if (idx >= 0) list.add(it.getString(idx))
                    }
                }
                list
            }
            if (numbers.isEmpty()) {
                _statusMessage.value = "No phone numbers found in device contacts."
                return@launch
            }
            try {
                val res = withContext(Dispatchers.IO) {
                    networkClient.api().syncContacts(mapOf("phoneNumbers" to numbers, "countryCode" to "LK"))
                }
                _statusMessage.value = res.message
                loadContacts()
            } catch (e: Exception) {
                _statusMessage.value = extractErrorMessage(e, "Contact sync failed.")
            }
        }
    }

    fun blockUser(targetUserId: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) { networkClient.api().blockUser(mapOf("targetUserId" to targetUserId)) }
            }
            loadBlockedUsers()
            _statusMessage.value = "User blocked."
        }
    }

    fun unblockUser(targetUserId: String) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { networkClient.api().unblockUser(targetUserId) } }
            loadBlockedUsers()
        }
    }

    fun loadBlockedUsers() {
        viewModelScope.launch {
            runCatching {
                val res = withContext(Dispatchers.IO) { networkClient.api().getBlockedUsers() }
                if (res.success && res.data != null) _blockedUsers.value = res.data
            }
        }
    }

    fun reportUser(targetUserId: String, reason: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    networkClient.api().submitReport(mapOf("reportedUserId" to targetUserId, "reason" to reason))
                }
                _statusMessage.value = "Report submitted."
            }
        }
    }

    fun loadGroups() {
        viewModelScope.launch {
            runCatching {
                val res = withContext(Dispatchers.IO) { networkClient.api().listGroups() }
                if (res.success && res.data != null) _groups.value = res.data
            }
        }
    }

    fun createGroup(name: String, description: String, memberIds: List<String>, onCreated: () -> Unit) {
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    networkClient.api().createGroup(CreateGroupRequest(name, description, memberIds))
                }
                if (res.success) {
                    loadGroups()
                    loadConversations()
                    onCreated()
                }
            } catch (e: Exception) {
                _statusMessage.value = extractErrorMessage(e, "Group creation failed.")
            }
        }
    }

    fun loadGroupDetail(groupId: String) {
        viewModelScope.launch {
            runCatching {
                val res = withContext(Dispatchers.IO) { networkClient.api().getGroupDetails(groupId) }
                if (res.success) _activeGroupDetail.value = res.data
            }
        }
    }

    fun leaveGroup(groupId: String, onLeft: () -> Unit) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { networkClient.api().leaveGroup(groupId) } }
            loadGroups()
            loadConversations()
            onLeft()
        }
    }

    fun loadStatuses() {
        viewModelScope.launch {
            runCatching {
                val res = withContext(Dispatchers.IO) { networkClient.api().getStatusFeed() }
                if (res.success && res.data != null) _statuses.value = res.data
            }
        }
    }

    fun postTextStatus(text: String, bgHex: String) {
        viewModelScope.launch {
            runCatching {
                withContext(Dispatchers.IO) {
                    networkClient.api().createTextStatus(
                        mapOf("type" to "text", "textContent" to text, "backgroundColor" to bgHex, "privacy" to "contacts")
                    )
                }
            }
            loadStatuses()
        }
    }

    fun postMediaStatus(uri: Uri, caption: String, isVideo: Boolean) {
        viewModelScope.launch {
            try {
                val ctx = getApplication<Application>()
                val bytes = if (!isVideo) {
                    withContext(Dispatchers.Default) { VoiceRecorderPlayer.compressImageUri(ctx, uri) }
                } else {
                    withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)?.use { it.readBytes() } }
                } ?: return@launch

                val mime = if (isVideo) "video/mp4" else "image/jpeg"
                val filePart = MultipartBody.Part.createFormData(
                    "media",
                    if (isVideo) "status.mp4" else "status.jpg",
                    bytes.toRequestBody(mime.toMediaTypeOrNull())
                )
                withContext(Dispatchers.IO) {
                    networkClient.api().createMediaStatus(
                        media = filePart,
                        type = (if (isVideo) "video" else "image").toRequestBody("text/plain".toMediaTypeOrNull()),
                        caption = caption.toRequestBody("text/plain".toMediaTypeOrNull()),
                        privacy = "contacts".toRequestBody("text/plain".toMediaTypeOrNull()),
                    )
                }
                loadStatuses()
            } catch (e: Exception) {
                _statusMessage.value = extractErrorMessage(e, "Failed to post status.")
            }
        }
    }

    fun markStatusViewed(statusId: String) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { networkClient.api().viewStatus(statusId) } }
            loadStatuses()
        }
    }

    fun deleteStatus(statusId: String) {
        viewModelScope.launch {
            runCatching { withContext(Dispatchers.IO) { networkClient.api().deleteStatus(statusId) } }
            loadStatuses()
        }
    }

    fun loadCallHistory() {
        viewModelScope.launch {
            runCatching {
                val res = withContext(Dispatchers.IO) { networkClient.api().getCallHistory() }
                if (res.success && res.data != null) _callHistory.value = res.data
            }
        }
    }

    fun updateProfile(displayName: String, username: String, about: String, privacy: PrivacySettingsDto) {
        viewModelScope.launch {
            try {
                val res = withContext(Dispatchers.IO) {
                    networkClient.api().updateProfile(
                        UpdateProfileRequest(
                            displayName = displayName,
                            username = username,
                            about = about,
                            privacySettings = privacy,
                        )
                    )
                }
                val updated = res.data
                if (res.success && updated != null) {
                    sessionStore.updateUserProfile(
                        updated.displayName,
                        updated.username,
                        updated.about,
                        updated.profilePicture,
                    )
                    _statusMessage.value = "Profile saved."
                } else {
                    _statusMessage.value = res.message
                }
            } catch (e: Exception) {
                _statusMessage.value = extractErrorMessage(e, "Profile update failed.")
            }
        }
    }

    fun uploadAvatar(uri: Uri) {
        viewModelScope.launch {
            try {
                val ctx = getApplication<Application>()
                val bytes = withContext(Dispatchers.Default) { VoiceRecorderPlayer.compressImageUri(ctx, uri, 720, 82) }
                    ?: return@launch
                val part = MultipartBody.Part.createFormData(
                    "avatar",
                    "avatar.jpg",
                    bytes.toRequestBody("image/jpeg".toMediaTypeOrNull())
                )
                val res = withContext(Dispatchers.IO) { networkClient.api().uploadAvatar(part) }
                val updated = res.data
                if (res.success && updated != null) {
                    sessionStore.updateUserProfile(
                        updated.displayName,
                        updated.username,
                        updated.about,
                        updated.profilePicture,
                    )
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun handleSocketEvent(event: SocketEvent) {
        when (event) {
            is SocketEvent.NewMessage -> {
                val convId = event.json.optString("conversationId")
                val msgId = event.json.optString("_id")
                socketManager.emitMessageDelivered(msgId, convId)
                if (convId == activeConversationId) {
                    loadMessages(convId)
                    socketManager.emitMessageSeen(convId, msgId)
                }
                loadConversations()
            }
            is SocketEvent.MessageDelivered,
            is SocketEvent.MessageSeen,
            is SocketEvent.MessageDeleted,
            is SocketEvent.MessageReaction -> {
                activeConversationId?.let { loadMessages(it) }
                loadConversations()
            }
            is SocketEvent.Typing -> {
                if (event.conversationId == activeConversationId && event.userId != session.value.userId) {
                    _typingUsers.value = if (event.isTyping) {
                        _typingUsers.value + event.userId
                    } else {
                        _typingUsers.value - event.userId
                    }
                }
            }
            is SocketEvent.Presence -> {
                loadConversations()
            }
            else -> Unit
        }
    }

    private fun extractErrorMessage(e: Exception, fallback: String): String {
        if (e is retrofit2.HttpException) {
            val raw = e.response()?.errorBody()?.string()
            if (!raw.isNullOrBlank()) {
                return runCatching { JSONObject(raw).optString("message").ifBlank { fallback } }.getOrDefault(fallback)
            }
        }
        return e.localizedMessage ?: fallback
    }
}
