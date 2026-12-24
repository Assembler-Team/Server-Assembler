import com.macuguita.gradle.ModModule
import com.macuguita.gradle.ModuleSetup
import me.modmuss50.mpp.ReleaseType
import dev.kikugie.stonecutter.controller.task.StonecutterTaskMutexService
import net.neoforged.moddevgradle.legacyforge.tasks.RemapJar

plugins {
    id("net.neoforged.moddev.legacyforge")
    id("me.modmuss50.mod-publish-plugin")
    `maven-publish`
    kotlin("jvm")
    alias(ft.plugins.default)
}

// DO NOT set group = ...!
version = "${sc.properties["mod.version"]}+${sc.current.version}"
base.archivesName = "${sc.properties["mod.id"]}-forge"

val requiredJava: JavaVersion = when {
    sc.current.parsed >= "1.18" -> JavaVersion.VERSION_17
    else -> JavaVersion.VERSION_16
}

// This can be used for publishing on Modrinth and Curseforge
val compatibleVersions: List<String> = sc.properties.rawOrNull("mod", "mc_releases")
    ?.asList().orEmpty().map { it.toString() }

// The modules in `src/`, see `src/*/module.properties`
val setup = ModuleSetup(
    project, "forge", sc.properties["mod.version"], sc.properties["mod.license"], sc.properties["mod.mc_compat"], requiredJava.majorVersion.toInt()
)

val mixinExtras: Configuration by configurations.creating { isTransitive = false }
val configLibrary: Configuration by configurations.creating { isTransitive = false }

dependencies {
    // Minecraft only has it since 26.1
    compileOnly("org.jspecify:jspecify:1.0.0")
    configLibrary("com.macuguita:assembler-config:${sc.properties["deps.assembler_config"]}")
    for (module in setup.modules.filter { it.hasMixins() }) {
        val processor = setup.sourceSet(module).annotationProcessorConfigurationName
        processor("org.spongepowered:mixin:${sc.properties["deps.mixin"]}:processor")
        processor("io.github.llamalad7:mixinextras-common:${sc.properties["deps.mixinextras"]}")
    }
    compileOnly("io.github.llamalad7:mixinextras-common:${sc.properties["deps.mixinextras"]}")
    implementation("io.github.llamalad7:mixinextras-forge:${sc.properties["deps.mixinextras"]}")
    mixinExtras("io.github.llamalad7:mixinextras-forge:${sc.properties["deps.mixinextras"]}")
    modImplementation("dev.nyon:KotlinLangForge:${sc.properties["deps.kotlin_forge"]}")
    implementation("com.macuguita:assembler-config:${sc.properties["deps.assembler_config"]}")
    // Only for the client side of the admin module, which works without it too
    modCompileOnly("com.macuguita:assembler_core-forge:${sc.properties["deps.assembler_core"]}")
    // Remapping drops the libraries that are not mods
    compileOnly("com.macuguita:assembler-imgui-binding:1.90.0+assembler.1") { isTransitive = false }

    for (module in setup.modules) runtimeOnly(setup.sourceSet(module).output)
}

legacyForge {
    enable {
        forgeVersion = sc.properties["deps.forge_loader"]
    }

    mods {
        for (module in setup.modules + setup.bundle) register(module.id()) { sourceSet(setup.sourceSet(module)) }
    }

    runs {
        register("client") {
            gameDirectory = rootProject.file("run") // Shares the run directory between versions
            client()
        }

        register("server") {
            gameDirectory = rootProject.file("run")
            server()
        }
    }
}

mixin {
    for (module in setup.modules.filter { it.hasMixins() }) {
        add(setup.sourceSet(module), module.refmap())
        config(module.mixinConfig())
    }
}

// Declared after the loader block, which creates the configuration
dependencies {
    // Not a mod, so the game does not find it on the classpath by itself in development
    "additionalRuntimeClasspath"("com.macuguita:assembler-config:${sc.properties["deps.assembler_config"]}")
}

fletchingTable {
    // Converts language files in `assets/*/lang/` to Json
    for (module in setup.modules) lang.configure(setup.sourceSet(module)) {}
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
    named("createMinecraftArtifacts") {
        dependsOn("stonecutterGenerate")

        // Forge recompiling multiple versions in parallel can slow down the system
        usesService(StonecutterTaskMutexService.create(gradle, name))
    }

    register<Copy>("buildAndCollect") {
        group = "build"
        description = "Builds mod jars and copies results to `build/libs/{mod version}/`"

        inputs.property("version", sc.properties["mod.version"])
        from(named<Jar>("reobfJar").flatMap { it.archiveFile }, named<Jar>("sourcesJar").flatMap { it.archiveFile })
        // The modules, for those who want only some of them
        into("modules") { from(moduleJars.values.map { jar -> jar.flatMap { it.archiveFile } }) }
        into(rootProject.layout.buildDirectory.file("libs/${sc.properties["mod.version"]}"))
    }

    withType<AbstractPublishToMaven>().configureEach {
        usesService(StonecutterTaskMutexService.create(gradle, name))
    }
}

// Minecraft is obfuscated, so the jar of every module is remapped like the one of the bundle
val moduleJars: Map<ModModule, TaskProvider<out org.gradle.jvm.tasks.Jar>> = setup.modules.associateWith { module ->
    val jar = setup.jar(module)
    jar.configure { if (module.hasMixins()) manifest.attributes("MixinConfigs" to module.mixinConfig()) }
    jar.configure { destinationDirectory = layout.buildDirectory.dir("devlibs") }
    // Like `obfuscation.reobfuscate`, which only works for source sets that are published as a variant
    tasks.register<RemapJar>("reobf${module.name().replaceFirstChar(Char::uppercase)}Jar") {
        input = jar.flatMap { it.archiveFile }
        archiveBaseName = setup.archiveName(module)
        destinationDirectory = layout.buildDirectory.dir("libs")
        libraries.from(setup.sourceSet(module).compileClasspath)
        obfuscation.configureNamedToSrgOperation(remapOperation)
    }
}

// Nested by hand: the plugin's `jarJar` only knows the main jar and jars from repositories
fun module(name: String): ModModule = setup.modules.first { it.name() == name }
setup.jarJar(setup.jar(module("base")), "base", mapOf("com.macuguita:assembler-config:${sc.properties["deps.assembler_config"]}" to configLibrary))
setup.jarJar(setup.jar(module("translations")), "translations", mapOf("io.github.llamalad7:mixinextras-forge:${sc.properties["deps.mixinextras"]}" to mixinExtras))
setup.jarJar(tasks.named<Jar>("jar"), "bundle", moduleJars.entries.associate { (module, jar) -> setup.notation(module) to jar.flatMap { it.archiveFile } })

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
    file = tasks.named<Jar>("reobfJar").flatMap { it.archiveFile }
    additionalFiles.from(tasks.named<Jar>("sourcesJar").flatMap { it.archiveFile })
    displayName = "${sc.properties["mod.name"]} Forge ${sc.properties["mod.version"]} for ${sc.current.version}"
    changelog = providers.fileContents(rootProject.layout.projectDirectory.file("CHANGELOG-latest.md")).asText
    modLoaders.add("forge")

    if (publishMr) modrinth {
        projectId = sc.properties["publish.modrinth_id"]
        accessToken = modrinthToken
        minecraftVersions.addAll(compatibleVersions)
        requires("kotlin-lang-forge")
    }

    if (publishCf) curseforge {
        projectId = sc.properties["publish.curseforge_id"]
        accessToken = curseforgeToken
        minecraftVersions.addAll(compatibleVersions)
        client = true
        server = true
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
            artifactId = "${sc.properties["mod.id"]}-forge"
            from(components["java"])
        }
        for ((module, jar) in moduleJars) register<MavenPublication>(module.name()) {
            groupId = "com.macuguita"
            artifactId = setup.archiveName(module)
            artifact(jar)
        }
    }
}
