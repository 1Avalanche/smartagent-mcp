package com.github.mcp.telegram

import io.ktor.client.HttpClient
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import org.slf4j.LoggerFactory

class TelegramClient(
    private val config: TelegramConfig,
    private val httpClient: HttpClient,
) {

    private val log = LoggerFactory.getLogger(TelegramClient::class.java)

    suspend fun sendMessage(chatId: Long, text: String) {
        val url = "${config.baseUrl}sendMessage"
        log.info("Telegram sendMessage request. chatId={}", chatId)

        try {
            val response = httpClient.post(url) {
                contentType(ContentType.Application.Json)
                setBody(buildBody(chatId, text))
            }
            val body = response.bodyAsText()
            if (!response.status.isSuccess()) {
                log.error("Telegram sendMessage failed. code={} body={}", response.status.value, body)
                throw TelegramApiException("Telegram API returned ${response.status.value}: $body")
            }
            log.info("Telegram sendMessage success. code={} body={}", response.status.value, body)
        } catch (e: CancellationException) {
            throw e
        } catch (e: TelegramApiException) {
            throw e
        } catch (e: Exception) {
            log.error("Telegram network error chatId={}", chatId, e)
            throw TelegramApiException("Network error sending to chatId=$chatId: ${e.message}", e)
        }
    }

    private fun buildBody(chatId: Long, text: String): String =
        """{"chat_id":$chatId,"text":${Json.encodeToString(text)}}"""
}
