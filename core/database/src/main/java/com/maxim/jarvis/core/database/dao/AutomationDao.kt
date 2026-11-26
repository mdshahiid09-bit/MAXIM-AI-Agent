package com.maxim.jarvis.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.maxim.jarvis.core.database.entity.AutomationRoutineEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for [AutomationRoutineEntity].
 */
@Dao
interface AutomationDao {

    @Query("SELECT * FROM automation_routines ORDER BY isEnabled DESC, createdAt DESC")
    fun getAll(): Flow<List<AutomationRoutineEntity>>

    @Query("SELECT * FROM automation_routines WHERE id = :id")
    fun getById(id: String): Flow<AutomationRoutineEntity?>

    @Query("SELECT * FROM automation_routines WHERE id = :id")
    suspend fun getByIdOnce(id: String): AutomationRoutineEntity?

    @Query("SELECT * FROM automation_routines WHERE isEnabled = 1 ORDER BY createdAt DESC")
    fun getEnabled(): Flow<List<AutomationRoutineEntity>>

    @Query("SELECT * FROM automation_routines WHERE isEnabled = 1 ORDER BY createdAt DESC")
    suspend fun getEnabledOnce(): List<AutomationRoutineEntity>

    @Query("SELECT * FROM automation_routines WHERE triggerType = :triggerType ORDER BY createdAt DESC")
    fun getByTriggerType(triggerType: String): Flow<List<AutomationRoutineEntity>>

    @Query("SELECT * FROM automation_routines WHERE triggerType = :triggerType AND isEnabled = 1 ORDER BY createdAt DESC")
    suspend fun getEnabledByTriggerTypeOnce(triggerType: String): List<AutomationRoutineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(routine: AutomationRoutineEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(routines: List<AutomationRoutineEntity>)

    @Update
    suspend fun update(routine: AutomationRoutineEntity)

    @Delete
    suspend fun delete(routine: AutomationRoutineEntity)

    @Query("DELETE FROM automation_routines WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE automation_routines SET isEnabled = :isEnabled WHERE id = :id")
    suspend fun setEnabled(id: String, isEnabled: Boolean)

    @Query(
        """
        UPDATE automation_routines
        SET lastRunAt = :lastRunAt,
            runCount = runCount + 1,
            lastError = :lastError
        WHERE id = :id
        """,
    )
    suspend fun recordExecution(id: String, lastRunAt: Long, lastError: String?)

    @Query("DELETE FROM automation_routines")
    suspend fun deleteAll()
}
