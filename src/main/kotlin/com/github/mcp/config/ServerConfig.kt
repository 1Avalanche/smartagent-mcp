package com.github.mcp.config

data class ServerConfig(
    val transportMode: TransportMode = TransportMode.STDIO,
    val port: Int = 8080,
)

enum class TransportMode { STDIO, HTTP, HYBRID }
