package com.maxim.jarvis.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.maxim.jarvis.core.database.entity.PersonaInstructionEntity
import kotlinx.coroutines.flow.Flow

/**
 * Data Access Object for [PersonaInstructionEntity].
 */
@Dao
interface PersonaInstructionDao {

    @Query("SELECT * FROM persona_instructions WHERE personaId = :personaId ORDER BY priority DESC, createdAt ASC")
    fun getByPersonaId(personaId: String): Flow<List<PersonaInstructionEntity>>

    @Query(
        """
        SELECT * FROM persona_instructions
        WHERE personaId = :personaId AND isEnabled = 1
        ORDER BY priority DESC, createdAt ASC
        """,
    )
    suspend fun getEnabledByPersonaIdOnce(personaId: String): List<PersonaInstructionEntity>

    @Query("SELECT * FROM persona_instructions WHERE id = :id")
    fun getById(id: String): Flow<PersonaInstructionEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(instruction: PersonaInstructionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(instructions: List<PersonaInstructionEntity>)

    @Update
    suspend fun update(instruction: PersonaInstructionEntity)

    @Delete
    suspend fun delete(instruction: PersonaInstructionEntity)

    @Query("DELETE FROM persona_instructions WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM persona_instructions WHERE personaId = :personaId")
    suspend fun deleteByPersonaId(personaId: String)
}
