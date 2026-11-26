package com.maxim.jarvis.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.maxim.jarvis.core.database.entity.ReminderEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for [ReminderEntity] with active, upcoming, and due queries.
 */
@Dao
interface ReminderDao {

    @Query("SELECT * FROM reminders ORDER BY scheduledAt ASC")
    fun getAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE id = :id")
    fun getById(id: String): Flow<ReminderEntity?>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun getByIdOnce(id: String): ReminderEntity?

    @Query("SELECT * FROM reminders WHERE isActive = 1 AND isCompleted = 0 ORDER BY scheduledAt ASC")
    fun getActive(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders WHERE isActive = 1 AND isCompleted = 0 ORDER BY scheduledAt ASC")
    suspend fun getActiveOnce(): List<ReminderEntity>

    @Query(
        """
        SELECT * FROM reminders
        WHERE isActive = 1
          AND isCompleted = 0
          AND scheduledAt >= :fromTime
        ORDER BY scheduledAt ASC
        """,
    )
    fun getUpcoming(fromTime: Long): Flow<List<ReminderEntity>>

    @Query(
        """
        SELECT * FROM reminders
        WHERE isActive = 1
          AND isCompleted = 0
          AND scheduledAt <= :currentTime
        ORDER BY scheduledAt ASC
        """,
    )
    suspend fun getDueReminders(currentTime: Long): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE isCompleted = 1 ORDER BY scheduledAt DESC")
    fun getCompleted(): Flow<List<ReminderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(reminder: ReminderEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(reminders: List<ReminderEntity>)

    @Update
    suspend fun update(reminder: ReminderEntity)

    @Delete
    suspend fun delete(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE reminders SET isActive = :isActive WHERE id = :id")
    suspend fun setActive(id: String, isActive: Boolean)

    @Query("UPDATE reminders SET isCompleted = 1, isActive = 0 WHERE id = :id")
    suspend fun markCompleted(id: String)

    @Query("UPDATE reminders SET scheduledAt = :scheduledAt, isCompleted = 0, isActive = 1 WHERE id = :id")
    suspend fun reschedule(id: String, scheduledAt: Long)

    @Query("DELETE FROM reminders")
    suspend fun deleteAll()
}
