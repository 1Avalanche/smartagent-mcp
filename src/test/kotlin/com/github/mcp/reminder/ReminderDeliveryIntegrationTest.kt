package com.github.mcp.reminder

import com.github.mcp.reminder.model.ReminderStatus
import com.github.mcp.reminder.notifier.ReminderNotifier
import com.github.mcp.reminder.repository.SQLiteReminderRepository
import com.github.mcp.reminder.scheduler.ReminderScheduler
import com.github.mcp.reminder.service.ReminderServiceImpl
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList

class ReminderDeliveryIntegrationTest {

    @Test
    fun `scheduler delivers due reminder and marks it SENT`() = runBlocking {
        val repository = SQLiteReminderRepository(":memory:")
        val service = ReminderServiceImpl(repository)

        val delivered = CopyOnWriteArrayList<Pair<Long, String>>()
        val testNotifier = object : ReminderNotifier {
            override suspend fun send(chatId: Long, text: String) {
                delivered.add(chatId to text)
            }
        }

        val reminder = service.createReminder(
            chatId = 12345L,
            text = "integration test reminder",
            executeAt = Instant.now().minusSeconds(5),
        )

        val job = ReminderScheduler(service, testNotifier, intervalMillis = 50L).start(this)
        delay(300L)
        job.cancelAndJoin()

        assertEquals(1, delivered.size)
        assertEquals(12345L, delivered[0].first)
        assertEquals("integration test reminder", delivered[0].second)

        val updated = repository.findById(reminder.id)
        assertNotNull(updated)
        assertEquals(ReminderStatus.SENT, updated!!.status)
    }

    @Test
    fun `scheduler does not redeliver SENT reminder`() = runBlocking {
        val repository = SQLiteReminderRepository(":memory:")
        val service = ReminderServiceImpl(repository)

        val delivered = CopyOnWriteArrayList<Pair<Long, String>>()
        val testNotifier = object : ReminderNotifier {
            override suspend fun send(chatId: Long, text: String) {
                delivered.add(chatId to text)
            }
        }

        service.createReminder(
            chatId = 99L,
            text = "once only",
            executeAt = Instant.now().minusSeconds(5),
        )

        val job = ReminderScheduler(service, testNotifier, intervalMillis = 50L).start(this)
        delay(300L)
        job.cancelAndJoin()

        assertEquals(1, delivered.size, "Expected exactly 1 delivery but got ${delivered.size}")
    }

    @Test
    fun `scheduler skips future reminder and delivers past one`() = runBlocking {
        val repository = SQLiteReminderRepository(":memory:")
        val service = ReminderServiceImpl(repository)

        val delivered = CopyOnWriteArrayList<Pair<Long, String>>()
        val testNotifier = object : ReminderNotifier {
            override suspend fun send(chatId: Long, text: String) {
                delivered.add(chatId to text)
            }
        }

        service.createReminder(chatId = 1L, text = "past", executeAt = Instant.now().minusSeconds(5))
        service.createReminder(chatId = 2L, text = "future", executeAt = Instant.now().plusSeconds(3600))

        val job = ReminderScheduler(service, testNotifier, intervalMillis = 50L).start(this)
        delay(300L)
        job.cancelAndJoin()

        assertEquals(1, delivered.size)
        assertEquals("past", delivered[0].second)
    }

    @Test
    fun `failed notifier leaves reminder PENDING for retry`() = runBlocking {
        val repository = SQLiteReminderRepository(":memory:")
        val service = ReminderServiceImpl(repository)

        val failingNotifier = object : ReminderNotifier {
            override suspend fun send(chatId: Long, text: String) {
                throw RuntimeException("network failure")
            }
        }

        val reminder = service.createReminder(
            chatId = 7L,
            text = "will fail",
            executeAt = Instant.now().minusSeconds(5),
        )

        val job = ReminderScheduler(service, failingNotifier, intervalMillis = 50L).start(this)
        delay(300L)
        job.cancelAndJoin()

        val updated = repository.findById(reminder.id)
        assertNotNull(updated)
        assertEquals(ReminderStatus.PENDING, updated!!.status)
    }
}
