package com.github.mcp.transport.stdio

import com.github.mcp.transport.base.Transport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.io.OutputStreamWriter
import java.io.PrintWriter

class StdioTransport(
    input: InputStream = System.`in`,
    output: OutputStream = System.out,
) : Transport {

    private val log = LoggerFactory.getLogger(StdioTransport::class.java)
    private val reader = input.bufferedReader(Charsets.UTF_8)
    private val writer = PrintWriter(OutputStreamWriter(output, Charsets.UTF_8), true)

    override suspend fun readMessage(): String = withContext(Dispatchers.IO) {
        reader.readLine() ?: throw EOFException("stdin closed")
    }

    override suspend fun sendMessage(message: String) = withContext(Dispatchers.IO) {
        writer.println(message)
    }

    override suspend fun close() {
        log.info("StdioTransport closed")
    }
}
