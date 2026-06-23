package com.github.mcp.github.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Owner(
    val login: String,
    val id: Long,
    @SerialName("avatar_url") val avatarUrl: String,
    val type: String,
)
