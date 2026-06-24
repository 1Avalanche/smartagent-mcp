package com.github.mcp.reminder.scheduler

import com.github.mcp.reminder.model.Reminder
import com.github.mcp.reminder.model.ReminderStatus
import com.github.mcp.reminder.notifier.ReminderNotifier
import com.github.mcp.reminder.service.ReminderService
import io.mockk.coEvery
import io.mockk.coJustRun
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant

class ReminderSchedulerTest {

    private val reminderService = mockk<ReminderService>()
    private val notifier = mockk<ReminderNotifier>()

    private val intervalMillis = 1_000L
    private lateinit var scheduler: ReminderScheduler

    @BeforeEach
    fun setUp() {
        scheduler = ReminderScheduler(reminderService, notifier, intervalMillis = intervalMillis)
    }

    private fun reminder(id: Long = 1L, chatId: Long = 10L, text: String = "Test $id") = Reminder(
        id = id,
        chatId = chatId,
        text = text,
        executeAt = Instant.now(),
        status = ReminderStatus.PENDING,
        createdAt = Instant.now(),
    )

    // --- first tick ---

    @Test
    fun `fetches due reminders on first tick`() = runTest {
        coEvery { reminderService.getDueReminders(any()) } returns emptyList()

        scheduler.start(backgroundScope)
        runCurrent()

        coVerify(exactly = 1) { reminderService.getDueReminders(any()) }
    }

    @Test
    fun `sends notification for each due reminder`() = runTest {
        coEvery { reminderService.getDueReminders(any()) } returns listOf(
            reminder(id = 1L, chatId = 10L, text = "First"),
            reminder(id = 2L, chatId = 20L, text = "Second"),
        )
        coJustRun { notifier.send(any(), any()) }
        coJustRun { reminderService.markSent(any()) }

        scheduler.start(backgroundScope)
        runCurrent()

        coVerify { notifier.send(10L, "First") }
        coVerify { notifier.send(20L, "Second") }
    }

    @Test
    fun `marks reminder as sent after successful notification`() = runTest {
        coEvery { reminderService.getDueReminders(any()) } returns listOf(reminder(id = 5L))
        coJustRun { notifier.send(any(), any()) }
        coJustRun { reminderService.markSent(any()) }

        scheduler.start(backgroundScope)
        runCurrent()

        coVerify { reminderService.markSent(5L) }
    }

    @Test
    fun `does not call markSent when notifier throws`() = runTest {
        coEvery { reminderService.getDueReminders(any()) } returns listOf(reminder())
        coEvery { notifier.send(any(), any()) } throws RuntimeException("network error")

        scheduler.start(backgroundScope)
        runCurrent()

        coVerify(exactly = 0) { reminderService.markSent(any()) }
    }

    // --- failure isolation ---

    @Test
    fun `skips failed reminder and continues to next`() = runTest {
        coEvery { reminderService.getDueReminders(any()) } returns listOf(
            reminder(id = 1L, text = "fails"),
            reminder(id = 2L, text = "succeeds"),
        )
        coEvery { notifier.send(any(), "fails") } throws RuntimeException("send failed")
        coJustRun { notifier.send(any(), "succeeds") }
        coJustRun { reminderService.markSent(any()) }

        scheduler.start(backgroundScope)
        runCurrent()

        coVerify(exactly = 0) { reminderService.markSent(1L) }
        coVerify(exactly = 1) { reminderService.markSent(2L) }
    }

    @Test
    fun `continues scheduler loop when getDueReminders throws`() = runTest {
        var callNum = 0
        coEvery { reminderService.getDueReminders(any()) } answers {
            if (++callNum == 1) throw RuntimeException("db error")
            emptyList()
        }

        scheduler.start(backgroundScope)
        runCurrent()                    // tick 1: throws, outer catch handles it
        advanceTimeBy(intervalMillis + 1)   // tick 2: returns empty

        assertTrue(callNum >= 2, "Expected at least 2 getDueReminders calls but got $callNum")
    }

    @Test
    fun `does not mark sent when markSent throws, continues to next reminder`() = runTest {
        coEvery { reminderService.getDueReminders(any()) } returns listOf(
            reminder(id = 1L, text = "r1"),
            reminder(id = 2L, text = "r2"),
        )
        coJustRun { notifier.send(any(), any()) }
        coEvery { reminderService.markSent(1L) } throws RuntimeException("write error")
        coJustRun { reminderService.markSent(2L) }

        scheduler.start(backgroundScope)
        runCurrent()

        coVerify { reminderService.markSent(2L) }
    }

    // --- periodic repeat ---

    @Test
    fun `repeats processing on each tick`() = runTest {
        coEvery { reminderService.getDueReminders(any()) } returns emptyList()

        scheduler.start(backgroundScope)
        runCurrent()                    // tick 1
        advanceTimeBy(intervalMillis + 1)   // tick 2

        coVerify(exactly = 2) { reminderService.getDueReminders(any()) }
    }

    // --- cancellation ---

    @Test
    fun `stops processing when job is cancelled`() = runTest {
        coEvery { reminderService.getDueReminders(any()) } returns emptyList()

        val schedulerJob = scheduler.start(backgroundScope)
        runCurrent()            // tick 1

        schedulerJob.cancel()
        advanceTimeBy(intervalMillis * 5)  // time passes but no more ticks

        coVerify(exactly = 1) { reminderService.getDueReminders(any()) }
    }

    // --- empty list ---

    @Test
    fun `does nothing when no reminders are due`() = runTest {
        coEvery { reminderService.getDueReminders(any()) } returns emptyList()

        scheduler.start(backgroundScope)
        runCurrent()

        coVerify(exactly = 0) { notifier.send(any(), any()) }
        coVerify(exactly = 0) { reminderService.markSent(any()) }
    }
}
