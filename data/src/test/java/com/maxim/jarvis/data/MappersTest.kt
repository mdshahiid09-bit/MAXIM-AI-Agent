package com.maxim.jarvis.data

import com.maxim.jarvis.core.database.entity.AiProviderEntity
import com.maxim.jarvis.core.database.entity.AutomationRoutineEntity
import com.maxim.jarvis.core.database.entity.ConversationEntity
import com.maxim.jarvis.core.database.entity.DownloadEntity
import com.maxim.jarvis.core.database.entity.MemoryEntity
import com.maxim.jarvis.core.database.entity.MessageEntity
import com.maxim.jarvis.core.database.entity.ModelConfigEntity
import com.maxim.jarvis.core.database.entity.PersonaEntity
import com.maxim.jarvis.core.database.entity.PersonaInstructionEntity
import com.maxim.jarvis.core.database.entity.ReminderEntity
import com.maxim.jarvis.core.database.entity.TaskHistoryEntity
import com.maxim.jarvis.core.database.entity.UpdateHistoryEntity
import com.maxim.jarvis.core.database.relation.ConversationWithMessages
import com.maxim.jarvis.core.database.relation.PersonaWithInstructions
import com.maxim.jarvis.core.network.model.GithubAsset
import com.maxim.jarvis.core.network.model.GithubRelease
import com.maxim.jarvis.core.network.model.ModelInfo
import com.maxim.jarvis.data.mapper.toDomain
import com.maxim.jarvis.data.mapper.toDomainModelConfig
import com.maxim.jarvis.data.mapper.toEntity
import com.maxim.jarvis.data.mapper.toNetworkConfig
import com.maxim.jarvis.data.mapper.toNetworkProviderType
import com.maxim.jarvis.data.mapper.toUpdateInfo
import com.maxim.jarvis.domain.model.AgentType
import com.maxim.jarvis.domain.model.AutomationAction
import com.maxim.jarvis.domain.model.AutomationRoutine
import com.maxim.jarvis.domain.model.ChatMode
import com.maxim.jarvis.domain.model.DownloadStatus
import com.maxim.jarvis.domain.model.EnergyLevel
import com.maxim.jarvis.domain.model.InstructionCategory
import com.maxim.jarvis.domain.model.MemoryCategory
import com.maxim.jarvis.domain.model.MemorySource
import com.maxim.jarvis.domain.model.ProviderType
import com.maxim.jarvis.domain.model.RepeatInterval
import com.maxim.jarvis.domain.model.ResponseStyle
import com.maxim.jarvis.domain.model.Role
import com.maxim.jarvis.domain.model.TaskResult
import com.maxim.jarvis.domain.model.TaskStatus
import com.maxim.jarvis.domain.model.TaskStep
import com.maxim.jarvis.domain.model.TaskType
import com.maxim.jarvis.domain.model.TriggerType
import com.maxim.jarvis.domain.model.UpdateStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.maxim.jarvis.core.network.model.ProviderType as NetworkProviderType

class MappersTest {

    @Test
    fun `conversation with messages maps and sorts messages chronologically`() {
        val convEntity = ConversationEntity(
            id = "conv-1",
            title = "Architecture Review",
            createdAt = 1_000L,
            updatedAt = 2_000L,
            lastMessagePreview = "Looks good",
            personaId = "persona_maxim",
            modelId = "gpt-4o",
            providerId = "openai",
            isPinned = true,
            isArchived = false,
            chatMode = ConversationEntity.MODE_CODING,
            messageCount = 2,
            tokenCount = 150,
        )
        val msgLater = MessageEntity(
            id = "m2",
            conversationId = "conv-1",
            role = MessageEntity.ROLE_ASSISTANT,
            content = "Second",
            timestamp = 2_000L,
            attachmentPaths = """["/tmp/a.kt"]""",
            modelUsed = "gpt-4o",
            tokenCount = 100,
        )
        val msgEarlier = MessageEntity(
            id = "m1",
            conversationId = "conv-1",
            role = MessageEntity.ROLE_USER,
            content = "First",
            timestamp = 1_500L,
            tokenCount = 50,
        )

        val domain = ConversationWithMessages(
            conversation = convEntity,
            messages = listOf(msgLater, msgEarlier),
        ).toDomain()

        assertEquals("conv-1", domain.id)
        assertEquals(ChatMode.Coding, domain.chatMode)
        assertTrue(domain.isPinned)
        assertEquals(listOf("m1", "m2"), domain.messages.map { it.id })
        assertEquals(Role.User, domain.messages[0].role)
        assertEquals(Role.Assistant, domain.messages[1].role)
        assertEquals(listOf("/tmp/a.kt"), domain.messages[1].attachmentPaths)

        val roundTrip = domain.toEntity()
        assertEquals(convEntity, roundTrip)
    }

    @Test
    fun `persona with instructions maps priority order and energy level`() {
        val personaEntity = PersonaEntity(
            id = "p-1",
            name = "MAXIM",
            displayName = "MAXIM",
            description = "Core assistant",
            personality = "Analytical",
            voiceId = "maxim_default",
            language = "en",
            systemPrompt = "Be precise",
            responseStyle = PersonaEntity.STYLE_TECHNICAL,
            emotionIntensity = 0.4f,
            energyLevel = 0.75f,
            isDefault = true,
            isActive = true,
            createdAt = 100L,
            updatedAt = 200L,
        )
        val lowPriority = PersonaInstructionEntity(
            id = "i-low",
            personaId = "p-1",
            title = "Low",
            instruction = "Keep brief",
            category = PersonaInstructionEntity.CATEGORY_FORMAT,
            priority = 1,
            createdAt = 100L,
            updatedAt = 100L,
        )
        val highPriority = PersonaInstructionEntity(
            id = "i-high",
            personaId = "p-1",
            title = "High",
            instruction = "Verify facts",
            category = PersonaInstructionEntity.CATEGORY_CONSTRAINT,
            priority = 10,
            createdAt = 200L,
            updatedAt = 200L,
        )

        val domain = PersonaWithInstructions(
            persona = personaEntity,
            instructions = listOf(lowPriority, highPriority),
        ).toDomain()

        assertEquals(ResponseStyle.Technical, domain.responseStyle)
        assertEquals(EnergyLevel.High, domain.energyLevel)
        assertEquals(listOf("i-high", "i-low"), domain.instructions.map { it.id })
        assertEquals(InstructionCategory.Constraint, domain.instructions[0].category)

        val roundTrip = domain.toEntity()
        assertEquals(EnergyLevel.High.value, roundTrip.energyLevel, 0.001f)
        assertEquals(ResponseStyle.Technical.storageKey, roundTrip.responseStyle)
    }

    @Test
    fun `memory entity round-trips tags category and source`() {
        val entity = MemoryEntity(
            id = "mem-1",
            personaId = "persona_maxim",
            category = MemoryEntity.CATEGORY_PREFERENCE,
            content = "User prefers Kotlin and Jetpack Compose",
            source = MemoryEntity.SOURCE_USER,
            importance = 9,
            createdAt = 1_000L,
            lastAccessedAt = 2_000L,
            accessCount = 4,
            isActive = true,
            tags = """["kotlin","compose"]""",
        )

        val domain = entity.toDomain()
        assertEquals(MemoryCategory.Preference, domain.category)
        assertEquals(MemorySource.User, domain.source)
        assertEquals(listOf("kotlin", "compose"), domain.tags)

        val roundTrip = domain.toEntity()
        assertEquals(entity, roundTrip)
    }

    @Test
    fun `provider types map cleanly between domain and network`() {
        ProviderType.entries.forEach { domainType ->
            val networkType = domainType.toNetworkProviderType()
            assertEquals(domainType.storageKey, networkType.id)
        }
        assertEquals(NetworkProviderType.TOGETHER_AI, ProviderType.TogetherAI.toNetworkProviderType())

        val entity = AiProviderEntity(
            id = "openrouter",
            name = "OpenRouter",
            type = AiProviderEntity.TYPE_OPENROUTER,
            baseUrl = "https://openrouter.ai/api/v1",
            isActive = true,
            isConnected = true,
            supportsStreaming = true,
            supportsToolCalls = true,
            supportsVision = true,
        )
        val domain = entity.toDomain(hasApiKey = true)
        val config = domain.toNetworkConfig(apiKey = "sk-test", defaultModel = "openai/gpt-4o")

        assertTrue(domain.hasApiKey)
        assertEquals(NetworkProviderType.OPENROUTER, config.type)
        assertEquals("sk-test", config.apiKey)
        assertEquals("openai/gpt-4o", config.defaultModel)
    }

    @Test
    fun `model info and model config entity map to domain correctly`() {
        val modelInfo = ModelInfo(
            id = "deepseek-coder-v2",
            name = "DeepSeek Coder V2",
            contextLength = 32768,
            maxOutputTokens = 8192,
            supportsStreaming = true,
            supportsToolCalls = true,
            supportsVision = false,
        )
        val mappedFromInfo = modelInfo.toDomainModelConfig(providerId = "deepseek")
        assertEquals(TaskType.Coding, mappedFromInfo.taskType)
        assertEquals(32768, mappedFromInfo.contextLength)
        assertEquals(8192, mappedFromInfo.maxTokens)

        val entity = ModelConfigEntity(
            id = "m-1",
            providerId = "groq",
            modelId = "llama-3.3-70b-versatile",
            displayName = "Llama 3.3 70B",
            taskType = ModelConfigEntity.TASK_REASONING,
            isDefault = true,
        )
        val domain = entity.toDomain()
        assertEquals(TaskType.Reasoning, domain.taskType)
        assertTrue(domain.isDefault)
        assertEquals(entity, domain.toEntity())
    }

    @Test
    fun `download entity round-trips status and progress fields`() {
        val entity = DownloadEntity(
            id = "dl-1",
            url = "https://example.com/app.apk",
            fileName = "app.apk",
            filePath = "/storage/app.apk",
            totalBytes = 1000L,
            downloadedBytes = 500L,
            status = DownloadEntity.STATUS_DOWNLOADING,
            speed = 100L,
            startedAt = 123L,
        )
        val domain = entity.toDomain()
        assertEquals(DownloadStatus.Downloading, domain.status)
        assertEquals(50, domain.progressPercent)
        assertEquals(entity, domain.toEntity())
    }

    @Test
    fun `automation routine reminder and task history round-trip JSON payloads`() {
        val routine = AutomationRoutine(
            id = "r-1",
            name = "Morning Brief",
            description = "Summarize tasks",
            isEnabled = true,
            triggerType = TriggerType.Time,
            triggerConfig = mapOf("cron" to "0 8 * * *"),
            actions = listOf(
                AutomationAction(
                    id = "a-1",
                    type = "notify",
                    parameters = mapOf("channel" to "assistant"),
                ),
            ),
            conditions = mapOf("network" to "any"),
            createdAt = 500L,
        )
        val routineRoundTrip = routine.toEntity().toDomain()
        assertEquals(routine, routineRoundTrip)

        val reminderEntity = ReminderEntity(
            id = "rem-1",
            title = "Standup",
            message = "Join call",
            scheduledAt = 10_000L,
            repeatInterval = ReminderEntity.REPEAT_DAILY,
            createdAt = 5_000L,
        )
        val reminderDomain = reminderEntity.toDomain()
        assertEquals(RepeatInterval.Daily, reminderDomain.repeatInterval)
        assertEquals(reminderEntity, reminderDomain.toEntity())

        val taskResult = TaskResult(
            taskId = "t-1",
            agentType = AgentType.Coding,
            taskDescription = "Refactor mapper",
            status = TaskStatus.Completed,
            steps = listOf(
                TaskStep(
                    stepNumber = 1,
                    title = "Read file",
                    description = "Inspect mapper",
                    status = TaskStatus.Completed,
                    durationMs = 45L,
                ),
            ),
            summary = "Done",
            output = "Done",
            startedAt = 100L,
            completedAt = 145L,
            durationMs = 45L,
        )
        val taskRoundTrip = taskResult.toEntity().toDomain()
        assertEquals(AgentType.Coding, taskRoundTrip.agentType)
        assertEquals(TaskStatus.Completed, taskRoundTrip.status)
        assertEquals(1, taskRoundTrip.steps.size)
        assertEquals("Read file", taskRoundTrip.steps.first().title)
    }

    @Test
    fun `github release maps apk asset sha256 and mandatory flag`() {
        val digestHex = "a".repeat(64)
        val release = GithubRelease(
            id = 42L,
            tagName = "v2.1.0",
            name = "MAXIM 2.1.0 [CRITICAL]",
            body = "Security fixes.\nSHA-256: $digestHex",
            prerelease = false,
            publishedAt = "2026-11-26T09:00:00Z",
            htmlUrl = "https://github.com/mdshahiid09-bit/MAXIM-AI-Agent/releases/tag/v2.1.0",
            assets = listOf(
                GithubAsset(
                    id = 1L,
                    name = "maxim-v2.1.0.apk",
                    contentType = "application/vnd.android.package-archive",
                    size = 24_000_000L,
                    browserDownloadUrl = "https://github.com/mdshahiid09-bit/MAXIM-AI-Agent/releases/download/v2.1.0/maxim-v2.1.0.apk",
                    digest = "sha256:$digestHex",
                ),
            ),
        )

        val updateInfo = release.toUpdateInfo()
        assertEquals("2.1.0", updateInfo.version)
        assertEquals("maxim-v2.1.0.apk", updateInfo.assetName)
        assertEquals(24_000_000L, updateInfo.fileSizeBytes)
        assertEquals(digestHex, updateInfo.sha256)
        assertTrue(updateInfo.isMandatory)
        assertFalse(updateInfo.isPreRelease)
        assertEquals(UpdateStatus.Available, updateInfo.status)

        val historyEntity = UpdateHistoryEntity(
            id = updateInfo.id,
            version = updateInfo.version,
            releaseNotes = updateInfo.releaseNotes,
            downloadUrl = updateInfo.downloadUrl,
            fileSize = updateInfo.fileSizeBytes,
            sha256 = updateInfo.sha256,
            status = UpdateHistoryEntity.STATUS_DOWNLOADED,
        )
        assertEquals(UpdateStatus.Downloaded, historyEntity.toDomain().status)
    }
}
