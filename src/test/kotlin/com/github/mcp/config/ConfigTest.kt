package com.github.mcp.config

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ConfigTest {

    @Test
    fun `GitHubConfig holds token and default baseUrl`() {
        val config = GitHubConfig(token = "ghp_test123")
        assertEquals("ghp_test123", config.token)
        assertEquals("https://api.github.com", config.baseUrl)
    }

    @Test
    fun `GitHubConfig accepts custom baseUrl`() {
        val config = GitHubConfig(token = "t", baseUrl = "https://github.example.com")
        assertEquals("https://github.example.com", config.baseUrl)
    }

    @Test
    fun `ServerConfig defaults to STDIO and port 8080`() {
        val config = ServerConfig()
        assertEquals(TransportMode.STDIO, config.transportMode)
        assertEquals(8080, config.port)
    }

    @Test
    fun `ServerConfig accepts HTTP mode`() {
        val config = ServerConfig(transportMode = TransportMode.HTTP, port = 9090)
        assertEquals(TransportMode.HTTP, config.transportMode)
        assertEquals(9090, config.port)
    }

    @Test
    fun `ServerConfig accepts HYBRID mode`() {
        val config = ServerConfig(transportMode = TransportMode.HYBRID)
        assertEquals(TransportMode.HYBRID, config.transportMode)
    }
}
