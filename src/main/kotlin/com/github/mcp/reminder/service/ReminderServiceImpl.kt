package com.github.mcp.reminder.service

import com.github.mcp.reminder.model.Reminder
import com.github.mcp.reminder.model.ReminderStatus
import com.github.mcp.reminder.repository.ReminderRepository
import org.slf4j.LoggerFactory
import java.time.Instant

class ReminderServiceImpl(
    private val repository: ReminderRepository,
) : ReminderService {

    private val log = LoggerFactory.getLogger(ReminderServiceImpl::class.java)

    override suspend fun createReminder(chatId: Long, text: String, executeAt: Instant): Reminder {
        val now = Instant.now()
        val reminder = Reminder(
            id = 0L,
            chatId = chatId,
            text = text,
            executeAt = executeAt,
            status = ReminderStatus.PENDING,
            createdAt = now,
        )
        return repository.save(reminder).also {
            log.debug("Created reminder id={} chatId={} executeAt={}", it.id, chatId, executeAt)
        }
    }

    override suspend fun findById(id: Long): Reminder? = repository.findById(id)

    override suspend fun getPendingReminders(): List<Reminder> = repository.listPending()

    override suspend fun getDueReminders(now: Instant): List<Reminder> = repository.findDueReminders(now)

    override suspend fun markSent(id: Long) {
        repository.markSent(id)
        log.debug("Marked reminder {} as sent", id)
    }

    override suspend fun countPending(): Int = repository.countPending()

    override suspend fun countSent(): Int = repository.countSent()
}
