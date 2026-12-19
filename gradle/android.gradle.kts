val androidPlatform: String by project
val androidBuildTools: String by project
val sdk = providers.gradleProperty("androidSdk")
    .orElse(providers.environmentVariable("ANDROID_HOME"))
    .orElse(providers.environmentVariable("ANDROID_SDK_ROOT"))
    .orNull?.let { file(it) }
val desktopJar = tasks.named<Jar>("jar").flatMap { it.archiveFile }
val dexJar = layout.buildDirectory.file("intermediates/android/dex.jar")
val host = configurations.named("xServer")

val jarAndroid = tasks.register<JavaExec>("jarAndroid") {
    group = "build"
    description = "Convert the mod classes to Android dex with SDK Build Tools."
    val d8 = sdk?.resolve("build-tools/$androidBuildTools/lib/d8.jar")
    val platform = sdk?.resolve("platforms/android-$androidPlatform/android.jar")
    classpath = files(listOfNotNull(d8))
    mainClass.set("com.android.tools.r8.D8")
    inputs.files(desktopJar, host, listOfNotNull(platform))
    outputs.file(dexJar)
    doFirst {
        check(d8?.isFile == true && platform != null && platform.isFile) {
            "Set ANDROID_HOME or -PandroidSdk to an SDK with platforms;android-$androidPlatform and build-tools;$androidBuildTools."
        }
        val output = dexJar.get().asFile
        output.parentFile.mkdirs()
        args("--min-api", "21", "--lib", platform.absolutePath,
            "--classpath", host.get().singleFile.absolutePath,
            "--output", output.absolutePath, desktopJar.get().asFile.absolutePath)
    }
}

tasks.register<Jar>("deploy") {
    group = "build"
    description = "Build a combined desktop and Android mod JAR."
    dependsOn("verifyMod", jarAndroid)
    from(zipTree(desktopJar)) { exclude("META-INF/MANIFEST.MF") }
    from(zipTree(dexJar)) { include("classes*.dex") }
}
