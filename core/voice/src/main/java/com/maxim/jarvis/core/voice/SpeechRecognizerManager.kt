package com.maxim.jarvis.core.voice

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import com.maxim.jarvis.core.common.ApplicationScope
import com.maxim.jarvis.core.permissions.MaximPermission
import com.maxim.jarvis.core.permissions.PermissionManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import timber.log.Timber
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Main-thread-safe wrapper around Android's [SpeechRecognizer].
 *
 * Enforces [MaximPermission.Microphone] checks via [PermissionManager] and verifies
 * device speech recognition availability before starting a session.
 */
@Singleton
class SpeechRecognizerManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permissionManager: PermissionManager,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    private var speechRecognizer: SpeechRecognizer? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _recognizedText = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val recognizedText: SharedFlow<String> = _recognizedText.asSharedFlow()

    private val _partialResults = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val partialResults: SharedFlow<String> = _partialResults.asSharedFlow()

    private val _rmsLevel = MutableStateFlow(0f)
    val rmsLevel: StateFlow<Float> = _rmsLevel.asStateFlow()

    private val _error = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val error: SharedFlow<String> = _error.asSharedFlow()

    fun isRecognitionAvailable(): Boolean =
        SpeechRecognizer.isRecognitionAvailable(context)

    /**
     * Starts speech recognition on the Android main thread for [languageTag].
     * Emits an error if microphone permission is missing or recognition is unavailable.
     */
    fun startListening(languageTag: String = Locale.getDefault().toLanguageTag()) {
        if (!permissionManager.isGranted(MaximPermission.Microphone)) {
            emitError("Microphone permission (RECORD_AUDIO) is required for speech recognition.")
            return
        }

        if (!isRecognitionAvailable()) {
            emitError("Speech recognition service is not available on this device.")
            return
        }

        runOnMainThread {
            try {
                destroyInternal()
                val recognizer = SpeechRecognizer.createSpeechRecognizer(context)
                recognizer.setRecognitionListener(createListener())
                speechRecognizer = recognizer

                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(
                        RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                        RecognizerIntent.LANGUAGE_MODEL_FREE_FORM,
                    )
                    putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                    if (languageTag.isNotBlank()) {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, languageTag)
                    }
                }

                _rmsLevel.value = 0f
                _isListening.value = true
                recognizer.startListening(intent)
            } catch (t: Throwable) {
                Timber.e(t, "Failed to start SpeechRecognizer")
                _isListening.value = false
                _rmsLevel.value = 0f
                emitError(t.message ?: "Failed to start speech recognition.")
            }
        }
    }

    /**
     * Signals the active recognizer to finish capturing audio and return final results.
     */
    fun stopListening() {
        runOnMainThread {
            try {
                speechRecognizer?.stopListening()
            } catch (t: Throwable) {
                Timber.w(t, "Error stopping SpeechRecognizer")
            } finally {
                _isListening.value = false
                _rmsLevel.value = 0f
            }
        }
    }

    /**
     * Cancels the current recognition session immediately without awaiting results.
     */
    fun cancel() {
        runOnMainThread {
            try {
                speechRecognizer?.cancel()
            } catch (t: Throwable) {
                Timber.w(t, "Error cancelling SpeechRecognizer")
            } finally {
                _isListening.value = false
                _rmsLevel.value = 0f
            }
        }
    }

    /**
     * Releases the underlying [SpeechRecognizer] instance.
     */
    fun destroy() {
        runOnMainThread {
            destroyInternal()
        }
    }

    private fun destroyInternal() {
        try {
            speechRecognizer?.destroy()
        } catch (t: Throwable) {
            Timber.w(t, "Error destroying SpeechRecognizer")
        } finally {
            speechRecognizer = null
            _isListening.value = false
            _rmsLevel.value = 0f
        }
    }

    private fun createListener(): RecognitionListener = object : RecognitionListener {
        override fun onReadyForSpeech(params: Bundle?) {
            _isListening.value = true
        }

        override fun onBeginningOfSpeech() = Unit

        override fun onRmsChanged(rmsdB: Float) {
            // Android reports RMS roughly in [-2, 10] dB; normalize to [0, 1]
            val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
            _rmsLevel.value = normalized
        }

        override fun onBufferReceived(buffer: ByteArray?) = Unit

        override fun onEndOfSpeech() {
            _isListening.value = false
            _rmsLevel.value = 0f
        }

        override fun onError(errorCode: Int) {
            _isListening.value = false
            _rmsLevel.value = 0f
            val message = mapErrorMessage(errorCode)
            Timber.w("SpeechRecognizer error (%d): %s", errorCode, message)
            emitError(message)
        }

        override fun onResults(results: Bundle?) {
            _isListening.value = false
            _rmsLevel.value = 0f
            val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val best = matches?.firstOrNull()?.trim().orEmpty()
            if (best.isNotEmpty()) {
                scope.launch { _recognizedText.emit(best) }
            } else {
                emitError("No speech recognized. Please try again.")
            }
        }

        override fun onPartialResults(partialResults: Bundle?) {
            val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            val partial = matches?.firstOrNull()?.trim().orEmpty()
            if (partial.isNotEmpty()) {
                scope.launch { _partialResults.emit(partial) }
            }
        }

        override fun onEvent(eventType: Int, params: Bundle?) = Unit
    }

    private fun emitError(message: String) {
        scope.launch { _error.emit(message) }
    }

    private fun runOnMainThread(block: () -> Unit) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            block()
        } else {
            mainHandler.post(block)
        }
    }

    companion object {
        internal fun mapErrorMessage(errorCode: Int): String = when (errorCode) {
            SpeechRecognizer.ERROR_AUDIO -> "Audio recording error."
            SpeechRecognizer.ERROR_CLIENT -> "Speech recognizer client error."
            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                "Microphone permission is required for speech recognition."
            SpeechRecognizer.ERROR_NETWORK -> "Network error during speech recognition."
            SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Speech recognition network timeout."
            SpeechRecognizer.ERROR_NO_MATCH -> "No matching speech was detected."
            SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Speech recognizer is currently busy."
            SpeechRecognizer.ERROR_SERVER -> "Speech recognition server error."
            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech input detected."
            12 -> "Language not supported for offline/on-device speech recognition."
            13 -> "Speech language pack unavailable on this device."
            else -> "Speech recognition failed (code $errorCode)."
        }
    }
}
