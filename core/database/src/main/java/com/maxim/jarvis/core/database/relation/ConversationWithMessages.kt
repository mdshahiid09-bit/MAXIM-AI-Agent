package com.maxim.jarvis.core.database.relation

import androidx.room.Embedded
import androidx.room.Relation
import com.maxim.jarvis.core.database.entity.ConversationEntity
import com.maxim.jarvis.core.database.entity.MessageEntity

/**
 * Room relation grouping a [ConversationEntity] with all of its [MessageEntity] entries.
 */
data class ConversationWithMessages(
    @Embedded
    val conversation: ConversationEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "conversationId",
    )
    val messages: List<MessageEntity>,
)
