package com.github.mcp.tool.reminders

import com.github.mcp.reminder.service.ReminderService
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolInputValidator
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import com.github.mcp.tool.base.ValidationResult
import org.slf4j.LoggerFactory
import java.time.Instant

class CreateReminderTool(
    private val reminderService: ReminderService,
) : Tool {

    private val log = LoggerFactory.getLogger(CreateReminderTool::class.java)

    override val name = "create_reminder"
    override val description = "Create a reminder to be executed later."
    override val parameters = listOf(
        ToolParameter(name = "chat_id", description = "Chat identifier for the reminder recipient"),
        ToolParameter(name = "text", description = "Reminder message text"),
        ToolParameter(name = "execute_at_epoch_millis", description = "Scheduled execution time as UTC epoch milliseconds"),
    )

    override suspend fun execute(input: ToolInput): ToolResult {
        val validation = ToolInputValidator.validate(this, input)
        if (validation is ValidationResult.Invalid) {
            return ToolResult.Error(
                "Missing required arguments: ${validation.missing.joinToString(", ")}",
                ErrorCode.INVALID_PARAMS,
            )
        }

        val chatId = input.arguments["chat_id"]!!.toLongOrNull()
            ?: return ToolResult.Error("chat_id must be a valid integer", ErrorCode.INVALID_PARAMS)

        val epochMillis = input.arguments["execute_at_epoch_millis"]!!.toLongOrNull()
            ?: return ToolResult.Error("execute_at_epoch_millis must be a valid integer", ErrorCode.INVALID_PARAMS)

        val executeAt = runCatching { Instant.ofEpochMilli(epochMillis) }.getOrElse {
            return ToolResult.Error("execute_at_epoch_millis out of range", ErrorCode.INVALID_PARAMS)
        }

        val text = input.arguments["text"]!!

        log.debug("create_reminder chatId={} executeAt={}", chatId, executeAt)

        val reminder = reminderService.createReminder(chatId, text, executeAt)
        return ToolResult.Success("Reminder created: id=${reminder.id} text=${reminder.text} execute_at=${reminder.executeAt}")
    }
}
