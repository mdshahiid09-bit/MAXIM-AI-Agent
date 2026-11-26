package com.maxim.jarvis.core.voice

import com.maxim.jarvis.core.common.ApplicationScope
import com.maxim.jarvis.core.common.Constants
import com.maxim.jarvis.core.permissions.MaximPermission
import com.maxim.jarvis.core.permissions.PermissionManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Configurable keyword detector that listens for a wake word (default `"Maxim"`) using
 * [SpeechRecognizerManager] while active.
 *
 * Honestly surfaces Android's background microphone restrictions via [restrictionNotice] rather
 * than claiming true always-on DSP hotword detection.
 */
@Singleton
class WakeWordDetector @Inject constructor(
    private val speechRecognizerManager: SpeechRecognizerManager,
    private val permissionManager: PermissionManager,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _isActive = MutableStateFlow(false)
    val isActive: StateFlow<Boolean> = _isActive.asStateFlow()

    private val _wakeWordDetected = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val wakeWordDetected: SharedFlow<String> = _wakeWordDetected.asSharedFlow()

    private val _restrictionNotice = MutableStateFlow<String?>(null)
    val restrictionNotice: StateFlow<String?> = _restrictionNotice.asStateFlow()

    private var targetWakeWord: String = Constants.DEFAULT_WAKE_WORD
    private var detectionJob: Job? = null
    private var collectorJob: Job? = null

    /**
     * Starts wake-word detection for [wakeWord] while the app/foreground voice service is active.
     */
    fun start(wakeWord: String = Constants.DEFAULT_WAKE_WORD) {
        targetWakeWord = wakeWord.trim().ifBlank { Constants.DEFAULT_WAKE_WORD }

        if (!permissionManager.isGranted(MaximPermission.Microphone)) {
            _restrictionNotice.value =
                "Wake-word detection requires Microphone permission (RECORD_AUDIO)."
            _isActive.value = false
            return
        }

        if (!speechRecognizerManager.isRecognitionAvailable()) {
            _restrictionNotice.value =
                "Wake-word detection is unavailable because Android SpeechRecognizer is not present on this device."
            _isActive.value = false
            return
        }

        _restrictionNotice.value = BACKGROUND_LIMITATION_NOTICE
        if (_isActive.value) return
        _isActive.value = true

        collectorJob?.cancel()
        collectorJob = scope.launch {
            launch {
                speechRecognizerManager.partialResults.collect { text ->
                    checkForWakeWord(text)
                }
            }
            launch {
                speechRecognizerManager.recognizedText.collect { text ->
                    checkForWakeWord(text)
                }
            }
        }

        detectionJob?.cancel()
        detectionJob = scope.launch {
            while (isActive && _isActive.value) {
                if (!speechRecognizerManager.isListening.value) {
                    speechRecognizerManager.startListening()
                }
                delay(RECOGNIZER_POLL_INTERVAL_MS)
            }
        }
    }

    /**
     * Stops the wake-word detection loop and releases the recognizer.
     */
    fun stop() {
        _isActive.value = false
        detectionJob?.cancel()
        detectionJob = null
        collectorJob?.cancel()
        collectorJob = null
        speechRecognizerManager.cancel()
        _restrictionNotice.value = null
    }

    private fun checkForWakeWord(transcript: String) {
        if (!_isActive.value) return
        if (containsWakeWord(transcript, targetWakeWord)) {
            Timber.d("Wake word '%s' detected in '%s'", targetWakeWord, transcript)
            stop()
            scope.launch {
                _wakeWordDetected.emit(targetWakeWord)
            }
        }
    }

    internal fun containsWakeWord(transcript: String, wakeWord: String): Boolean {
        val normalizedTranscript = transcript.trim().lowercase()
        val normalizedWakeWord = wakeWord.trim().lowercase()
        if (normalizedWakeWord.isEmpty() || normalizedTranscript.isEmpty()) return false
        val pattern = Regex("\\b${Regex.escape(normalizedWakeWord)}\\b")
        return pattern.containsMatchIn(normalizedTranscript)
    }

    companion object {
        private const val RECOGNIZER_POLL_INTERVAL_MS = 3_500L
        const val BACKGROUND_LIMITATION_NOTICE =
            "Android restricts background microphone access; wake-word listening uses an active SpeechRecognizer loop while MAXIM is in the foreground or running its Voice foreground service."
    }
}
