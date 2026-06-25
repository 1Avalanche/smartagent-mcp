package com.github.mcp.reminder.service

import com.github.mcp.reminder.model.Reminder
import com.github.mcp.reminder.model.ReminderStatus
import com.github.mcp.reminder.repository.ReminderRepository
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import io.mockk.slot
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant

class ReminderServiceImplTest {

    private val repository = mockk<ReminderRepository>()
    private lateinit var service: ReminderServiceImpl

    private val now = Instant.parse("2025-06-25T12:00:00Z")

    @BeforeEach
    fun setUp() {
        service = ReminderServiceImpl(repository)
    }

    private fun savedReminder(id: Long, chatId: Long, text: String, executeAt: Instant) = Reminder(
        id = id,
        chatId = chatId,
        text = text,
        executeAt = executeAt,
        status = ReminderStatus.PENDING,
        createdAt = Instant.now(),
    )

    @Test
    fun `createReminder passes correct chatId and text to repository`() = runTest {
        val executeAt = now.plusSeconds(3600)
        val slot = slot<Reminder>()
        coEvery { repository.save(capture(slot)) } answers { slot.captured.copy(id = 1L) }

        service.createReminder(chatId = 42L, text = "Buy milk", executeAt = executeAt)

        assertEquals(42L, slot.captured.chatId)
        assertEquals("Buy milk", slot.captured.text)
        assertEquals(executeAt, slot.captured.executeAt)
    }

    @Test
    fun `createReminder sets initial status to PENDING`() = runTest {
        val slot = slot<Reminder>()
        coEvery { repository.save(capture(slot)) } answers { slot.captured.copy(id = 1L) }

        service.createReminder(1L, "text", now)

        assertEquals(ReminderStatus.PENDING, slot.captured.status)
    }

    @Test
    fun `createReminder uses zero as placeholder id before save`() = runTest {
        val slot = slot<Reminder>()
        coEvery { repository.save(capture(slot)) } answers { slot.captured.copy(id = 7L) }

        service.createReminder(1L, "text", now)

        assertEquals(0L, slot.captured.id)
    }

    @Test
    fun `createReminder returns reminder with id from repository`() = runTest {
        coEvery { repository.save(any()) } answers { firstArg<Reminder>().copy(id = 99L) }

        val result = service.createReminder(1L, "text", now)

        assertEquals(99L, result.id)
    }

    @Test
    fun `createReminder sets createdAt to approximately now`() = runTest {
        val beforeCall = Instant.now()
        val slot = slot<Reminder>()
        coEvery { repository.save(capture(slot)) } answers { slot.captured.copy(id = 1L) }

        service.createReminder(1L, "text", now)

        val afterCall = Instant.now()
        assertTrue(!slot.captured.createdAt.isBefore(beforeCall))
        assertTrue(!slot.captured.createdAt.isAfter(afterCall))
    }

    @Test
    fun `getPendingReminders delegates to repository listPending`() = runTest {
        val reminders = listOf(savedReminder(1L, 1L, "r1", now))
        coEvery { repository.listPending() } returns reminders

        val result = service.getPendingReminders()

        assertEquals(reminders, result)
        coVerify(exactly = 1) { repository.listPending() }
    }

    @Test
    fun `getDueReminders delegates to repository findDueReminders`() = runTest {
        val reminders = listOf(savedReminder(1L, 1L, "due", now))
        coEvery { repository.findDueReminders(now) } returns reminders

        val result = service.getDueReminders(now)

        assertEquals(reminders, result)
        coVerify(exactly = 1) { repository.findDueReminders(now) }
    }

    @Test
    fun `markSent delegates to repository markSent`() = runTest {
        coEvery { repository.markSent(5L) } returns Unit

        service.markSent(5L)

        coVerify(exactly = 1) { repository.markSent(5L) }
    }

    @Test
    fun `countPending delegates to repository countPending`() = runTest {
        coEvery { repository.countPending() } returns 4

        val result = service.countPending()

        assertEquals(4, result)
        coVerify(exactly = 1) { repository.countPending() }
    }

    @Test
    fun `countSent delegates to repository countSent`() = runTest {
        coEvery { repository.countSent() } returns 9

        val result = service.countSent()

        assertEquals(9, result)
        coVerify(exactly = 1) { repository.countSent() }
    }
}
