package com.maxim.jarvis.core.notifications

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.domain.model.Reminder
import com.maxim.jarvis.domain.repository.AutomationRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules, cancels, and restores persistent user reminders via [WorkManager] and [AutomationRepository].
 */
@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val automationRepository: AutomationRepository,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher,
) {
    private val workManager: WorkManager
        get() = WorkManager.getInstance(context)

    /**
     * Persists and enqueues [reminder] to fire at [Reminder.scheduledAt].
     */
    suspend fun scheduleReminder(reminder: Reminder) = withContext(ioDispatcher) {
        automationRepository.saveReminder(reminder)
        if (!reminder.isActive || reminder.isCompleted) {
            workManager.cancelUniqueWork(uniqueWorkName(reminder.id))
            return@withContext
        }

        val delayMillis = (reminder.scheduledAt - System.currentTimeMillis()).coerceAtLeast(0L)
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
            .setInputData(workDataOf(ReminderWorker.KEY_REMINDER_ID to reminder.id))
            .addTag(TAG_REMINDER)
            .addTag(reminderTag(reminder.id))
            .build()

        workManager.enqueueUniqueWork(
            uniqueWorkName(reminder.id),
            ExistingWorkPolicy.REPLACE,
            request,
        )
        Timber.d("Scheduled reminder %s in %d ms", reminder.id, delayMillis)
    }

    /**
     * Cancels scheduled work for [reminderId] and marks it inactive in [AutomationRepository].
     */
    suspend fun cancelReminder(reminderId: String) = withContext(ioDispatcher) {
        workManager.cancelUniqueWork(uniqueWorkName(reminderId))
        automationRepository.setReminderActive(reminderId, isActive = false)
    }

    /**
     * Updates the trigger timestamp for [reminderId] and re-enqueues its worker.
     */
    suspend fun rescheduleReminder(reminderId: String, newScheduledAt: Long) = withContext(ioDispatcher) {
        automationRepository.rescheduleReminder(reminderId, newScheduledAt)
        val updated = automationRepository.getReminderById(reminderId) ?: return@withContext
        scheduleReminder(updated.copy(scheduledAt = newScheduledAt, isActive = true, isCompleted = false))
    }

    /**
     * Re-enqueues all active, incomplete reminders (for example after device reboot).
     */
    suspend fun rescheduleAllActiveReminders() = withContext(ioDispatcher) {
        val activeReminders = automationRepository.observeActiveReminders().first()
        activeReminders.forEach { reminder ->
            if (reminder.isActive && !reminder.isCompleted) {
                scheduleReminder(reminder)
            }
        }
    }

    companion object {
        private const val TAG_REMINDER = "maxim_reminder"

        fun uniqueWorkName(reminderId: String): String = "maxim_reminder_$reminderId"
        fun reminderTag(reminderId: String): String = "maxim_reminder_id_$reminderId"
    }
}
