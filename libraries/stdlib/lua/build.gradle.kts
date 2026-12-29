description = "Kotlin Standard Library for Lua"

plugins {
    id("common-configuration")
    id("com.autonomousapps.dependency-analysis")
    base
}

val compilerClasspath = configurations.create("compilerClasspath") {
    isCanBeConsumed = false
    attributes {
        attribute(Usage.USAGE_ATTRIBUTE, objects.named(Usage.JAVA_RUNTIME))
        attribute(Category.CATEGORY_ATTRIBUTE, objects.named(Category.LIBRARY))
    }
}
val commonMetadata = configurations.create("commonMetadata") {
    isCanBeConsumed = false
}

dependencies {
    // Use the compiler under development. The bootstrap plugin has no Lua target.
    compilerClasspath(project(":kotlin-compiler"))
    commonMetadata(project(":kotlin-stdlib", configuration = "commonMainMetadataElements"))
}

val outputKlib = layout.buildDirectory.file("libs/kotlin-stdlib-lua.klib")

val compileStdlib = tasks.register<JavaExec>("compileStdlib") {
    classpath(compilerClasspath)
    mainClass.set("org.jetbrains.kotlin.cli.lua.K2LuaCompiler")

    val metadata = commonMetadata.incoming.files
    // TODO: Include Nothing.kt once FIR stops treating dynamic equality as a safe smart cast via its lower bound.
    val (common, platform) = layout.projectDirectory.file("sharedSources.txt").asFile.readLines()
        .partition { it.startsWith("src/") }
    val commonSources = common.map { layout.projectDirectory.file("../$it").asFile }
    val platformSources = platform.map { layout.projectDirectory.file("../$it").asFile }
    inputs.files(platformSources).withPathSensitivity(PathSensitivity.RELATIVE)
    val output = outputKlib
    inputs.files(metadata).withPathSensitivity(PathSensitivity.NONE)
    inputs.files(commonSources).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("builtins").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("runtime").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("generated").withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.file(output)

    // Compile shared IR against the baseline dialect without the Luau-only declarations.
    args("-lua-target", "5.1", "-Xallow-kotlin-package", "-Xstdlib-compilation", "-Xdont-warn-on-error-suppression", "-Xverify-ir=error")
    args("-Xmulti-platform", "-Xexpect-actual-classes", "-Xcommon-sources=${commonSources.joinToString(",") { it.path }}")
    args(commonSources)
    args(platformSources)
    argumentProviders.add {
        listOf("-libraries", metadata.singleFile.path, "-output", output.get().asFile.path, "builtins", "runtime", "generated")
    }
}

tasks.assemble {
    dependsOn(compileStdlib)
}

configurations.consumable("distLuaKlib") {
    outgoing.artifact(outputKlib) {
        builtBy(compileStdlib)
    }
}
