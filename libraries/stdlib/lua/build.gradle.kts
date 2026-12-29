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
    val commonSources = listOf(
        "CharSequence.kt",
        "Comparable.kt",
        "Enum.kt",
        "String.kt",
        "internal/Annotations.kt",
        "internal/AnnotationsBuiltin.kt",
    ).map { layout.projectDirectory.file("../src/kotlin/$it").asFile }
    val caseMappings = listOf("_UppercaseMappings.kt", "_LowercaseMappings.kt").map {
        layout.projectDirectory.file("../native-wasm/src/generated/$it").asFile
    }
    inputs.files(caseMappings).withPathSensitivity(PathSensitivity.RELATIVE)
    val output = outputKlib
    inputs.files(metadata).withPathSensitivity(PathSensitivity.NONE)
    inputs.files(commonSources).withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("builtins").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("runtime").withPathSensitivity(PathSensitivity.RELATIVE)
    inputs.dir("generated").withPathSensitivity(PathSensitivity.RELATIVE)
    outputs.file(output)

    // Compile shared IR against the baseline dialect without the Luau-only declarations.
    args("-lua-target", "5.1", "-Xallow-kotlin-package", "-Xstdlib-compilation", "-Xverify-ir=error")
    args("-Xmulti-platform", "-Xexpect-actual-classes", "-Xcommon-sources=${commonSources.joinToString(",") { it.path }}")
    args(commonSources)
    args(caseMappings)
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
