package com.github.mcp.document.repository

import com.github.mcp.document.model.Document

interface DocumentRepository {
    suspend fun save(document: Document): Document
    suspend fun findById(id: String): Document?
    suspend fun listAll(): List<Document>
    suspend fun deleteById(id: String): Boolean
}
