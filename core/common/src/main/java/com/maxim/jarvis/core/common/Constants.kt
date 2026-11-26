package com.maxim.jarvis.core.common

/**
 * Application-wide constants for MAXIM.
 */
object Constants {
    const val APP_NAME = "MAXIM"
    const val ASSISTANT_NAME = "MAXIM"
    const val USER_AGENT_PREFIX = "MAXIM-Android"

    // Local persistence
    const val DATABASE_NAME = "maxim_jarvis.db"
    const val DATABASE_VERSION = 1
    const val DATASTORE_PREFERENCES_NAME = "maxim_preferences"
    const val ENCRYPTED_PREFERENCES_NAME = "maxim_secure_prefs"

    // Networking & streaming
    const val CONNECT_TIMEOUT_SECONDS = 30L
    const val READ_TIMEOUT_SECONDS = 60L
    const val WRITE_TIMEOUT_SECONDS = 60L
    const val SSE_STREAM_TIMEOUT_SECONDS = 120L
    const val MAX_RETRY_ATTEMPTS = 3
    const val RETRY_INITIAL_DELAY_MS = 1_000L
    const val RETRY_MAX_DELAY_MS = 16_000L
    const val RETRY_BACKOFF_MULTIPLIER = 2.0

    // Chat & AI model defaults
    const val DEFAULT_TEMPERATURE = 0.7f
    const val DEFAULT_MAX_TOKENS = 4096
    const val DEFAULT_CONTEXT_WINDOW = 16_384
    const val MAX_SYSTEM_PROMPT_LENGTH = 8_000
    const val MAX_CONVERSATION_TITLE_LENGTH = 100
    const val DEFAULT_PAGE_SIZE = 30

    // Voice & audio pipeline
    const val DEFAULT_SPEECH_RATE = 1.0f
    const val DEFAULT_SPEECH_PITCH = 1.0f
    const val VOICE_SILENCE_TIMEOUT_MS = 2_500L
    const val DEFAULT_WAKE_WORD = "Maxim"

    // Memory & search
    const val MAX_MEMORY_ITEMS_IN_CONTEXT = 12
    const val MEMORY_SIMILARITY_THRESHOLD = 0.72f
    const val MIN_SEARCH_QUERY_LENGTH = 2
    const val SEARCH_DEBOUNCE_MS = 300L

    // Downloads & updates
    const val DOWNLOAD_BUFFER_SIZE_BYTES = 8_192
    const val MAX_CONCURRENT_DOWNLOADS = 2
    const val UPDATE_CHECK_INTERVAL_HOURS = 24L
    const val DEFAULT_GITHUB_OWNER = "mdshahiid09-bit"
    const val DEFAULT_GITHUB_REPO = "MAXIM-AI-Agent"

    /**
     * Section identifiers passed to the settings section route.
     */
    object SettingsSections {
        const val GENERAL = "general"
        const val PROVIDERS = "providers"
        const val PERSONAS = "personas"
        const val VOICE = "voice"
        const val MEMORY = "memory"
        const val AUTOMATION = "automation"
        const val PRIVACY = "privacy"
        const val APPEARANCE = "appearance"
        const val UPDATES = "updates"
        const val ABOUT = "about"
    }

    /**
     * Android notification channel identifiers.
     */
    object NotificationChannels {
        const val ASSISTANT = "maxim_assistant"
        const val VOICE = "maxim_voice"
        const val DOWNLOADS = "maxim_downloads"
        const val UPDATES = "maxim_updates"
    }

    /**
     * Foreground service and alert notification IDs.
     */
    object NotificationIds {
        const val VOICE_SERVICE = 1001
        const val DOWNLOAD_SERVICE = 1002
        const val UPDATE_AVAILABLE = 1003
        const val ASSISTANT_ALERT_BASE = 2000
    }
}
