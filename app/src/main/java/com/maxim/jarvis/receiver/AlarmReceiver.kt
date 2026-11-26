package com.maxim.jarvis.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.maxim.jarvis.core.notifications.NotificationHelper
import dagger.hilt.android.AndroidEntryPoint
import timber.log.Timber
import java.util.UUID
import javax.inject.Inject

/**
 * BroadcastReceiver for scheduled exact alarms, displaying reminder alerts via [NotificationHelper].
 */
@AndroidEntryPoint
class AlarmReceiver : BroadcastReceiver() {

    @Inject
    lateinit var notificationHelper: NotificationHelper

    override fun onReceive(context: Context?, intent: Intent?) {
        if (intent == null) return
        val reminderId = intent.getStringExtra(EXTRA_REMINDER_ID)
            ?.takeIf { it.isNotBlank() }
            ?: UUID.randomUUID().toString()
        val title = intent.getStringExtra(EXTRA_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: DEFAULT_REMINDER_TITLE
        val message = intent.getStringExtra(EXTRA_MESSAGE)
            ?.takeIf { it.isNotBlank() }
            ?: title

        Timber.d("AlarmReceiver triggered for reminderId=%s", reminderId)
        notificationHelper.showReminderNotification(
            reminderId = reminderId,
            title = title,
            message = message,
        )
    }

    companion object {
        const val EXTRA_REMINDER_ID = "extra_alarm_reminder_id"
        const val EXTRA_TITLE = "extra_alarm_title"
        const val EXTRA_MESSAGE = "extra_alarm_message"
        private const val DEFAULT_REMINDER_TITLE = "MAXIM Reminder"

        fun createIntent(
            context: Context,
            reminderId: String,
            title: String,
            message: String,
        ): Intent = Intent(context, AlarmReceiver::class.java).apply {
            putExtra(EXTRA_REMINDER_ID, reminderId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_MESSAGE, message)
        }
    }
}
