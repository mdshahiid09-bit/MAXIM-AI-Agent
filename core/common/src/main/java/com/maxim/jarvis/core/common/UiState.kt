package com.maxim.jarvis.core.common

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/**
 * Represents the lifecycle state of data rendered by a screen or UI component.
 */
sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String, val throwable: Throwable? = null) : UiState<Nothing>
    data object Empty : UiState<Nothing>
}

val UiState<*>.isLoading: Boolean
    get() = this is UiState.Loading

val UiState<*>.isSuccess: Boolean
    get() = this is UiState.Success

val UiState<*>.isError: Boolean
    get() = this is UiState.Error

val UiState<*>.isEmpty: Boolean
    get() = this is UiState.Empty

fun <T> UiState<T>.getOrNull(): T? = (this as? UiState.Success)?.data

inline fun <T, R> UiState<T>.map(transform: (T) -> R): UiState<R> = when (this) {
    is UiState.Loading -> UiState.Loading
    is UiState.Empty -> UiState.Empty
    is UiState.Error -> UiState.Error(message = message, throwable = throwable)
    is UiState.Success -> UiState.Success(transform(data))
}

inline fun <T> UiState<T>.onSuccess(action: (T) -> Unit): UiState<T> {
    if (this is UiState.Success) {
        action(data)
    }
    return this
}

inline fun <T> UiState<T>.onError(action: (message: String, throwable: Throwable?) -> Unit): UiState<T> {
    if (this is UiState.Error) {
        action(message, throwable)
    }
    return this
}

fun <T> Flow<T>.asUiState(
    isEmpty: (T) -> Boolean = { it is Collection<*> && it.isEmpty() },
): Flow<UiState<T>> = this
    .map<T, UiState<T>> { value ->
        if (isEmpty(value)) UiState.Empty else UiState.Success(value)
    }
    .onStart { emit(UiState.Loading) }
    .catch { throwable ->
        emit(
            UiState.Error(
                message = throwable.localizedMessage ?: throwable.message ?: "Unexpected error",
                throwable = throwable,
            ),
        )
    }
