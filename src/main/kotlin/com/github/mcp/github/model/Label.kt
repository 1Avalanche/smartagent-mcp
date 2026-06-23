package com.github.mcp.github.model

import kotlinx.serialization.Serializable

@Serializable
data class Label(
    val id: Long,
    val name: String,
    val color: String,
    val description: String? = null,
)
