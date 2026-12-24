package com.macuguita.server_assembler.home

import com.macuguita.assembler_core.api.config.ConfigComment
import com.macuguita.assembler_core.api.config.ConfigRange
import com.macuguita.assembler_core.api.config.ConfigRestartRequired

class HomeConfig {
    @ConfigComment("Whether the module should be enabled.")
    @ConfigRestartRequired
    var isEnabled: Boolean = true

    @ConfigComment("How many homes players can have, unless changed for a player with /setmaxhomes.")
    @ConfigRange(min = 1.0, max = 1000.0)
    var maxDefaultHomes: Int = 3
}
