package com.maxim.jarvis.core.integrations

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import com.maxim.jarvis.core.common.DateTimeUtil
import com.maxim.jarvis.core.common.IoDispatcher
import com.maxim.jarvis.core.common.isValidHttpUrl
import com.maxim.jarvis.core.security.SecureStorage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Auth mechanism used by an external integration.
 */
enum class IntegrationAuthType {
    NONE,
    API_KEY,
    BEARER,
    OAUTH2,
}

/**
 * Persistent metadata and live connection health for an external service integration.
 * Sensitive credentials are stored exclusively in [SecureStorage].
 */
@Serializable
data class IntegrationRecord(
    val id: String,
    val name: String,
    val type: String,
    val description: String = "",
    val endpointUrl: String? = null,
    val authType: IntegrationAuthType = IntegrationAuthType.NONE,
    val isEnabled: Boolean = false,
    val isConnected: Boolean = false,
    val lastCheckedAt: Long? = null,
    val lastError: String? = null,
)

/**
 * Lightweight projection of a device calendar event.
 */
data class CalendarEventSummary(
    val id: Long,
    val title: String,
    val startTimeMillis: Long,
    val endTimeMillis: Long,
    val location: String? = null,
)

/**
 * Manages external service integrations, encrypted token storage via [SecureStorage],
 * real connection health checks, browser search intents, and calendar helpers.
 */
@Singleton
class IntegrationManager internal constructor(
    private val context: Context,
    private val secureStorage: SecureStorage,
    private val okHttpClient: OkHttpClient,
    private val json: Json,
    private val shizukuBridge: ShizukuBridge,
    private val preferences: SharedPreferences,
    private val ioDispatcher: CoroutineDispatcher,
) {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        secureStorage: SecureStorage,
        okHttpClient: OkHttpClient,
        json: Json,
        shizukuBridge: ShizukuBridge,
        @IoDispatcher ioDispatcher: CoroutineDispatcher,
    ) : this(
        context = context.applicationContext,
        secureStorage = secureStorage,
        okHttpClient = okHttpClient,
        json = json,
        shizukuBridge = shizukuBridge,
        preferences = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE),
        ioDispatcher = ioDispatcher,
    )

    private val _integrations = MutableStateFlow(loadIntegrations())
    val integrations: StateFlow<List<IntegrationRecord>> = _integrations.asStateFlow()

    /**
     * Saves or updates an integration and stores its [token] in [SecureStorage] when provided.
     */
    suspend fun connectIntegration(
        record: IntegrationRecord,
        token: String? = null,
    ): IntegrationRecord = withContext(ioDispatcher) {
        if (!token.isNullOrBlank()) {
            secureStorage.saveApiKey(tokenStorageKey(record.id), token.trim())
        }

        val updated = record.copy(isEnabled = true)
        upsertRecord(updated)
        checkHealth(updated.id) ?: updated
    }

    /**
     * Performs a real reachability / capability check for integration [id] and updates its health state.
     */
    suspend fun checkHealth(id: String): IntegrationRecord? = withContext(ioDispatcher) {
        val current = _integrations.value.firstOrNull { it.id == id } ?: return@withContext null
        val now = DateTimeUtil.nowEpochMillis()

        val result = when (current.type.lowercase()) {
            "shizuku" -> {
                val status = shizukuBridge.refreshStatus()
                if (status.availability == ShizukuAvailability.AVAILABLE) {
                    true to null
                } else {
                    false to "Shizuku status: ${status.availability.name}"
                }
            }

            "calendar" -> {
                val granted = hasCalendarReadPermission()
                if (granted) true to null else false to "READ_CALENDAR permission not granted"
            }

            else -> checkHttpEndpointHealth(current)
        }

        val updated = current.copy(
            isConnected = result.first,
            lastCheckedAt = now,
            lastError = result.second,
        )
        upsertRecord(updated)
        updated
    }

    /**
     * Disconnects integration [id] and revokes any stored OAuth/API token from [SecureStorage].
     */
    suspend fun disconnect(id: String) = withContext(ioDispatcher) {
        secureStorage.deleteApiKey(tokenStorageKey(id))
        val current = _integrations.value.firstOrNull { it.id == id } ?: return@withContext
        upsertRecord(
            current.copy(
                isEnabled = false,
                isConnected = false,
                lastError = null,
                lastCheckedAt = DateTimeUtil.nowEpochMillis(),
            ),
        )
    }

    fun getToken(id: String): String? = secureStorage.getApiKey(tokenStorageKey(id))

    fun hasToken(id: String): Boolean = secureStorage.hasApiKey(tokenStorageKey(id))

    /**
     * Opens the device browser to search [query] on DuckDuckGo.
     *
     * @return `true` if a browser activity handled the intent.
     */
    fun openBrowserSearch(query: String): Boolean {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return false
        val encoded = URLEncoder.encode(trimmed, Charsets.UTF_8.name())
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://duckduckgo.com/?q=$encoded"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        return try {
            context.startActivity(intent)
            true
        } catch (e: ActivityNotFoundException) {
            Timber.w(e, "No browser available to handle search intent")
            false
        }
    }

    /**
     * Builds a standard Android [Intent] to insert a calendar event without requiring special permissions.
     */
    fun createCalendarEventIntent(
        title: String,
        startTimeMillis: Long,
        endTimeMillis: Long,
        description: String = "",
        location: String = "",
    ): Intent = Intent(Intent.ACTION_INSERT).apply {
        data = CalendarContract.Events.CONTENT_URI
        putExtra(CalendarContract.Events.TITLE, title)
        putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startTimeMillis)
        putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endTimeMillis)
        if (description.isNotBlank()) {
            putExtra(CalendarContract.Events.DESCRIPTION, description)
        }
        if (location.isNotBlank()) {
            putExtra(CalendarContract.Events.EVENT_LOCATION, location)
        }
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /**
     * Queries upcoming calendar events if `READ_CALENDAR` is granted; returns an empty list otherwise.
     */
    suspend fun queryUpcomingCalendarEvents(limit: Int = 10): List<CalendarEventSummary> =
        withContext(ioDispatcher) {
            if (!hasCalendarReadPermission()) {
                return@withContext emptyList()
            }
            val now = DateTimeUtil.nowEpochMillis()
            val projection = arrayOf(
                CalendarContract.Events._ID,
                CalendarContract.Events.TITLE,
                CalendarContract.Events.DTSTART,
                CalendarContract.Events.DTEND,
                CalendarContract.Events.EVENT_LOCATION,
            )
            val selection = "${CalendarContract.Events.DTSTART} >= ?"
            val selectionArgs = arrayOf(now.toString())
            val sortOrder = "${CalendarContract.Events.DTSTART} ASC"

            val events = mutableListOf<CalendarEventSummary>()
            try {
                context.contentResolver.query(
                    CalendarContract.Events.CONTENT_URI,
                    projection,
                    selection,
                    selectionArgs,
                    sortOrder,
                )?.use { cursor ->
                    val idIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events._ID)
                    val titleIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.TITLE)
                    val startIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTSTART)
                    val endIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.DTEND)
                    val locIdx = cursor.getColumnIndexOrThrow(CalendarContract.Events.EVENT_LOCATION)

                    while (cursor.moveToNext() && events.size < limit) {
                        events += CalendarEventSummary(
                            id = cursor.getLong(idIdx),
                            title = cursor.getString(titleIdx).orEmpty(),
                            startTimeMillis = cursor.getLong(startIdx),
                            endTimeMillis = cursor.getLong(endIdx),
                            location = cursor.getString(locIdx),
                        )
                    }
                }
            } catch (t: Throwable) {
                Timber.w(t, "Failed to query calendar events")
            }
            events
        }

    private fun checkHttpEndpointHealth(record: IntegrationRecord): Pair<Boolean, String?> {
        val url = record.endpointUrl?.trim()
        if (url.isNullOrBlank()) {
            val needsToken = record.authType != IntegrationAuthType.NONE
            return if (needsToken && !hasToken(record.id)) {
                false to "Missing credentials for ${record.name}"
            } else {
                true to null
            }
        }
        if (!url.isValidHttpUrl()) {
            return false to "Invalid endpoint URL"
        }

        val requestBuilder = Request.Builder().url(url).get()
        val token = getToken(record.id)
        if (!token.isNullOrBlank()) {
            when (record.authType) {
                IntegrationAuthType.BEARER,
                IntegrationAuthType.OAUTH2 -> requestBuilder.header("Authorization", "Bearer $token")
                IntegrationAuthType.API_KEY -> requestBuilder.header("X-API-Key", token)
                IntegrationAuthType.NONE -> Unit
            }
        }

        return try {
            okHttpClient.newCall(requestBuilder.build()).execute().use { response ->
                if (response.isSuccessful) {
                    true to null
                } else {
                    false to "HTTP ${response.code}"
                }
            }
        } catch (t: Throwable) {
            Timber.w(t, "Health check failed for %s", record.id)
            false to (t.message ?: "Connection failed")
        }
    }

    private fun hasCalendarReadPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR,
        ) == PackageManager.PERMISSION_GRANTED

    private fun upsertRecord(record: IntegrationRecord) {
        val updatedList = _integrations.value
            .filterNot { it.id == record.id } + record
        val sorted = updatedList.sortedBy { it.name.lowercase() }
        _integrations.value = sorted
        saveIntegrations(sorted)
    }

    private fun loadIntegrations(): List<IntegrationRecord> {
        val raw = preferences.getString(KEY_INTEGRATIONS_JSON, null) ?: return emptyList()
        return try {
            json.decodeFromString<List<IntegrationRecord>>(raw)
        } catch (t: Throwable) {
            Timber.w(t, "Failed to decode saved integrations")
            emptyList()
        }
    }

    private fun saveIntegrations(records: List<IntegrationRecord>) {
        preferences.edit()
            .putString(KEY_INTEGRATIONS_JSON, json.encodeToString(records))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "maxim_integrations_prefs"
        private const val KEY_INTEGRATIONS_JSON = "integrations_json"
        private const val TOKEN_KEY_PREFIX = "integration_"

        fun tokenStorageKey(integrationId: String): String = "$TOKEN_KEY_PREFIX$integrationId"
    }
}
