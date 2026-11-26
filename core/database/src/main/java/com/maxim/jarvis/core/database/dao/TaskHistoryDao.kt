package com.maxim.jarvis.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.maxim.jarvis.core.database.entity.TaskHistoryEntity
import kotlinx.coroutines.flow.Flow
import java.util.Date

/**
 * Data Access Object for [TaskHistoryEntity] with date range and agent filters.
 */
@Dao
interface TaskHistoryDao {

    @Query("SELECT * FROM task_history ORDER BY startedAt DESC")
    fun getAll(): Flow<List<TaskHistoryEntity>>

    @Query("SELECT * FROM task_history WHERE id = :id")
    fun getById(id: String): Flow<TaskHistoryEntity?>

    @Query("SELECT * FROM task_history WHERE id = :id")
    suspend fun getByIdOnce(id: String): TaskHistoryEntity?

    @Query("SELECT * FROM task_history WHERE status = :status ORDER BY startedAt DESC")
    fun getByStatus(status: String): Flow<List<TaskHistoryEntity>>

    @Query("SELECT * FROM task_history WHERE agentType = :agentType ORDER BY startedAt DESC")
    fun getByAgentType(agentType: String): Flow<List<TaskHistoryEntity>>

    @Query(
        """
        SELECT * FROM task_history
        WHERE startedAt >= :startTime AND startedAt <= :endTime
        ORDER BY startedAt DESC
        """,
    )
    fun getByDateRange(startTime: Long, endTime: Long): Flow<List<TaskHistoryEntity>>

    @Query(
        """
        SELECT * FROM task_history
        WHERE startedAt BETWEEN :startDate AND :endDate
        ORDER BY startedAt DESC
        """,
    )
    fun getByDateWindow(startDate: Date, endDate: Date): Flow<List<TaskHistoryEntity>>

    @Query("SELECT * FROM task_history WHERE startedAt >= :since ORDER BY startedAt DESC")
    fun getSince(since: Long): Flow<List<TaskHistoryEntity>>

    @Query("SELECT * FROM task_history ORDER BY startedAt DESC LIMIT :limit")
    fun getRecent(limit: Int): Flow<List<TaskHistoryEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(tasks: List<TaskHistoryEntity>)

    @Update
    suspend fun update(task: TaskHistoryEntity)

    @Delete
    suspend fun delete(task: TaskHistoryEntity)

    @Query("DELETE FROM task_history WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM task_history WHERE startedAt < :cutoffTime")
    suspend fun deleteOlderThan(cutoffTime: Long)

    @Query("DELETE FROM task_history")
    suspend fun clearAll()
}
