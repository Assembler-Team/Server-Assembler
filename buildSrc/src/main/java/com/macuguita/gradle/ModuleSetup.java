package com.macuguita.gradle;

import org.gradle.api.Project;
import org.gradle.api.artifacts.Configuration;
import org.gradle.api.file.DuplicatesStrategy;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.SourceSetContainer;
import org.gradle.api.tasks.TaskProvider;
import org.gradle.api.tasks.bundling.Jar;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** The part of the build that is the same on every mod loader: source sets, metadata and jars of the modules. */
public final class ModuleSetup {
    private final Project project;
    private final String loader;
    private final String modVersion;
    private final SourceSetContainer sourceSets;
    public final List<ModModule> modules;
    public final ModModule bundle;

    public ModuleSetup(Project project, String loader, String modVersion, String license, String minecraft, int javaVersion) {
        this.project = project;
        this.loader = loader;
        this.modVersion = modVersion;
        this.sourceSets = project.getExtensions().getByType(SourceSetContainer.class);
        this.modules = ModModule.load(project.getRootProject().file("src").toPath());
        this.bundle = ModModule.bundle("Server Assembler", "Server utilities that work with vanilla clients: homes, teleport requests, warps, player management and a Discord bridge", modules);

        SourceSet main = sourceSets.getByName("main");
        for (ModModule module : modules) {
            SourceSet set = sourceSets.create(module.name());
            // Minecraft and the libraries are declared once, on the main source set
            set.setCompileClasspath(set.getCompileClasspath().plus(main.getCompileClasspath()));
            // but a module only sees the modules it says it depends on
            for (ModModule dependency : ModModule.closure(module, modules)) {
                set.setCompileClasspath(set.getCompileClasspath().plus(sourceSets.getByName(dependency.name()).getOutput()));
            }
        }
        List<ModModule> all = new ArrayList<>(modules);
        all.add(bundle);
        for (ModModule module : all) {
            TaskProvider<GenerateModMetadata> metadata = project.getTasks().register(taskName("generate", module, "Metadata"), GenerateModMetadata.class, task -> {
                task.getModule().set(module);
                task.getBundle().set(bundle);
                task.getLoader().set(loader);
                task.getModVersion().set(modVersion);
                task.getLicense().set(license);
                task.getMinecraft().set(minecraft);
                task.getJavaVersion().set(javaVersion);
                task.getOutput().set(project.getLayout().getBuildDirectory().dir("generated/metadata/" + module.name()));
            });
            sourceSet(module).getResources().srcDir(metadata);
        }
        for (ModModule module : modules) {
            project.getTasks().register(module.name() + "Jar", Jar.class, task -> {
                task.setGroup("build");
                task.setDescription("Builds the jar of the module " + module.name());
                task.from(sourceSet(module).getOutput());
                task.getArchiveBaseName().set(archiveName(module));
                task.setDuplicatesStrategy(DuplicatesStrategy.FAIL);
            });
        }
        // Every jar is distributed on its own, so each has the licence
        project.getTasks().withType(Jar.class).matching(task -> !task.getName().equals("libraryModJar")).configureEach(task ->
                task.from(project.getRootProject().file("LICENSE"), spec -> spec.rename(name -> "LICENSE_server_assembler")));
        // The sources of the bundle are those of all modules
        project.getTasks().withType(Jar.class).matching(task -> task.getName().equals("sourcesJar")).configureEach(task -> {
            task.setDuplicatesStrategy(DuplicatesStrategy.EXCLUDE);
            for (ModModule module : modules) task.from(sourceSet(module).getAllSource());
        });
    }

    public SourceSet sourceSet(ModModule module) {
        return sourceSets.getByName(module.name());
    }

    public TaskProvider<Jar> jar(ModModule module) {
        return project.getTasks().named(module.name() + "Jar", Jar.class);
    }

    public String archiveName(ModModule module) {
        return module.id() + "-" + loader;
    }

    /** Nests {@code jars} (each {@code group:artifact:version} and its file) in a Forge or NeoForge jar. */
    public void jarJar(TaskProvider<? extends Jar> outer, String name, Map<String, ? extends Object> jars) {
        List<String> entries = new ArrayList<>();
        jars.keySet().forEach(notation -> entries.add(notation + ":" + fileName(notation)));
        TaskProvider<GenerateJarJarMetadata> metadata = project.getTasks().register("generate" + capitalize(name) + "JarJar", GenerateJarJarMetadata.class, task -> {
            task.getEntries().set(entries);
            task.getOutput().set(project.getLayout().getBuildDirectory().dir("generated/nested-jars/" + name));
        });
        outer.configure(task -> {
            task.from(metadata);
            jars.forEach((notation, file) -> {
                String fileName = fileName(notation);
                task.from(file, spec -> {
                    spec.into("META-INF/jarjar");
                    spec.rename(old -> fileName);
                });
            });
        });
    }

    /** Makes a Fabric mod of a library, given as a configuration with only its jar. */
    public TaskProvider<Jar> libraryMod(String name, String modId, String version, Configuration library) {
        String metadata = """
                {"schemaVersion": 1, "id": "%s", "version": "%s", "name": "%s", "custom": {"modmenu": {"badges": ["library"]}}}
                """.formatted(modId, version, name);
        return project.getTasks().register("libraryModJar", Jar.class, task -> {
            task.getArchiveBaseName().set(name);
            task.getArchiveVersion().set(version);
            task.getDestinationDirectory().set(project.getLayout().getBuildDirectory().dir("devlibs"));
            task.from(project.zipTree(library.getElements().map(files -> files.iterator().next())));
            task.from(project.getResources().getText().fromString(metadata), spec -> spec.rename(".+", "fabric.mod.json"));
            task.exclude("META-INF/MANIFEST.MF");
        });
    }

    public String notation(ModModule module) {
        return "com.macuguita:" + archiveName(module) + ":" + modVersion;
    }

    private static String fileName(String notation) {
        String[] parts = notation.split(":");
        return parts[1] + "-" + parts[2] + ".jar";
    }

    private static String taskName(String prefix, ModModule module, String suffix) {
        return prefix + capitalize(module.name()) + suffix;
    }

    private static String capitalize(String name) {
        return Character.toUpperCase(name.charAt(0)) + name.substring(1);
    }
}
