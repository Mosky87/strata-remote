package com.strata.remote.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/** One persisted conversation. [id] doubles as the chat key ("chat-<modelId>"). */
@Entity(tableName = "conversations")
data class ConversationEntity(
    @PrimaryKey val id: String,
    val modelId: String,
    val updatedAt: Long,
)

/**
 * One chat bubble. Rows are ordered by [id] (autoincrement = insertion order),
 * which is what the display list needs; role is "user" | "assistant" | "tool".
 */
@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ConversationEntity::class,
            parentColumns = ["id"],
            childColumns = ["conversationId"],
            onDelete = ForeignKey.CASCADE,
        )
    ],
    indices = [Index("conversationId")],
)
data class MessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val conversationId: String,
    val role: String,
    val text: String,
    /** JSON list of Attachment (see data/Models.kt), or null. Added in schema v2. */
    val attachments: String? = null,
)

/** Projection for the message query: only what the UI shows. */
data class MessageRow(val role: String, val text: String, val attachments: String?)

@Dao
interface ConversationDao {

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun getConversation(id: String): ConversationEntity?

    @Query("SELECT role, text, attachments FROM messages WHERE conversationId = :id ORDER BY id")
    suspend fun getMessages(id: String): List<MessageRow>

    /** Newest first: what a future "history" screen would list. */
    @Query("SELECT * FROM conversations ORDER BY updatedAt DESC")
    suspend fun getAllConversations(): List<ConversationEntity>

    @Upsert
    suspend fun upsertConversation(conversation: ConversationEntity)

    @Insert
    suspend fun insertMessages(messages: List<MessageEntity>)

    @Query("DELETE FROM messages WHERE conversationId = :id")
    suspend fun deleteMessages(id: String)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteConversation(id: String)

    /** Swap a conversation's messages atomically (save = replace, chat is append-only in spirit). */
    @Transaction
    suspend fun replaceConversation(conversation: ConversationEntity, messages: List<MessageEntity>) {
        upsertConversation(conversation)
        deleteMessages(conversation.id)
        insertMessages(messages)
    }
}

@Database(
    entities = [ConversationEntity::class, MessageEntity::class],
    version = 2,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun conversationDao(): ConversationDao

    companion object {
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE messages ADD COLUMN attachments TEXT")
            }
        }

        @Volatile
        private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "strata.db",
                ).addMigrations(MIGRATION_1_2).build().also { instance = it }
            }
    }
}