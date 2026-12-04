package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "pending_messages")
data class PendingMessageEntity(
    @PrimaryKey val clientMessageId: String,
    val conversationId: String,
    val isPrivateChat: Boolean,
    val recipientUserId: String?,
    val messageType: String,
    val plaintext: String,
    val mediaUrl: String = "",
    val mediaPublicId: String = "",
    val mediaMimeType: String = "",
    val mediaSize: Long = 0,
    val mediaDurationMs: Long = 0,
    val fileName: String = "",
    val replyToId: String? = null,
    val createdAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "public_keys")
data class PublicKeyEntity(
    @PrimaryKey val userId: String,
    val identityPublicKey: String,
    val keyVersion: Int,
    val updatedAtMs: Long = System.currentTimeMillis(),
)

@Entity(tableName = "cached_messages")
data class CachedMessageEntity(
    @PrimaryKey val id: String,
    val conversationId: String,
    val senderId: String,
    val senderName: String,
    val messageType: String,
    val displayBody: String,
    val mediaUrl: String,
    val mediaDurationMs: Long,
    val fileName: String,
    val createdAtIso: String,
    val isDelivered: Boolean,
    val isSeen: Boolean,
)
