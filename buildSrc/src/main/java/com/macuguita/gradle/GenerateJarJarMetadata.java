package com.macuguita.gradle;

import org.gradle.api.DefaultTask;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.provider.ListProperty;
import org.gradle.api.tasks.CacheableTask;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.TaskAction;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Collectors;

/** Writes the list of nested jars that Forge and NeoForge load, for jars that this build nests by itself. */
@CacheableTask
public abstract class GenerateJarJarMetadata extends DefaultTask {
    /** Each entry is {@code group:artifact:version:file name}. */
    @Input
    public abstract ListProperty<String> getEntries();

    @OutputDirectory
    public abstract DirectoryProperty getOutput();

    @TaskAction
    void generate() throws IOException {
        String jars = getEntries().get().stream().map(entry -> {
            String[] parts = entry.split(":", 4);
            return """
                        {
                          "identifier": {"group": "%s", "artifact": "%s"},
                          "version": {"range": "[%s,)", "artifactVersion": "%s"},
                          "path": "META-INF/jarjar/%s",
                          "isObfuscated": false
                        }""".formatted(parts[0], parts[1], parts[2], parts[2], parts[3]);
        }).collect(Collectors.joining(",\n"));
        Path file = getOutput().get().getAsFile().toPath().resolve("META-INF/jarjar/metadata.json");
        Files.createDirectories(file.getParent());
        Files.writeString(file, "{\n  \"jars\": [\n" + jars + "\n  ]\n}\n");
    }
}
