package com.github.mcp.transport.base

interface Transport {
    suspend fun readMessage(): String
    suspend fun sendMessage(message: String)
    suspend fun close()
}
