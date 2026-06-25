package com.github.mcp.reminder.scheduler

import com.github.mcp.reminder.notifier.ReminderNotifier
import com.github.mcp.reminder.service.ReminderService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.slf4j.LoggerFactory
import java.time.Instant

class ReminderScheduler(
    private val reminderService: ReminderService,
    private val notifier: ReminderNotifier,
    private val intervalMillis: Long = 60_000L,
) {

    private val log = LoggerFactory.getLogger(ReminderScheduler::class.java)

    fun start(scope: CoroutineScope): Job = scope.launch {
        log.info("ReminderScheduler started. intervalMillis={}", intervalMillis)
        while (isActive) {
            try {
                processDueReminders()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("Error during scheduler tick", e)
            }
            delay(intervalMillis)
        }
        log.info("ReminderScheduler stopped")
    }

    private suspend fun processDueReminders() {
        val now = Instant.now()
        log.info("ReminderScheduler tick")
        log.info("Searching due reminders. nowEpochMillis={} nowInstant={}", now.toEpochMilli(), now)
        val due = reminderService.getDueReminders(now)
        log.info("Found {} due reminders", due.size)
        if (due.isEmpty()) return

        for (reminder in due) {
            log.info(
                "Executing reminder id={} chatId={} executeAt={} text={}",
                reminder.id,
                reminder.chatId,
                reminder.executeAt,
                reminder.text,
            )
            try {
                notifier.send(reminder.chatId, reminder.text)
                reminderService.markSent(reminder.id)
                log.info("Reminder {} marked as SENT", reminder.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.error("Failed to process reminder id={}", reminder.id, e)
            }
        }
    }
}
