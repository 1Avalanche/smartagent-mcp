package com.github.mcp.telegram

data class TelegramConfig(
    val token: String,
    val baseUrl: String = "https://api.telegram.org/bot$token/",
)
