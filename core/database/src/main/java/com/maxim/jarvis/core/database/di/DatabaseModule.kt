package com.maxim.jarvis.core.database.di

import android.content.Context
import androidx.room.Room
import com.maxim.jarvis.core.database.MaximDatabase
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
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Hilt module providing [MaximDatabase] and all DAO instances across the application.
 */
@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideMaximDatabase(
        @ApplicationContext context: Context,
    ): MaximDatabase = Room.databaseBuilder(
        context,
        MaximDatabase::class.java,
        MaximDatabase.DATABASE_NAME,
    ).build()

    @Provides
    fun provideConversationDao(database: MaximDatabase): ConversationDao =
        database.conversationDao()

    @Provides
    fun provideMessageDao(database: MaximDatabase): MessageDao =
        database.messageDao()

    @Provides
    fun providePersonaDao(database: MaximDatabase): PersonaDao =
        database.personaDao()

    @Provides
    fun providePersonaInstructionDao(database: MaximDatabase): PersonaInstructionDao =
        database.personaInstructionDao()

    @Provides
    fun provideMemoryDao(database: MaximDatabase): MemoryDao =
        database.memoryDao()

    @Provides
    fun provideAiProviderDao(database: MaximDatabase): AiProviderDao =
        database.aiProviderDao()

    @Provides
    fun provideModelConfigDao(database: MaximDatabase): ModelConfigDao =
        database.modelConfigDao()

    @Provides
    fun provideDownloadDao(database: MaximDatabase): DownloadDao =
        database.downloadDao()

    @Provides
    fun provideUpdateHistoryDao(database: MaximDatabase): UpdateHistoryDao =
        database.updateHistoryDao()

    @Provides
    fun provideAutomationDao(database: MaximDatabase): AutomationDao =
        database.automationDao()

    @Provides
    fun provideTaskHistoryDao(database: MaximDatabase): TaskHistoryDao =
        database.taskHistoryDao()

    @Provides
    fun provideUserSettingsDao(database: MaximDatabase): UserSettingsDao =
        database.userSettingsDao()

    @Provides
    fun provideNotificationDao(database: MaximDatabase): NotificationDao =
        database.notificationDao()

    @Provides
    fun provideIntegrationDao(database: MaximDatabase): IntegrationDao =
        database.integrationDao()

    @Provides
    fun provideReminderDao(database: MaximDatabase): ReminderDao =
        database.reminderDao()
}
