package com.macuguita.server_assembler.discord

import com.macuguita.server_assembler.base.opens
import com.macuguita.server_assembler.base.shows
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.MutableComponent

/** Turns messages from Discord into texts for the game, and the other way around. */
internal class MessageFormatter(private val config: () -> DiscordConfig) {
    fun toGame(message: Message, author: User, roleColor: Int?): Component {
        val settings = config()
        val text = Component.empty()
        message.repliesTo?.let { text.append(reply(it)).append("\n") }

        val username = author.username
        val displayName = message.member?.nick ?: author.globalName ?: username
        val name = Component.literal(displayName)
        if (settings.colorUsernamesBasedOnRole) name.withStyle {
            it.withColor(
                roleColor ?: settings.defaultDiscordUsernameColor
            )
        }
        if (displayName != username) name.shows(Component.literal("@$username"))

        val content = readable(message.text)
        text.append(
            fill(
                settings.discordMessageFormat,
                mapOf("%username%" to name, "%messageContent%" to Component.literal(content))
            )
        )
        message.attachments.forEachIndexed { index, attachment ->
            if (index > 0 || content.isNotBlank()) text.append(" ")
            text.append(attachment(attachment))
        }
        return text
    }

    fun escapeMarkdown(text: String): String = text.replace(Regex("""[\\*_~`>|\[\]()#]"""), """\\$0""")

    private fun reply(message: MessageText): Component {
        val settings = config()
        val name = message.author?.username ?: "Unknown"
        val content = readable(message).ifBlank { "[attachment/embed]" }
        val preview = if (content.length > 120) content.take(120) + "..." else content
        val author = Component.literal(name).withStyle { it.withColor(settings.replyAuthorColor) }
            .shows(Component.literal("<@$name> $content"))
        val quoted = Component.literal(preview).withStyle { it.withColor(settings.replyContentColor) }
        return fill(
            settings.replyFormat,
            mapOf("%replyAuthor%" to author, "%replyContent%" to quoted)
        ).withStyle { it.withItalic(true) }
    }

    private fun attachment(attachment: Attachment): Component {
        val settings = config()
        val url = attachment.url
        val type = attachment.contentType
        val label = if (type.startsWith("image/")) "Image" else if (type.startsWith("video/")) "Video" else "File"
        val values =
            mapOf("%attachmentLabel%" to label, "%attachmentFilename%" to attachment.filename, "%attachmentUrl%" to url)
        val text = PLACEHOLDER.replace(settings.attachmentFormat) { values[it.value] ?: it.value }
        val component =
            Component.literal(text).withStyle { it.withColor(settings.attachmentLinkColor).withUnderlined(true) }
        return if (url.startsWith("https://")) component.opens(url, Component.literal(url)) else component
    }

    /** The content with names instead of the ids that Discord puts for mentions and emojis. */
    private fun readable(message: MessageText): String {
        var content = message.content
        for (user in message.mentions) {
            val name = user.member?.nick ?: user.globalName ?: user.username
            content = content.replace("<@${user.id}>", "@$name").replace("<@!${user.id}>", "@$name")
        }
        return content.replace(Regex("<a?(:[a-zA-Z0-9_]+:)[0-9]+>"), "$1")
    }

    /** Replaces the placeholders in one go, so that those in the message of a user stay what they are. */
    private fun fill(format: String, values: Map<String, Component>): MutableComponent {
        val result = Component.empty()
        var end = 0
        for (match in PLACEHOLDER.findAll(format)) {
            val value = values[match.value] ?: continue
            if (match.range.first > end) result.append(format.substring(end, match.range.first))
            result.append(value)
            end = match.range.last + 1
        }
        if (end < format.length) result.append(format.substring(end))
        return result
    }

    private companion object {
        val PLACEHOLDER = Regex("%[a-zA-Z]+%")
    }
}
