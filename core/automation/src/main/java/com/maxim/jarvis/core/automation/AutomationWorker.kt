package com.maxim.jarvis.core.automation

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import timber.log.Timber

/**
 * [CoroutineWorker] that executes scheduled automation routines via [AutomationEngine].
 */
@HiltWorker
class AutomationWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val automationEngine: AutomationEngine,
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val routineId = inputData.getString(KEY_ROUTINE_ID)?.takeIf { it.isNotBlank() }
            ?: return Result.failure()
        val confirmedSensitive = inputData.getBoolean(KEY_CONFIRMED_SENSITIVE, false)

        return try {
            val taskResult = automationEngine.executeRoutine(
                id = routineId,
                confirmedSensitive = confirmedSensitive,
            )
            if (taskResult.isSuccess) {
                Result.success()
            } else {
                Timber.w("Automation routine %s finished with error: %s", routineId, taskResult.error)
                Result.failure()
            }
        } catch (t: Throwable) {
            Timber.e(t, "AutomationWorker crashed for routine %s", routineId)
            if (runAttemptCount < MAX_RETRY_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    companion object {
        const val KEY_ROUTINE_ID = "routine_id"
        const val KEY_CONFIRMED_SENSITIVE = "confirmed_sensitive"
        private const val MAX_RETRY_ATTEMPTS = 2
    }
}
