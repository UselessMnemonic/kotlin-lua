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

// Each target compiles the common sources directly. No stdlib KLIB depends on another.
fun registerStdlib(name: String, compilerTarget: String) {
    val dialect = if (compilerTarget == "luau") "luau" else "puc"
    val outputKlib = layout.buildDirectory.file("libs/kotlin-stdlib-${name.lowercase()}.klib")
    val compileStdlib = tasks.register<JavaExec>("compile${name}Stdlib") {
        classpath(compilerClasspath)
        mainClass.set("org.jetbrains.kotlin.cli.lua.K2LuaCompiler")

        val metadata = commonMetadata.incoming.files
        val (commonByDirectory, platform) = layout.projectDirectory.file("sharedSources.txt").asFile.readLines()
            .partition { it.startsWith("src/") || it.startsWith("common/src/") || it.startsWith("lua/common/") }
        val common = commonByDirectory + layout.projectDirectory.file("additionalCommonSources.txt").asFile.readLines()
        val commonSources = common.map { layout.projectDirectory.file("../$it").asFile }
        val platformSources = platform.map { layout.projectDirectory.file("../$it").asFile }
        inputs.files(platformSources).withPathSensitivity(PathSensitivity.RELATIVE)
        val output = outputKlib
        inputs.files(metadata).withPathSensitivity(PathSensitivity.NONE)
        inputs.files(commonSources).withPathSensitivity(PathSensitivity.RELATIVE)
        inputs.dir("builtins").withPathSensitivity(PathSensitivity.RELATIVE)
        inputs.dir("runtime").withPathSensitivity(PathSensitivity.RELATIVE)
        inputs.dir("generated").withPathSensitivity(PathSensitivity.RELATIVE)
        inputs.dir(dialect).withPathSensitivity(PathSensitivity.RELATIVE)
        outputs.file(output)

        args("-lua-target", compilerTarget, "-Xallow-kotlin-package", "-Xstdlib-compilation", "-Xdont-warn-on-error-suppression", "-Xverify-ir=error")
        args("-Xcompanion-blocks", "-Xcollection-literals")
        args("-opt-in=kotlin.contracts.ExperimentalContracts", "-opt-in=kotlin.ExperimentalMultiplatform")
        args("-Xmulti-platform", "-Xexpect-actual-classes", "-Xcommon-sources=${commonSources.joinToString(",") { it.path }}")
        args(commonSources)
        args(platformSources)
        args(dialect)
        argumentProviders.add {
            listOf("-libraries", metadata.singleFile.path, "-output", output.get().asFile.path, "builtins", "runtime", "generated")
        }
    }

    tasks.assemble {
        dependsOn(compileStdlib)
    }

    configurations.consumable("dist${name}Klib") {
        outgoing.artifact(outputKlib) {
            builtBy(compileStdlib)
        }
    }
}

registerStdlib("Lua", "5.1")
registerStdlib("Luau", "luau")
