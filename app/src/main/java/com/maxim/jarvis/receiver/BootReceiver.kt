package com.maxim.jarvis.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.maxim.jarvis.core.automation.AutomationEngine
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.notifications.ReminderScheduler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

/**
 * Restores persisted reminders and enabled automation routines via [WorkManager]
 * after device reboot (`BOOT_COMPLETED`) or app upgrade (`MY_PACKAGE_REPLACED`).
 */
@AndroidEntryPoint
class BootReceiver : BroadcastReceiver() {

    @Inject
    lateinit var reminderScheduler: ReminderScheduler

    @Inject
    lateinit var automationEngine: AutomationEngine

    @Inject
    @IoDispatcher
    lateinit var ioDispatcher: CoroutineDispatcher

    override fun onReceive(context: Context?, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + ioDispatcher).launch {
            try {
                Timber.i("BootReceiver restoring scheduled work for action=%s", action)
                reminderScheduler.rescheduleAllActiveReminders()
                val routines = automationEngine.observeRoutines().first()
                routines.forEach { routine ->
                    if (routine.isEnabled) {
                        automationEngine.scheduleRoutine(routine)
                    }
                }
                Timber.i("BootReceiver finished restoring %d routines", routines.count { it.isEnabled })
            } catch (t: Throwable) {
                Timber.e(t, "BootReceiver failed to restore scheduled reminders/automations")
            } finally {
                pendingResult.finish()
            }
        }
    }
}
