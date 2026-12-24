package com.macuguita.server_assembler.discord

import com.macuguita.server_assembler.base.data.parseJson
import com.macuguita.server_assembler.base.data.toJson
import com.mojang.serialization.Codec
import kotlinx.coroutines.delay
import kotlinx.coroutines.future.await
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

internal class DiscordException(val status: Int, message: String) : IOException(message)

/** Discord's HTTP API. Its methods wait for the answer, and longer if Discord limits the requests. */
internal class DiscordRest(private val http: HttpClient, private val token: String) {
    suspend fun <T : Any> get(path: String, answer: Codec<T>): T = answer.parseJson(send("GET", path, null))

    /** Returns the answer as it is, as there may be none. */
    suspend fun <T : Any> post(path: String, codec: Codec<T>, body: T): String = send("POST", path, codec.toJson(body))

    private suspend fun send(method: String, path: String, body: String?): String {
        val request = HttpRequest.newBuilder(URI.create(API + path))
            .timeout(Duration.ofSeconds(15))
            .header("Authorization", "Bot $token")
            .header("User-Agent", "DiscordBot (https://macuguita.com, 1)")
            .header("Content-Type", "application/json")
            .method(
                method,
                body?.let { HttpRequest.BodyPublishers.ofString(it) } ?: HttpRequest.BodyPublishers.noBody())
            .build()
        repeat(MAX_ATTEMPTS) {
            val response = http.sendAsync(request, HttpResponse.BodyHandlers.ofString()).await()
            when (val status = response.statusCode()) {
                in 200..299 -> return response.body()
                // Too many requests: Discord says when to try again
                429 -> delay(retryDelay(response.body()))
                // The path is left out, as those of webhooks contain their secret
                else -> throw DiscordException(status, "Discord answered $status: ${response.body().take(300)}")
            }
        }
        throw DiscordException(429, "Discord is limiting the requests of the bot")
    }

    private fun retryDelay(body: String): Long {
        val seconds = runCatching { RETRY_AFTER.parseJson(body) }.getOrDefault(1.0)
        return (seconds * 1000).toLong().coerceIn(100, 30_000)
    }

    companion object {
        /** Only to be changed for tests. */
        private val API = System.getProperty("server_assembler.discord.api", "https://discord.com/api/v10")
        private const val MAX_ATTEMPTS = 5
    }
}
