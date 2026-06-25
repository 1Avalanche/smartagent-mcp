package com.github.mcp.document.repository

import com.github.mcp.document.model.Document
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.sql.Connection
import java.sql.DriverManager
import java.sql.ResultSet
import kotlin.coroutines.CoroutineContext

class SQLiteDocumentRepository(
    dbPath: String,
    private val ioContext: CoroutineContext = Dispatchers.IO,
) : DocumentRepository {

    private val log = LoggerFactory.getLogger(SQLiteDocumentRepository::class.java)
    private val connection: Connection = DriverManager.getConnection("jdbc:sqlite:$dbPath")
    private val mutex = Mutex()

    init {
        createSchema()
        log.info("SQLiteDocumentRepository initialized: {}", dbPath)
    }

    private fun createSchema() {
        connection.createStatement().use { stmt ->
            stmt.execute(
                """
                CREATE TABLE IF NOT EXISTS documents (
                    id         TEXT    PRIMARY KEY,
                    url        TEXT    NOT NULL,
                    title      TEXT,
                    text       TEXT    NOT NULL,
                    created_at INTEGER NOT NULL,
                    length     INTEGER NOT NULL
                )
                """.trimIndent()
            )
            stmt.execute("CREATE INDEX IF NOT EXISTS idx_documents_url ON documents(url)")
        }
    }

    override suspend fun save(document: Document): Document = withContext(ioContext) {
        mutex.withLock {
            connection.prepareStatement(
                "INSERT INTO documents (id, url, title, text, created_at, length) VALUES (?, ?, ?, ?, ?, ?)"
            ).use { stmt ->
                stmt.setString(1, document.id)
                stmt.setString(2, document.url)
                stmt.setString(3, document.title)
                stmt.setString(4, document.text)
                stmt.setLong(5, document.createdAt)
                stmt.setInt(6, document.length)
                stmt.executeUpdate()
                log.debug("Saved document id={} url={} length={}", document.id, document.url, document.length)
            }
            document
        }
    }

    override suspend fun findById(id: String): Document? = withContext(ioContext) {
        mutex.withLock {
            connection.prepareStatement("SELECT * FROM documents WHERE id = ?").use { stmt ->
                stmt.setString(1, id)
                stmt.executeQuery().use { rs ->
                    if (rs.next()) rs.toDocument() else null
                }
            }
        }
    }

    override suspend fun deleteById(id: String): Boolean = withContext(ioContext) {
        mutex.withLock {
            connection.prepareStatement("DELETE FROM documents WHERE id = ?").use { stmt ->
                stmt.setString(1, id)
                val affected = stmt.executeUpdate()
                log.debug("Deleted document id={} affected={}", id, affected)
                affected > 0
            }
        }
    }

    override suspend fun listAll(): List<Document> = withContext(ioContext) {
        mutex.withLock {
            connection.prepareStatement(
                "SELECT * FROM documents ORDER BY created_at DESC"
            ).use { stmt ->
                stmt.executeQuery().use { rs ->
                    val result = mutableListOf<Document>()
                    while (rs.next()) result.add(rs.toDocument())
                    result
                }
            }
        }
    }

    private fun ResultSet.toDocument() = Document(
        id = getString("id"),
        url = getString("url"),
        title = getString("title"),
        text = getString("text"),
        createdAt = getLong("created_at"),
        length = getInt("length"),
    )
}
