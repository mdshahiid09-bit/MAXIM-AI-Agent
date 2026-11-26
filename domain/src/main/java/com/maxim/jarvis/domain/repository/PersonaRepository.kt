package com.maxim.jarvis.domain.repository

import com.maxim.jarvis.domain.model.Persona
import com.maxim.jarvis.domain.model.PersonaInstruction
import kotlinx.coroutines.flow.Flow

/**
 * Contract for managing AI personas, active persona selection, and modular instructions.
 */
interface PersonaRepository {

    fun observeAll(): Flow<List<Persona>>

    suspend fun getAll(): List<Persona>

    fun observeById(id: String): Flow<Persona?>

    suspend fun getById(id: String): Persona?

    fun observeActive(): Flow<Persona?>

    suspend fun getActive(): Persona?

    fun observeDefault(): Flow<Persona?>

    suspend fun getDefault(): Persona?

    fun search(query: String): Flow<List<Persona>>

    fun observePersonaWithInstructions(id: String): Flow<Persona?>

    suspend fun getPersonaWithInstructions(id: String): Persona?

    suspend fun insert(persona: Persona)

    suspend fun insertAll(personas: List<Persona>)

    suspend fun update(persona: Persona)

    suspend fun delete(persona: Persona)

    suspend fun deleteById(id: String)

    suspend fun setActivePersona(id: String, updatedAt: Long)

    fun observeInstructions(personaId: String): Flow<List<PersonaInstruction>>

    suspend fun getEnabledInstructions(personaId: String): List<PersonaInstruction>

    suspend fun saveInstruction(instruction: PersonaInstruction)

    suspend fun deleteInstructionById(id: String)

    suspend fun deleteAll()
}
