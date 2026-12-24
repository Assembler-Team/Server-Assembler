package com.macuguita.gradle;

import java.io.IOException;
import java.io.Reader;
import java.io.Serializable;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * One module of the mod. Every directory of {@code src/} with a {@code module.properties} is a source set
 * that is built into a mod jar of its own. The {@code main} source set is the mod that bundles them all.
 * A {@code library} does nothing for players by itself.
 */
public record ModModule(String name, String title, String description, List<String> depends, List<String> suggests,
                        List<String> mixins, boolean library) implements Serializable {
    public static final String ROOT_ID = "server_assembler";
    public static final String ROOT_PACKAGE = "com.macuguita.server_assembler";

    public boolean isBundle() {
        return name.equals("main");
    }

    /** The mod id. */
    public String id() {
        return isBundle() ? ROOT_ID : ROOT_ID + "_" + name;
    }

    public String packageName() {
        return isBundle() ? ROOT_PACKAGE : ROOT_PACKAGE + "." + name;
    }

    public boolean hasMixins() {
        return !mixins.isEmpty();
    }

    public String mixinConfig() {
        return id() + ".mixins.json";
    }

    public String refmap() {
        return id() + ".refmap.json";
    }

    /** All modules but the bundle, each after the ones it depends on. */
    public static List<ModModule> load(Path src) {
        Map<String, ModModule> found = new TreeMap<>();
        try (Stream<Path> directories = Files.list(src)) {
            for (Path directory : directories.sorted().toList()) {
                Path file = directory.resolve("module.properties");
                if (Files.isRegularFile(file)) {
                    ModModule module = read(directory.getFileName().toString(), file);
                    found.put(module.name(), module);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        Map<String, ModModule> sorted = new LinkedHashMap<>();
        found.keySet().forEach(name -> visit(name, found, sorted, new ArrayList<>()));
        return List.copyOf(sorted.values());
    }

    /** The names of all modules that {@code module} needs, its dependencies' own ones included. */
    public static List<ModModule> closure(ModModule module, List<ModModule> all) {
        List<ModModule> result = new ArrayList<>();
        // `all` is sorted, so going backwards sees a module before the ones it depends on
        List<String> wanted = new ArrayList<>(module.depends());
        for (int i = all.size() - 1; i >= 0; i--) {
            ModModule candidate = all.get(i);
            if (wanted.contains(candidate.name())) {
                result.add(candidate);
                wanted.addAll(candidate.depends());
            }
        }
        return result;
    }

    public static ModModule bundle(String title, String description, List<ModModule> modules) {
        return new ModModule("main", title, description, modules.stream().map(ModModule::name).toList(),
                List.of(), List.of(), false);
    }

    private static void visit(String name, Map<String, ModModule> found, Map<String, ModModule> sorted, List<String> path) {
        if (sorted.containsKey(name)) return;
        if (path.contains(name)) throw new IllegalStateException("Modules depend on each other: " + path + " -> " + name);
        ModModule module = found.get(name);
        if (module == null) throw new IllegalStateException("Module " + path + " depends on '" + name + "', which does not exist");
        path.add(name);
        module.depends().forEach(dependency -> visit(dependency, found, sorted, path));
        path.remove(path.size() - 1);
        sorted.put(name, module);
    }

    private static ModModule read(String name, Path file) throws IOException {
        Properties properties = new Properties();
        try (Reader reader = Files.newBufferedReader(file)) {
            properties.load(reader);
        }
        return new ModModule(name, require(properties, "name", file), require(properties, "description", file),
                list(properties, "depends"), list(properties, "suggests"), list(properties, "mixins"),
                Boolean.parseBoolean(properties.getProperty("library")));
    }

    private static String require(Properties properties, String key, Path file) {
        String value = properties.getProperty(key);
        if (value == null) throw new IllegalStateException(file + " has no '" + key + "'");
        return value;
    }

    private static List<String> list(Properties properties, String key) {
        return Arrays.stream(properties.getProperty(key, "").split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
    }
}
