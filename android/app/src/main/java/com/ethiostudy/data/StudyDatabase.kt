package com.ethiostudy.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey val id: String,
    val title: String,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
)

@Entity(tableName = "messages")
data class MessageEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "chat_id")
    val chatId: String,
    val role: String,
    @ColumnInfo(name = "thinking_mode")
    val thinkingMode: String,
    val content: String,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
)

@Entity(tableName = "memories")
data class MemoryEntity(
    @PrimaryKey val id: String,
    val fact: String,
    val enabled: Boolean = true,
)

@Entity(tableName = "entitlement")
data class EntitlementEntity(
    @PrimaryKey val id: Int = 1,
    @ColumnInfo(name = "is_pro")
    val isPro: Boolean = false,
    @ColumnInfo(name = "free_chats_used")
    val freeChatsUsed: Int = 0,
    @ColumnInfo(name = "free_chat_date")
    val freeChatDate: String,
    @ColumnInfo(name = "license_token")
    val licenseToken: String? = null,
    @ColumnInfo(name = "verified_at")
    val verifiedAt: Long? = null,
)

@Dao
interface StudyDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChat(chat: ChatEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(message: MessageEntity)

    @Query("SELECT * FROM chats ORDER BY updated_at DESC")
    suspend fun chats(): List<ChatEntity>

    @Query("SELECT * FROM messages WHERE chat_id = :chatId ORDER BY created_at")
    suspend fun messages(chatId: String): List<MessageEntity>

    @Query("SELECT * FROM entitlement WHERE id = 1")
    suspend fun entitlement(): EntitlementEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveEntitlement(entitlement: EntitlementEntity)
}

@Database(
    entities = [ChatEntity::class, MessageEntity::class, MemoryEntity::class, EntitlementEntity::class],
    version = 2,
)
abstract class StudyDatabase : RoomDatabase() {
    abstract fun studyDao(): StudyDao

    companion object {
        val MIGRATION_1 = Migration(1, 2) { db ->
            db.execSQL(
                """
                CREATE VIRTUAL TABLE IF NOT EXISTS source_chunks USING fts5(
                    doc_name, page_num, chunk_text
                )
                """.trimIndent()
            )
        }
    }
}

