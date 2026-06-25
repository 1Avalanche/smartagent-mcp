package com.github.mcp.tool.reminders

import com.github.mcp.reminder.service.ReminderService
import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolInputValidator
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import com.github.mcp.tool.base.ValidationResult

class DebugReminderTool(
    private val reminderService: ReminderService,
) : Tool {

    override val name = "debug_reminder"
    override val description = "Return full internal state of a single reminder for debugging. Read-only."
    override val parameters = listOf(
        ToolParameter(name = "id", description = "Reminder id to inspect"),
    )

    override suspend fun execute(input: ToolInput): ToolResult {
        val validation = ToolInputValidator.validate(this, input)
        if (validation is ValidationResult.Invalid) {
            return ToolResult.Error(
                "Missing required arguments: ${validation.missing.joinToString(", ")}",
                ErrorCode.INVALID_PARAMS,
            )
        }

        val id = input.arguments["id"]!!.toLongOrNull()
            ?: return ToolResult.Error("id must be a valid integer", ErrorCode.INVALID_PARAMS)

        val reminder = reminderService.findById(id)
            ?: return ToolResult.Error("Reminder not found: id=$id", ErrorCode.NOT_FOUND)

        val content = buildString {
            appendLine("Reminder Debug Info")
            appendLine("-------------------")
            appendLine("id: ${reminder.id}")
            appendLine("chatId: ${reminder.chatId}")
            appendLine("text: \"${reminder.text}\"")
            appendLine("status: ${reminder.status}")
            appendLine("executeAtEpochMillis: ${reminder.executeAt.toEpochMilli()}")
            appendLine("executeAt: ${reminder.executeAt}")
            append("createdAt: ${reminder.createdAt}")
        }

        return ToolResult.Success(content)
    }
}
