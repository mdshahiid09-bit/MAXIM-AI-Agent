package com.maxim.jarvis.domain.repository

import com.maxim.jarvis.domain.model.AgentType
import com.maxim.jarvis.domain.model.AutomationRoutine
import com.maxim.jarvis.domain.model.Reminder
import com.maxim.jarvis.domain.model.TaskResult
import com.maxim.jarvis.domain.model.TaskStatus
import com.maxim.jarvis.domain.model.TriggerType
import kotlinx.coroutines.flow.Flow

/**
 * Contract for automation routines, scheduled reminders, and autonomous agent task history.
 */
interface AutomationRepository {

    // Automation routines
    fun observeAllRoutines(): Flow<List<AutomationRoutine>>

    fun observeEnabledRoutines(): Flow<List<AutomationRoutine>>

    fun observeRoutineById(id: String): Flow<AutomationRoutine?>

    suspend fun getRoutineById(id: String): AutomationRoutine?

    fun observeByTriggerType(triggerType: TriggerType): Flow<List<AutomationRoutine>>

    suspend fun getEnabledByTriggerType(triggerType: TriggerType): List<AutomationRoutine>

    suspend fun saveRoutine(routine: AutomationRoutine)

    suspend fun updateRoutine(routine: AutomationRoutine)

    suspend fun deleteRoutine(routine: AutomationRoutine)

    suspend fun deleteRoutineById(id: String)

    suspend fun setRoutineEnabled(id: String, isEnabled: Boolean)

    suspend fun recordRoutineExecution(id: String, lastRunAt: Long, lastError: String?)

    suspend fun deleteAllRoutines()

    // Reminders
    fun observeAllReminders(): Flow<List<Reminder>>

    fun observeActiveReminders(): Flow<List<Reminder>>

    fun observeUpcomingReminders(fromTime: Long): Flow<List<Reminder>>

    suspend fun getDueReminders(currentTime: Long): List<Reminder>

    fun observeCompletedReminders(): Flow<List<Reminder>>

    fun observeReminderById(id: String): Flow<Reminder?>

    suspend fun getReminderById(id: String): Reminder?

    suspend fun saveReminder(reminder: Reminder)

    suspend fun deleteReminderById(id: String)

    suspend fun setReminderActive(id: String, isActive: Boolean)

    suspend fun markReminderCompleted(id: String)

    suspend fun rescheduleReminder(id: String, scheduledAt: Long)

    // Agent task history
    fun observeTaskHistory(): Flow<List<TaskResult>>

    fun observeRecentTasks(limit: Int = 20): Flow<List<TaskResult>>

    fun observeTaskById(taskId: String): Flow<TaskResult?>

    suspend fun getTaskById(taskId: String): TaskResult?

    fun observeTasksByStatus(status: TaskStatus): Flow<List<TaskResult>>

    fun observeTasksByAgentType(agentType: AgentType): Flow<List<TaskResult>>

    suspend fun saveTaskResult(taskResult: TaskResult)

    suspend fun updateTaskResult(taskResult: TaskResult)

    suspend fun deleteTaskById(taskId: String)

    suspend fun clearTaskHistory()
}
