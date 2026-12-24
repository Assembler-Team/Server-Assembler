package com.macuguita.gradle;

import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.TaskAction;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;

/** Writes the files that describe a module to its mod loader, and its mixin config. */
@CacheableTask
public abstract class GenerateModMetadata extends DefaultTask {
    @Input
    public abstract Property<ModModule> getModule();

    /** The mod that has all modules in it. */
    @Input
    public abstract Property<ModModule> getBundle();

    /** fabric, neoforge or forge. */
    @Input
    public abstract Property<String> getLoader();

    @Input
    public abstract Property<String> getModVersion();

    @Input
    public abstract Property<String> getLicense();

    /** The compatible Minecraft versions, in the loader's format. */
    @Input
    public abstract Property<String> getMinecraft();

    @Input
    public abstract Property<Integer> getJavaVersion();

    @OutputDirectory
    public abstract DirectoryProperty getOutput();

    @TaskAction
    void generate() throws IOException {
        ModModule module = getModule().get();
        switch (getLoader().get()) {
            case "fabric" -> write("fabric.mod.json", fabric(module));
            case "neoforge" -> write("META-INF/neoforge.mods.toml", toml(module, false));
            case "forge" -> {
                write("META-INF/mods.toml", toml(module, true));
                write("pack.mcmeta", """
                        {
                          "pack": {
                            "description": %s,
                            "pack_format": 15
                          }
                        }
                        """.formatted(quote(module.title())));
            }
            default -> throw new IllegalArgumentException("Unknown loader " + getLoader().get());
        }
        if (module.hasMixins()) write(module.mixinConfig(), mixins(module));
    }

    private String fabric(ModModule module) {
        StringBuilder depends = new StringBuilder();
        for (String dependency : module.depends()) {
            depends.append("    \"").append(ModModule.ROOT_ID).append('_').append(dependency)
                    .append("\": \">=").append(getModVersion().get()).append("\",\n");
        }
        String suggests = module.suggests().stream().map(id -> "    " + quote(id) + ": \"*\"").collect(Collectors.joining(",\n"));
        return """
                {
                  "schemaVersion": 1,
                  "id": %s,
                  "version": %s,
                  "name": %s,
                  "description": %s,
                  "authors": ["macuguita", "To0pa"],
                  "license": %s,
                  "environment": "*",
                  "entrypoints": {
                    "main": [{"adapter": "kotlin", "value": %s}]
                  },%s
                  "depends": {
                %s    "fabricloader": ">=0.17",
                    "minecraft": %s,
                    "fabric-api": "*",
                    "fabric-language-kotlin": ">=1.13.0"
                  }%s%s
                }
                """.formatted(quote(module.id()), quote(getModVersion().get()), quote(module.title()), quote(module.description()), quote(getLicense().get()),
                quote(module.packageName() + ".ModuleEntrypoint"), module.hasMixins() ? "\n  \"mixins\": [" + quote(module.mixinConfig()) + "]," : "",
                depends, quote(getMinecraft().get()), suggests.isEmpty() ? "" : ",\n  \"suggests\": {\n" + suggests + "\n  }",
                module.isBundle() ? "" : modMenu(module));
    }

    /**
     * Shows the modules below the bundle in Mod Menu, like those of Fabric API. Its name and description are for those
     * who only have single modules. The mod lists of Forge and NeoForge have nothing like this.
     */
    private String modMenu(ModModule module) {
        ModModule bundle = getBundle().get();
        return """
                ,
                  "custom": {
                    "modmenu": {
                      "badges": %s,
                      "parent": {
                        "id": %s,
                        "name": %s,
                        "description": %s
                      }
                    }
                  }""".formatted(array(module.library() ? List.of("library") : List.of()), quote(bundle.id()), quote(bundle.title()), quote(bundle.description()));
    }

    private String toml(ModModule module, boolean forge) {
        String required = forge ? "mandatory = true" : "type = \"required\"";
        String optional = forge ? "mandatory = false" : "type = \"optional\"";
        StringBuilder toml = new StringBuilder("""
                license = %s

                # Kotlin mods are loaded by KotlinLangForge (https://modrinth.com/mod/kotlin-lang-forge)
                modLoader = "klf"
                loaderVersion = "[1,)"

                [[mods]]
                modId = %s
                displayName = %s
                version = %s
                authors = "macuguita, To0pa"
                description = %s
                """.formatted(quote(getLicense().get()), quote(module.id()), quote(module.title()), quote(getModVersion().get()), quote(module.description())));
        // Players without the mod can join, and those with it can join servers without it
        if (forge) toml.append("displayTest = \"IGNORE_ALL_VERSION\"\n");
        // Forge reads the mixin configs from the manifest instead
        if (!forge && module.hasMixins()) toml.append("\n[[mixins]]\nconfig = ").append(quote(module.mixinConfig())).append('\n');
        dependency(toml, module, "minecraft", required, getMinecraft().get(), "NONE");
        for (String dependency : module.depends()) {
            dependency(toml, module, ModModule.ROOT_ID + "_" + dependency, required, "[" + getModVersion().get() + ",)", "AFTER");
        }
        for (String suggestion : module.suggests()) {
            dependency(toml, module, suggestion, optional, "[0,)", "AFTER");
        }
        return toml.toString();
    }

    private static void dependency(StringBuilder toml, ModModule module, String id, String type, String range, String ordering) {
        toml.append("""

                [[dependencies.%s]]
                modId = %s
                %s
                versionRange = %s
                ordering = "%s"
                side = "BOTH"
                """.formatted(module.id(), quote(id), type, quote(range), ordering));
    }

    private String mixins(ModModule module) {
        String refmap = getLoader().get().equals("forge") ? "\n  \"refmap\": " + quote(module.refmap()) + "," : "";
        return """
                {
                  "required": true,
                  "package": "%s.mixin",%s
                  "compatibilityLevel": "JAVA_%d",
                  "mixins": %s,
                  "injectors": {
                    "defaultRequire": 1
                  }
                }
                """.formatted(module.packageName(), refmap, getJavaVersion().get(), array(module.mixins()));
    }

    private static String array(List<String> values) {
        return values.stream().map(GenerateModMetadata::quote).collect(Collectors.joining(", ", "[", "]"));
    }

    private static String quote(String value) {
        return '"' + value.replace("\\", "\\\\").replace("\"", "\\\"") + '"';
    }

    private void write(String name, String content) throws IOException {
        Path file = getOutput().get().getAsFile().toPath().resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, content);
    }
}
