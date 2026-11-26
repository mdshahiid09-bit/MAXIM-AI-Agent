package com.maxim.jarvis.data.repository

import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.database.dao.AutomationDao
import com.maxim.jarvis.core.database.dao.ReminderDao
import com.maxim.jarvis.core.database.dao.TaskHistoryDao
import com.maxim.jarvis.data.mapper.toDomain
import com.maxim.jarvis.data.mapper.toEntity
import com.maxim.jarvis.domain.model.AgentType
import com.maxim.jarvis.domain.model.AutomationRoutine
import com.maxim.jarvis.domain.model.Reminder
import com.maxim.jarvis.domain.model.TaskResult
import com.maxim.jarvis.domain.model.TaskStatus
import com.maxim.jarvis.domain.model.TriggerType
import com.maxim.jarvis.domain.repository.AutomationRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AutomationRepositoryImpl @Inject constructor(
    private val automationDao: AutomationDao,
    private val reminderDao: ReminderDao,
    private val taskHistoryDao: TaskHistoryDao,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) : AutomationRepository {

    override fun observeAllRoutines(): Flow<List<AutomationRoutine>> =
        automationDao.getAll()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeEnabledRoutines(): Flow<List<AutomationRoutine>> =
        automationDao.getEnabled()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeRoutineById(id: String): Flow<AutomationRoutine?> =
        automationDao.getById(id)
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getRoutineById(id: String): AutomationRoutine? =
        withContext(ioDispatcher) {
            automationDao.getByIdOnce(id)?.toDomain()
        }

    override fun observeByTriggerType(triggerType: TriggerType): Flow<List<AutomationRoutine>> =
        automationDao.getByTriggerType(triggerType.storageKey)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun getEnabledByTriggerType(triggerType: TriggerType): List<AutomationRoutine> =
        withContext(ioDispatcher) {
            automationDao.getEnabledByTriggerTypeOnce(triggerType.storageKey)
                .map { it.toDomain() }
        }

    override suspend fun saveRoutine(routine: AutomationRoutine) = withContext(ioDispatcher) {
        automationDao.insert(routine.toEntity())
    }

    override suspend fun updateRoutine(routine: AutomationRoutine) = withContext(ioDispatcher) {
        automationDao.update(routine.toEntity())
    }

    override suspend fun deleteRoutine(routine: AutomationRoutine) = withContext(ioDispatcher) {
        automationDao.delete(routine.toEntity())
    }

    override suspend fun deleteRoutineById(id: String) = withContext(ioDispatcher) {
        automationDao.deleteById(id)
    }

    override suspend fun setRoutineEnabled(id: String, isEnabled: Boolean) =
        withContext(ioDispatcher) {
            automationDao.setEnabled(id = id, isEnabled = isEnabled)
        }

    override suspend fun recordRoutineExecution(id: String, lastRunAt: Long, lastError: String?) =
        withContext(ioDispatcher) {
            automationDao.recordExecution(id = id, lastRunAt = lastRunAt, lastError = lastError)
        }

    override suspend fun deleteAllRoutines() = withContext(ioDispatcher) {
        automationDao.deleteAll()
    }

    override fun observeAllReminders(): Flow<List<Reminder>> =
        reminderDao.getAll()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeActiveReminders(): Flow<List<Reminder>> =
        reminderDao.getActive()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeUpcomingReminders(fromTime: Long): Flow<List<Reminder>> =
        reminderDao.getUpcoming(fromTime)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun getDueReminders(currentTime: Long): List<Reminder> =
        withContext(ioDispatcher) {
            reminderDao.getDueReminders(currentTime).map { it.toDomain() }
        }

    override fun observeCompletedReminders(): Flow<List<Reminder>> =
        reminderDao.getCompleted()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeReminderById(id: String): Flow<Reminder?> =
        reminderDao.getById(id)
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getReminderById(id: String): Reminder? = withContext(ioDispatcher) {
        reminderDao.getByIdOnce(id)?.toDomain()
    }

    override suspend fun saveReminder(reminder: Reminder) = withContext(ioDispatcher) {
        reminderDao.insert(reminder.toEntity())
    }

    override suspend fun deleteReminderById(id: String) = withContext(ioDispatcher) {
        reminderDao.deleteById(id)
    }

    override suspend fun setReminderActive(id: String, isActive: Boolean) =
        withContext(ioDispatcher) {
            reminderDao.setActive(id = id, isActive = isActive)
        }

    override suspend fun markReminderCompleted(id: String) = withContext(ioDispatcher) {
        reminderDao.markCompleted(id)
    }

    override suspend fun rescheduleReminder(id: String, scheduledAt: Long) =
        withContext(ioDispatcher) {
            reminderDao.reschedule(id = id, scheduledAt = scheduledAt)
        }

    override fun observeTaskHistory(): Flow<List<TaskResult>> =
        taskHistoryDao.getAll()
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeRecentTasks(limit: Int): Flow<List<TaskResult>> =
        taskHistoryDao.getRecent(limit)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeTaskById(taskId: String): Flow<TaskResult?> =
        taskHistoryDao.getById(taskId)
            .map { it?.toDomain() }
            .flowOn(ioDispatcher)

    override suspend fun getTaskById(taskId: String): TaskResult? = withContext(ioDispatcher) {
        taskHistoryDao.getByIdOnce(taskId)?.toDomain()
    }

    override fun observeTasksByStatus(status: TaskStatus): Flow<List<TaskResult>> =
        taskHistoryDao.getByStatus(status.storageKey)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override fun observeTasksByAgentType(agentType: AgentType): Flow<List<TaskResult>> =
        taskHistoryDao.getByAgentType(agentType.storageKey)
            .map { entities -> entities.map { it.toDomain() } }
            .flowOn(ioDispatcher)

    override suspend fun saveTaskResult(taskResult: TaskResult) = withContext(ioDispatcher) {
        taskHistoryDao.insert(taskResult.toEntity())
    }

    override suspend fun updateTaskResult(taskResult: TaskResult) = withContext(ioDispatcher) {
        taskHistoryDao.update(taskResult.toEntity())
    }

    override suspend fun deleteTaskById(taskId: String) = withContext(ioDispatcher) {
        taskHistoryDao.deleteById(taskId)
    }

    override suspend fun clearTaskHistory() = withContext(ioDispatcher) {
        taskHistoryDao.clearAll()
    }
}
