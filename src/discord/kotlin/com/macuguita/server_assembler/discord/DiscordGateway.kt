package com.macuguita.server_assembler.discord

import com.macuguita.server_assembler.base.data.getOrThrowJson
import com.macuguita.server_assembler.base.data.parseJson
import com.macuguita.server_assembler.base.data.toJson
import com.mojang.serialization.Codec
import com.mojang.serialization.Dynamic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.future.await
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.slf4j.Logger
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.WebSocket
import java.util.concurrent.CompletionStage
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Trying again would not help. */
private class FatalGatewayException(message: String) : IOException(message)

private class GatewayClosedException(val status: Int, reason: String) : IOException("$status $reason")

/**
 * The connection Discord sends events through (https://discord.com/developers/docs/events/gateway).
 * Not thread-safe: [run] it on a dispatcher that does one thing at a time.
 */
internal class DiscordGateway(
    private val http: HttpClient,
    private val token: String,
    private val logger: Logger,
    private val findUrl: suspend () -> String,
    /** Must not wait for long, as nothing else is received until it returns. */
    private val onEvent: (type: String, data: Dynamic<*>) -> Unit,
) {
    private var sessionId: String? = null
    private var resumeUrl: String? = null
    private var sequence: Long? = null
    private var failures = 0

    /** Stays connected until it is cancelled, or until Discord does not want the bot. */
    suspend fun run() {
        while (true) {
            try {
                connect()
            } catch (e: FatalGatewayException) {
                return logger.error("Disconnected from Discord: {}. Fix this and restart the server.", e.message)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                logger.warn("Lost the connection to Discord ({}), trying again", e.message ?: e.toString())
            }
            failures++
            delay((1 shl failures.coerceAtMost(6)).coerceAtMost(60).seconds)
        }
    }

    /** Returns only by throwing. */
    private suspend fun connect() {
        val url = resumeUrl?.takeIf { sessionId != null } ?: try {
            findUrl()
        } catch (e: DiscordException) {
            throw if (e.status == 401) FatalGatewayException("the token of the bot is wrong") else e
        }
        val listener = Listener()
        val socket = http.newWebSocketBuilder().buildAsync(URI.create("$url/?v=10&encoding=json"), listener).await()
        try {
            coroutineScope { Connection(socket, this).receiveAll(listener.messages) }
        } catch (e: GatewayClosedException) {
            throw explain(e)
        } catch (e: CancellationException) {
            // A normal close ends the session, which is only right when the server stops
            withContext(NonCancellable) {
                withTimeoutOrNull(2.seconds) { runCatching { socket.sendClose(WebSocket.NORMAL_CLOSURE, "").await() } }
            }
            throw e
        } finally {
            socket.abort()
        }
    }

    private fun explain(closed: GatewayClosedException): IOException = when (closed.status) {
        4004 -> FatalGatewayException("the token of the bot is wrong")
        4014 -> FatalGatewayException("the bot is missing the Message Content intent, which you can enable in the Discord developer portal")
        4010, 4011, 4012, 4013 -> FatalGatewayException("${closed.message}")
        else -> closed.also {
            // These mean that the session is over
            if (closed.status == 4007 || closed.status == 4009) sessionId = null
        }
    }

    /** Hands the messages over from the threads of the client. */
    private class Listener : WebSocket.Listener {
        val messages = Channel<String>(Channel.UNLIMITED)
        private val parts = StringBuilder()

        override fun onText(webSocket: WebSocket, data: CharSequence, last: Boolean): CompletionStage<*>? {
            parts.append(data)
            if (last) {
                messages.trySend(parts.toString())
                parts.setLength(0)
            }
            webSocket.request(1)
            return null
        }

        override fun onClose(webSocket: WebSocket, statusCode: Int, reason: String): CompletionStage<*>? {
            messages.close(GatewayClosedException(statusCode, reason))
            return null
        }

        override fun onError(webSocket: WebSocket, error: Throwable) {
            messages.close(IOException(error.toString(), error))
        }
    }

    private inner class Connection(private val socket: WebSocket, private val scope: CoroutineScope) {
        private val sending = Mutex()
        private var heartbeat: Job? = null
        private var acknowledged = true

        suspend fun receiveAll(messages: Channel<String>) {
            for (message in messages) receive(Payload.CODEC.parseJson(message))
        }

        private suspend fun receive(payload: Payload) {
            when (payload.op) {
                DISPATCH -> dispatch(payload)
                HEARTBEAT -> beat()
                RECONNECT -> throw IOException("Discord asked to reconnect")
                INVALID_SESSION -> {
                    val canResume = Codec.BOOL.parse(payload.data).result().orElse(false)
                    if (!canResume) sessionId = null
                    throw IOException("the session ended")
                }

                HELLO -> {
                    val interval = HEARTBEAT_INTERVAL.parse(payload.data).getOrThrowJson()
                    heartbeat?.cancel()
                    heartbeat = scope.launch { keepAlive(interval) }
                    identify()
                }

                HEARTBEAT_ACKNOWLEDGED -> acknowledged = true
            }
        }

        private fun dispatch(payload: Payload) {
            sequence = payload.sequence ?: sequence
            val type = payload.type ?: return
            if (type == "READY") {
                val ready = Ready.CODEC.parse(payload.data).getOrThrowJson()
                sessionId = ready.sessionId
                resumeUrl = ready.resumeUrl
            }
            if (type == "READY" || type == "RESUMED") failures = 0
            try {
                onEvent(type, payload.data)
            } catch (e: Exception) {
                logger.error("Could not handle {} from Discord", type, e)
            }
        }

        private suspend fun identify() {
            val session = sessionId
            val last = sequence
            if (session != null && last != null) send(Payload.of(RESUME, Resume.CODEC, Resume(token, session, last)))
            else send(Payload.of(IDENTIFY, Identify.CODEC, Identify(token, INTENTS)))
        }

        /** Throws once Discord stops answering, which also ends [receiveAll]. */
        private suspend fun keepAlive(interval: Long) {
            delay((interval * Random.nextDouble()).toLong().milliseconds)
            while (true) {
                // Without an answer to the last one, the connection is dead even if it looks open
                if (!acknowledged) throw IOException("no answer")
                acknowledged = false
                beat()
                delay(interval.milliseconds)
            }
        }

        private suspend fun beat() {
            // Discord wants a null if there was no event yet
            send(sequence?.let { Payload.of(HEARTBEAT, Codec.LONG, it) } ?: Payload(HEARTBEAT, Payload.NOTHING))
        }

        /** The client can only send one message at a time. */
        private suspend fun send(payload: Payload) =
            sending.withLock { socket.sendText(Payload.CODEC.toJson(payload), true).await() }
    }

    private companion object {
        const val DISPATCH = 0
        const val HEARTBEAT = 1
        const val IDENTIFY = 2
        const val RESUME = 6
        const val RECONNECT = 7
        const val INVALID_SESSION = 9
        const val HELLO = 10
        const val HEARTBEAT_ACKNOWLEDGED = 11

        /** Guilds (for the colors of roles), messages in them, and the content of those. */
        const val INTENTS = (1 shl 0) or (1 shl 9) or (1 shl 15)
    }
}
