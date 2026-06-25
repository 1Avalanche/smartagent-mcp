package com.github.mcp.reminder.repository

import com.github.mcp.reminder.model.Reminder
import java.time.Instant

interface ReminderRepository {
    suspend fun save(reminder: Reminder): Reminder
    suspend fun findById(id: Long): Reminder?
    suspend fun findDueReminders(now: Instant): List<Reminder>
    suspend fun markSent(id: Long)
    suspend fun countPending(): Int
    suspend fun countSent(): Int
    suspend fun listPending(): List<Reminder>
}
