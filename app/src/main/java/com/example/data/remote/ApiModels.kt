package com.example.data.remote

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class ApiResponse<T>(
    val success: Boolean = false,
    val message: String = "",
    val data: T? = null,
)

@JsonClass(generateAdapter = true)
data class HealthDto(
    val success: Boolean = false,
    val service: String = "",
    val status: String = "",
    val timestamp: String = "",
)

@JsonClass(generateAdapter = true)
data class PrivacySettingsDto(
    val phoneVisibility: String = "contacts",
    val lastSeenVisibility: String = "everyone",
    val onlineVisibility: String = "everyone",
    val profilePhotoVisibility: String = "everyone",
)

@JsonClass(generateAdapter = true)
data class UserDto(
    val id: String = "",
    @Json(name = "_id") val mongoId: String = "",
    val username: String = "",
    val displayName: String = "",
    val phoneNumber: String? = null,
    val profilePicture: String = "",
    val about: String = "",
    val isOnline: Boolean = false,
    val lastSeen: String? = null,
) {
    fun resolvedId(): String = id.ifBlank { mongoId }
}

@JsonClass(generateAdapter = true)
data class AuthDataDto(
    val user: UserDto,
    val accessToken: String,
    val refreshToken: String,
    val recoveryCode: String? = null,
    val recoveryNotice: String? = null,
)

@JsonClass(generateAdapter = true)
data class RefreshDataDto(
    val accessToken: String,
    val refreshToken: String,
)

@JsonClass(generateAdapter = true)
data class ForgotPasswordDataDto(
    val newRecoveryCode: String = "",
)

@JsonClass(generateAdapter = true)
data class EncryptedContentDto(
    val ciphertext: String = "",
    val iv: String = "",
    val authTag: String = "",
    val senderPublicKey: String = "",
    val keyVersion: Int = 1,
    val algorithm: String = "ECDH-P256-HKDF-SHA256-AES256GCM",
)

@JsonClass(generateAdapter = true)
data class ReactionDto(
    val userId: String = "",
    val emoji: String = "",
)

@JsonClass(generateAdapter = true)
data class DeliveryStampDto(
    val userId: String = "",
    val deliveredAt: String? = null,
    val seenAt: String? = null,
)

@JsonClass(generateAdapter = true)
data class MessageDto(
    val id: String = "",
    @Json(name = "_id") val mongoId: String = "",
    val conversationId: String = "",
    val senderId: Any? = null,
    val clientMessageId: String? = null,
    val messageType: String = "text",
    val encryptedContent: EncryptedContentDto? = null,
    val groupText: String = "",
    val mediaUrl: String = "",
    val mediaPublicId: String = "",
    val mediaMimeType: String = "",
    val mediaSize: Long = 0,
    val mediaDurationMs: Long = 0,
    val fileName: String = "",
    val reactions: List<ReactionDto> = emptyList(),
    val deliveredTo: List<DeliveryStampDto> = emptyList(),
    val seenBy: List<DeliveryStampDto> = emptyList(),
    val editedAt: String? = null,
    val deletedForAll: Boolean = false,
    val createdAt: String = "",
) {
    fun resolvedId(): String = id.ifBlank { mongoId }

    fun resolvedSenderId(): String = when (senderId) {
        is String -> senderId
        is Map<*, *> -> (senderId["_id"] as? String) ?: (senderId["id"] as? String).orEmpty()
        else -> ""
    }

    fun resolvedSenderName(): String = when (senderId) {
        is Map<*, *> -> (senderId["displayName"] as? String) ?: (senderId["username"] as? String).orEmpty()
        else -> ""
    }
}

@JsonClass(generateAdapter = true)
data class GroupSettingsDto(
    val onlyAdminsCanMessage: Boolean = false,
    val onlyAdminsCanEditInfo: Boolean = true,
    val allowMemberInvite: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class GroupDto(
    val id: String = "",
    @Json(name = "_id") val mongoId: String = "",
    val name: String = "",
    val description: String = "",
    val avatarUrl: String = "",
    val admins: List<String> = emptyList(),
    val settings: GroupSettingsDto = GroupSettingsDto(),
    val conversationId: String? = null,
) {
    fun resolvedId(): String = id.ifBlank { mongoId }
}

@JsonClass(generateAdapter = true)
data class GroupMemberDto(
    val role: String = "member",
    val joinedAt: String = "",
    val user: UserDto,
)

@JsonClass(generateAdapter = true)
data class GroupDetailDto(
    val id: String = "",
    val name: String = "",
    val description: String = "",
    val avatarUrl: String = "",
    val admins: List<String> = emptyList(),
    val settings: GroupSettingsDto = GroupSettingsDto(),
    val conversationId: String? = null,
    val members: List<GroupMemberDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class ConversationDto(
    val id: String = "",
    val type: String = "private",
    val participants: List<UserDto> = emptyList(),
    val group: GroupDto? = null,
    val lastMessage: MessageDto? = null,
    val lastMessageAt: String = "",
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val isMuted: Boolean = false,
    val unreadCount: Int = 0,
)

@JsonClass(generateAdapter = true)
data class EncryptionKeyDto(
    val userId: String = "",
    val deviceId: String = "",
    val identityPublicKey: String = "",
    val keyVersion: Int = 1,
    val algorithm: String = "",
)

@JsonClass(generateAdapter = true)
data class ContactDto(
    val id: String = "",
    val nickname: String = "",
    val user: UserDto,
)

@JsonClass(generateAdapter = true)
data class BlockedUserDto(
    val id: String = "",
    val reason: String = "",
    val createdAt: String = "",
    val user: UserDto,
)

@JsonClass(generateAdapter = true)
data class StatusDto(
    val id: String = "",
    val user: UserDto,
    val type: String = "text",
    val textContent: String = "",
    val backgroundColor: String = "#0D2038",
    val mediaUrl: String = "",
    val caption: String = "",
    val privacy: String = "contacts",
    val viewsCount: Int = 0,
    val hasViewed: Boolean = false,
    val createdAt: String = "",
    val expiresAt: String = "",
    val isMine: Boolean = false,
)

@JsonClass(generateAdapter = true)
data class StatusViewerDto(
    val viewedAt: String = "",
    val user: UserDto,
)

@JsonClass(generateAdapter = true)
data class IceServerDto(
    val urls: String = "",
    val username: String? = null,
    val credential: String? = null,
)

@JsonClass(generateAdapter = true)
data class IceConfigResponseDto(
    val iceServers: List<IceServerDto> = emptyList(),
)

@JsonClass(generateAdapter = true)
data class CallDto(
    val id: String = "",
    val callType: String = "voice",
    val status: String = "ended",
    val direction: String = "outgoing",
    val caller: UserDto,
    val callees: List<UserDto> = emptyList(),
    val startedAt: String = "",
    val durationSeconds: Int = 0,
)

@JsonClass(generateAdapter = true)
data class UploadMediaResponseDto(
    val mediaUrl: String = "",
    val mediaPublicId: String = "",
    val mediaMimeType: String = "",
    val mediaSize: Long = 0,
    val mediaDurationMs: Long = 0,
    val fileName: String = "",
)

@JsonClass(generateAdapter = true)
data class RegisterRequest(
    val countryCode: String,
    val phoneNumber: String,
    val username: String,
    val displayName: String,
    val password: String,
    val deviceId: String,
    val deviceName: String,
    val identityPublicKey: String,
)

@JsonClass(generateAdapter = true)
data class LoginRequest(
    val countryCode: String,
    val phoneNumber: String,
    val password: String,
    val deviceId: String,
    val deviceName: String,
)

@JsonClass(generateAdapter = true)
data class RefreshRequest(
    val refreshToken: String,
    val deviceId: String,
)

@JsonClass(generateAdapter = true)
data class ForgotPasswordRequest(
    val countryCode: String,
    val phoneNumber: String,
    val recoveryCode: String,
    val newPassword: String,
)

@JsonClass(generateAdapter = true)
data class SendMessageRequest(
    val conversationId: String,
    val messageType: String,
    val encryptedContent: EncryptedContentDto? = null,
    val groupText: String = "",
    val mediaUrl: String = "",
    val mediaPublicId: String = "",
    val mediaMimeType: String = "",
    val mediaSize: Long = 0,
    val mediaDurationMs: Long = 0,
    val fileName: String = "",
    val replyTo: String? = null,
    val clientMessageId: String? = null,
)

@JsonClass(generateAdapter = true)
data class CreateGroupRequest(
    val name: String,
    val description: String,
    val memberIds: List<String>,
)

@JsonClass(generateAdapter = true)
data class UpdateProfileRequest(
    val displayName: String? = null,
    val username: String? = null,
    val about: String? = null,
    val privacySettings: PrivacySettingsDto? = null,
)
