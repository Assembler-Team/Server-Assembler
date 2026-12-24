import com.macuguita.gradle.ModModule
import com.macuguita.gradle.ModuleSetup
import me.modmuss50.mpp.ReleaseType
import dev.kikugie.stonecutter.controller.task.StonecutterTaskMutexService
import net.fabricmc.loom.task.RemapJarTask

plugins {
    // This plugin applies the correct loom variant based on the Minecraft version
    id("dev.kikugie.loom-back-compat")
    id("me.modmuss50.mod-publish-plugin")
    `maven-publish`
    kotlin("jvm")
    alias(ft.plugins.default)
}

// DO NOT set group = ...!
version = "${sc.properties["mod.version"]}+${sc.current.version}"
base.archivesName = "${sc.properties["mod.id"]}-fabric"

val requiredJava: JavaVersion = when {
    sc.current.parsed >= "26.1" -> JavaVersion.VERSION_25
    sc.current.parsed >= "1.20.5" -> JavaVersion.VERSION_21
    sc.current.parsed >= "1.18" -> JavaVersion.VERSION_17
    sc.current.parsed >= "1.17" -> JavaVersion.VERSION_16
    else -> JavaVersion.VERSION_1_8
}

// This can be used for publishing on Modrinth and Curseforge
val compatibleVersions: List<String> = sc.properties.rawOrNull("mod", "mc_releases")
    ?.asList().orEmpty().map { it.toString() }

// The modules in `src/`, see `src/*/module.properties`
val setup = ModuleSetup(
    project, "fabric", sc.properties["mod.version"], sc.properties["mod.license"], sc.properties["mod.mc_compat"], requiredJava.majorVersion.toInt()
)

loom {
    mods {
        for (module in setup.modules + setup.bundle) register(module.id()) { sourceSet(setup.sourceSet(module)) }
    }

    decompilerOptions.named("vineflower") {
        options.put("mark-corresponding-synthetics", "1") // Adds names to lambdas - useful for mixins
    }

    runConfigs.all {
        preferGradleTask = true
        generateRunConfig = true
        runDirectory = rootProject.file("run") // Shares the run directory between versions
        jvmArguments.add("-Dmixin.debug.export=true") // Exports transformed classes for debugging
    }
}

fletchingTable {
    // Converts language files in `assets/*/lang/` to Json
    for (module in setup.modules) lang.configure(setup.sourceSet(module)) {}
}

dependencies {
    // Minecraft only has it since 26.1
    compileOnly("org.jspecify:jspecify:1.0.0")
    /**
     * Fetches only the required Fabric API modules to not waste time downloading all of them for each version.
     * @see <a href="https://github.com/FabricMC/fabric">List of Fabric API modules</a>
     */
    fun fapi(vararg modules: String) {
        for (it in modules) modImplementation(fabricApi.module(it, sc.properties["deps.fabric_api"]))
    }

    minecraft("com.mojang:minecraft:${sc.current.version}")
    // Applies Mojang Mappings on obfuscated versions
    loomx.applyMojangMappings()

    // Use `mod{dependency type}` even on 26.1+ - loom-back-compat converts them
    modImplementation("net.fabricmc:fabric-loader:${sc.properties["deps.fabric_loader"]}")
    fapi(
        "fabric-lifecycle-events-v1", "fabric-command-api-v2", "fabric-networking-api-v1", "fabric-message-api-v1",
        "fabric-entity-events-v1", "fabric-data-attachment-api-v1"
    )
    // The mod asks for all of Fabric API, which is what players install
    modLocalRuntime("net.fabricmc.fabric-api:fabric-api:${sc.properties["deps.fabric_api"]}")
    // Bundles the Kotlin runtime and standard library
    modImplementation("net.fabricmc:fabric-language-kotlin:${sc.properties["deps.fabric_kotlin"]}")

    implementation("com.macuguita:assembler-config:${sc.properties["deps.assembler_config"]}")
    // Only for the client side of the admin module, which works without it too
    modCompileOnly("com.macuguita:assembler_core-fabric:${sc.properties["deps.assembler_core"]}")

    for (module in setup.modules) runtimeOnly(setup.sourceSet(module).output)
}

java {
    withSourcesJar()
    targetCompatibility = requiredJava
    sourceCompatibility = requiredJava

    toolchain {
        vendor = JvmVendorSpec.ADOPTIUM
        languageVersion = JavaLanguageVersion.of(requiredJava.majorVersion)
    }
}

tasks {
    register<Copy>("buildAndCollect") {
        group = "build"
        description = "Builds mod jars and copies results to `build/libs/{mod version}/`"

        inputs.property("version", sc.properties["mod.version"])
        // loomx.mod(Sources)Jar returns the jar task for the applied loom variant
        from(loomx.modJar.flatMap { it.archiveFile }, loomx.modSourcesJar.flatMap { it.archiveFile })
        // The modules, for those who want only some of them
        into("modules") { from(moduleJars.values.map { jar -> jar.flatMap { it.archiveFile } }) }
        into(rootProject.layout.buildDirectory.file("libs/${sc.properties["mod.version"]}"))
    }

    withType<AbstractPublishToMaven>().configureEach {
        usesService(StonecutterTaskMutexService.create(gradle, name))
    }
}

// Minecraft is obfuscated before 26.1, so the jar of every module is remapped like the one of the bundle
val moduleJars: Map<ModModule, TaskProvider<out org.gradle.jvm.tasks.Jar>> = setup.modules.associateWith { module ->
    val jar = setup.jar(module)
    if (sc.current.parsed >= "26.1") jar
    else {
        jar.configure {
            archiveClassifier = "dev"
            destinationDirectory = layout.buildDirectory.dir("devlibs")
        }
        tasks.register<RemapJarTask>("remap${module.name().replaceFirstChar(Char::uppercase)}Jar") {
            inputFile = jar.flatMap { it.archiveFile }
            archiveBaseName = setup.archiveName(module)
            classpath.from(setup.sourceSet(module).compileClasspath)
            // Each loads all of Minecraft, so together they would run out of memory
            usesService(StonecutterTaskMutexService.create(gradle, "remapModules"))
        }
    }
}

// Fabric Loader only loads nested jars that are mods. Has the id that Loom's `include` would give it,
// so that only one copy is loaded if another mod, such as Assembler Core, bundles it as well.
val configLibrary: Configuration by configurations.creating { isTransitive = false }
dependencies { configLibrary("com.macuguita:assembler-config:${sc.properties["deps.assembler_config"]}") }
val configLibraryMod = setup.libraryMod("assembler-config", "com_macuguita_assembler-config", sc.properties["deps.assembler_config"], configLibrary)
loom.nestJars(moduleJars.entries.first { it.key.name() == "base" }.value, files(configLibraryMod))
loom.nestJars(loomx.modJar, files(moduleJars.values))

tasks.assemble { dependsOn(moduleJars.values) }

publishMods {
    val modrinthToken: String? = env.fetchOrNull("MODRINTH_TOKEN")
    val publishMr: Boolean = sc.properties.getAs("publish.modrinth")
    val curseforgeToken: String? = env.fetchOrNull("CURSEFORGE_TOKEN")
    val publishCf: Boolean = sc.properties.getAs("publish.curseforge")
    val releaseToken: String? = env.fetchOrNull("GITHUB_TOKEN")
    val publishRelease: Boolean = sc.properties.getAs("publish.github")

    dryRun = sc.properties.getAs<Boolean>("publish.dry_run")
        || (publishMr && modrinthToken == null)
        || (publishCf && curseforgeToken == null)
        || (publishRelease && releaseToken == null)
    type = ReleaseType.of(sc.properties["publish.status"])
    file = loomx.modJar.flatMap { it.archiveFile }
    additionalFiles.from(loomx.modSourcesJar.flatMap { it.archiveFile })
    displayName = "${sc.properties["mod.name"]} Fabric ${sc.properties["mod.version"]} for ${sc.current.version}"
    changelog = providers.fileContents(rootProject.layout.projectDirectory.file("CHANGELOG-latest.md")).asText
    modLoaders.add("fabric")

    if (publishMr) modrinth {
        projectId = sc.properties["publish.modrinth_id"]
        accessToken = modrinthToken
        minecraftVersions.addAll(compatibleVersions)
        requires("fabric-api", "fabric-language-kotlin")
    }

    if (publishCf) curseforge {
        projectId = sc.properties["publish.curseforge_id"]
        accessToken = curseforgeToken
        minecraftVersions.addAll(compatibleVersions)
        client = true
        server = true
        requires("fabric-api", "fabric-language-kotlin")
    }

    if (publishRelease) github {
        accessToken = releaseToken
        parent(rootProject.tasks.named("publishGithub"))
    }
}

publishing {
    repositories {
        val mavenUsername: String? = env.fetchOrNull("MAVEN_USERNAME")
        val mavenPassword: String? = env.fetchOrNull("MAVEN_PASSWORD")
        if (sc.properties.getAs<Boolean>("publish.maven") && mavenUsername != null && mavenPassword != null) maven(sc.properties["publish.maven_url"]) {
            name = "Maven"
            credentials {
                username = mavenUsername
                password = mavenPassword
            }
        }
    }

    publications {
        register<MavenPublication>("maven") {
            groupId = "com.macuguita"
            artifactId = "${sc.properties["mod.id"]}-fabric"
            from(components["java"])
        }
        for ((module, jar) in moduleJars) register<MavenPublication>(module.name()) {
            groupId = "com.macuguita"
            artifactId = setup.archiveName(module)
            artifact(jar)
        }
    }
}
