package com.maxim.jarvis.core.common

import app.cash.turbine.test
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ResultAndUiStateTest {

    @Test
    fun `resultOf wraps success and error while rethrowing cancellation`() {
        val success = resultOf { 42 }
        assertTrue(success.isSuccess)
        assertEquals(42, success.getOrNull())

        val failure = resultOf<Int> { throw IllegalStateException("boom") }
        assertTrue(failure.isError)
        assertEquals("boom", (failure as Result.Error).message)

        var cancellationPropagated = false
        try {
            resultOf { throw CancellationException("cancelled") }
        } catch (_: CancellationException) {
            cancellationPropagated = true
        }
        assertTrue(cancellationPropagated)
    }

    @Test
    fun `result map flatMap and toUiState preserve state semantics`() {
        val mapped = Result.success(10).map { it * 2 }
        assertEquals(20, mapped.getOrNull())

        val chained = mapped.flatMap { value ->
            if (value > 10) Result.success("ok:$value") else Result.error("too small")
        }
        assertEquals(UiState.Success("ok:20"), chained.toUiState())

        val emptyListUiState = Result.success(emptyList<String>()).toUiState()
        assertEquals(UiState.Empty, emptyListUiState)

        val errorUiState = Result.error("network down").toUiState()
        assertTrue(errorUiState.isError)
        assertEquals("network down", (errorUiState as UiState.Error).message)
    }

    @Test
    fun `flow asResult emits loading then success or error`() = runTest {
        flowOf("hello").asResult().test {
            assertEquals(Result.Loading, awaitItem())
            assertEquals(Result.Success("hello"), awaitItem())
            awaitComplete()
        }

        flow<String> { throw IllegalArgumentException("bad input") }.asResult().test {
            assertEquals(Result.Loading, awaitItem())
            val error = awaitItem()
            assertTrue(error is Result.Error)
            assertEquals("bad input", (error as Result.Error).message)
            awaitComplete()
        }
    }

    @Test
    fun `flow asUiState emits loading empty and success`() = runTest {
        flowOf(emptyList<Int>(), listOf(1, 2, 3)).asUiState().test {
            assertEquals(UiState.Loading, awaitItem())
            assertEquals(UiState.Empty, awaitItem())
            assertEquals(UiState.Success(listOf(1, 2, 3)), awaitItem())
            awaitComplete()
        }
    }

    @Test
    fun `uiState map and callbacks work as expected`() {
        var captured = 0
        val mapped = UiState.Success(5)
            .onSuccess { captured = it }
            .map { it.toString() }

        assertEquals(5, captured)
        assertEquals("5", mapped.getOrNull())
        assertNull(UiState.Empty.getOrNull())
    }
}
