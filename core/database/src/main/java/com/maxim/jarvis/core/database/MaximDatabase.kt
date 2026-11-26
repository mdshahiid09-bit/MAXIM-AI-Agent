package com.maxim.jarvis.core.database

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.maxim.jarvis.core.database.converter.Converters
import com.maxim.jarvis.core.database.dao.AiProviderDao
import com.maxim.jarvis.core.database.dao.AutomationDao
import com.maxim.jarvis.core.database.dao.ConversationDao
import com.maxim.jarvis.core.database.dao.DownloadDao
import com.maxim.jarvis.core.database.dao.IntegrationDao
import com.maxim.jarvis.core.database.dao.MemoryDao
import com.maxim.jarvis.core.database.dao.MessageDao
import com.maxim.jarvis.core.database.dao.ModelConfigDao
import com.maxim.jarvis.core.database.dao.NotificationDao
import com.maxim.jarvis.core.database.dao.PersonaDao
import com.maxim.jarvis.core.database.dao.PersonaInstructionDao
import com.maxim.jarvis.core.database.dao.ReminderDao
import com.maxim.jarvis.core.database.dao.TaskHistoryDao
import com.maxim.jarvis.core.database.dao.UpdateHistoryDao
import com.maxim.jarvis.core.database.dao.UserSettingsDao
import com.maxim.jarvis.core.database.entity.AiProviderEntity
import com.maxim.jarvis.core.database.entity.AutomationRoutineEntity
import com.maxim.jarvis.core.database.entity.ConversationEntity
import com.maxim.jarvis.core.database.entity.DownloadEntity
import com.maxim.jarvis.core.database.entity.IntegrationEntity
import com.maxim.jarvis.core.database.entity.MemoryEntity
import com.maxim.jarvis.core.database.entity.MessageEntity
import com.maxim.jarvis.core.database.entity.ModelConfigEntity
import com.maxim.jarvis.core.database.entity.NotificationEntity
import com.maxim.jarvis.core.database.entity.PersonaEntity
import com.maxim.jarvis.core.database.entity.PersonaInstructionEntity
import com.maxim.jarvis.core.database.entity.ReminderEntity
import com.maxim.jarvis.core.database.entity.TaskHistoryEntity
import com.maxim.jarvis.core.database.entity.UpdateHistoryEntity
import com.maxim.jarvis.core.database.entity.UserSettingsEntity

/**
 * Primary Room database for MAXIM storing conversations, personas, memories,
 * provider/model configurations, downloads, updates, automation routines, tasks,
 * settings, notifications, integrations, and reminders.
 */
@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        PersonaEntity::class,
        PersonaInstructionEntity::class,
        MemoryEntity::class,
        AiProviderEntity::class,
        ModelConfigEntity::class,
        DownloadEntity::class,
        UpdateHistoryEntity::class,
        AutomationRoutineEntity::class,
        TaskHistoryEntity::class,
        UserSettingsEntity::class,
        NotificationEntity::class,
        IntegrationEntity::class,
        ReminderEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class MaximDatabase : RoomDatabase() {

    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun personaDao(): PersonaDao
    abstract fun personaInstructionDao(): PersonaInstructionDao
    abstract fun memoryDao(): MemoryDao
    abstract fun aiProviderDao(): AiProviderDao
    abstract fun modelConfigDao(): ModelConfigDao
    abstract fun downloadDao(): DownloadDao
    abstract fun updateHistoryDao(): UpdateHistoryDao
    abstract fun automationDao(): AutomationDao
    abstract fun taskHistoryDao(): TaskHistoryDao
    abstract fun userSettingsDao(): UserSettingsDao
    abstract fun notificationDao(): NotificationDao
    abstract fun integrationDao(): IntegrationDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        const val DATABASE_NAME = "maxim_jarvis.db"
    }
}
