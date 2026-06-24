package com.github.mcp.tool.reminders

import com.github.mcp.reminder.service.ReminderService
import com.github.mcp.tool.base.Tool
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolParameter
import com.github.mcp.tool.base.ToolResult
import org.slf4j.LoggerFactory

class GetReminderSummaryTool(
    private val reminderService: ReminderService,
) : Tool {

    private val log = LoggerFactory.getLogger(GetReminderSummaryTool::class.java)

    override val name = "get_reminder_summary"
    override val description = "Return aggregated reminder statistics."
    override val parameters: List<ToolParameter> = emptyList()

    override suspend fun execute(input: ToolInput): ToolResult {
        log.debug("get_reminder_summary")
        val count = reminderService.getPendingReminders().size
        return ToolResult.Success("Pending reminders: $count")
    }
}
