package com.macuguita.server_assembler.admin.client

import com.macuguita.assembler_core.client.api.ImGuiScaling
import com.macuguita.assembler_core.client.api.ImGuiScreen
import com.macuguita.assembler_core.client.api.picker.ColorPickerScreen
import com.macuguita.assembler_core.client.api.picker.ImGuiPickerScreen
import com.macuguita.assembler_core.client.api.render.ImGuiText
import com.macuguita.assembler_core.client.api.theme.ImGuiTheme
import com.macuguita.assembler_core.client.api.widget.ImGuiButton
import com.macuguita.assembler_core.client.api.widget.ImGuiButtonStyle
import com.macuguita.assembler_core.client.api.widget.ImGuiIcon
import com.macuguita.assembler_core.client.api.widget.ImGuiPanel
import com.macuguita.assembler_core.client.api.widget.ImGuiWidgets
import com.macuguita.imgui.ImGui
import com.macuguita.imgui.flag.ImGuiCol
import com.macuguita.imgui.flag.ImGuiCond
import com.macuguita.imgui.flag.ImGuiStyleVar
import com.macuguita.imgui.flag.ImGuiTableColumnFlags
import com.macuguita.imgui.flag.ImGuiTableFlags
import com.macuguita.imgui.flag.ImGuiWindowFlags
import com.macuguita.imgui.type.ImBoolean
import com.macuguita.imgui.type.ImString
import com.macuguita.server_assembler.admin.network.Request
import com.macuguita.server_assembler.admin.network.ScreenData
import com.macuguita.server_assembler.admin.network.ScreenData.Setting
import net.minecraft.ChatFormatting
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component

/** Only loaded if Assembler Core is there. */
internal object AdminScreens {
    fun show(data: ScreenData) {
        val client = Minecraft.getInstance()
        val screen = client.screen as? AdminScreen
        if (screen != null) screen.update(data) else if (data.open) client.setScreen(AdminScreen(data))
    }
}

/**
 * The panels and settings of the server. Looks and works like the config screens of Assembler Core, which only know the
 * files of the client: settings do not change until they are confirmed.
 */
internal class AdminScreen(private var data: ScreenData) :
    ImGuiScreen(Component.literal("Server Assembler")), ImGuiPickerScreen.Backdrop {

    private val search = ImString(128)
    private val inputs = HashMap<String, ImString>()
    private val folds = HashMap<String, ImBoolean>()
    /** The settings that were changed but not confirmed yet. */
    private val draft = LinkedHashMap<Setting, String>()
    private var confirming: ScreenData.Action? = null
    private var saving = false
    private var pending: (() -> Unit)? = null
    private val unit get() = ImGuiScaling.guiPixel()

    override fun theme(): ImGuiTheme = ImGuiPickerScreen.DEFAULT_THEME

    override fun isPauseScreen() = false

    fun update(data: ScreenData) {
        if (saving && data.error.isEmpty()) return onClose()
        // After a wrong value, the others are kept, so that they do not have to be entered again
        val kept = if (saving) draft.mapKeys { it.key.id } else emptyMap()
        saving = false
        if (data.panel != this.data.panel || data.argument != this.data.argument) search.set("")
        confirming = null
        inputs.clear()
        draft.clear()
        for (setting in data.settings) kept[setting.id]?.let { draft[setting] = it }
        this.data = data
    }

    override fun renderImGui() {
        window(ImGuiWindowFlags.None)
        // Other screens can only be opened once the frame is over
        pending?.let {
            pending = null
            it()
        }
    }

    override fun renderImGuiBackdrop() {
        window(ImGuiWindowFlags.NoInputs)
        pending = null
    }

    private fun window(inputFlags: Int) {
        val display = ImGui.getIO().displaySize
        ImGui.setNextWindowPos(display.x / 2, display.y / 2, ImGuiCond.Always, 0.5F, 0.5F)
        ImGui.setNextWindowSize(minOf(WIDTH * unit, display.x - 2 * MARGIN * unit), display.y - 2 * MARGIN * unit)
        ImGui.pushStyleVar(ImGuiStyleVar.WindowPadding, PADDING * unit, PADDING * unit)
        ImGui.pushStyleVar(ImGuiStyleVar.ItemSpacing, SPACING * unit, SPACING * unit)
        val flags = ImGuiWindowFlags.NoMove or ImGuiWindowFlags.NoResize or ImGuiWindowFlags.NoScrollbar or
            ImGuiWindowFlags.NoScrollWithMouse or ImGuiWindowFlags.NoSavedSettings or inputFlags
        if (ImGuiPanel.LIGHT.begin("##server_assembler", flags)) {
            header()
            val lines = data.forms.size + 1
            ImGui.pushStyleColor(ImGuiCol.ChildBg, 0)
            if (ImGui.beginChild("##content_${data.panel}", 0F, -lines * (BUTTON_HEIGHT + SPACING) * unit, false, inputFlags)) {
                if (isSettings) settings() else rows()
            }
            ImGui.endChild()
            ImGui.popStyleColor()
            data.forms.forEachIndexed(::form)
            footer()
        }
        ImGuiPanel.LIGHT.end()
        ImGui.popStyleVar(2)
    }

    private val isSettings get() = data.settings.isNotEmpty()

    private fun header() {
        ImGuiWidgets.title(if (data.heading.isEmpty()) title else Component.literal(data.heading), ImGui.getContentRegionAvailX())
        val width = columns(data.tabs.size)
        data.tabs.forEachIndexed { index, tab ->
            val label = Component.literal(tab.title)
            if (tab.id == data.panel) label.withStyle(ChatFormatting.UNDERLINE)
            if (index > 0) ImGui.sameLine()
            if (button(label, "tab_${tab.id}", width) && (tab.id != data.panel || data.argument.isNotEmpty())) show(tab.id, "")
        }
        ImGui.setNextItemWidth(-1F)
        ImGuiWidgets.textField("search", text("search"), search)
        if (data.error.isNotEmpty()) ImGuiWidgets.label(Component.literal(data.error).withStyle(ChatFormatting.DARK_RED))
    }

    private fun matches(vararg texts: String) = search.get().trim().let { query -> texts.any { it.contains(query, ignoreCase = true) } }

    private fun rows() {
        if (data.rows.isEmpty()) return ImGuiWidgets.label(Component.literal(data.empty))
        data.rows.forEachIndexed { index, row ->
            if (!matches(row.title, row.subtitle)) return@forEachIndexed
            ImGui.pushID(index)
            // Wide enough for the question too, so that nothing moves when it is asked
            val widths = row.actions.map { if (it.confirm) maxOf(buttonWidth(it.label), buttonWidth(text("confirm"))) else buttonWidth(it.label) }
            val y = ImGui.getCursorPosY()
            val start = ImGui.getCursorPosX()
            val end = start + ImGui.getContentRegionAvailX()
            val space = ImGui.getContentRegionAvailX() - widths.sum() - (widths.size + 1) * SPACING * unit
            ImGui.setCursorPosY(y + TEXT_OFFSET * unit)
            // Only the subtitle scrolls if there is too little space, as the title says what the row is about
            val titleWidth = ImGuiText.of(Component.literal(row.title)).width() + 2 * SPACING * unit
            label(Component.literal(row.title), space)
            if (row.subtitle.isNotEmpty() && space - titleWidth >= MIN_SUBTITLE_WIDTH * unit) {
                ImGui.setCursorPos(start + titleWidth, y + TEXT_OFFSET * unit)
                label(Component.literal(row.subtitle).withStyle(ChatFormatting.DARK_GRAY), space - titleWidth)
            }
            var x = end - widths.sum() - (widths.size - 1) * SPACING * unit
            row.actions.forEachIndexed { number, action ->
                ImGui.setCursorPos(x, y)
                x += widths[number] + SPACING * unit
                val sure = action === confirming
                // Asks again on the button itself
                val shown = Component.literal(if (sure) text("confirm") else action.label)
                val style = if (action.confirm) ImGuiButtonStyle.DANGER else ImGuiButtonStyle.NORMAL
                if (button(shown, "action$number", widths[number], style)) if (action.confirm && !sure) confirming = action else run(action)
                if (action.confirm && ImGui.isItemHovered()) ImGuiWidgets.tooltip(Component.literal("/${action.command}"))
            }
            ImGui.setCursorPosY(y + (BUTTON_HEIGHT + SPACING) * unit)
            ImGui.popID()
        }
        // Moving the cursor needs an item after it
        ImGui.dummy(0F, 0F)
    }

    private fun run(action: ScreenData.Action) {
        if (action.panel.isNotEmpty()) show(action.panel, action.argument) else run(action.command)
    }

    private fun form(index: Int, form: ScreenData.Form) {
        ImGui.pushID("form$index")
        val button = maxOf(buttonWidth(form.label), FORM_BUTTON_WIDTH * unit)
        val width = (ImGui.getContentRegionAvailX() - button - form.fields.size * SPACING * unit) / form.fields.size.coerceAtLeast(1)
        val values = form.fields.mapIndexed { number, field ->
            val value = inputs.getOrPut("$index/$number") { ImString(256).also { it.set(field.default) } }
            ImGui.setNextItemWidth(width)
            ImGuiWidgets.textField("field$number", field.label, value)
            ImGui.sameLine()
            value.get().trim()
        }
        val incomplete = values.any { it.isEmpty() }
        if (incomplete) ImGui.beginDisabled()
        if (button(Component.literal(form.label), "run", button)) {
            // In one go, so that a value with {1} in it stays what it is
            run(Regex("\\{(\\d+)}").replace(form.command) { Regex.escapeReplacement(values[it.groupValues[1].toInt()]) })
        }
        if (incomplete) ImGui.endDisabled()
        ImGui.popID()
    }

    private fun settings() {
        for ((module, all) in data.settings.groupBy { it.module }) {
            val name = module.replace('_', ' ').replaceFirstChar(Char::uppercase)
            // A module found by its own name shows everything in it
            val shown = if (matches(name)) all else all.filter { matches(it.label, it.name) }
            if (shown.isEmpty()) continue
            val open = ImGuiWidgets.section(Component.literal(name), folds.getOrPut(module) { ImBoolean(true) })
            // A search shows what it found, folded or not
            if (!open && search.get().isBlank()) continue
            ImGui.indent(INDENT * unit)
            table(module, shown)
            ImGui.unindent(INDENT * unit)
        }
    }

    private fun table(module: String, settings: List<Setting>) {
        val editorWidth = minOf(EDITOR_WIDTH * unit, ImGui.getContentRegionAvailX() / 2)
        if (!ImGui.beginTable("##$module", 3, ImGuiTableFlags.None)) return
        ImGui.tableSetupColumn("name", ImGuiTableColumnFlags.WidthStretch)
        ImGui.tableSetupColumn("value", ImGuiTableColumnFlags.WidthFixed, editorWidth)
        ImGui.tableSetupColumn("action", ImGuiTableColumnFlags.WidthFixed, ICON_SIZE * unit)
        for (setting in settings) {
            ImGui.pushID(setting.name)
            ImGui.tableNextRow()
            ImGui.tableNextColumn()
            ImGui.setCursorPosY(ImGui.getCursorPosY() + TEXT_OFFSET * unit)
            label(Component.literal(setting.label), ImGui.getContentRegionAvailX())
            if (ImGui.isItemHovered()) tooltip(setting)
            ImGui.tableNextColumn()
            editor(setting)
            ImGui.tableNextColumn()
            val isDefault = value(setting) == setting.default
            if (isDefault) ImGui.beginDisabled()
            if (ImGuiWidgets.iconButton(ImGuiIcon.UNDO, Component.translatable("assembler_core.config.reset"))) reset(setting)
            if (isDefault) ImGui.endDisabled()
            ImGui.popID()
        }
        ImGui.endTable()
    }

    private fun tooltip(setting: Setting) {
        val lines = setting.comment.lines().filter { it.isNotEmpty() }.map<String, Component> { Component.literal(it) }.toMutableList()
        if (setting.restart) lines += Component.literal(text("restart")).withStyle(ChatFormatting.GOLD)
        if (lines.isNotEmpty()) ImGuiWidgets.tooltip(lines)
    }

    private fun value(setting: Setting) = draft[setting] ?: setting.value

    private fun change(setting: Setting, value: String) {
        if (value == setting.value) draft.remove(setting) else draft[setting] = value
    }

    private fun reset(setting: Setting) {
        change(setting, setting.default)
        inputs.remove(setting.id)
    }

    private fun editor(setting: Setting) {
        val value = value(setting)
        when (setting.kind) {
            Setting.SWITCH -> {
                val state = ImBoolean(value.toBoolean())
                if (ImGuiWidgets.toggle(Component.empty(), state)) change(setting, state.get().toString())
            }
            Setting.CHOICE -> {
                ImGui.setNextItemWidth(-1F)
                if (!ImGuiWidgets.beginDropdown("value", Component.literal(value))) return
                for (option in setting.options) if (ImGuiWidgets.dropdownOption(Component.literal(option))) change(setting, option)
                ImGuiWidgets.endDropdown()
            }
            Setting.COLOR -> color(setting, value.toIntOrNull() ?: 0)
            else -> {
                val x = ImGui.getCursorScreenPosX()
                val y = ImGui.getCursorScreenPosY()
                val width = ImGui.getContentRegionAvailX()
                val input = inputs.getOrPut(setting.id) { ImString(maxOf(4096, value.length * 4 + 1)).also { it.set(value) } }
                ImGui.setNextItemWidth(-1F)
                if (ImGuiWidgets.textField("value", input)) change(setting, input.get())
                if (setting.accepts(input.get())) return
                ImGui.getWindowDrawList().addRectFilled(x, y + FIELD_HEIGHT * unit, x + width, y + (FIELD_HEIGHT + 1) * unit, ERROR_COLOR)
            }
        }
    }

    private fun color(setting: Setting, value: Int) {
        val x = ImGui.getCursorScreenPosX()
        val y = ImGui.getCursorScreenPosY()
        val width = ImGui.getContentRegionAvailX()
        val height = FIELD_HEIGHT * unit
        if (ImGui.invisibleButton("##value", width, height)) {
            pending = { Minecraft.getInstance().setScreen(ColorPickerScreen(this, value) { change(setting, it.toString()) }) }
        }
        // ImGui packs colors as 0xAABBGGRR
        val packed = (0xFF shl 24) or ((value and 0xFF) shl 16) or (value and 0xFF00) or ((value shr 16) and 0xFF)
        val list = ImGui.getWindowDrawList()
        list.addRectFilled(x, y, x + width, y + height, ImGui.getColorU32(ImGuiCol.Text))
        list.addRectFilled(x + unit, y + unit, x + width - unit, y + height - unit, packed)
        if (ImGui.isItemHovered()) ImGuiWidgets.tooltip(Component.literal("#%06X".format(value and 0xFFFFFF)))
    }

    private fun footer() {
        if (!isSettings) {
            val width = columns(2)
            if (button(Component.literal(text(if (data.argument.isEmpty()) "refresh" else "back")), "refresh", width)) show(data.panel, "")
            ImGui.sameLine()
            if (button(Component.translatable("gui.done"), "done", width)) pending = ::onClose
            return
        }
        val width = columns(3)
        if (button(Component.translatable("assembler_core.config.defaults"), "defaults", width)) data.settings.forEach(::reset)
        ImGui.sameLine()
        if (button(Component.translatable("gui.cancel"), "cancel", width)) pending = ::onClose
        ImGui.sameLine()
        val invalid = saving || draft.any { (setting, value) -> !setting.accepts(value) }
        if (invalid) ImGui.beginDisabled()
        if (button(Component.translatable("gui.done"), "done", width)) {
            if (draft.isEmpty()) pending = ::onClose else save()
        }
        if (invalid) ImGui.endDisabled()
        if (draft.keys.any { it.restart } && ImGui.isItemHovered()) ImGuiWidgets.tooltip(Component.literal(text("restart")))
    }

    /** Closes once the server says that everything is stored. */
    private fun save() {
        saving = true
        send(Request.CONFIGURE, data.panel, "", changes = draft.map { (setting, value) -> Request.Change(setting.module, setting.name, value) })
    }

    private fun label(text: Component, space: Float) {
        val line = ImGuiText.of(text).withColor(textColor())
        (if (space > 0 && line.width() > space) line.scrolling(space) else line).submit()
    }

    private fun textColor(): Int {
        val packed = ImGui.getColorU32(ImGuiCol.Text)
        return ((packed and 0xFF) shl 16) or (packed and 0xFF00) or ((packed shr 16) and 0xFF)
    }

    private fun button(label: Component, id: String, width: Float, style: ImGuiButtonStyle = ImGuiButtonStyle.NORMAL): Boolean =
        ImGuiButton.of(label).withId(id).withStyle(style).withSize(width, BUTTON_HEIGHT * unit).submit()

    private fun buttonWidth(label: String) = ImGuiText.of(Component.literal(label)).width() + 2 * PADDING * unit

    private fun columns(count: Int) = (ImGui.getContentRegionAvailX() - (count - 1) * SPACING * unit) / count

    private fun text(key: String) = data.texts[key] ?: key

    private fun show(panel: String, argument: String) = send(Request.SHOW, panel, argument)

    private fun run(command: String) = send(Request.RUN, data.panel, data.argument, command)

    private fun send(type: String, panel: String, argument: String, command: String = "", changes: List<Request.Change> = emptyList()) =
        AdminClient.send(Request(type, panel, argument, command, changes))

    private companion object {
        // In GUI units, the same as in the config screens of Assembler Core
        const val WIDTH = 360F
        const val MARGIN = 12F
        const val PADDING = 8F
        const val SPACING = 4F
        const val EDITOR_WIDTH = 150F
        const val ICON_SIZE = 16F
        const val BUTTON_HEIGHT = 18F
        const val FIELD_HEIGHT = 16F
        const val INDENT = 8F
        const val TEXT_OFFSET = 4F
        const val MIN_SUBTITLE_WIDTH = 24F
        const val FORM_BUTTON_WIDTH = 90F
        const val ERROR_COLOR = 0xFF2020C0.toInt()
    }
}
