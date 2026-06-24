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

class GetReminderSummaryToolTest {

    private val reminderService = mockk<ReminderService>()
    private lateinit var tool: GetReminderSummaryTool

    @BeforeEach
    fun setUp() {
        tool = GetReminderSummaryTool(reminderService)
    }

    private fun reminder(id: Long) = Reminder(
        id = id,
        chatId = 1L,
        text = "reminder $id",
        executeAt = Instant.now().plusSeconds(3600),
        status = ReminderStatus.PENDING,
        createdAt = Instant.now(),
    )

    @Test
    fun `name is get_reminder_summary`() {
        assertEquals("get_reminder_summary", tool.name)
    }

    @Test
    fun `has no parameters`() {
        assertTrue(tool.parameters.isEmpty())
    }

    @Test
    fun `execute returns zero count when no pending reminders`() = runTest {
        coEvery { reminderService.getPendingReminders() } returns emptyList()

        val result = tool.execute(ToolInput())

        assertInstanceOf(ToolResult.Success::class.java, result)
        assertEquals("Pending reminders: 0", (result as ToolResult.Success).content)
    }

    @Test
    fun `execute returns correct count for single reminder`() = runTest {
        coEvery { reminderService.getPendingReminders() } returns listOf(reminder(1L))

        val result = tool.execute(ToolInput())

        assertInstanceOf(ToolResult.Success::class.java, result)
        assertEquals("Pending reminders: 1", (result as ToolResult.Success).content)
    }

    @Test
    fun `execute returns correct count for multiple reminders`() = runTest {
        coEvery { reminderService.getPendingReminders() } returns listOf(
            reminder(1L), reminder(2L), reminder(3L),
        )

        val result = tool.execute(ToolInput())

        assertInstanceOf(ToolResult.Success::class.java, result)
        assertEquals("Pending reminders: 3", (result as ToolResult.Success).content)
    }
}
