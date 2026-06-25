package com.github.mcp.tool.reminders

import com.github.mcp.reminder.model.Reminder
import com.github.mcp.reminder.model.ReminderStatus
import com.github.mcp.reminder.service.ReminderService
import com.github.mcp.tool.base.ErrorCode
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

class DebugReminderToolTest {

    private val reminderService = mockk<ReminderService>()
    private lateinit var tool: DebugReminderTool

    private val executeAt = Instant.parse("2026-06-25T09:44:00Z")
    private val createdAt = Instant.parse("2026-06-25T09:30:00Z")

    @BeforeEach
    fun setUp() {
        tool = DebugReminderTool(reminderService)
    }

    private fun reminder(
        id: Long = 12L,
        chatId: Long = 123456789L,
        text: String = "попить чай",
        status: ReminderStatus = ReminderStatus.PENDING,
    ) = Reminder(
        id = id,
        chatId = chatId,
        text = text,
        executeAt = executeAt,
        status = status,
        createdAt = createdAt,
    )

    @Test
    fun `returns INVALID_PARAMS when id is missing`() = runTest {
        val result = tool.execute(ToolInput(emptyMap()))

        assertTrue(result is ToolResult.Error)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `returns INVALID_PARAMS when id is not a number`() = runTest {
        val result = tool.execute(ToolInput(mapOf("id" to "abc")))

        assertTrue(result is ToolResult.Error)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `returns NOT_FOUND when reminder does not exist`() = runTest {
        coEvery { reminderService.findById(99L) } returns null

        val result = tool.execute(ToolInput(mapOf("id" to "99")))

        assertTrue(result is ToolResult.Error)
        assertEquals(ErrorCode.NOT_FOUND, (result as ToolResult.Error).code)
    }

    @Test
    fun `returns reminder fields for PENDING reminder`() = runTest {
        coEvery { reminderService.findById(12L) } returns reminder()

        val result = tool.execute(ToolInput(mapOf("id" to "12")))

        assertTrue(result is ToolResult.Success)
        val content = (result as ToolResult.Success).content
        assertTrue(content.contains("id: 12"))
        assertTrue(content.contains("chatId: 123456789"))
        assertTrue(content.contains("status: PENDING"))
        assertTrue(content.contains("executeAt: 2026-06-25T09:44:00Z"))
        assertTrue(content.contains("createdAt: 2026-06-25T09:30:00Z"))
        assertTrue(content.contains("executeAtEpochMillis: ${executeAt.toEpochMilli()}"))
    }

    @Test
    fun `returns reminder fields for SENT reminder`() = runTest {
        coEvery { reminderService.findById(5L) } returns reminder(id = 5L, status = ReminderStatus.SENT)

        val result = tool.execute(ToolInput(mapOf("id" to "5")))

        assertTrue(result is ToolResult.Success)
        assertTrue((result as ToolResult.Success).content.contains("status: SENT"))
    }

    @Test
    fun `output includes text with quotes`() = runTest {
        coEvery { reminderService.findById(12L) } returns reminder(text = "попить чай")

        val result = tool.execute(ToolInput(mapOf("id" to "12")))

        assertTrue(result is ToolResult.Success)
        assertTrue((result as ToolResult.Success).content.contains("\"попить чай\""))
    }

    @Test
    fun `output header is present`() = runTest {
        coEvery { reminderService.findById(1L) } returns reminder(id = 1L)

        val result = tool.execute(ToolInput(mapOf("id" to "1")))

        assertTrue(result is ToolResult.Success)
        val content = (result as ToolResult.Success).content
        assertTrue(content.contains("Reminder Debug Info"))
        assertTrue(content.contains("-------------------"))
    }

    @Test
    fun `tool name is debug_reminder`() {
        assertEquals("debug_reminder", tool.name)
    }

    @Test
    fun `tool has exactly one required parameter named id`() {
        assertEquals(1, tool.parameters.size)
        assertEquals("id", tool.parameters[0].name)
        assertTrue(tool.parameters[0].required)
    }
}
