package com.maxim.jarvis.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import com.maxim.jarvis.R
import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.notifications.NotificationHelper
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import timber.log.Timber
import javax.inject.Inject

/**
 * Foreground service keeping MAXIM's microphone and voice pipeline active
 * during hands-free speech capture and real-time audio interactions.
 */
@AndroidEntryPoint
class VoiceForegroundService : Service() {

    @Inject
    lateinit var notificationHelper: NotificationHelper

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                Timber.i("Stopping VoiceForegroundService")
                _isRunning.value = false
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_START, ACTION_UPDATE_STATUS, null -> {
                val title = intent?.getStringExtra(EXTRA_TITLE)
                    ?.takeIf { it.isNotBlank() }
                    ?: getString(R.string.voice_listening_notification_title)
                val statusText = intent?.getStringExtra(EXTRA_STATUS_TEXT)
                    ?.takeIf { it.isNotBlank() }
                    ?: getString(R.string.voice_listening_notification_text)
                val isListening = intent?.getBooleanExtra(EXTRA_IS_LISTENING, true) ?: true

                val notification = notificationHelper.buildVoiceServiceNotification(
                    title = title,
                    statusText = statusText,
                    isListening = isListening,
                )

                val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    0
                }
                ServiceCompat.startForeground(
                    this,
                    Constants.NotificationIds.VOICE_SERVICE,
                    notification,
                    foregroundType,
                )
                _isRunning.value = true
                Timber.d("VoiceForegroundService active (isListening=%s)", isListening)
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        _isRunning.value = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.maxim.jarvis.action.VOICE_START"
        const val ACTION_UPDATE_STATUS = "com.maxim.jarvis.action.VOICE_UPDATE_STATUS"
        const val ACTION_STOP = "com.maxim.jarvis.action.VOICE_STOP"

        const val EXTRA_TITLE = "extra_voice_title"
        const val EXTRA_STATUS_TEXT = "extra_voice_status_text"
        const val EXTRA_IS_LISTENING = "extra_voice_is_listening"

        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

        fun startIntent(
            context: Context,
            title: String? = null,
            statusText: String? = null,
            isListening: Boolean = true,
        ): Intent = Intent(context, VoiceForegroundService::class.java).apply {
            action = ACTION_START
            if (title != null) putExtra(EXTRA_TITLE, title)
            if (statusText != null) putExtra(EXTRA_STATUS_TEXT, statusText)
            putExtra(EXTRA_IS_LISTENING, isListening)
        }

        fun updateStatusIntent(
            context: Context,
            title: String? = null,
            statusText: String,
            isListening: Boolean = true,
        ): Intent = Intent(context, VoiceForegroundService::class.java).apply {
            action = ACTION_UPDATE_STATUS
            if (title != null) putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_STATUS_TEXT, statusText)
            putExtra(EXTRA_IS_LISTENING, isListening)
        }

        fun stopIntent(context: Context): Intent =
            Intent(context, VoiceForegroundService::class.java).apply {
                action = ACTION_STOP
            }
    }
}
