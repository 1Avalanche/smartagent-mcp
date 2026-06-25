package com.github.mcp.tool.reminders

import com.github.mcp.reminder.service.ReminderService
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import java.time.Instant

class DebugRemindersTool(
    private val reminderService: ReminderService,
) : Tool {

    override val name = "debug_reminders"
    override val description = "Diagnostic tool: current server time, reminder counts, and next 10 upcoming reminders."
    override val parameters = emptyList<ToolParameter>()

    override suspend fun execute(input: ToolInput): ToolResult {
        val now = Instant.now()
        val pendingCount = reminderService.countPending()
        val sentCount = reminderService.countSent()
        val upcoming = reminderService.getPendingReminders().take(10)

        val sb = StringBuilder()
        sb.appendLine("Current time: $now")
        sb.appendLine()
        sb.appendLine("Pending: $pendingCount")
        sb.appendLine("Sent: $sentCount")

        if (upcoming.isEmpty()) {
            sb.appendLine()
            sb.append("No upcoming reminders")
        } else {
            sb.appendLine()
            sb.appendLine("Upcoming:")
            upcoming.forEach { reminder ->
                sb.appendLine("[${reminder.id}] ${reminder.executeAt} chatId=${reminder.chatId}")
            }
        }

        return ToolResult.Success(sb.toString().trimEnd())
    }
}
