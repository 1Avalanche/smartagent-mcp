package com.github.mcp.tool.reminders

import com.github.mcp.reminder.model.Reminder
import com.github.mcp.reminder.model.ReminderStatus
import com.github.mcp.reminder.service.ReminderService
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolResult
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.time.Instant

class CreateReminderToolTest {

    private val reminderService = mockk<ReminderService>()
    private lateinit var tool: CreateReminderTool

    private val epochMillis = Instant.parse("2025-07-01T09:00:00Z").toEpochMilli()

    private val validInput = mapOf(
        "chat_id" to "42",
        "text" to "Buy milk",
        "execute_at_epoch_millis" to epochMillis.toString(),
    )

    @BeforeEach
    fun setUp() {
        tool = CreateReminderTool(reminderService)
    }

    private fun savedReminder(id: Long = 1L) = Reminder(
        id = id,
        chatId = 42L,
        text = "Buy milk",
        executeAt = Instant.ofEpochMilli(epochMillis),
        status = ReminderStatus.PENDING,
        createdAt = Instant.now(),
    )

    @Test
    fun `name is create_reminder`() {
        assertEquals("create_reminder", tool.name)
    }

    @Test
    fun `all three parameters are required`() {
        val required = tool.parameters.filter { it.required }.map { it.name }
        assertTrue(required.containsAll(listOf("chat_id", "text", "execute_at_epoch_millis")))
    }

    @Test
    fun `execute returns INVALID_PARAMS when chat_id missing`() = runTest {
        val result = tool.execute(ToolInput(validInput - "chat_id"))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `execute returns INVALID_PARAMS when text missing`() = runTest {
        val result = tool.execute(ToolInput(validInput - "text"))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `execute returns INVALID_PARAMS when execute_at_epoch_millis missing`() = runTest {
        val result = tool.execute(ToolInput(validInput - "execute_at_epoch_millis"))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `execute returns INVALID_PARAMS when chat_id is not a number`() = runTest {
        val result = tool.execute(ToolInput(validInput + ("chat_id" to "not_a_number")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `execute returns INVALID_PARAMS when execute_at_epoch_millis is not a number`() = runTest {
        val result = tool.execute(ToolInput(validInput + ("execute_at_epoch_millis" to "tomorrow")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `execute calls service with correct arguments`() = runTest {
        coEvery { reminderService.createReminder(any(), any(), any()) } returns savedReminder()

        tool.execute(ToolInput(validInput))

        coVerify {
            reminderService.createReminder(
                chatId = 42L,
                text = "Buy milk",
                executeAt = Instant.ofEpochMilli(epochMillis),
            )
        }
    }

    @Test
    fun `execute returns success with id text and executeAt`() = runTest {
        coEvery { reminderService.createReminder(any(), any(), any()) } returns savedReminder(id = 7L)

        val result = tool.execute(ToolInput(validInput))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val content = (result as ToolResult.Success).content
        assertTrue(content.contains("id=7"))
        assertTrue(content.contains("Buy milk"))
    }
}
