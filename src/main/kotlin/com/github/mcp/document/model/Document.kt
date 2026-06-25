package com.github.mcp.document.model

data class Document(
    val id: String,
    val url: String,
    val title: String?,
    val text: String,
    val createdAt: Long,
    val length: Int,
)
