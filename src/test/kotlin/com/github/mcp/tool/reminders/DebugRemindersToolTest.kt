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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant

class DebugRemindersToolTest {

    private val reminderService = mockk<ReminderService>()
    private lateinit var tool: DebugRemindersTool

    @BeforeEach
    fun setUp() {
        tool = DebugRemindersTool(reminderService)
    }

    private fun reminder(
        id: Long,
        chatId: Long = 123L,
        text: String = "reminder $id",
        executeAt: Instant = Instant.parse("2026-07-01T10:00:00Z"),
    ) = Reminder(
        id = id,
        chatId = chatId,
        text = text,
        executeAt = executeAt,
        status = ReminderStatus.PENDING,
        createdAt = Instant.now(),
    )

    @Test
    fun `returns zero counts and no upcoming when no reminders exist`() = runTest {
        coEvery { reminderService.countPending() } returns 0
        coEvery { reminderService.countSent() } returns 0
        coEvery { reminderService.getPendingReminders() } returns emptyList()

        val result = tool.execute(ToolInput(emptyMap()))

        assertTrue(result is ToolResult.Success)
        val content = (result as ToolResult.Success).content
        assertTrue(content.contains("Pending: 0"))
        assertTrue(content.contains("Sent: 0"))
        assertTrue(content.contains("No upcoming reminders"))
    }

    @Test
    fun `returns correct pending and sent counts`() = runTest {
        coEvery { reminderService.countPending() } returns 3
        coEvery { reminderService.countSent() } returns 7
        coEvery { reminderService.getPendingReminders() } returns emptyList()

        val result = tool.execute(ToolInput(emptyMap()))

        assertTrue(result is ToolResult.Success)
        val content = (result as ToolResult.Success).content
        assertTrue(content.contains("Pending: 3"))
        assertTrue(content.contains("Sent: 7"))
    }

    @Test
    fun `lists upcoming reminders with id and chatId`() = runTest {
        val r1 = reminder(id = 12L, chatId = 555L, executeAt = Instant.parse("2026-07-01T10:00:00Z"))
        val r2 = reminder(id = 13L, chatId = 555L, executeAt = Instant.parse("2026-07-01T11:00:00Z"))
        coEvery { reminderService.countPending() } returns 2
        coEvery { reminderService.countSent() } returns 0
        coEvery { reminderService.getPendingReminders() } returns listOf(r1, r2)

        val result = tool.execute(ToolInput(emptyMap()))

        assertTrue(result is ToolResult.Success)
        val content = (result as ToolResult.Success).content
        assertTrue(content.contains("[12]"))
        assertTrue(content.contains("[13]"))
        assertTrue(content.contains("chatId=555"))
        assertTrue(content.contains("Upcoming:"))
    }

    @Test
    fun `limits upcoming list to 10 reminders`() = runTest {
        val reminders = (1L..15L).map { reminder(id = it) }
        coEvery { reminderService.countPending() } returns 15
        coEvery { reminderService.countSent() } returns 0
        coEvery { reminderService.getPendingReminders() } returns reminders

        val result = tool.execute(ToolInput(emptyMap()))

        assertTrue(result is ToolResult.Success)
        val content = (result as ToolResult.Success).content
        val lineCount = content.lines().count { it.trimStart().startsWith("[") }
        assertEquals(10, lineCount)
    }

    @Test
    fun `includes current time line`() = runTest {
        coEvery { reminderService.countPending() } returns 0
        coEvery { reminderService.countSent() } returns 0
        coEvery { reminderService.getPendingReminders() } returns emptyList()

        val result = tool.execute(ToolInput(emptyMap()))

        assertTrue(result is ToolResult.Success)
        val content = (result as ToolResult.Success).content
        assertTrue(content.startsWith("Current time:"))
    }

    @Test
    fun `tool name is debug_reminders`() {
        assertEquals("debug_reminders", tool.name)
    }

    @Test
    fun `tool has no parameters`() {
        assertTrue(tool.parameters.isEmpty())
    }
}
