import com.macuguita.gradle.ModModule
import com.macuguita.gradle.ModuleSetup
import me.modmuss50.mpp.ReleaseType
import dev.kikugie.stonecutter.controller.task.StonecutterTaskMutexService

plugins {
    id("net.neoforged.moddev")
    id("me.modmuss50.mod-publish-plugin")
    `maven-publish`
    kotlin("jvm")
    alias(ft.plugins.default)
}

// DO NOT set group = ...!
version = "${sc.properties["mod.version"]}+${sc.current.version}"
base.archivesName = "${sc.properties["mod.id"]}-neoforge"

val requiredJava: JavaVersion = when {
    sc.current.parsed >= "26.1" -> JavaVersion.VERSION_25
    sc.current.parsed >= "1.20.5" -> JavaVersion.VERSION_21
    else -> JavaVersion.VERSION_17
}

// This can be used for publishing on Modrinth and Curseforge
val compatibleVersions: List<String> = sc.properties.rawOrNull("mod", "mc_releases")
    ?.asList().orEmpty().map { it.toString() }

// The modules in `src/`, see `src/*/module.properties`
val setup = ModuleSetup(
    project, "neoforge", sc.properties["mod.version"], sc.properties["mod.license"], sc.properties["mod.mc_compat"], requiredJava.majorVersion.toInt()
)

val configLibrary: Configuration by configurations.creating { isTransitive = false }

dependencies {
    // Minecraft only has it since 26.1
    compileOnly("org.jspecify:jspecify:1.0.0")
    configLibrary("com.macuguita:assembler-config:${sc.properties["deps.assembler_config"]}")
    implementation("dev.nyon:KotlinLangForge:${sc.properties["deps.kotlin_forge"]}")
    implementation("com.macuguita:assembler-config:${sc.properties["deps.assembler_config"]}")
    // Only for the client side of the admin module, which works without it too
    compileOnly("com.macuguita:assembler_core-neoforge:${sc.properties["deps.assembler_core"]}")

    for (module in setup.modules) runtimeOnly(setup.sourceSet(module).output)
}

neoForge {
    version = sc.properties["deps.neo_loader"]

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

// Declared after the loader block, which creates the configuration
dependencies {
    // Not a mod, so the game does not find it on the classpath by itself in development
    if (sc.current.parsed < "26.1") "additionalRuntimeClasspath"("com.macuguita:assembler-config:${sc.properties["deps.assembler_config"]}")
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

        // NeoForge recompiling multiple versions in parallel can slow down the system
        usesService(StonecutterTaskMutexService.create(gradle, name))
    }

    register<Copy>("buildAndCollect") {
        group = "build"
        description = "Builds mod jars and copies results to `build/libs/{mod version}/`"

        inputs.property("version", sc.properties["mod.version"])
        from(jar.flatMap { it.archiveFile }, named<Jar>("sourcesJar").flatMap { it.archiveFile })
        // The modules, for those who want only some of them
        into("modules") { from(moduleJars.values.map { jar -> jar.flatMap { it.archiveFile } }) }
        into(rootProject.layout.buildDirectory.file("libs/${sc.properties["mod.version"]}"))
    }

    withType<AbstractPublishToMaven>().configureEach {
        usesService(StonecutterTaskMutexService.create(gradle, name))
    }
}

val moduleJars: Map<ModModule, TaskProvider<out org.gradle.jvm.tasks.Jar>> = setup.modules.associateWith { setup.jar(it) }

// Nested by hand: the plugin's `jarJar` only knows the main jar and jars from repositories
fun module(name: String): ModModule = setup.modules.first { it.name() == name }
setup.jarJar(setup.jar(module("base")), "base", mapOf("com.macuguita:assembler-config:${sc.properties["deps.assembler_config"]}" to configLibrary))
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
    file = tasks.jar.flatMap { it.archiveFile }
    additionalFiles.from(tasks.named<Jar>("sourcesJar").flatMap { it.archiveFile })
    displayName = "${sc.properties["mod.name"]} NeoForge ${sc.properties["mod.version"]} for ${sc.current.version}"
    changelog = providers.fileContents(rootProject.layout.projectDirectory.file("CHANGELOG-latest.md")).asText
    modLoaders.add("neoforge")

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
            artifactId = "${sc.properties["mod.id"]}-neoforge"
            from(components["java"])
        }
        for ((module, jar) in moduleJars) register<MavenPublication>(module.name()) {
            groupId = "com.macuguita"
            artifactId = setup.archiveName(module)
            artifact(jar)
        }
    }
}
