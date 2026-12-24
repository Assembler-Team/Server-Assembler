package com.macuguita.server_assembler.discord

import com.google.gson.JsonNull
import com.mojang.serialization.Codec
import com.mojang.serialization.Dynamic
import com.mojang.serialization.JsonOps
import com.mojang.serialization.MapCodec
import com.mojang.serialization.codecs.RecordCodecBuilder
import java.util.*

// The parts of Discord's data that the bot uses (https://discord.com/developers/docs/reference).
// Discord leaves out fields or sets them to null, which codecs treat the same.

private fun <O, T : Any> Codec<T>.nullable(name: String, getter: (O) -> T?): RecordCodecBuilder<O, Optional<T>> =
    optionalFieldOf(name).forGetter { Optional.ofNullable(getter(it)) }

private fun <T : Any> Optional<T>.orNull(): T? = orElse(null)

// What the bot receives

internal class Member(val nick: String?, val roles: List<String>) {
    companion object {
        val CODEC: Codec<Member> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.nullable("nick", Member::nick),
                Codec.STRING.listOf().optionalFieldOf("roles", emptyList()).forGetter(Member::roles),
            ).apply(instance) { nick, roles -> Member(nick.orNull(), roles) }
        }
    }
}

internal class User(
    val id: String,
    val username: String,
    val globalName: String?,
    val isBot: Boolean,
    val member: Member?
) {
    companion object {
        val CODEC: Codec<User> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("id").forGetter(User::id),
                Codec.STRING.optionalFieldOf("username", "Unknown").forGetter(User::username),
                Codec.STRING.nullable("global_name", User::globalName),
                Codec.BOOL.optionalFieldOf("bot", false).forGetter(User::isBot),
                // Only there for those who are mentioned
                Member.CODEC.nullable("member", User::member),
            ).apply(instance) { id, username, globalName, isBot, member ->
                User(
                    id,
                    username,
                    globalName.orNull(),
                    isBot,
                    member.orNull()
                )
            }
        }
    }
}

internal class Attachment(val url: String, val filename: String, val contentType: String) {
    companion object {
        val CODEC: Codec<Attachment> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.optionalFieldOf("url", "").forGetter(Attachment::url),
                Codec.STRING.optionalFieldOf("filename", "").forGetter(Attachment::filename),
                Codec.STRING.optionalFieldOf("content_type", "").forGetter(Attachment::contentType),
            ).apply(instance, ::Attachment)
        }
    }
}

/** What someone wrote, which is all the bot needs of a message that another one replies to. */
internal class MessageText(val author: User?, val content: String, val mentions: List<User>) {
    companion object {
        val MAP_CODEC: MapCodec<MessageText> = RecordCodecBuilder.mapCodec { instance ->
            instance.group(
                User.CODEC.nullable("author", MessageText::author),
                Codec.STRING.optionalFieldOf("content", "").forGetter(MessageText::content),
                User.CODEC.listOf().optionalFieldOf("mentions", emptyList()).forGetter(MessageText::mentions),
            ).apply(instance) { author, content, mentions -> MessageText(author.orNull(), content, mentions) }
        }
    }
}

internal class Message(
    val text: MessageText,
    val channelId: String,
    val webhookId: String?,
    val member: Member?,
    val attachments: List<Attachment>,
    val repliesTo: MessageText?,
) {
    companion object {
        val CODEC: Codec<Message> = RecordCodecBuilder.create { instance ->
            instance.group(
                MessageText.MAP_CODEC.forGetter(Message::text),
                Codec.STRING.fieldOf("channel_id").forGetter(Message::channelId),
                Codec.STRING.nullable("webhook_id", Message::webhookId),
                Member.CODEC.nullable("member", Message::member),
                Attachment.CODEC.listOf().optionalFieldOf("attachments", emptyList()).forGetter(Message::attachments),
                MessageText.MAP_CODEC.codec().nullable("referenced_message", Message::repliesTo),
            ).apply(instance) { text, channelId, webhookId, member, attachments, repliesTo ->
                Message(text, channelId, webhookId.orNull(), member.orNull(), attachments, repliesTo.orNull())
            }
        }
    }
}

internal class Role(val id: String, val position: Int, val color: Int) {
    companion object {
        val CODEC: Codec<Role> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("id").forGetter(Role::id),
                Codec.INT.optionalFieldOf("position", 0).forGetter(Role::position),
                Codec.INT.optionalFieldOf("color", 0).forGetter(Role::color),
            ).apply(instance, ::Role)
        }

        /** Of the events about a server, about one role, and about a deleted one, which only has its id. */
        val OF_GUILD: Codec<List<Role>> = CODEC.listOf().optionalFieldOf("roles", emptyList()).codec()
        val CHANGED: Codec<Role> = CODEC.fieldOf("role").codec()
        val DELETED: Codec<String> = Codec.STRING.fieldOf("role_id").codec()
    }
}

internal class Interaction(val id: String, val token: String, val locale: String, val command: String?) {
    companion object {
        val CODEC: Codec<Interaction> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("id").forGetter(Interaction::id),
                Codec.STRING.fieldOf("token").forGetter(Interaction::token),
                Codec.STRING.optionalFieldOf("locale", "en-US").forGetter(Interaction::locale),
                // Buttons and the like have no name
                Codec.STRING.optionalFieldOf("name").codec().optionalFieldOf("data", Optional.empty())
                    .forGetter { Optional.ofNullable(it.command) },
            ).apply(instance) { id, token, locale, command -> Interaction(id, token, locale, command.orNull()) }
        }
    }
}

internal class Ready(val sessionId: String, val resumeUrl: String, val user: User, val applicationId: String) {
    companion object {
        val CODEC: Codec<Ready> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("session_id").forGetter(Ready::sessionId),
                Codec.STRING.fieldOf("resume_gateway_url").forGetter(Ready::resumeUrl),
                User.CODEC.fieldOf("user").forGetter(Ready::user),
                Codec.STRING.fieldOf("id").codec().fieldOf("application").forGetter(Ready::applicationId),
            ).apply(instance, ::Ready)
        }
    }
}

internal class Webhook(val id: String, val name: String?, val token: String?) {
    companion object {
        val CODEC: Codec<Webhook> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("id").forGetter(Webhook::id),
                Codec.STRING.nullable("name", Webhook::name),
                Codec.STRING.nullable("token", Webhook::token),
            ).apply(instance) { id, name, token -> Webhook(id, name.orNull(), token.orNull()) }
        }
    }
}

internal val GATEWAY_URL: Codec<String> = Codec.STRING.fieldOf("url").codec()
internal val HEARTBEAT_INTERVAL: Codec<Long> = Codec.LONG.fieldOf("heartbeat_interval").codec()
internal val RETRY_AFTER: Codec<Double> = Codec.DOUBLE.fieldOf("retry_after").codec()

// What the bot sends

internal class Post(val content: String, val username: String? = null, val avatarUrl: String? = null) {
    companion object {
        val CODEC: Codec<Post> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("content").forGetter(Post::content),
                Codec.STRING.nullable("username", Post::username),
                Codec.STRING.nullable("avatar_url", Post::avatarUrl),
                // Players must not be able to notify everyone
                Codec.STRING.listOf().fieldOf("parse").codec().fieldOf("allowed_mentions").forGetter { emptyList() },
            ).apply(instance) { content, username, avatarUrl, _ ->
                Post(
                    content,
                    username.orNull(),
                    avatarUrl.orNull()
                )
            }
        }
    }
}

internal val WEBHOOK_NAME_BODY: Codec<String> = Codec.STRING.fieldOf("name").codec()

internal class SlashCommand(val name: String, val description: String) {
    companion object {
        private const val CHAT_INPUT = 1
        val CODEC: Codec<SlashCommand> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("name").forGetter(SlashCommand::name),
                Codec.STRING.fieldOf("description").forGetter(SlashCommand::description),
                Codec.INT.fieldOf("type").forGetter { CHAT_INPUT },
            ).apply(instance) { name, description, _ -> SlashCommand(name, description) }
        }
    }
}

/** An answer to an [Interaction] that only the one who asked sees. */
internal class PrivateAnswer(val content: String) {
    companion object {
        private const val MESSAGE = 4
        private const val EPHEMERAL = 64
        private val DATA: MapCodec<PrivateAnswer> = RecordCodecBuilder.mapCodec { instance ->
            instance.group(
                Codec.STRING.fieldOf("content").forGetter(PrivateAnswer::content),
                Codec.INT.fieldOf("flags").forGetter { EPHEMERAL },
            ).apply(instance) { content, _ -> PrivateAnswer(content) }
        }
        val CODEC: Codec<PrivateAnswer> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.INT.fieldOf("type").forGetter { MESSAGE },
                DATA.codec().fieldOf("data").forGetter { it },
            ).apply(instance) { _, answer -> answer }
        }
    }
}

// The gateway

/** Every message of the gateway, in both directions. What [data] is depends on [op] and [type]. */
internal class Payload(val op: Int, val data: Dynamic<*>, val sequence: Long? = null, val type: String? = null) {
    companion object {
        val NOTHING: Dynamic<*> = Dynamic(JsonOps.INSTANCE, JsonNull.INSTANCE)
        val CODEC: Codec<Payload> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.INT.fieldOf("op").forGetter(Payload::op),
                Codec.PASSTHROUGH.optionalFieldOf("d").forGetter { Optional.of(it.data) },
                Codec.LONG.nullable("s", Payload::sequence),
                Codec.STRING.nullable("t", Payload::type),
            ).apply(instance) { op, data, sequence, type ->
                Payload(
                    op,
                    data.orElse(NOTHING),
                    sequence.orNull(),
                    type.orNull()
                )
            }
        }

        fun <T : Any> of(op: Int, codec: Codec<T>, value: T): Payload =
            Payload(
                op,
                codec.encodeStart(JsonOps.INSTANCE, value).result().map { Dynamic(JsonOps.INSTANCE, it) }.orElseThrow()
            )
    }
}

internal class Identify(val token: String, val intents: Int) {
    companion object {
        val CODEC: Codec<Identify> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("token").forGetter(Identify::token),
                Codec.INT.fieldOf("intents").forGetter(Identify::intents),
                Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("properties").forGetter {
                    mapOf(
                        "os" to System.getProperty("os.name"),
                        "browser" to "server_assembler",
                        "device" to "server_assembler"
                    )
                },
            ).apply(instance) { token, intents, _ -> Identify(token, intents) }
        }
    }
}

internal class Resume(val token: String, val sessionId: String, val sequence: Long) {
    companion object {
        val CODEC: Codec<Resume> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("token").forGetter(Resume::token),
                Codec.STRING.fieldOf("session_id").forGetter(Resume::sessionId),
                Codec.LONG.fieldOf("seq").forGetter(Resume::sequence),
            ).apply(instance, ::Resume)
        }
    }
}
