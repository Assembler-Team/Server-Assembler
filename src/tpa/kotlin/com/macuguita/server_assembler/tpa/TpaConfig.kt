package com.macuguita.server_assembler.tpa

import com.macuguita.assembler_core.api.config.ConfigComment
import com.macuguita.assembler_core.api.config.ConfigRange
import com.macuguita.assembler_core.api.config.ConfigRestartRequired

class TpaConfig {
    @ConfigComment("Whether the module should be enabled.")
    @ConfigRestartRequired
    var isEnabled: Boolean = true

    @ConfigComment("How long a request can be accepted, in milliseconds.")
    @ConfigRange(min = 1000.0, max = 3600000.0)
    var requestExpiryMs: Int = 60_000

    @ConfigComment("How many requests a player can have waiting for an answer, from different players.")
    @ConfigRange(min = 1.0, max = 100.0)
    var maxPendingRequests: Int = 3
}
