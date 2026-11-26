package com.maxim.jarvis.core.common

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.annotation.RequiresPermission
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.net.URI
import java.util.Locale
import kotlin.math.min

/**
 * Returns this string if non-null and non-blank, otherwise [default].
 */
fun String?.orDefaultIfBlank(default: String): String =
    if (isNullOrBlank()) default else this

/**
 * Truncates this string to [maxLength] characters, appending [ellipsis] when shortened.
 */
fun String.truncate(maxLength: Int, ellipsis: String = "..."): String {
    require(maxLength >= 0) { "maxLength must be non-negative" }
    if (length <= maxLength) return this
    if (maxLength <= ellipsis.length) return take(maxLength)
    return take(maxLength - ellipsis.length).trimEnd() + ellipsis
}

/**
 * Collapses consecutive whitespace characters into single spaces and trims both ends.
 */
fun String.normalizeWhitespace(): String =
    trim().replace(Regex("\\s+"), " ")

/**
 * Masks sensitive tokens or API keys while keeping an optional prefix and suffix visible.
 */
fun String.maskSecret(visiblePrefix: Int = 4, visibleSuffix: Int = 4): String {
    if (isBlank()) return ""
    val minLengthToMask = visiblePrefix + visibleSuffix + 2
    if (length <= minLengthToMask) {
        return "*".repeat(length)
    }
    val prefix = take(visiblePrefix)
    val suffix = takeLast(visibleSuffix)
    val maskedCount = min(length - visiblePrefix - visibleSuffix, 12)
    return prefix + "*".repeat(maskedCount) + suffix
}

/**
 * Checks whether this string is a syntactically valid HTTP or HTTPS URL.
 */
fun String.isValidHttpUrl(): Boolean = try {
    val uri = URI(trim())
    val scheme = uri.scheme?.lowercase(Locale.ROOT)
    (scheme == "http" || scheme == "https") && !uri.host.isNullOrBlank()
} catch (_: Exception) {
    false
}

/**
 * Formats a byte count into a human-readable file size string (e.g., "1.4 MB").
 */
fun Long.formatFileSize(): String {
    if (this <= 0L) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB", "TB")
    var value = toDouble()
    var unitIndex = 0
    while (value >= 1024.0 && unitIndex < units.lastIndex) {
        value /= 1024.0
        unitIndex++
    }
    return if (unitIndex == 0) {
        "${toLong()} B"
    } else {
        String.format(Locale.US, "%.1f %s", value, units[unitIndex])
    }
}

/**
 * Formats a duration in milliseconds as "MM:SS" or "HH:MM:SS".
 */
fun Long.formatElapsedDuration(): String {
    val totalSeconds = (coerceAtLeast(0L)) / 1000L
    val hours = totalSeconds / 3600L
    val minutes = (totalSeconds % 3600L) / 60L
    val seconds = totalSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

/**
 * Replaces the first element matching [predicate] with the result of [transform], or appends
 * the existing list unchanged if no match is found.
 */
inline fun <T> List<T>.replaceFirst(
    predicate: (T) -> Boolean,
    transform: (T) -> T,
): List<T> {
    val index = indexOfFirst(predicate)
    if (index == -1) return this
    return toMutableList().apply {
        this[index] = transform(this[index])
    }
}

/**
 * Updates an existing element matching [predicate] or appends [item] when absent.
 */
inline fun <T> List<T>.upsert(
    item: T,
    predicate: (T) -> Boolean,
): List<T> {
    val index = indexOfFirst(predicate)
    return toMutableList().apply {
        if (index == -1) add(item) else this[index] = item
    }
}

/**
 * Drops emissions that occur within [windowDurationMillis] of the previous emitted item.
 */
fun <T> Flow<T>.throttleFirst(windowDurationMillis: Long): Flow<T> = flow {
    require(windowDurationMillis >= 0L) { "windowDurationMillis must be non-negative" }
    var lastEmissionTimeMs = Long.MIN_VALUE
    collect { value ->
        val currentTimeMs = System.currentTimeMillis()
        if (lastEmissionTimeMs == Long.MIN_VALUE || currentTimeMs - lastEmissionTimeMs >= windowDurationMillis) {
            lastEmissionTimeMs = currentTimeMs
            emit(value)
        }
    }
}

/**
 * Runs [block] and returns a [kotlin.Result], propagating [CancellationException].
 */
inline fun <T> runCatchingCancellable(block: () -> T): kotlin.Result<T> = try {
    kotlin.Result.success(block())
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (throwable: Throwable) {
    kotlin.Result.failure(throwable)
}

/**
 * Executes [block] with exponential backoff on retryable failures while preserving cancellation.
 */
suspend inline fun <T> retryWithBackoff(
    times: Int = Constants.MAX_RETRY_ATTEMPTS,
    initialDelayMs: Long = Constants.RETRY_INITIAL_DELAY_MS,
    maxDelayMs: Long = Constants.RETRY_MAX_DELAY_MS,
    factor: Double = Constants.RETRY_BACKOFF_MULTIPLIER,
    crossinline shouldRetry: (Throwable) -> Boolean = { true },
    block: suspend () -> T,
): T {
    require(times >= 1) { "times must be at least 1" }
    var currentDelayMs = initialDelayMs.coerceAtLeast(0L)
    var lastError: Throwable? = null
    repeat(times) { attempt ->
        try {
            return block()
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (throwable: Throwable) {
            lastError = throwable
            val isLastAttempt = attempt == times - 1
            if (isLastAttempt || !shouldRetry(throwable)) {
                throw throwable
            }
            if (currentDelayMs > 0L) {
                delay(currentDelayMs)
            }
            currentDelayMs = (currentDelayMs * factor).toLong().coerceAtMost(maxDelayMs)
        }
    }
    throw lastError ?: IllegalStateException("Retry loop terminated without result")
}

/**
 * Copies [text] to the system clipboard under [label].
 */
fun Context.copyToClipboard(label: String, text: String) {
    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

/**
 * Checks whether [permission] is currently granted to this application.
 */
fun Context.hasPermission(permission: String): Boolean =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/**
 * Returns true if the device currently has an active network connection with internet capability.
 */
@RequiresPermission(Manifest.permission.ACCESS_NETWORK_STATE)
fun Context.isNetworkAvailable(): Boolean {
    val connectivityManager =
        getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val activeNetwork = connectivityManager.activeNetwork ?: return false
    val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
    return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}
