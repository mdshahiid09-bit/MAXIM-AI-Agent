package com.maxim.jarvis.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.maxim.jarvis.core.database.entity.PersonaEntity
import com.maxim.jarvis.core.database.relation.PersonaWithInstructions
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for [PersonaEntity] and [PersonaWithInstructions].
 */
@Dao
interface PersonaDao {

    @Query("SELECT * FROM personas ORDER BY isActive DESC, isDefault DESC, displayName ASC")
    fun getAll(): Flow<List<PersonaEntity>>

    @Query("SELECT * FROM personas ORDER BY isActive DESC, isDefault DESC, displayName ASC")
    suspend fun getAllOnce(): List<PersonaEntity>

    @Query("SELECT * FROM personas WHERE id = :id")
    fun getById(id: String): Flow<PersonaEntity?>

    @Query("SELECT * FROM personas WHERE id = :id")
    suspend fun getByIdOnce(id: String): PersonaEntity?

    @Query("SELECT * FROM personas WHERE isActive = 1 LIMIT 1")
    fun getActive(): Flow<PersonaEntity?>

    @Query("SELECT * FROM personas WHERE isActive = 1 LIMIT 1")
    suspend fun getActiveOnce(): PersonaEntity?

    @Query("SELECT * FROM personas WHERE isDefault = 1 LIMIT 1")
    fun getDefault(): Flow<PersonaEntity?>

    @Query("SELECT * FROM personas WHERE isDefault = 1 LIMIT 1")
    suspend fun getDefaultOnce(): PersonaEntity?

    @Query(
        """
        SELECT * FROM personas
        WHERE name LIKE '%' || :query || '%'
           OR displayName LIKE '%' || :query || '%'
           OR description LIKE '%' || :query || '%'
        ORDER BY isActive DESC, displayName ASC
        """,
    )
    fun search(query: String): Flow<List<PersonaEntity>>

    @Transaction
    @Query("SELECT * FROM personas WHERE id = :id")
    fun getPersonaWithInstructions(id: String): Flow<PersonaWithInstructions?>

    @Transaction
    @Query("SELECT * FROM personas WHERE id = :id")
    suspend fun getPersonaWithInstructionsOnce(id: String): PersonaWithInstructions?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(persona: PersonaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(personas: List<PersonaEntity>)

    @Update
    suspend fun update(persona: PersonaEntity)

    @Delete
    suspend fun delete(persona: PersonaEntity)

    @Query("DELETE FROM personas WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE personas SET isActive = 0 WHERE isActive = 1")
    suspend fun clearActive()

    @Query("UPDATE personas SET isActive = 1, updatedAt = :updatedAt WHERE id = :id")
    suspend fun markActive(id: String, updatedAt: Long)

    @Transaction
    suspend fun setActivePersona(id: String, updatedAt: Long) {
        clearActive()
        markActive(id = id, updatedAt = updatedAt)
    }

    @Query("DELETE FROM personas")
    suspend fun deleteAll()
}
