package com.maxim.jarvis.core.notifications

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.maxim.jarvis.domain.model.RepeatInterval
import com.maxim.jarvis.domain.repository.AutomationRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * [CoroutineWorker] that delivers a scheduled reminder notification and reschedules recurring reminders.
 */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val automationRepository: AutomationRepository,
    private val notificationHelper: NotificationHelper,
    private val reminderScheduler: ReminderScheduler,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val reminderId = inputData.getString(KEY_REMINDER_ID)?.takeIf { it.isNotBlank() }
            ?: return Result.failure()

        return try {
            val reminder = automationRepository.getReminderById(reminderId)
            if (reminder == null || !reminder.isActive || reminder.isCompleted) {
                Timber.d("Reminder %s is missing, inactive, or already completed", reminderId)
                return Result.success()
            }

            notificationHelper.showReminderNotification(
                reminderId = reminder.id,
                title = reminder.title,
                message = reminder.message,
            )

            if (reminder.repeatInterval == RepeatInterval.None) {
                automationRepository.markReminderCompleted(reminder.id)
            } else {
                val nextTriggerAt = computeNextScheduledTime(
                    currentScheduledAt = reminder.scheduledAt,
                    interval = reminder.repeatInterval,
                    nowMillis = System.currentTimeMillis(),
                )
                automationRepository.rescheduleReminder(reminder.id, nextTriggerAt)
                reminderScheduler.scheduleReminder(
                    reminder.copy(
                        scheduledAt = nextTriggerAt,
                        isActive = true,
                        isCompleted = false,
                    ),
                )
            }
            Result.success()
        } catch (t: Throwable) {
            Timber.e(t, "Failed to process reminder %s", reminderId)
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val KEY_REMINDER_ID = "reminder_id"
        private const val MAX_RETRY_ATTEMPTS = 3

        internal fun computeNextScheduledTime(
            currentScheduledAt: Long,
            interval: RepeatInterval,
            nowMillis: Long,
        ): Long {
            val base = maxOf(currentScheduledAt, nowMillis)
            return when (interval) {
                RepeatInterval.None -> base
                RepeatInterval.Hourly -> base + TimeUnit.HOURS.toMillis(1)
                RepeatInterval.Daily -> base + TimeUnit.DAYS.toMillis(1)
                RepeatInterval.Weekly -> base + TimeUnit.DAYS.toMillis(7)
                RepeatInterval.Monthly -> {
                    Calendar.getInstance().apply {
                        timeInMillis = base
                        add(Calendar.MONTH, 1)
                    }.timeInMillis
                }
            }
        }
    }
}
