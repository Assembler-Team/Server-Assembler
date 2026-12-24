package com.macuguita.server_assembler.base.config

import com.macuguita.assembler_core.api.config.AssemblerConfigs
import com.macuguita.assembler_core.api.config.ConfigFile
import com.macuguita.server_assembler.base.Loader
import java.util.function.Supplier

/** A setting that must not leave the server, such as a password or token. Operators do not see it on their screens. */
@Target(AnnotationTarget.FIELD)
@Retention(AnnotationRetention.RUNTIME)
annotation class Secret

/** The settings of all modules, which are stored in `config/server_assembler/`. */
object ModuleConfigs {
    private val files = LinkedHashMap<String, ConfigFile<*>>()

    /** By module name. */
    val all: Map<String, ConfigFile<*>> get() = files

    /** Reads the settings of the module [name], creating the file if there is none. */
    fun <T : Any> register(name: String, defaults: () -> T): ConfigFile<T> =
        AssemblerConfigs.builder(Loader.configDir, "server_assembler", Supplier(defaults))
            .name(name).folder("server_assembler").register()
            .also { files[name] = it }
}
