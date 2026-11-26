package com.maxim.jarvis.core.automation

import android.content.Context
import com.maxim.jarvis.core.notifications.NotificationHelper
import com.maxim.jarvis.core.notifications.ReminderScheduler
import com.maxim.jarvis.domain.model.AutomationAction
import com.maxim.jarvis.domain.model.AutomationRoutine
import com.maxim.jarvis.domain.model.TaskStatus
import com.maxim.jarvis.domain.model.TriggerType
import com.maxim.jarvis.domain.repository.AutomationRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutomationEngineTest {

    private val testDispatcher = UnconfinedTestDispatcher()
    private val context = mockk<Context>(relaxed = true)
    private val notificationHelper = mockk<NotificationHelper>(relaxed = true) {
        every { showAssistantNotification(any(), any(), any(), any(), any()) } returns true
    }
    private val reminderScheduler = mockk<ReminderScheduler>(relaxed = true)

    private fun buildEngine(
        repository: AutomationRepository,
        currentHour: Int = 10,
    ): AutomationEngine = AutomationEngine(
        context = context,
        automationRepository = repository,
        notificationHelper = notificationHelper,
        reminderScheduler = reminderScheduler,
        ioDispatcher = testDispatcher,
        workManagerProvider = { null },
        currentHourProvider = { currentHour },
    )

    @Test
    fun `executeRoutine runs sequential actions and logs completion`() = runTest(testDispatcher) {
        val routine = AutomationRoutine(
            id = "r-1",
            name = "Morning Briefing",
            triggerType = TriggerType.Command,
            actions = listOf(
                AutomationAction(type = "Delay", parameters = mapOf("duration_ms" to "1")),
                AutomationAction(type = "Notification", parameters = mapOf("title" to "Briefing", "message" to "Ready")),
                AutomationAction(type = "Speak", parameters = mapOf("text" to "Good morning")),
                AutomationAction(type = "Reminder", parameters = mapOf("title" to "Standup", "delay_minutes" to "15")),
            ),
        )
        val repository = mockk<AutomationRepository>(relaxed = true) {
            coEvery { getRoutineById("r-1") } returns routine
        }

        val engine = buildEngine(repository)
        val result = engine.executeRoutine("r-1")

        assertTrue(result.isSuccess)
        assertEquals(TaskStatus.Completed, result.status)
        assertEquals(4, result.steps.size)
        assertNull(result.error)
        coVerify(exactly = 1) { repository.recordRoutineExecution("r-1", any(), null) }
        coVerify(exactly = 1) { repository.saveTaskResult(match { it.status == TaskStatus.Completed }) }
        coVerify(exactly = 1) { reminderScheduler.scheduleReminder(match { it.title == "Standup" }) }
    }

    @Test
    fun `sensitive command action requires confirmation before execution`() = runTest(testDispatcher) {
        val routine = AutomationRoutine(
            id = "r-cmd",
            name = "Run Shell",
            triggerType = TriggerType.Command,
            actions = listOf(
                AutomationAction(type = "Command", parameters = mapOf("command" to "ls -la")),
            ),
        )
        val repository = mockk<AutomationRepository>(relaxed = true) {
            coEvery { getRoutineById("r-cmd") } returns routine
        }

        val engine = buildEngine(repository)

        val blocked = engine.executeRoutine("r-cmd", confirmedSensitive = false)
        assertFalse(blocked.isSuccess)
        assertEquals(TaskStatus.Failed, blocked.status)
        assertNotNull(blocked.error)
        assertTrue(blocked.error!!.contains("Confirmation required"))

        val allowed = engine.executeRoutine("r-cmd", confirmedSensitive = true)
        assertTrue(allowed.isSuccess)
        assertEquals(TaskStatus.Completed, allowed.status)
    }

    @Test
    fun `time window condition skips execution when current hour is outside range`() = runTest(testDispatcher) {
        val routine = AutomationRoutine(
            id = "r-cond",
            name = "Daytime Alert",
            triggerType = TriggerType.Time,
            conditions = mapOf("min_hour" to "9", "max_hour" to "17"),
            actions = listOf(
                AutomationAction(type = "Notification", parameters = mapOf("title" to "Ping", "message" to "Hi")),
            ),
        )
        val repository = mockk<AutomationRepository>(relaxed = true) {
            coEvery { getRoutineById("r-cond") } returns routine
        }

        val engine = buildEngine(repository, currentHour = 22)
        val result = engine.executeRoutine("r-cond")

        assertFalse(result.isSuccess)
        assertEquals(TaskStatus.Failed, result.status)
        assertTrue(result.error!!.contains("Condition not met"))
        coVerify(exactly = 1) { repository.recordRoutineExecution("r-cond", any(), match { it.contains("Condition not met") }) }
    }
}
