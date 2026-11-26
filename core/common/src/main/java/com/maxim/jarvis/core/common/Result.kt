package com.maxim.jarvis.core.common

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/**
 * Represents the outcome of an asynchronous or domain operation across MAXIM modules.
 */
sealed interface Result<out T> {
    data class Success<T>(val data: T) : Result<T>
    data class Error(
        val message: String,
        val throwable: Throwable? = null,
    ) : Result<Nothing>
    data object Loading : Result<Nothing>

    companion object {
        fun <T> success(data: T): Result<T> = Success(data)

        fun error(
            throwable: Throwable,
            fallbackMessage: String = "An unexpected error occurred",
        ): Result<Nothing> = Error(
            message = throwable.localizedMessage ?: throwable.message ?: fallbackMessage,
            throwable = throwable,
        )

        fun error(
            message: String,
            throwable: Throwable? = null,
        ): Result<Nothing> = Error(message = message, throwable = throwable)

        fun loading(): Result<Nothing> = Loading
    }
}

val Result<*>.isSuccess: Boolean
    get() = this is Result.Success

val Result<*>.isError: Boolean
    get() = this is Result.Error

val Result<*>.isLoading: Boolean
    get() = this is Result.Loading

fun <T> Result<T>.getOrNull(): T? = (this as? Result.Success)?.data

fun <T> Result<T>.getOrDefault(defaultValue: T): T = when (this) {
    is Result.Success -> data
    else -> defaultValue
}

fun <T> Result<T>.exceptionOrNull(): Throwable? = (this as? Result.Error)?.throwable

inline fun <T, R> Result<T>.map(transform: (T) -> R): Result<R> = when (this) {
    is Result.Loading -> Result.Loading
    is Result.Error -> Result.Error(message = message, throwable = throwable)
    is Result.Success -> Result.Success(transform(data))
}

inline fun <T, R> Result<T>.flatMap(transform: (T) -> Result<R>): Result<R> = when (this) {
    is Result.Loading -> Result.Loading
    is Result.Error -> Result.Error(message = message, throwable = throwable)
    is Result.Success -> transform(data)
}

inline fun <T> Result<T>.onSuccess(action: (T) -> Unit): Result<T> {
    if (this is Result.Success) {
        action(data)
    }
    return this
}

inline fun <T> Result<T>.onError(action: (message: String, throwable: Throwable?) -> Unit): Result<T> {
    if (this is Result.Error) {
        action(message, throwable)
    }
    return this
}

inline fun <T> Result<T>.onLoading(action: () -> Unit): Result<T> {
    if (this is Result.Loading) {
        action()
    }
    return this
}

inline fun <T> Result<T>.toUiState(
    isEmpty: (T) -> Boolean = { it is Collection<*> && it.isEmpty() },
): UiState<T> = when (this) {
    is Result.Loading -> UiState.Loading
    is Result.Error -> UiState.Error(message = message, throwable = throwable)
    is Result.Success -> if (isEmpty(data)) UiState.Empty else UiState.Success(data)
}

/**
 * Executes [block] and wraps its result in [Result], rethrowing [CancellationException]
 * so structured coroutine cancellation is preserved.
 */
inline fun <T> resultOf(block: () -> T): Result<T> = try {
    Result.Success(block())
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (throwable: Throwable) {
    Result.error(throwable)
}

fun <T> Flow<T>.asResult(): Flow<Result<T>> = this
    .map<T, Result<T>> { Result.Success(it) }
    .onStart { emit(Result.Loading) }
    .catch { throwable -> emit(Result.error(throwable)) }

fun <T> Flow<Result<T>>.asUiState(
    isEmpty: (T) -> Boolean = { it is Collection<*> && it.isEmpty() },
): Flow<UiState<T>> = map { result -> result.toUiState(isEmpty) }
