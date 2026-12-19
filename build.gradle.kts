import groovy.json.JsonSlurper
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.time.Duration
import java.util.zip.ZipFile

plugins {
    java
}

val mod = JsonSlurper().parse(file("mod.json"), "UTF-8") as Map<*, *>
val modName = mod["name"] as String
val modId = modName.lowercase().replace(' ', '-')
val gameVersion = mod["minGameVersion"] as String
val vanillaEntry = mod["main"] as String
val xEntry = mod["mainX"] as String? ?: vanillaEntry
val mindustryXVersion: String by project

version = mod["version"] as String
base.archivesName.set(modName)
java.toolchain.languageVersion.set(JavaLanguageVersion.of(17))

repositories {
    ivy {
        name = "LocalGameJars"
        url = uri("libs")
        patternLayout {
            artifact("[artifact]-[revision].[ext]")
            artifact("[artifact].[ext]")
        }
        metadataSources { artifact() }
        content {
            includeGroup("Anuken.Mindustry")
            includeGroup("TinyLake.MindustryX")
        }
    }
    ivy {
        name = "MindustryReleases"
        url = uri("https://github.com/Anuken/Mindustry/releases/download")
        patternLayout { artifact("v[revision]/[artifact].[ext]") }
        metadataSources { artifact() }
        content { includeGroup("Anuken.Mindustry") }
    }
    ivy {
        name = "MindustryXReleases"
        url = uri("https://github.com/TinyLake/MindustryX/releases/download")
        patternLayout { artifact("v[revision]/[artifact]-[revision].[ext]") }
        metadataSources { artifact() }
        content { includeGroup("TinyLake.MindustryX") }
    }
}

val vanillaServer by configurations.creating { isCanBeConsumed = false }
val xServer by configurations.creating { isCanBeConsumed = false }
val xCompat by sourceSets.creating {
    compileClasspath += sourceSets.main.get().output
}
configurations[xCompat.compileOnlyConfigurationName].extendsFrom(xServer)

dependencies {
    compileOnly("Anuken.Mindustry:dependencies:$gameVersion")
    vanillaServer("Anuken.Mindustry:server-release:$gameVersion")
    xServer("TinyLake.MindustryX:server:$mindustryXVersion")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(17)
}

tasks.processResources {
    inputs.property("modId", modId)
    filteringCharset = "UTF-8"
    from("mod.json", "icon.png")
    from("assets") { exclude("**/.gitkeep") }
    filesMatching("bundles/bundle*.properties") {
        filter { line: String -> line.replace("@modId@", modId) }
    }
}

tasks.withType<Jar>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
    duplicatesStrategy = DuplicatesStrategy.FAIL
}

tasks.jar {
    archiveClassifier.set("desktop")
    from(xCompat.output)
}

val desktopJar = tasks.jar.flatMap { it.archiveFile }
val verifyMod by tasks.registering {
    group = "verification"
    description = "Check entry points, mod metadata and forbidden host classes."
    inputs.file(desktopJar)
    doLast {
        ZipFile(desktopJar.get().asFile).use { jar ->
            val files = jar.entries().asSequence().map { it.name }.toSet()
            for (entry in setOf(vanillaEntry, xEntry)) {
                check(entry.replace('.', '/') + ".class" in files) { "Missing entry class: $entry" }
            }
            val descriptors = files.intersect(setOf("mod.json", "mod.hjson", "plugin.json", "plugin.hjson"))
            check(descriptors == setOf("mod.json")) { "Unexpected descriptors: $descriptors" }
            val forbidden = listOf("arc/", "mindustry/", "mindustryX/", "kotlin/")
            val leak = files.firstOrNull { path -> forbidden.any { path.startsWith(it) } }
            check(leak == null) { "Host dependency in mod JAR: $leak" }
            if (mod["hidden"] == true) {
                check(files.none { it.startsWith("content/") || it.startsWith("patches/") }) {
                    "Use hidden: false for content and data patches."
                }
            }
        }
    }
}
tasks.check { dependsOn(verifyMod) }

fun serverTest(taskName: String, server: Configuration, entry: String) = tasks.register<JavaExec>(taskName) {
    group = "verification"
    description = "Load the desktop JAR on ${server.name} in a fresh game directory."
    dependsOn(verifyMod)
    classpath = server
    mainClass.set("mindustry.server.ServerLauncher")
    defaultCharacterEncoding = "UTF-8"
    args("version,mods,exit")
    timeout.set(Duration.ofSeconds(90))
    val log = ByteArrayOutputStream()
    standardOutput = log
    errorOutput = log
    isIgnoreExitValue = true
    doFirst {
        val sandbox = Files.createTempDirectory(temporaryDir.toPath(), "game-").toFile()
        workingDir(sandbox)
        desktopJar.get().asFile.copyTo(sandbox.resolve("config/mods/mod-under-test.jar"))
    }
    doLast {
        val output = log.toString(Charsets.UTF_8).replace(Regex("\u001B\\[[0-9;]*m"), "")
        logger.lifecycle(output)
        val marker = "Loaded $modId via "
        val loaded = output.lineSequence().filter { marker in it }.map { it.substringAfter(marker).trim() }
        check(executionResult.get().exitValue == 0 && loaded.singleOrNull() == entry) {
            "Expected $entry to load once on ${server.name}."
        }
    }
}

val smokeVanilla = serverTest("smokeVanilla", vanillaServer, vanillaEntry)
val smokeX = serverTest("smokeX", xServer, xEntry)
tasks.register("smokeTest") {
    group = "verification"
    description = "Load the same desktop JAR on Mindustry and MindustryX."
    dependsOn(smokeVanilla, smokeX)
}

apply(from = "gradle/android.gradle.kts")
