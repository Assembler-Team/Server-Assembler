package com.macuguita.server_assembler.player_management

import com.macuguita.assembler_core.api.config.ConfigComment
import com.macuguita.assembler_core.api.config.ConfigRestartRequired

class PlayerManagementConfig {
    @ConfigComment("Whether the module should be enabled.")
    @ConfigRestartRequired
    var isEnabled: Boolean = true
}
