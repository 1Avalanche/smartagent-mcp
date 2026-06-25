package com.github.mcp.reminder.repository

import com.github.mcp.reminder.model.Reminder
import com.github.mcp.reminder.model.ReminderStatus
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import java.time.Instant
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.Dispatchers

class SQLiteReminderRepository(
    dbPath: String,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : ReminderRepository {

    private val log = LoggerFactory.getLogger(SQLiteReminderRepository::class.java)
    private val connection: Connection = DriverManager.getConnection("jdbc:sqlite:$dbPath")
    private val mutex = Mutex()

    init {
        createSchema()
        log.info("SQLiteReminderRepository initialized: {}", dbPath)
    }

    private fun createSchema() {
        connection.createStatement().use { stmt ->
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS reminders (
                    id         INTEGER PRIMARY KEY AUTOINCREMENT,
                    chat_id    INTEGER NOT NULL,
                    text       TEXT    NOT NULL,
                    execute_at INTEGER NOT NULL,
                    status     TEXT    NOT NULL DEFAULT 'PENDING',
                    created_at INTEGER NOT NULL
                )
                """.trimIndent(),
            )
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_reminders_status ON reminders(status)")
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_reminders_execute_at ON reminders(execute_at)")
        }
    }

    override suspend fun save(reminder: Reminder): Reminder = withContext(ioContext) {
        mutex.withLock {
            connection.prepareStatement(
                "INSERT INTO reminders (chat_id, text, execute_at, status, created_at) VALUES (?, ?, ?, ?, ?)",
            ).use { stmt ->
                stmt.setLong(1, reminder.chatId)
                stmt.setString(2, reminder.text)
                stmt.setLong(3, reminder.executeAt.toEpochMilli())
                stmt.setString(4, reminder.status.name)
                stmt.setLong(5, reminder.createdAt.toEpochMilli())
                stmt.executeUpdate()
                val generatedId = stmt.generatedKeys.getLong(1)
                log.debug("Saved reminder id={} chatId={}", generatedId, reminder.chatId)
                reminder.copy(id = generatedId)
            }
        }
    }

    override suspend fun findById(id: Long): Reminder? = withContext(ioContext) {
        mutex.withLock {
            connection.prepareStatement("SELECT * FROM reminders WHERE id = ?").use { stmt ->
                stmt.setLong(1, id)
                stmt.executeQuery().use { rs ->
                    if (rs.next()) rs.toReminder() else null
                }
            }
        }
    }

    override suspend fun findDueReminders(now: Instant): List<Reminder> = withContext(ioContext) {
        mutex.withLock {
            log.info("getDueReminders(now={})", now)
            connection.prepareStatement(
                "SELECT * FROM reminders WHERE status = 'PENDING' AND execute_at <= ? ORDER BY execute_at ASC",
            ).use { stmt ->
                stmt.setLong(1, now.toEpochMilli())
                stmt.executeQuery().use { rs ->
                    val result = rs.toReminderList()
                    log.info("getDueReminders returned {} reminders", result.size)
                    log.info("Due reminder ids={}", result.map { it.id })
                    result
                }
            }
        }
    }

    override suspend fun markSent(id: Long): Unit = withContext(ioContext) {
        mutex.withLock {
            connection.prepareStatement("UPDATE reminders SET status = 'SENT' WHERE id = ?").use { stmt ->
                stmt.setLong(1, id)
                stmt.executeUpdate()
                log.info("Marked reminder {} as SENT", id)
            }
        }
    }

    override suspend fun countPending(): Int = withContext(ioContext) {
        mutex.withLock {
            connection.prepareStatement("SELECT COUNT(*) FROM reminders WHERE status = 'PENDING'").use { stmt ->
                stmt.executeQuery().use { rs ->
                    if (rs.next()) rs.getInt(1) else 0
                }
            }
        }
    }

    override suspend fun countSent(): Int = withContext(ioContext) {
        mutex.withLock {
            connection.prepareStatement("SELECT COUNT(*) FROM reminders WHERE status = 'SENT'").use { stmt ->
                stmt.executeQuery().use { rs ->
                    if (rs.next()) rs.getInt(1) else 0
                }
            }
        }
    }

    override suspend fun listPending(): List<Reminder> = withContext(ioContext) {
        mutex.withLock {
            connection.prepareStatement(
                "SELECT * FROM reminders WHERE status = 'PENDING' ORDER BY execute_at ASC",
            ).use { stmt ->
                stmt.executeQuery().use { rs -> rs.toReminderList() }
            }
        }
    }

    private fun ResultSet.toReminder() = Reminder(
        id = getLong("id"),
        chatId = getLong("chat_id"),
        text = getString("text"),
        executeAt = Instant.ofEpochMilli(getLong("execute_at")),
        status = ReminderStatus.valueOf(getString("status")),
        createdAt = Instant.ofEpochMilli(getLong("created_at")),
    )

    private fun ResultSet.toReminderList(): List<Reminder> {
        val result = mutableListOf<Reminder>()
        while (next()) result.add(toReminder())
        return result
    }
}
