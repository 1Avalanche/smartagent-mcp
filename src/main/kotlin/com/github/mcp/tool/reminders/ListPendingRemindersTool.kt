package com.github.mcp.tool.reminders

import com.github.mcp.reminder.service.ReminderService
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import org.slf4j.LoggerFactory

class ListPendingRemindersTool(
    private val reminderService: ReminderService,
) : Tool {

    private val log = LoggerFactory.getLogger(ListPendingRemindersTool::class.java)

    override val name = "list_pending_reminders"
    override val description = "List all pending reminders."
    override val parameters: List<ToolParameter> = emptyList()

    override suspend fun execute(input: ToolInput): ToolResult {
        log.debug("list_pending_reminders")
        val reminders = reminderService.getPendingReminders()
        if (reminders.isEmpty()) {
            return ToolResult.Success("No pending reminders.")
        }
        val content = reminders.joinToString("\n") { "[${it.id}] ${it.executeAt} - ${it.text}" }
        return ToolResult.Success(content)
    }
}
