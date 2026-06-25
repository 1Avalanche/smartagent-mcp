package com.github.mcp.document.service

import com.github.mcp.document.model.Document
import com.github.mcp.document.repository.DocumentRepository
import org.slf4j.LoggerFactory
import java.time.Instant
import java.util.UUID

class DocumentServiceImpl(
    private val repository: DocumentRepository,
) : DocumentService {

    private val log = LoggerFactory.getLogger(DocumentServiceImpl::class.java)

    override suspend fun saveDocument(url: String, title: String?, text: String): Document {
        val document = Document(
            id = UUID.randomUUID().toString(),
            url = url,
            title = title,
            text = text,
            createdAt = Instant.now().toEpochMilli(),
            length = text.length,
        )
        return repository.save(document).also {
            log.debug("Saved document id={} url={} length={}", it.id, url, it.length)
        }
    }

    override suspend fun findById(id: String): Document? = repository.findById(id)

    override suspend fun listDocuments(): List<Document> = repository.listAll()

    override suspend fun deleteDocument(id: String): Boolean = repository.deleteById(id)
}
