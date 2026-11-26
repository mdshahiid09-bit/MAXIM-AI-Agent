package com.maxim.jarvis.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.maxim.jarvis.core.database.entity.MemoryEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for [MemoryEntity] including keyword and importance-ranked retrieval.
 */
@Dao
interface MemoryDao {

    @Query("SELECT * FROM memories WHERE isActive = 1 ORDER BY importance DESC, lastAccessedAt DESC")
    fun getAll(): Flow<List<MemoryEntity>>

    @Query("SELECT * FROM memories WHERE id = :id")
    fun getById(id: String): Flow<MemoryEntity?>

    @Query("SELECT * FROM memories WHERE id = :id")
    suspend fun getByIdOnce(id: String): MemoryEntity?

    @Query(
        """
        SELECT * FROM memories
        WHERE personaId = :personaId AND isActive = 1
        ORDER BY importance DESC, lastAccessedAt DESC
        """,
    )
    fun getByPersonaId(personaId: String): Flow<List<MemoryEntity>>

    @Query(
        """
        SELECT * FROM memories
        WHERE (personaId = :personaId OR personaId IS NULL) AND isActive = 1
        ORDER BY importance DESC, lastAccessedAt DESC
        """,
    )
    fun getForPersonaOrGlobal(personaId: String): Flow<List<MemoryEntity>>

    @Query(
        """
        SELECT * FROM memories
        WHERE isActive = 1
          AND (
              content LIKE '%' || :query || '%'
              OR tags LIKE '%' || :query || '%'
              OR category LIKE '%' || :query || '%'
          )
        ORDER BY importance DESC, lastAccessedAt DESC
        """,
    )
    fun search(query: String): Flow<List<MemoryEntity>>

    @Query(
        """
        SELECT * FROM memories
        WHERE category = :category AND isActive = 1
        ORDER BY importance DESC, lastAccessedAt DESC
        """,
    )
    fun getByCategory(category: String): Flow<List<MemoryEntity>>

    @Query(
        """
        SELECT * FROM memories
        WHERE isActive = 1
          AND (
              :query = ''
              OR content LIKE '%' || :query || '%'
              OR tags LIKE '%' || :query || '%'
              OR category LIKE '%' || :query || '%'
          )
        ORDER BY
            CASE WHEN content LIKE '%' || :query || '%' THEN 1 ELSE 0 END DESC,
            importance DESC,
            accessCount DESC,
            lastAccessedAt DESC
        LIMIT :limit
        """,
    )
    suspend fun getRelevant(query: String, limit: Int): List<MemoryEntity>

    @Query(
        """
        SELECT * FROM memories
        WHERE isActive = 1
          AND (
              :query = ''
              OR content LIKE '%' || :query || '%'
              OR tags LIKE '%' || :query || '%'
              OR category LIKE '%' || :query || '%'
          )
        ORDER BY
            CASE WHEN content LIKE '%' || :query || '%' THEN 1 ELSE 0 END DESC,
            importance DESC,
            accessCount DESC,
            lastAccessedAt DESC
        LIMIT :limit
        """,
    )
    fun observeRelevant(query: String, limit: Int): Flow<List<MemoryEntity>>

    @Query(
        """
        SELECT * FROM memories
        WHERE isActive = 1
        ORDER BY importance DESC, lastAccessedAt DESC
        LIMIT :limit
        """,
    )
    suspend fun getTopImportant(limit: Int): List<MemoryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(memory: MemoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(memories: List<MemoryEntity>)

    @Update
    suspend fun update(memory: MemoryEntity)

    @Delete
    suspend fun delete(memory: MemoryEntity)

    @Query("DELETE FROM memories WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM memories WHERE personaId = :personaId")
    suspend fun clearByPersonaId(personaId: String)

    @Query("UPDATE memories SET accessCount = accessCount + 1, lastAccessedAt = :accessedAt WHERE id = :id")
    suspend fun recordAccess(id: String, accessedAt: Long)

    @Query("DELETE FROM memories")
    suspend fun deleteAll()
}
