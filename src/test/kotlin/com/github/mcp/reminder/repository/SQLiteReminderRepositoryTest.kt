package com.github.mcp.reminder.repository

import com.github.mcp.reminder.model.Reminder
import com.github.mcp.reminder.model.ReminderStatus
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant

class SQLiteReminderRepositoryTest {

    private lateinit var repository: SQLiteReminderRepository

    private val now = Instant.parse("2025-06-25T12:00:00Z")

    @BeforeEach
    fun setUp() {
        repository = SQLiteReminderRepository(":memory:")
    }

    private fun reminder(
        chatId: Long = 1L,
        text: String = "Test reminder",
        executeAt: Instant = now.plusSeconds(3600),
        status: ReminderStatus = ReminderStatus.PENDING,
    ) = Reminder(
        id = 0L,
        chatId = chatId,
        text = text,
        executeAt = executeAt,
        status = status,
        createdAt = now,
    )

    @Test
    fun `save returns reminder with generated id`() = runTest {
        val saved = repository.save(reminder())

        assertTrue(saved.id > 0)
    }

    @Test
    fun `save assigns sequential ids`() = runTest {
        val first = repository.save(reminder(text = "first"))
        val second = repository.save(reminder(text = "second"))

        assertTrue(second.id > first.id)
    }

    @Test
    fun `save preserves all fields`() = runTest {
        val executeAt = Instant.parse("2025-07-01T09:00:00Z")
        val saved = repository.save(reminder(chatId = 42L, text = "Call mom", executeAt = executeAt))

        assertEquals(42L, saved.chatId)
        assertEquals("Call mom", saved.text)
        assertEquals(executeAt.toEpochMilli(), saved.executeAt.toEpochMilli())
        assertEquals(ReminderStatus.PENDING, saved.status)
        assertEquals(now.toEpochMilli(), saved.createdAt.toEpochMilli())
    }

    @Test
    fun `findById returns saved reminder`() = runTest {
        val saved = repository.save(reminder(text = "Find me"))

        val found = repository.findById(saved.id)

        assertNotNull(found)
        assertEquals(saved.id, found!!.id)
        assertEquals("Find me", found.text)
    }

    @Test
    fun `findById returns null for unknown id`() = runTest {
        val found = repository.findById(99999L)

        assertNull(found)
    }

    @Test
    fun `findDueReminders returns pending reminders with executeAt at or before now`() = runTest {
        repository.save(reminder(text = "past", executeAt = now.minusSeconds(1)))
        repository.save(reminder(text = "exact", executeAt = now))
        repository.save(reminder(text = "future", executeAt = now.plusSeconds(1)))

        val due = repository.findDueReminders(now)

        assertEquals(2, due.size)
        assertTrue(due.any { it.text == "past" })
        assertTrue(due.any { it.text == "exact" })
    }

    @Test
    fun `findDueReminders excludes SENT reminders`() = runTest {
        val saved = repository.save(reminder(text = "already sent", executeAt = now.minusSeconds(60)))
        repository.markSent(saved.id)
        repository.save(reminder(text = "pending due", executeAt = now.minusSeconds(30)))

        val due = repository.findDueReminders(now)

        assertEquals(1, due.size)
        assertEquals("pending due", due[0].text)
    }

    @Test
    fun `findDueReminders returns results ordered by executeAt ascending`() = runTest {
        repository.save(reminder(text = "third", executeAt = now.minusSeconds(10)))
        repository.save(reminder(text = "first", executeAt = now.minusSeconds(100)))
        repository.save(reminder(text = "second", executeAt = now.minusSeconds(50)))

        val due = repository.findDueReminders(now)

        assertEquals(listOf("first", "second", "third"), due.map { it.text })
    }

    @Test
    fun `markSent changes status to SENT`() = runTest {
        val saved = repository.save(reminder())

        repository.markSent(saved.id)

        val found = repository.findById(saved.id)
        assertEquals(ReminderStatus.SENT, found!!.status)
    }

    @Test
    fun `markSent does not affect other reminders`() = runTest {
        val target = repository.save(reminder(text = "target"))
        val other = repository.save(reminder(text = "other"))

        repository.markSent(target.id)

        val otherFound = repository.findById(other.id)
        assertEquals(ReminderStatus.PENDING, otherFound!!.status)
    }

    @Test
    fun `countPending returns zero when no reminders`() = runTest {
        assertEquals(0, repository.countPending())
    }

    @Test
    fun `countPending returns number of PENDING reminders only`() = runTest {
        val r1 = repository.save(reminder(text = "one"))
        repository.save(reminder(text = "two"))
        repository.markSent(r1.id)

        assertEquals(1, repository.countPending())
    }

    @Test
    fun `listPending returns only PENDING reminders`() = runTest {
        val sent = repository.save(reminder(text = "sent"))
        repository.save(reminder(text = "pending"))
        repository.markSent(sent.id)

        val pending = repository.listPending()

        assertEquals(1, pending.size)
        assertEquals("pending", pending[0].text)
        assertEquals(ReminderStatus.PENDING, pending[0].status)
    }

    @Test
    fun `listPending returns reminders ordered by executeAt ascending`() = runTest {
        repository.save(reminder(text = "later", executeAt = now.plusSeconds(200)))
        repository.save(reminder(text = "sooner", executeAt = now.plusSeconds(100)))

        val pending = repository.listPending()

        assertEquals("sooner", pending[0].text)
        assertEquals("later", pending[1].text)
    }

    @Test
    fun `listPending returns empty list when no pending reminders`() = runTest {
        val saved = repository.save(reminder())
        repository.markSent(saved.id)

        val pending = repository.listPending()

        assertTrue(pending.isEmpty())
    }

    @Test
    fun `countSent returns zero when no reminders`() = runTest {
        assertEquals(0, repository.countSent())
    }

    @Test
    fun `countSent returns number of SENT reminders only`() = runTest {
        val r1 = repository.save(reminder(text = "one"))
        val r2 = repository.save(reminder(text = "two"))
        repository.save(reminder(text = "three"))
        repository.markSent(r1.id)
        repository.markSent(r2.id)

        assertEquals(2, repository.countSent())
    }

    @Test
    fun `countPending and countSent sum to total reminders`() = runTest {
        val r1 = repository.save(reminder(text = "a"))
        repository.save(reminder(text = "b"))
        repository.save(reminder(text = "c"))
        repository.markSent(r1.id)

        assertEquals(2, repository.countPending())
        assertEquals(1, repository.countSent())
    }
}
