package com.macuguita.server_assembler.warp

import com.macuguita.assembler_core.api.config.ConfigComment
import com.macuguita.assembler_core.api.config.ConfigRestartRequired

class WarpConfig {
    @ConfigComment("Whether the module should be enabled.")
    @ConfigRestartRequired
    var isEnabled: Boolean = true

    @ConfigComment("Whether players can use /spawn.")
    @ConfigRestartRequired
    var allowSpawnCommand: Boolean = true
}
