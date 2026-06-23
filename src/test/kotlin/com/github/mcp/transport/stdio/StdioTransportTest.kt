package com.github.mcp.transport.stdio

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException

class StdioTransportTest {

    private fun transport(
        input: String = "",
        output: ByteArrayOutputStream = ByteArrayOutputStream(),
    ) = Pair(StdioTransport(ByteArrayInputStream(input.toByteArray()), output), output)

    // --- readMessage ---

    @Test
    fun `readMessage returns single line`() = runTest {
        val (t, _) = transport("hello\n")
        assertEquals("hello", t.readMessage())
    }

    @Test
    fun `readMessage returns lines in order`() = runTest {
        val (t, _) = transport("first\nsecond\n")
        assertEquals("first", t.readMessage())
        assertEquals("second", t.readMessage())
    }

    @Test
    fun `readMessage throws EOFException when stream exhausted`() = runTest {
        val (t, _) = transport("")
        assertThrows<EOFException> { t.readMessage() }
    }

    @Test
    fun `readMessage handles line without trailing newline`() = runTest {
        val (t, _) = transport("no-newline")
        assertEquals("no-newline", t.readMessage())
    }

    // --- sendMessage ---

    @Test
    fun `sendMessage writes message followed by newline`() = runTest {
        val out = ByteArrayOutputStream()
        val (t, _) = transport(output = out)
        t.sendMessage("""{"jsonrpc":"2.0","id":1}""")
        val written = out.toString(Charsets.UTF_8)
        assertTrue(written.endsWith("\n"), "Expected trailing newline, got: $written")
    }

    @Test
    fun `sendMessage writes exact content`() = runTest {
        val out = ByteArrayOutputStream()
        val (t, _) = transport(output = out)
        t.sendMessage("""{"jsonrpc":"2.0","id":1,"result":"ok"}""")
        val written = out.toString(Charsets.UTF_8).trimEnd('\r', '\n')
        assertEquals("""{"jsonrpc":"2.0","id":1,"result":"ok"}""", written)
    }

    @Test
    fun `sendMessage multiple messages each on own line`() = runTest {
        val out = ByteArrayOutputStream()
        val (t, _) = transport(output = out)
        t.sendMessage("msg1")
        t.sendMessage("msg2")
        val lines = out.toString(Charsets.UTF_8).lines().filter { it.isNotEmpty() }
        assertEquals(listOf("msg1", "msg2"), lines)
    }

    // --- stdout isolation ---

    @Test
    fun `sendMessage does not write to System out directly`() = runTest {
        val capturedOut = ByteArrayOutputStream()
        val original = System.out
        System.setOut(java.io.PrintStream(capturedOut))
        try {
            val customOut = ByteArrayOutputStream()
            val (t, _) = transport(output = customOut)
            t.sendMessage("test-message")
            val systemOutContent = capturedOut.toString(Charsets.UTF_8)
            assertTrue(systemOutContent.isEmpty(), "Expected nothing written to System.out, got: $systemOutContent")
        } finally {
            System.setOut(original)
        }
    }

    // --- close ---

    @Test
    fun `close completes without error`() = runTest {
        val (t, _) = transport()
        t.close()
    }
}
