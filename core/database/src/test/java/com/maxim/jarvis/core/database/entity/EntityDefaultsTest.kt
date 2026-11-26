package com.maxim.jarvis.core.database.entity

import com.maxim.jarvis.core.database.MaximDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntityDefaultsTest {

    @Test
    fun `conversation and message defaults produce unique ids and valid json strings`() {
        val c1 = ConversationEntity(title = "First")
        val c2 = ConversationEntity(title = "Second")

        assertNotEquals(c1.id, c2.id)
        assertEquals(ConversationEntity.MODE_GENERAL, c1.chatMode)
        assertFalse(c1.isPinned)
        assertFalse(c1.isArchived)
        assertEquals(0, c1.messageCount)

        val msg = MessageEntity(
            conversationId = c1.id,
            role = MessageEntity.ROLE_USER,
            content = "Hello MAXIM",
        )
        assertEquals("[]", msg.attachmentPaths)
        assertNull(msg.parentMessageId)
        assertFalse(msg.isStreaming)
        assertFalse(msg.isError)
    }

    @Test
    fun `automation, memory, download, and settings defaults match expected contract`() {
        val memory = MemoryEntity(content = "Prefers Kotlin")
        assertEquals(MemoryEntity.CATEGORY_FACT, memory.category)
        assertEquals(5, memory.importance)
        assertEquals("[]", memory.tags)
        assertTrue(memory.isActive)

        val routine = AutomationRoutineEntity(
            name = "Morning Briefing",
            triggerType = AutomationRoutineEntity.TRIGGER_TIME,
        )
        assertEquals("{}", routine.triggerConfig)
        assertEquals("[]", routine.actions)
        assertEquals("{}", routine.conditions)
        assertTrue(routine.isEnabled)

        val download = DownloadEntity(
            url = "https://example.com/model.gguf",
            fileName = "model.gguf",
            filePath = "/data/user/0/com.maxim.jarvis/files/models/model.gguf",
        )
        assertEquals(DownloadEntity.STATUS_PENDING, download.status)

        val settings = UserSettingsEntity()
        assertEquals(UserSettingsEntity.DEFAULT_ID, settings.id)
        assertEquals("maxim_jarvis.db", MaximDatabase.DATABASE_NAME)
    }
}
