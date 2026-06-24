package com.github.mcp.tool.reminders

import com.github.mcp.reminder.model.Reminder
import com.github.mcp.reminder.model.ReminderStatus
import com.github.mcp.reminder.service.ReminderService
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolResult
import io.mockk.coEvery
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant

class ListPendingRemindersToolTest {

    private val reminderService = mockk<ReminderService>()
    private lateinit var tool: ListPendingRemindersTool

    @BeforeEach
    fun setUp() {
        tool = ListPendingRemindersTool(reminderService)
    }

    private fun reminder(id: Long, text: String, executeAt: Instant) = Reminder(
        id = id,
        chatId = 1L,
        text = text,
        executeAt = executeAt,
        status = ReminderStatus.PENDING,
        createdAt = Instant.now(),
    )

    @Test
    fun `name is list_pending_reminders`() {
        assertEquals("list_pending_reminders", tool.name)
    }

    @Test
    fun `has no parameters`() {
        assertTrue(tool.parameters.isEmpty())
    }

    @Test
    fun `execute returns no pending reminders message when list is empty`() = runTest {
        coEvery { reminderService.getPendingReminders() } returns emptyList()

        val result = tool.execute(ToolInput())

        assertInstanceOf(ToolResult.Success::class.java, result)
        assertEquals("No pending reminders.", (result as ToolResult.Success).content)
    }

    @Test
    fun `execute returns one line per reminder`() = runTest {
        coEvery { reminderService.getPendingReminders() } returns listOf(
            reminder(1L, "Call mom", Instant.parse("2025-06-25T12:00:00Z")),
            reminder(2L, "Pay bills", Instant.parse("2025-06-26T09:00:00Z")),
        )

        val result = tool.execute(ToolInput())

        assertInstanceOf(ToolResult.Success::class.java, result)
        val lines = (result as ToolResult.Success).content.lines()
        assertEquals(2, lines.size)
    }

    @Test
    fun `execute formats line as id executeAt and text`() = runTest {
        val executeAt = Instant.parse("2025-06-25T12:00:00Z")
        coEvery { reminderService.getPendingReminders() } returns listOf(
            reminder(id = 5L, text = "Call mom", executeAt = executeAt),
        )

        val result = tool.execute(ToolInput())

        val content = (result as ToolResult.Success).content
        assertTrue(content.contains("[5]"))
        assertTrue(content.contains("Call mom"))
        assertTrue(content.contains(executeAt.toString()))
    }

    @Test
    fun `execute includes all reminders in output`() = runTest {
        coEvery { reminderService.getPendingReminders() } returns listOf(
            reminder(1L, "First task", Instant.parse("2025-06-25T08:00:00Z")),
            reminder(2L, "Second task", Instant.parse("2025-06-25T10:00:00Z")),
            reminder(3L, "Third task", Instant.parse("2025-06-25T14:00:00Z")),
        )

        val result = tool.execute(ToolInput())

        val content = (result as ToolResult.Success).content
        assertTrue(content.contains("[1]"))
        assertTrue(content.contains("First task"))
        assertTrue(content.contains("[2]"))
        assertTrue(content.contains("Second task"))
        assertTrue(content.contains("[3]"))
        assertTrue(content.contains("Third task"))
    }
}
