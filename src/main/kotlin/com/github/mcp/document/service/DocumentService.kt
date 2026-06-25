package com.github.mcp.document.service

import com.github.mcp.document.model.Document

interface DocumentService {
    suspend fun saveDocument(url: String, title: String?, text: String): Document
    suspend fun findById(id: String): Document?
    suspend fun listDocuments(): List<Document>
    suspend fun deleteDocument(id: String): Boolean
}
