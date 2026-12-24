package com.macuguita.server_assembler.discord

import com.macuguita.assembler_core.api.config.ConfigColor
import com.macuguita.assembler_core.api.config.ConfigComment
import com.macuguita.assembler_core.api.config.ConfigRestartRequired
import com.macuguita.server_assembler.base.config.Secret

class DiscordConfig {
    @ConfigComment("Whether the module should be enabled. Only dedicated servers use it.")
    @ConfigRestartRequired
    var isEnabled: Boolean = false

    @ConfigComment("The token of your bot, which needs the Message Content intent. Keep it secret.")
    @ConfigRestartRequired
    @Secret
    var botToken: String = ""

    @ConfigComment("The channel to connect with the chat. The bot needs permission to send messages and manage webhooks in it.")
    @ConfigRestartRequired
    var channelId: String = ""

    @ConfigComment("Whether to send what players write in the chat to Discord.")
    var sendChat: Boolean = true

    @ConfigComment("Whether to tell Discord who joins.")
    var sendJoins: Boolean = true

    @ConfigComment("Whether to tell Discord who leaves.")
    var sendLeaves: Boolean = true

    @ConfigComment("Whether to tell Discord how players die. Nothing is sent if the game rule for death messages is off.")
    var sendDeaths: Boolean = true

    @ConfigComment("Whether to tell Discord who makes an advancement. Nothing is sent if the game rule for announcing them is off.")
    var sendAdvancements: Boolean = true

    @ConfigComment("Whether to send messages from /say to Discord.")
    var sendSayCommand: Boolean = true

    @ConfigComment("Whether to send messages from /me to Discord.")
    var sendMeCommand: Boolean = true

    @ConfigComment("Whether to tell Discord when the server starts and stops.")
    var sendServerStatus: Boolean = true

    @ConfigComment("Whether to send everything else that is announced to all players, which is mostly from other mods.")
    var sendOtherAnnouncements: Boolean = false

    @ConfigComment("Where Discord gets the pictures of players from. Placeholder: %uuid%.")
    var avatarHeadsApi: String = "https://mc-heads.net/avatar/%uuid%"

    @ConfigComment("Placeholder: %username%. Messages that are empty are not sent.")
    var playerJoinMessage: String = "%username% joined the server"
    var playerLeaveMessage: String = "%username% left the server"
    var serverStartedMessage: String = "Server started."
    var serverStoppingMessage: String = "Server stopping..."

    @ConfigComment("How messages from Discord look in the game. Placeholders: %username%, %messageContent%.")
    var discordMessageFormat: String = "<%username%> %messageContent%"

    @ConfigComment("Shown above a message that replies to another. Placeholders: %replyAuthor%, %replyContent%.")
    var replyFormat: String = "↪ %replyAuthor% %replyContent%"

    @ConfigComment("Shown for each attachment. Placeholders: %attachmentLabel% (Image/Video/File), %attachmentFilename%, %attachmentUrl%.")
    var attachmentFormat: String = "[%attachmentLabel%: %attachmentFilename%]"

    @ConfigComment("Whether names from Discord have the color of their highest role.")
    var colorUsernamesBasedOnRole: Boolean = true

    @ConfigColor
    var defaultDiscordUsernameColor: Int = 0x99AAB5

    @ConfigColor
    var replyAuthorColor: Int = 0x888888

    @ConfigColor
    var replyContentColor: Int = 0xAAAAAA

    @ConfigColor
    var attachmentLinkColor: Int = 0x55AAFF
}
