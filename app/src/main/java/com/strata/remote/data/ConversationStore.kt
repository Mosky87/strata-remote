package com.strata.remote.data

import android.content.Context
import com.strata.remote.data.db.AppDatabase
import com.strata.remote.data.db.ConversationEntity
import com.strata.remote.data.db.MessageEntity

/**
 * Persists conversations in Room (see data/db/ConversationDb.kt): one row per
 * conversation, one row per bubble, cascading delete. The API is suspend-based;
 * the ViewModel calls it from viewModelScope.
 *
 * The old skeleton format (plain JSON files under filesDir/conversations/) is
 * not migrated: the schema was development-stage and the chats are throwaway.
 */
class ConversationStore(context: Context) {

    private val dao = AppDatabase.getInstance(context).conversationDao()

    suspend fun load(conversationId: String): List<UiMessage>? {
        if (dao.getConversation(conversationId) == null) return null
        return runCatching {
            dao.getMessages(conversationId).map { UiMessage(role = it.role, text = it.text) }
        }.getOrNull()
    }

    suspend fun save(conversationId: String, modelId: String, messages: List<UiMessage>) {
        if (messages.isEmpty()) return
        runCatching {
            dao.replaceConversation(
                conversation = ConversationEntity(
                    id = conversationId,
                    modelId = modelId,
                    updatedAt = System.currentTimeMillis(),
                ),
                messages = messages.map {
                    MessageEntity(conversationId = conversationId, role = it.role, text = it.text)
                },
            )
        }
    }

    suspend fun delete(conversationId: String) {
        runCatching { dao.deleteConversation(conversationId) }
    }
}