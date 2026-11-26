package com.maxim.jarvis.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.maxim.jarvis.core.database.entity.ConversationEntity
import com.maxim.jarvis.core.database.relation.ConversationWithMessages
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for [ConversationEntity] and [ConversationWithMessages].
 */
@Dao
interface ConversationDao {

    @Query("SELECT * FROM conversations ORDER BY isPinned DESC, updatedAt DESC")
    fun getAll(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE isArchived = 0 ORDER BY isPinned DESC, updatedAt DESC")
    fun getActive(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE id = :id")
    fun getById(id: String): Flow<ConversationEntity?>

    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun getByIdOnce(id: String): ConversationEntity?

    @Query("SELECT * FROM conversations WHERE isPinned = 1 AND isArchived = 0 ORDER BY updatedAt DESC")
    fun getPinned(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE isArchived = 1 ORDER BY updatedAt DESC")
    fun getArchived(): Flow<List<ConversationEntity>>

    @Query("SELECT * FROM conversations WHERE chatMode = :chatMode AND isArchived = 0 ORDER BY isPinned DESC, updatedAt DESC")
    fun getByChatMode(chatMode: String): Flow<List<ConversationEntity>>

    @Query(
        """
        SELECT * FROM conversations
        WHERE title LIKE '%' || :query || '%'
           OR COALESCE(lastMessagePreview, '') LIKE '%' || :query || '%'
        ORDER BY isPinned DESC, updatedAt DESC
        """,
    )
    fun search(query: String): Flow<List<ConversationEntity>>

    @Transaction
    @Query("SELECT * FROM conversations WHERE id = :id")
    fun getConversationWithMessages(id: String): Flow<ConversationWithMessages?>

    @Transaction
    @Query("SELECT * FROM conversations WHERE id = :id")
    suspend fun getConversationWithMessagesOnce(id: String): ConversationWithMessages?

    @Transaction
    @Query("SELECT * FROM conversations WHERE isArchived = 0 ORDER BY isPinned DESC, updatedAt DESC")
    fun getAllWithMessages(): Flow<List<ConversationWithMessages>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(conversation: ConversationEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(conversations: List<ConversationEntity>)

    @Update
    suspend fun update(conversation: ConversationEntity)

    @Delete
    suspend fun delete(conversation: ConversationEntity)

    @Query("DELETE FROM conversations WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE conversations SET isPinned = :isPinned, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updatePinStatus(id: String, isPinned: Boolean, updatedAt: Long)

    @Query("UPDATE conversations SET isArchived = :isArchived, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateArchiveStatus(id: String, isArchived: Boolean, updatedAt: Long)

    @Query(
        """
        UPDATE conversations
        SET lastMessagePreview = :lastMessagePreview,
            messageCount = :messageCount,
            tokenCount = :tokenCount,
            updatedAt = :updatedAt
        WHERE id = :id
        """,
    )
    suspend fun updateStats(
        id: String,
        lastMessagePreview: String?,
        messageCount: Int,
        tokenCount: Int,
        updatedAt: Long,
    )

    @Query("DELETE FROM conversations")
    suspend fun deleteAll()
}
