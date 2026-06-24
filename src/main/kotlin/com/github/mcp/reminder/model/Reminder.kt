package com.github.mcp.reminder.model

import java.time.Instant

enum class ReminderStatus { PENDING, SENT }

data class Reminder(
    val id: Long,
    val chatId: Long,
    val text: String,
    val executeAt: Instant,
    val status: ReminderStatus,
    val createdAt: Instant,
)
