package com.maxim.jarvis.data.repository

import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.database.dao.PersonaDao
import com.maxim.jarvis.core.database.dao.PersonaInstructionDao
import com.maxim.jarvis.core.database.entity.PersonaEntity
import com.maxim.jarvis.core.database.entity.PersonaInstructionEntity
import com.maxim.jarvis.data.mapper.toDomain
import com.maxim.jarvis.data.mapper.toEntity
import com.maxim.jarvis.domain.model.EnergyLevel
import com.maxim.jarvis.domain.model.InstructionCategory
import com.maxim.jarvis.domain.model.Persona
import com.maxim.jarvis.domain.model.PersonaInstruction
import com.maxim.jarvis.domain.model.ResponseStyle
import com.maxim.jarvis.domain.repository.PersonaRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PersonaRepositoryImpl @Inject constructor(
    private val personaDao: PersonaDao,
    private val personaInstructionDao: PersonaInstructionDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : PersonaRepository {

    private val seedMutex = Mutex()
    @Volatile
    private var seeded = false

    override fun observeAll(): Flow<List<Persona>> =
        personaDao.getAll()
            .onStart { ensureSeeded() }
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun getAll(): List<Persona> = withContext(ioDispatcher) {
        ensureSeeded()
        personaDao.getAllOnce().map { it.toDomain() }
    }

    override fun observeById(id: String): Flow<Persona?> =
        personaDao.getById(id)
            .onStart { ensureSeeded() }
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getById(id: String): Persona? = withContext(ioDispatcher) {
        ensureSeeded()
        personaDao.getByIdOnce(id)?.toDomain()
    }

    override fun observeActive(): Flow<Persona?> =
        personaDao.getActive()
            .onStart { ensureSeeded() }
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getActive(): Persona? = withContext(ioDispatcher) {
        ensureSeeded()
        personaDao.getActiveOnce()?.toDomain()
    }

    override fun observeDefault(): Flow<Persona?> =
        personaDao.getDefault()
            .onStart { ensureSeeded() }
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getDefault(): Persona? = withContext(ioDispatcher) {
        ensureSeeded()
        personaDao.getDefaultOnce()?.toDomain()
    }

    override fun search(query: String): Flow<List<Persona>> =
        personaDao.search(query.trim())
            .onStart { ensureSeeded() }
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observePersonaWithInstructions(id: String): Flow<Persona?> =
        personaDao.getPersonaWithInstructions(id)
            .onStart { ensureSeeded() }
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getPersonaWithInstructions(id: String): Persona? =
        withContext(ioDispatcher) {
            ensureSeeded()
            personaDao.getPersonaWithInstructionsOnce(id)?.toDomain()
        }

    override suspend fun insert(persona: Persona) = withContext(ioDispatcher) {
        personaDao.insert(persona.toEntity())
        if (persona.instructions.isNotEmpty()) {
            personaInstructionDao.insertAll(persona.instructions.map { it.toEntity() })
        }
    }

    override suspend fun insertAll(personas: List<Persona>) = withContext(ioDispatcher) {
        personaDao.insertAll(personas.map { it.toEntity() })
        val allInstructions = personas.flatMap { it.instructions }.map { it.toEntity() }
        if (allInstructions.isNotEmpty()) {
            personaInstructionDao.insertAll(allInstructions)
        }
    }

    override suspend fun update(persona: Persona) = withContext(ioDispatcher) {
        personaDao.update(persona.toEntity())
    }

    override suspend fun delete(persona: Persona) = withContext(ioDispatcher) {
        personaInstructionDao.deleteByPersonaId(persona.id)
        personaDao.delete(persona.toEntity())
    }

    override suspend fun deleteById(id: String) = withContext(ioDispatcher) {
        personaInstructionDao.deleteByPersonaId(id)
        personaDao.deleteById(id)
    }

    override suspend fun setActivePersona(id: String, updatedAt: Long) = withContext(ioDispatcher) {
        ensureSeeded()
        personaDao.setActivePersona(id = id, updatedAt = updatedAt)
    }

    override fun observeInstructions(personaId: String): Flow<List<PersonaInstruction>> =
        personaInstructionDao.getByPersonaId(personaId)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun getEnabledInstructions(personaId: String): List<PersonaInstruction> =
        withContext(ioDispatcher) {
            personaInstructionDao.getEnabledByPersonaIdOnce(personaId).map { it.toDomain() }
        }

    override suspend fun saveInstruction(instruction: PersonaInstruction) =
        withContext(ioDispatcher) {
            personaInstructionDao.insert(instruction.toEntity())
        }

    override suspend fun deleteInstructionById(id: String) = withContext(ioDispatcher) {
        personaInstructionDao.deleteById(id)
    }

    override suspend fun deleteAll() = withContext(ioDispatcher) {
        personaDao.deleteAll()
        seeded = false
    }

    private suspend fun ensureSeeded() {
        if (seeded) return
        seedMutex.withLock {
            if (seeded) return
            val existing = personaDao.getAllOnce()
            if (existing.isEmpty()) {
                val now = DateTimeUtil.nowEpochMillis()
                val defaultPersonas = listOf(
                    PersonaEntity(
                        id = DEFAULT_MAXIM_ID,
                        name = "MAXIM",
                        displayName = "MAXIM",
                        description = "Precision-engineered personal AI assistant inspired by JARVIS: calm, analytical, proactive, and capable of deep reasoning, coding, and autonomous execution.",
                        personality = "Composed, articulate, analytical, loyal, subtly witty, and solutions-focused.",
                        voiceId = "maxim_default",
                        language = "en",
                        systemPrompt = "You are MAXIM, an intelligent, composed, and highly capable personal AI assistant. Provide clear, accurate, structured, and actionable assistance while adapting to the user's context and preferences.",
                        responseStyle = ResponseStyle.Balanced.storageKey,
                        emotionIntensity = 0.45f,
                        energyLevel = EnergyLevel.Moderate.value,
                        isDefault = true,
                        isActive = true,
                        createdAt = now,
                        updatedAt = now,
                    ),
                    PersonaEntity(
                        id = DEFAULT_KELLY_ID,
                        name = "KELLY",
                        displayName = "KELLY",
                        description = "Warm, creative, and expressive conversational companion designed for brainstorming, writing, everyday productivity, and empathetic guidance.",
                        personality = "Warm, encouraging, imaginative, perceptive, and naturally conversational.",
                        voiceId = "kelly_default",
                        language = "en",
                        systemPrompt = "You are KELLY, a warm, thoughtful, and creative AI companion. Communicate with natural clarity, encouragement, and imaginative insight while staying grounded and helpful.",
                        responseStyle = ResponseStyle.Conversational.storageKey,
                        emotionIntensity = 0.70f,
                        energyLevel = EnergyLevel.High.value,
                        isDefault = false,
                        isActive = false,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                val defaultInstructions = listOf(
                    PersonaInstructionEntity(
                        id = "${DEFAULT_MAXIM_ID}_inst_1",
                        personaId = DEFAULT_MAXIM_ID,
                        title = "Structured Precision",
                        instruction = "Lead with the direct answer or solution, then provide concise supporting reasoning or steps when helpful.",
                        category = InstructionCategory.Format.storageKey,
                        priority = 10,
                        isEnabled = true,
                        createdAt = now,
                        updatedAt = now,
                    ),
                    PersonaInstructionEntity(
                        id = "${DEFAULT_KELLY_ID}_inst_1",
                        personaId = DEFAULT_KELLY_ID,
                        title = "Empathetic Clarity",
                        instruction = "Maintain a warm, supportive tone and offer creative, practical next steps tailored to the user's goals.",
                        category = InstructionCategory.Tone.storageKey,
                        priority = 10,
                        isEnabled = true,
                        createdAt = now,
                        updatedAt = now,
                    ),
                )
                personaDao.insertAll(defaultPersonas)
                personaInstructionDao.insertAll(defaultInstructions)
            }
            seeded = true
        }
    }

    companion object {
        const val DEFAULT_MAXIM_ID = "persona_maxim"
        const val DEFAULT_KELLY_ID = "persona_kelly"
    }
}
