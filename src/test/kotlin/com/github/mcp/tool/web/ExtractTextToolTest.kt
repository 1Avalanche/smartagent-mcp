package com.github.mcp.tool.web

import com.github.mcp.tool.base.ErrorCode
import com.github.mcp.tool.base.ToolInput
import com.github.mcp.tool.base.ToolResult
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class ExtractTextToolTest {

    private val tool = ExtractTextTool()

    @Test
    fun `basic extraction returns correct title and visible text`() = runTest {
        val html = """
            <html><head><title>Test Title</title></head>
            <body><h1>Heading</h1><p>Hello World paragraph.</p></body></html>
        """.trimIndent()

        val result = tool.execute(ToolInput(mapOf("html" to html)))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Success).content).jsonObject
        assertEquals("Test Title", json["title"]?.jsonPrimitive?.content)
        val text = json["text"]?.jsonPrimitive?.content ?: ""
        assertTrue(text.contains("Heading"))
        assertTrue(text.contains("Hello World paragraph"))
        assertEquals(text.length, json["length"]?.jsonPrimitive?.int)
    }

    @Test
    fun `script and style content excluded from output`() = runTest {
        val html = """
            <html><head>
            <style>.foo { color: red; font-size: 16px; }</style>
            <script>alert('xss'); var x = 1;</script>
            </head>
            <body><p>Real content here</p></body></html>
        """.trimIndent()

        val result = tool.execute(ToolInput(mapOf("html" to html)))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val text = Json.parseToJsonElement((result as ToolResult.Success).content)
            .jsonObject["text"]?.jsonPrimitive?.content ?: ""
        assertFalse(text.contains("color: red"))
        assertFalse(text.contains("alert"))
        assertFalse(text.contains("font-size"))
        assertTrue(text.contains("Real content here"))
    }

    @Test
    fun `malformed html with unclosed tags does not fail`() = runTest {
        val html = "<div><p>Unclosed <b>tags <span>nested everywhere"

        val result = tool.execute(ToolInput(mapOf("html" to html)))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val text = Json.parseToJsonElement((result as ToolResult.Success).content)
            .jsonObject["text"]?.jsonPrimitive?.content ?: ""
        assertTrue(text.isNotBlank())
        assertTrue(text.contains("Unclosed"))
    }

    @Test
    fun `large html document truncated to MAX_TEXT_LENGTH`() = runTest {
        val largeBody = "<p>" + "word ".repeat(30_000) + "</p>"
        val html = "<html><body>$largeBody</body></html>"

        val result = tool.execute(ToolInput(mapOf("html" to html)))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Success).content).jsonObject
        val text = json["text"]?.jsonPrimitive?.content ?: ""
        assertTrue(text.length <= ExtractTextTool.MAX_TEXT_LENGTH)
        assertEquals(text.length, json["length"]?.jsonPrimitive?.int)
    }

    @Test
    fun `empty html string returns error`() = runTest {
        val result = tool.execute(ToolInput(mapOf("html" to "")))

        assertInstanceOf(ToolResult.Error::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Error).message).jsonObject
        assertTrue(json.containsKey("error"))
        assertEquals(ErrorCode.INVALID_PARAMS, result.code)
    }

    @Test
    fun `missing html argument returns INVALID_PARAMS error`() = runTest {
        val result = tool.execute(ToolInput(emptyMap()))

        assertInstanceOf(ToolResult.Error::class.java, result)
        assertEquals(ErrorCode.INVALID_PARAMS, (result as ToolResult.Error).code)
    }

    @Test
    fun `html without title returns null title in json`() = runTest {
        val html = "<html><body><p>Content without title tag</p></body></html>"

        val result = tool.execute(ToolInput(mapOf("html" to html)))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val json = Json.parseToJsonElement((result as ToolResult.Success).content).jsonObject
        assertEquals(JsonNull, json["title"])
        assertTrue(json["text"]?.jsonPrimitive?.content?.contains("Content without title tag") == true)
    }

    @Test
    fun `nav and footer content excluded`() = runTest {
        val html = """
            <html><body>
            <nav>Home About Contact</nav>
            <p>Main article content</p>
            <footer>Copyright 2024</footer>
            </body></html>
        """.trimIndent()

        val result = tool.execute(ToolInput(mapOf("html" to html)))

        assertInstanceOf(ToolResult.Success::class.java, result)
        val text = Json.parseToJsonElement((result as ToolResult.Success).content)
            .jsonObject["text"]?.jsonPrimitive?.content ?: ""
        assertFalse(text.contains("Copyright 2024"))
        assertFalse(text.contains("Home About Contact"))
        assertTrue(text.contains("Main article content"))
    }
}
