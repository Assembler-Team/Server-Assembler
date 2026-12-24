package com.macuguita.server_assembler.admin

import com.macuguita.assembler_core.api.config.ConfigColor
import com.macuguita.assembler_core.api.config.ConfigComment
import com.macuguita.assembler_core.api.config.ConfigRange
import com.macuguita.assembler_core.api.config.ConfigRestartRequired
import com.macuguita.server_assembler.admin.network.Request
import com.macuguita.server_assembler.admin.network.ScreenData.Setting
import com.macuguita.server_assembler.base.config.ModuleConfigs
import com.macuguita.server_assembler.base.config.Secret
import java.lang.reflect.Field
import java.lang.reflect.Modifier

/** Shows and changes the settings of the modules. Settings marked as [Secret] are neither shown nor changed. */
internal object ConfigEditor {
    fun settings(): List<Setting> = ModuleConfigs.all.flatMap { (module, file) ->
        val holder = file.get()
        val defaults = holder.javaClass.getDeclaredConstructor().newInstance()
        fields(holder).mapNotNull { field ->
            val kind = kind(field) ?: return@mapNotNull null
            val range = field.getAnnotation(ConfigRange::class.java)
            Setting(
                module, field.name, label(field.name),
                field.getAnnotation(ConfigComment::class.java)?.value?.joinToString("\n").orEmpty(),
                kind, field.get(holder).toString(), field.get(defaults).toString(),
                field.type.enumConstants?.map { it.toString() }.orEmpty(),
                field.isAnnotationPresent(ConfigRestartRequired::class.java),
                field.type == Int::class.javaPrimitiveType || field.type == Long::class.javaPrimitiveType,
                range?.min ?: -Double.MAX_VALUE, range?.max ?: Double.MAX_VALUE,
            )
        }
    }

    /** Changes all of them, or none if a value is not valid, which is then returned. */
    fun change(changes: List<Request.Change>): Request.Change? {
        val parsed = changes.map { change ->
            val file = ModuleConfigs.all[change.module] ?: return change
            val field = fields(file.get()).find { it.name == change.setting && kind(it) != null } ?: return change
            Triple(file, field, parse(field, change.value) ?: return change)
        }
        for ((file, field, value) in parsed) field.set(file.get(), value)
        parsed.map { it.first }.distinct().forEach { it.save() }
        return null
    }

    /** The value as it is in the file, where colors are not plain numbers. */
    fun display(change: Request.Change): String {
        val field = ModuleConfigs.all[change.module]?.let { fields(it.get()) }?.find { it.name == change.setting }
        val color = change.value.toIntOrNull()
        return if (color != null && field?.isAnnotationPresent(ConfigColor::class.java) == true) "#%06X".format(color) else change.value
    }

    private fun parse(field: Field, value: String): Any? {
        val number = value.toDoubleOrNull()
        if (number != null && field.type.isPrimitive) {
            val range = field.getAnnotation(ConfigRange::class.java)
            if (!number.isFinite() || range != null && number !in range.min..range.max) return null
            if (field.isAnnotationPresent(ConfigColor::class.java) && number !in 0.0..0xFFFFFF.toDouble()) return null
        }
        return when (field.type) {
            Boolean::class.javaPrimitiveType -> value.toBooleanStrictOrNull()
            Int::class.javaPrimitiveType -> value.toIntOrNull()
            Long::class.javaPrimitiveType -> value.toLongOrNull()
            Float::class.javaPrimitiveType -> number?.toFloat()
            Double::class.javaPrimitiveType -> number
            String::class.java -> value
            else -> field.type.enumConstants?.find { it.toString() == value }
        }
    }

    private fun kind(field: Field): String? = when (field.type) {
        Boolean::class.javaPrimitiveType -> Setting.SWITCH
        Int::class.javaPrimitiveType -> if (field.isAnnotationPresent(ConfigColor::class.java)) Setting.COLOR else Setting.NUMBER
        Long::class.javaPrimitiveType, Float::class.javaPrimitiveType, Double::class.javaPrimitiveType -> Setting.NUMBER
        String::class.java -> Setting.TEXT
        // Lists and groups of settings can only be changed in the file
        else -> if (field.type.isEnum) Setting.CHOICE else null
    }

    private fun fields(holder: Any): List<Field> = holder.javaClass.declaredFields
        .filter { !Modifier.isStatic(it.modifiers) && !it.isSynthetic && !it.isAnnotationPresent(Secret::class.java) }
        .onEach { it.isAccessible = true }

    /** `maxDefaultHomes` becomes `Max default homes`. */
    private fun label(name: String): String =
        name.replace(Regex("(?<=[a-z0-9])(?=[A-Z])"), " ").lowercase().replaceFirstChar(Char::uppercase)
}
