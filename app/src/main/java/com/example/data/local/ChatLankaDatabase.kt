package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [PendingMessageEntity::class, PublicKeyEntity::class, CachedMessageEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class ChatLankaDatabase : RoomDatabase() {
    abstract fun pendingMessageDao(): PendingMessageDao
    abstract fun publicKeyDao(): PublicKeyDao
    abstract fun cachedMessageDao(): CachedMessageDao

    companion object {
        @Volatile
        private var instance: ChatLankaDatabase? = null

        fun getInstance(context: Context): ChatLankaDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    ChatLankaDatabase::class.java,
                    "chat_lanka_local.db"
                ).fallbackToDestructiveMigration().build().also { instance = it }
            }
        }
    }
}
