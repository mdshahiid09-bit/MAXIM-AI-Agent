package com.maxim.jarvis.core.automation

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.common.isValidHttpUrl
import com.maxim.jarvis.core.notifications.NotificationHelper
import com.maxim.jarvis.core.notifications.ReminderScheduler
import com.maxim.jarvis.domain.model.AgentType
import com.maxim.jarvis.domain.model.AutomationAction
import com.maxim.jarvis.domain.model.AutomationRoutine
import com.maxim.jarvis.domain.model.Reminder
import com.maxim.jarvis.domain.model.RepeatInterval
import com.maxim.jarvis.domain.model.TaskResult
import com.maxim.jarvis.domain.model.TaskStatus
import com.maxim.jarvis.domain.model.TaskStep
import com.maxim.jarvis.domain.model.TriggerType
import com.maxim.jarvis.domain.repository.AutomationRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Emitted when an automation routine executes a `Command` action for external handling.
 */
data class AutomationCommandRequest(
    val routineId: String,
    val actionId: String,
    val command: String,
    val arguments: Map<String, String> = emptyMap(),
)

/**
 * Core automation runtime managing routine persistence, condition evaluation,
 * sequential action execution, and [WorkManager] scheduling.
 */
@Singleton
class AutomationEngine internal constructor(
    private val context: Context,
    private val automationRepository: AutomationRepository,
    private val notificationHelper: NotificationHelper,
    private val reminderScheduler: ReminderScheduler,
    private val ioDispatcher: CoroutineDispatcher,
    private val workManagerProvider: () -> WorkManager?,
    private val currentHourProvider: () -> Int,
) {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        automationRepository: AutomationRepository,
        notificationHelper: NotificationHelper,
        reminderScheduler: ReminderScheduler,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        context = context.applicationContext,
        automationRepository = automationRepository,
        notificationHelper = notificationHelper,
        reminderScheduler = reminderScheduler,
        ioDispatcher = ioDispatcher,
        workManagerProvider = { WorkManager.getInstance(context.applicationContext) },
        currentHourProvider = { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) },
    )

    private val _speakRequests = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val speakRequests: SharedFlow<String> = _speakRequests.asSharedFlow()

    private val _commandRequests = MutableSharedFlow<AutomationCommandRequest>(extraBufferCapacity = 16)
    val commandRequests: SharedFlow<AutomationCommandRequest> = _commandRequests.asSharedFlow()

    fun observeRoutines(): Flow<List<AutomationRoutine>> = automationRepository.observeAllRoutines()

    fun observeHistory(): Flow<List<TaskResult>> = automationRepository.observeTaskHistory()

    suspend fun createRoutine(routine: AutomationRoutine): AutomationRoutine = withContext(ioDispatcher) {
        automationRepository.saveRoutine(routine)
        if (routine.isEnabled && routine.triggerType == TriggerType.Time) {
            scheduleRoutine(routine)
        }
        routine
    }

    suspend fun updateRoutine(routine: AutomationRoutine) = withContext(ioDispatcher) {
        automationRepository.updateRoutine(routine)
        if (routine.isEnabled && routine.triggerType == TriggerType.Time) {
            scheduleRoutine(routine)
        } else {
            cancelScheduledRoutine(routine.id)
        }
    }

    suspend fun deleteRoutine(id: String) = withContext(ioDispatcher) {
        cancelScheduledRoutine(id)
        automationRepository.deleteRoutineById(id)
    }

    suspend fun setEnabled(id: String, enabled: Boolean) = withContext(ioDispatcher) {
        automationRepository.setRoutineEnabled(id, enabled)
        val routine = automationRepository.getRoutineById(id) ?: return@withContext
        if (enabled && routine.triggerType == TriggerType.Time) {
            scheduleRoutine(routine.copy(isEnabled = true))
        } else {
            cancelScheduledRoutine(id)
        }
    }

    /**
     * Schedules or cancels [routine] in [WorkManager] based on its [TriggerType] and [AutomationRoutine.triggerConfig].
     */
    fun scheduleRoutine(routine: AutomationRoutine) {
        val workManager = workManagerProvider() ?: return
        if (!routine.isEnabled || routine.triggerType != TriggerType.Time) {
            cancelScheduledRoutine(routine.id)
            return
        }

        val intervalMinutes = routine.triggerConfig["interval_minutes"]?.toLongOrNull()
        val intervalHours = routine.triggerConfig["interval_hours"]?.toLongOrNull()
        val resolvedPeriodicMinutes = when {
            intervalMinutes != null && intervalMinutes >= 15L -> intervalMinutes
            intervalHours != null && intervalHours >= 1L -> intervalHours * 60L
            else -> null
        }

        val inputData = workDataOf(
            AutomationWorker.KEY_ROUTINE_ID to routine.id,
            AutomationWorker.KEY_CONFIRMED_SENSITIVE to false,
        )

        if (resolvedPeriodicMinutes != null) {
            val periodicRequest = PeriodicWorkRequestBuilder<AutomationWorker>(
                resolvedPeriodicMinutes,
                TimeUnit.MINUTES,
            )
                .setInputData(inputData)
                .addTag(TAG_AUTOMATION)
                .addTag(routineTag(routine.id))
                .build()

            workManager.enqueueUniquePeriodicWork(
                periodicWorkName(routine.id),
                ExistingPeriodicWorkPolicy.UPDATE,
                periodicRequest,
            )
            Timber.d("Scheduled periodic routine %s every %d min", routine.id, resolvedPeriodicMinutes)
        } else {
            val now = DateTimeUtil.nowEpochMillis()
            val targetAt = routine.triggerConfig["scheduled_at"]?.toLongOrNull()
            val delayMinutes = routine.triggerConfig["delay_minutes"]?.toLongOrNull()
            val delayMs = when {
                targetAt != null -> (targetAt - now).coerceAtLeast(0L)
                delayMinutes != null -> TimeUnit.MINUTES.toMillis(delayMinutes.coerceAtLeast(0L))
                else -> 0L
            }

            val oneTimeRequest = OneTimeWorkRequestBuilder<AutomationWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setInputData(inputData)
                .addTag(TAG_AUTOMATION)
                .addTag(routineTag(routine.id))
                .build()

            workManager.enqueueUniqueWork(
                oneTimeWorkName(routine.id),
                ExistingWorkPolicy.REPLACE,
                oneTimeRequest,
            )
            Timber.d("Scheduled one-time routine %s in %d ms", routine.id, delayMs)
        }
    }

    /**
     * Evaluates conditions and executes all actions in [id] sequentially,
     * recording run count, error status, and a [TaskResult] entry.
     */
    suspend fun executeRoutine(
        id: String,
        confirmedSensitive: Boolean = false,
    ): TaskResult = withContext(ioDispatcher) {
        val startedAt = DateTimeUtil.nowEpochMillis()
        val routine = automationRepository.getRoutineById(id)
            ?: return@withContext TaskResult(
                taskId = UUID.randomUUID().toString(),
                agentType = AgentType.Automation,
                taskDescription = "Routine $id",
                status = TaskStatus.Failed,
                error = "Automation routine not found: $id",
                startedAt = startedAt,
                completedAt = DateTimeUtil.nowEpochMillis(),
                durationMs = 0L,
            )

        val conditionError = evaluateConditions(routine.conditions)
        if (conditionError != null) {
            val finishedAt = DateTimeUtil.nowEpochMillis()
            val failedResult = TaskResult(
                taskId = UUID.randomUUID().toString(),
                agentType = AgentType.Automation,
                taskDescription = routine.name,
                status = TaskStatus.Failed,
                summary = "Skipped routine '${routine.name}'",
                error = conditionError,
                startedAt = startedAt,
                completedAt = finishedAt,
                durationMs = finishedAt - startedAt,
            )
            automationRepository.recordRoutineExecution(routine.id, finishedAt, conditionError)
            automationRepository.saveTaskResult(failedResult)
            return@withContext failedResult
        }

        val executedSteps = mutableListOf<TaskStep>()
        var failureError: String? = null

        for ((index, action) in routine.actions.withIndex()) {
            val stepStart = DateTimeUtil.nowEpochMillis()
            val stepNumber = index + 1
            try {
                val output = executeAction(
                    routine = routine,
                    action = action,
                    confirmedSensitive = confirmedSensitive,
                )
                val stepDuration = DateTimeUtil.nowEpochMillis() - stepStart
                executedSteps += TaskStep(
                    stepNumber = stepNumber,
                    title = action.type,
                    description = "Executed ${action.type}",
                    toolName = action.type,
                    toolArguments = action.parameters.toString(),
                    output = output,
                    status = TaskStatus.Completed,
                    durationMs = stepDuration,
                )
            } catch (t: Throwable) {
                val stepDuration = DateTimeUtil.nowEpochMillis() - stepStart
                val message = t.message ?: "Action ${action.type} failed"
                failureError = message
                executedSteps += TaskStep(
                    stepNumber = stepNumber,
                    title = action.type,
                    description = "Failed ${action.type}",
                    toolName = action.type,
                    toolArguments = action.parameters.toString(),
                    status = TaskStatus.Failed,
                    durationMs = stepDuration,
                    error = message,
                )
                break
            }
        }

        val completedAt = DateTimeUtil.nowEpochMillis()
        val finalStatus = if (failureError == null) TaskStatus.Completed else TaskStatus.Failed
        val summary = if (failureError == null) {
            "Completed '${routine.name}' (${executedSteps.size} step${if (executedSteps.size == 1) "" else "s"})"
        } else {
            "Failed '${routine.name}': $failureError"
        }

        val result = TaskResult(
            taskId = UUID.randomUUID().toString(),
            agentType = AgentType.Automation,
            taskDescription = routine.name,
            status = finalStatus,
            steps = executedSteps,
            summary = summary,
            output = executedSteps.lastOrNull()?.output,
            error = failureError,
            startedAt = startedAt,
            completedAt = completedAt,
            durationMs = completedAt - startedAt,
        )

        automationRepository.recordRoutineExecution(routine.id, completedAt, failureError)
        automationRepository.saveTaskResult(result)
        result
    }

    private suspend fun executeAction(
        routine: AutomationRoutine,
        action: AutomationAction,
        confirmedSensitive: Boolean,
    ): String {
        val normalizedType = action.type.trim().lowercase().replace("_", "")
        return when (normalizedType) {
            "speak" -> {
                val text = action.parameters["text"]
                    ?: action.parameters["message"]
                    ?: throw IllegalArgumentException("Speak action requires 'text' parameter")
                _speakRequests.emit(text)
                "Queued speech: $text"
            }

            "launchapp" -> {
                val packageName = action.parameters["packageName"]
                    ?: action.parameters["package"]
                    ?: throw IllegalArgumentException("LaunchApp action requires 'packageName' parameter")
                val launchIntent = context.packageManager.getLaunchIntentForPackage(packageName)
                    ?: throw IllegalStateException("App not installed or not launchable: $packageName")
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                "Launched $packageName"
            }

            "notification" -> {
                val title = action.parameters["title"].orEmpty().ifBlank { routine.name }
                val message = action.parameters["message"]
                    ?: action.parameters["text"]
                    ?: routine.description.ifBlank { "Automation executed" }
                val posted = notificationHelper.showAssistantNotification(
                    title = title,
                    message = message,
                )
                if (posted) "Notification posted: $title" else "Notification skipped (permission unavailable)"
            }

            "reminder" -> {
                val title = action.parameters["title"].orEmpty().ifBlank { routine.name }
                val message = action.parameters["message"].orEmpty()
                val delayMinutes = action.parameters["delay_minutes"]?.toLongOrNull() ?: 5L
                val scheduledAt = action.parameters["scheduled_at"]?.toLongOrNull()
                    ?: (DateTimeUtil.nowEpochMillis() + TimeUnit.MINUTES.toMillis(delayMinutes.coerceAtLeast(0L)))
                val repeatInterval = RepeatInterval.fromStorageKey(action.parameters["repeat"])
                val reminder = Reminder(
                    title = title,
                    message = message,
                    scheduledAt = scheduledAt,
                    repeatInterval = repeatInterval,
                )
                reminderScheduler.scheduleReminder(reminder)
                "Scheduled reminder '${reminder.title}'"
            }

            "delay" -> {
                val durationMs = action.parameters["duration_ms"]?.toLongOrNull()
                    ?: action.parameters["seconds"]?.toLongOrNull()?.let { it * 1000L }
                    ?: 1000L
                val clamped = durationMs.coerceIn(0L, MAX_DELAY_MS)
                delay(clamped)
                "Delayed ${clamped}ms"
            }

            "webhook" -> {
                ensureSensitiveActionConfirmed(routine, action, confirmedSensitive)
                executeWebhook(action)
            }

            "command" -> {
                ensureSensitiveActionConfirmed(routine, action, confirmedSensitive)
                val command = action.parameters["command"]
                    ?: throw IllegalArgumentException("Command action requires 'command' parameter")
                _commandRequests.emit(
                    AutomationCommandRequest(
                        routineId = routine.id,
                        actionId = action.id,
                        command = command,
                        arguments = action.parameters,
                    ),
                )
                "Dispatched command: $command"
            }

            else -> throw UnsupportedOperationException("Unsupported automation action type: ${action.type}")
        }
    }

    private fun ensureSensitiveActionConfirmed(
        routine: AutomationRoutine,
        action: AutomationAction,
        confirmedSensitive: Boolean,
    ) {
        val requiresConfirmation = action.parameters["requires_confirmation"]?.toBooleanStrictOrNull()
            ?: routine.conditions["require_confirmation"]?.toBooleanStrictOrNull()
            ?: true
        if (requiresConfirmation && !confirmedSensitive) {
            throw SecurityException("Confirmation required for sensitive action '${action.type}'")
        }
    }

    private fun executeWebhook(action: AutomationAction): String {
        val urlString = action.parameters["url"]?.trim().orEmpty()
        if (!urlString.isValidHttpUrl()) {
            throw IllegalArgumentException("Invalid webhook URL: $urlString")
        }
        val method = action.parameters["method"]?.trim()?.uppercase() ?: "POST"
        val body = action.parameters["body"]
        val connection = (URL(urlString).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = WEBHOOK_TIMEOUT_MS
            readTimeout = WEBHOOK_TIMEOUT_MS
            setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            action.parameters["auth_header"]?.takeIf { it.isNotBlank() }?.let { auth ->
                setRequestProperty("Authorization", auth)
            }
            if (method != "GET" && body != null) {
                doOutput = true
            }
        }
        return try {
            if (method != "GET" && body != null) {
                OutputStreamWriter(connection.outputStream, Charsets.UTF_8).use { writer ->
                    writer.write(body)
                    writer.flush()
                }
            }
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Webhook returned HTTP $code")
            }
            "Webhook $method $urlString -> HTTP $code"
        } finally {
            connection.disconnect()
        }
    }

    private fun evaluateConditions(conditions: Map<String, String>): String? {
        if (conditions.isEmpty()) return null

        val minHour = conditions["min_hour"]?.toIntOrNull()
        val maxHour = conditions["max_hour"]?.toIntOrNull()
        if (minHour != null && maxHour != null) {
            val hour = currentHourProvider().coerceIn(0, 23)
            val inWindow = if (minHour <= maxHour) {
                hour in minHour..maxHour
            } else {
                hour >= minHour || hour <= maxHour
            }
            if (!inWindow) {
                return "Condition not met: current hour $hour outside [$minHour, $maxHour]"
            }
        }

        if (conditions["require_charging"]?.toBooleanStrictOrNull() == true && !isDeviceCharging()) {
            return "Condition not met: device is not charging"
        }

        if (conditions["require_wifi"]?.toBooleanStrictOrNull() == true && !isWifiConnected()) {
            return "Condition not met: Wi-Fi is not connected"
        }

        return null
    }

    private fun isDeviceCharging(): Boolean {
        val statusIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return false
        val status = statusIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        return status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
    }

    private fun isWifiConnected(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    private fun cancelScheduledRoutine(routineId: String) {
        val workManager = workManagerProvider() ?: return
        workManager.cancelUniqueWork(oneTimeWorkName(routineId))
        workManager.cancelUniqueWork(periodicWorkName(routineId))
    }

    companion object {
        private const val TAG_AUTOMATION = "maxim_automation"
        private const val WEBHOOK_TIMEOUT_MS = 15_000
        private const val MAX_DELAY_MS = 300_000L

        fun oneTimeWorkName(routineId: String): String = "maxim_automation_once_$routineId"
        fun periodicWorkName(routineId: String): String = "maxim_automation_periodic_$routineId"
        fun routineTag(routineId: String): String = "maxim_routine_$routineId"
    }
}
