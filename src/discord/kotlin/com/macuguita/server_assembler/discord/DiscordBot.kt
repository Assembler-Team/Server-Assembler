package com.macuguita.server_assembler.discord

import com.macuguita.server_assembler.base.accountName
import com.macuguita.server_assembler.base.data.getOrThrowJson
import com.macuguita.server_assembler.base.data.parseJson
import com.macuguita.server_assembler.translations.Messages
import com.mojang.serialization.Dynamic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import net.minecraft.network.chat.Component
import net.minecraft.server.MinecraftServer
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import java.net.http.HttpClient
import java.time.Duration
import kotlin.time.Duration.Companion.seconds

/** Connects the chat of [server] with a Discord channel, from [start] until [stop]. */
internal class DiscordBot(
    private val server: MinecraftServer,
    private val config: () -> DiscordConfig,
    private val text: Messages
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO + CoroutineName("Server Assembler Discord"))

    /** What to send to Discord, in order. If it cannot keep up or is not reachable, new messages are dropped. */
    private val outgoing = Channel<suspend () -> Unit>(MAX_WAITING)
    private var connection: Job? = null
    private var sender: Job? = null

    private val http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build()
    private val channelId = config().channelId.trim()
    private val rest = DiscordRest(http, config().botToken.trim())
    private val gateway =
        DiscordGateway(http, config().botToken.trim(), LOGGER, { rest.get("/gateway/bot", GATEWAY_URL) }, ::handle)
    private val formatter = MessageFormatter(config)

    /** The path of the webhook that sends the messages of players, which has its secret. Only used by what [send] gets. */
    private var webhook: String? = null

    /** The message from Discord that is being sent to the players. */
    @Volatile
    private var relayed: Component? = null

    /** Only used by the gateway. */
    private val roles = HashMap<String, Role>()

    fun start() {
        connection = scope.launch(Dispatchers.IO.limitedParallelism(1)) { gateway.run() }
        sender = scope.launch { for (action in outgoing) perform(action) }
    }

    /** Sends what is left and disconnects. Waits for a few seconds at most. */
    fun stop() {
        outgoing.close()
        runBlocking {
            withTimeoutOrNull(5.seconds) { sender?.join() }
            withTimeoutOrNull(3.seconds) { connection?.cancelAndJoin() }
        }
        scope.cancel()
    }

    /** Sends a message from the config, with [username] in place of its placeholder. */
    fun sendSystemMessage(format: String, username: String = "") =
        post(format.replace("%username%", formatter.escapeMarkdown(username)))

    /** Sends what the chat shows, unless it came from Discord. */
    fun sendAnnouncement(message: Component) {
        if (message !== relayed) post(formatter.escapeMarkdown(message.string))
    }

    private fun post(message: String) {
        if (message.isBlank()) return
        send { rest.post("/channels/$channelId/messages", Post.CODEC, Post(message.take(MAX_LENGTH))) }
    }

    fun sendPlayerMessage(username: String, uuid: String, message: String) {
        val content = formatter.escapeMarkdown(message.trim())
        if (content.isEmpty()) return
        val avatar = config().avatarHeadsApi.replace("%uuid%", uuid)
        val body = Post(content.take(MAX_LENGTH), username, avatar)
        send {
            val path = webhook ?: findWebhook().also { webhook = it }
            try {
                rest.post(path, Post.CODEC, body)
            } catch (e: DiscordException) {
                if (e.status != 404) throw e
                // Someone deleted it
                val replacement = findWebhook()
                webhook = replacement
                rest.post(replacement, Post.CODEC, body)
            }
        }
    }

    private fun send(action: suspend () -> Unit) {
        outgoing.trySend(action)
    }

    private suspend fun perform(action: suspend () -> Unit) {
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            LOGGER.error("Could not send a message to Discord: {}", e.message ?: e.toString())
        }
    }

    private suspend fun findWebhook(): String {
        val existing = rest.get("/channels/$channelId/webhooks", Webhook.CODEC.listOf())
            .firstOrNull { it.name == WEBHOOK_NAME && it.token != null }
        val found = existing ?: Webhook.CODEC.parseJson(
            rest.post(
                "/channels/$channelId/webhooks",
                WEBHOOK_NAME_BODY,
                WEBHOOK_NAME
            )
        )
        return "/webhooks/${found.id}/${found.token}"
    }

    private fun handle(type: String, data: Dynamic<*>) {
        when (type) {
            "READY" -> {
                val ready = Ready.CODEC.parse(data).getOrThrowJson()
                LOGGER.info("Connected to Discord as {}", ready.user.username)
                val command = SlashCommand(PLAYER_LIST, text.plain("en_us", "playerlist.description"))
                send { rest.post("/applications/${ready.applicationId}/commands", SlashCommand.CODEC, command) }
            }

            "GUILD_CREATE" -> Role.OF_GUILD.parse(data).getOrThrowJson().forEach(::remember)
            "GUILD_ROLE_CREATE", "GUILD_ROLE_UPDATE" -> remember(Role.CHANGED.parse(data).getOrThrowJson())
            "GUILD_ROLE_DELETE" -> roles.remove(Role.DELETED.parse(data).getOrThrowJson())
            "MESSAGE_CREATE" -> receive(Message.CODEC.parse(data).getOrThrowJson())
            "INTERACTION_CREATE" -> {
                val interaction = Interaction.CODEC.parse(data).getOrThrowJson()
                if (interaction.command == PLAYER_LIST) answerPlayerList(interaction)
            }
        }
    }

    private fun remember(role: Role) {
        roles[role.id] = role
    }

    private fun receive(message: Message) {
        if (message.channelId != channelId) return
        // Including the messages of this bot and its webhook
        val author = message.text.author ?: return
        if (author.isBot || message.webhookId != null) return
        val color = message.member?.roles.orEmpty().mapNotNull(roles::get)
            .filter { it.color != 0 }.maxByOrNull { it.position }?.color
        val component = formatter.toGame(message, author, color)
        server.execute {
            relayed = component
            server.playerList.broadcastSystemMessage(component, false)
            relayed = null
        }
    }

    private fun answerPlayerList(interaction: Interaction) {
        val locale = interaction.locale.lowercase().replace('-', '_').let { if ('_' in it) it else "${it}_$it" }
        server.execute {
            val players = server.playerList.players.map { it.accountName }
            val header = text.plain(locale, "playerlist.header", players.size, server.playerList.maxPlayers)
            val list = if (players.isEmpty()) text.plain(locale, "playerlist.nobody") else players.joinToString(
                "\n",
                transform = formatter::escapeMarkdown
            )
            val answer = PrivateAnswer("$header\n$list".take(MAX_LENGTH))
            send {
                rest.post(
                    "/interactions/${interaction.id}/${interaction.token}/callback",
                    PrivateAnswer.CODEC,
                    answer
                )
            }
        }
    }

    private companion object {
        val LOGGER: Logger = LoggerFactory.getLogger("server_assembler_discord")
        const val WEBHOOK_NAME = "Server Assembler chat bridge"
        const val PLAYER_LIST = "playerlist"
        const val MAX_LENGTH = 2000
        const val MAX_WAITING = 200
    }
}
