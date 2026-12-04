package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingMessageDao {
    @Query("SELECT * FROM pending_messages ORDER BY createdAtMs ASC")
    suspend fun getAllPending(): List<PendingMessageEntity>

    @Query("SELECT COUNT(*) FROM pending_messages")
    fun observePendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(item: PendingMessageEntity)

    @Query("DELETE FROM pending_messages WHERE clientMessageId = :clientMessageId")
    suspend fun remove(clientMessageId: String)

    @Query("DELETE FROM pending_messages")
    suspend fun clearAll()
}

@Dao
interface PublicKeyDao {
    @Query("SELECT * FROM public_keys WHERE userId = :userId LIMIT 1")
    suspend fun getKey(userId: String): PublicKeyEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKey(entity: PublicKeyEntity)

    @Query("DELETE FROM public_keys")
    suspend fun clearAll()
}

@Dao
interface CachedMessageDao {
    @Query("SELECT * FROM cached_messages WHERE conversationId = :conversationId ORDER BY createdAtIso ASC")
    suspend fun getMessages(conversationId: String): List<CachedMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(items: List<CachedMessageEntity>)

    @Query("DELETE FROM cached_messages WHERE conversationId = :conversationId")
    suspend fun clearConversation(conversationId: String)

    @Query("DELETE FROM cached_messages")
    suspend fun clearAll()
}
