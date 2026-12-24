package com.macuguita.server_assembler.base.panel

import net.minecraft.server.level.ServerPlayer

/**
 * A screen for operators who have the mod on their client. The server describes what is on it, so modules need no code
 * on the client. Everything it does is a command, which runs as the operator and with their permissions.
 */
class Panel(
    val id: String,
    /** The name of its tab, for the language of the player. */
    val title: (ServerPlayer) -> String,
    /** What it shows. The text is empty, or what the action that opened it gave as [PanelAction.argument]. */
    val view: (ServerPlayer, String) -> PanelView,
)

class PanelView(
    val rows: List<PanelRow> = emptyList(),
    val forms: List<PanelForm> = emptyList(),
    /** Shown above the rows. */
    val heading: String = "",
    /** Shown if there are no rows. */
    val empty: String = "",
)

class PanelRow(val title: String, val subtitle: String = "", val actions: List<PanelAction> = emptyList())

/** A button. Runs [command] (without a slash), or shows the panel [panel] with [argument]. */
class PanelAction private constructor(
    val label: String,
    val command: String,
    val panel: String,
    val argument: String,
    /** Asks first, for what cannot be undone. */
    val confirm: Boolean,
) {
    companion object {
        fun run(label: String, command: String, confirm: Boolean = false) = PanelAction(label, command, "", "", confirm)

        fun open(label: String, panel: String, argument: String) = PanelAction(label, "", panel, argument, false)
    }
}

/** Runs [command], in which `{0}`, `{1}`... are replaced with the values of the [fields]. */
class PanelForm(val label: String, val command: String, val fields: List<PanelField>)

class PanelField(val label: String, val default: String = "")

object Panels {
    private val panels = LinkedHashMap<String, Panel>()

    val all: Collection<Panel> get() = panels.values

    operator fun get(id: String): Panel? = panels[id]

    fun register(panel: Panel) {
        require(panels.put(panel.id, panel) == null) { "There already is a panel ${panel.id}" }
    }
}
