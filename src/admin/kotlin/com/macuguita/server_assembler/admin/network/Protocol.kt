package com.macuguita.server_assembler.admin.network

import com.mojang.serialization.Codec
import com.mojang.serialization.codecs.RecordCodecBuilder

// What the server and the client tell each other, as JSON.

/** A request from the client. [type] is one of the constants. */
internal class Request(
    val type: String,
    /** The panel to show afterwards, and its argument. */
    val panel: String,
    val argument: String,
    /** For [RUN], without a slash. */
    val command: String,
    /** For [CONFIGURE]. */
    val changes: List<Change>,
) {
    class Change(val module: String, val setting: String, val value: String) {
        companion object {
            val CODEC: Codec<Change> = RecordCodecBuilder.create { instance ->
                instance.group(
                    Codec.STRING.fieldOf("module").forGetter(Change::module),
                    Codec.STRING.fieldOf("setting").forGetter(Change::setting),
                    Codec.STRING.fieldOf("value").forGetter(Change::value),
                ).apply(instance, ::Change)
            }
        }
    }

    companion object {
        const val SHOW = "show"
        const val RUN = "run"
        const val CONFIGURE = "configure"

        val CODEC: Codec<Request> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.STRING.fieldOf("type").forGetter(Request::type),
                Codec.STRING.fieldOf("panel").forGetter(Request::panel),
                Codec.STRING.fieldOf("argument").forGetter(Request::argument),
                Codec.STRING.fieldOf("command").forGetter(Request::command),
                Change.CODEC.listOf().fieldOf("changes").forGetter(Request::changes),
            ).apply(instance, ::Request)
        }
    }
}

/** What the screen shows. */
internal class ScreenData(
    /** Whether to open the screen, else it only changes one that is still open. */
    val open: Boolean,
    val tabs: List<Tab>,
    val panel: String,
    val argument: String,
    val heading: String,
    val empty: String,
    val rows: List<Row>,
    val forms: List<Form>,
    val settings: List<Setting>,
    /** If a setting could not be changed. */
    val error: String,
    /** The texts of the screen itself, in the language of the player. */
    val texts: Map<String, String>,
) {
    class Tab(val id: String, val title: String) {
        companion object {
            val CODEC: Codec<Tab> = RecordCodecBuilder.create { instance ->
                instance.group(
                    Codec.STRING.fieldOf("id").forGetter(Tab::id),
                    Codec.STRING.fieldOf("title").forGetter(Tab::title),
                ).apply(instance, ::Tab)
            }
        }
    }

    class Row(val title: String, val subtitle: String, val actions: List<Action>) {
        companion object {
            val CODEC: Codec<Row> = RecordCodecBuilder.create { instance ->
                instance.group(
                    Codec.STRING.fieldOf("title").forGetter(Row::title),
                    Codec.STRING.fieldOf("subtitle").forGetter(Row::subtitle),
                    Action.CODEC.listOf().fieldOf("actions").forGetter(Row::actions),
                ).apply(instance, ::Row)
            }
        }
    }

    class Action(val label: String, val command: String, val panel: String, val argument: String, val confirm: Boolean) {
        companion object {
            val CODEC: Codec<Action> = RecordCodecBuilder.create { instance ->
                instance.group(
                    Codec.STRING.fieldOf("label").forGetter(Action::label),
                    Codec.STRING.fieldOf("command").forGetter(Action::command),
                    Codec.STRING.fieldOf("panel").forGetter(Action::panel),
                    Codec.STRING.fieldOf("argument").forGetter(Action::argument),
                    Codec.BOOL.fieldOf("confirm").forGetter(Action::confirm),
                ).apply(instance, ::Action)
            }
        }
    }

    class Form(val label: String, val command: String, val fields: List<Field>) {
        companion object {
            val CODEC: Codec<Form> = RecordCodecBuilder.create { instance ->
                instance.group(
                    Codec.STRING.fieldOf("label").forGetter(Form::label),
                    Codec.STRING.fieldOf("command").forGetter(Form::command),
                    Field.CODEC.listOf().fieldOf("fields").forGetter(Form::fields),
                ).apply(instance, ::Form)
            }
        }
    }

    class Field(val label: String, val default: String) {
        companion object {
            val CODEC: Codec<Field> = RecordCodecBuilder.create { instance ->
                instance.group(
                    Codec.STRING.fieldOf("label").forGetter(Field::label),
                    Codec.STRING.fieldOf("default").forGetter(Field::default),
                ).apply(instance, ::Field)
            }
        }
    }

    class Setting(
        val module: String, val name: String, val label: String, val comment: String, val kind: String, val value: String, val default: String,
        /** For [CHOICE]. */
        val options: List<String>,
        val restart: Boolean,
        /** For [NUMBER]. */
        val isWhole: Boolean,
        val min: Double,
        val max: Double,
    ) {
        val id get() = "$module.$name"

        /** The server checks this too, but the screen can show it at once. */
        fun accepts(value: String): Boolean {
            if (kind != NUMBER) return true
            val number = (if (isWhole) value.toLongOrNull()?.toDouble() else value.toDoubleOrNull()) ?: return false
            return number in min..max
        }

        companion object {
            const val SWITCH = "switch"
            const val NUMBER = "number"
            const val TEXT = "text"
            const val COLOR = "color"
            const val CHOICE = "choice"

            val CODEC: Codec<Setting> = RecordCodecBuilder.create { instance ->
                instance.group(
                    Codec.STRING.fieldOf("module").forGetter(Setting::module),
                    Codec.STRING.fieldOf("name").forGetter(Setting::name),
                    Codec.STRING.fieldOf("label").forGetter(Setting::label),
                    Codec.STRING.fieldOf("comment").forGetter(Setting::comment),
                    Codec.STRING.fieldOf("kind").forGetter(Setting::kind),
                    Codec.STRING.fieldOf("value").forGetter(Setting::value),
                    Codec.STRING.fieldOf("default").forGetter(Setting::default),
                    Codec.STRING.listOf().fieldOf("options").forGetter(Setting::options),
                    Codec.BOOL.fieldOf("restart").forGetter(Setting::restart),
                    Codec.BOOL.fieldOf("isWhole").forGetter(Setting::isWhole),
                    Codec.DOUBLE.fieldOf("min").forGetter(Setting::min),
                    Codec.DOUBLE.fieldOf("max").forGetter(Setting::max),
                ).apply(instance, ::Setting)
            }
        }
    }

    companion object {
        val CODEC: Codec<ScreenData> = RecordCodecBuilder.create { instance ->
            instance.group(
                Codec.BOOL.fieldOf("open").forGetter(ScreenData::open),
                Tab.CODEC.listOf().fieldOf("tabs").forGetter(ScreenData::tabs),
                Codec.STRING.fieldOf("panel").forGetter(ScreenData::panel),
                Codec.STRING.fieldOf("argument").forGetter(ScreenData::argument),
                Codec.STRING.fieldOf("heading").forGetter(ScreenData::heading),
                Codec.STRING.fieldOf("empty").forGetter(ScreenData::empty),
                Row.CODEC.listOf().fieldOf("rows").forGetter(ScreenData::rows),
                Form.CODEC.listOf().fieldOf("forms").forGetter(ScreenData::forms),
                Setting.CODEC.listOf().fieldOf("settings").forGetter(ScreenData::settings),
                Codec.STRING.fieldOf("error").forGetter(ScreenData::error),
                Codec.unboundedMap(Codec.STRING, Codec.STRING).fieldOf("texts").forGetter(ScreenData::texts),
            ).apply(instance, ::ScreenData)
        }
    }
}
