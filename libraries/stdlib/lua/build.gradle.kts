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

// Each dialect compiles the common sources directly. No stdlib KLIB depends on another.
fun registerStdlib(dialect: String, target: String) {
    val outputKlib = layout.buildDirectory.file("libs/kotlin-stdlib-${dialect.lowercase()}.klib")
    val compileStdlib = tasks.register<JavaExec>("compile${dialect}Stdlib") {
        classpath(compilerClasspath)
        mainClass.set("org.jetbrains.kotlin.cli.lua.K2LuaCompiler")

        val metadata = commonMetadata.incoming.files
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
        if (target == "luau") inputs.dir("luau").withPathSensitivity(PathSensitivity.RELATIVE)
        outputs.file(output)

        args("-lua-target", target, "-Xallow-kotlin-package", "-Xstdlib-compilation", "-Xdont-warn-on-error-suppression", "-Xverify-ir=error")
        args("-Xmulti-platform", "-Xexpect-actual-classes", "-Xcommon-sources=${commonSources.joinToString(",") { it.path }}")
        args(commonSources)
        args(platformSources)
        if (target == "luau") args("luau")
        argumentProviders.add {
            listOf("-libraries", metadata.singleFile.path, "-output", output.get().asFile.path, "builtins", "runtime", "generated")
        }
    }

    tasks.assemble {
        dependsOn(compileStdlib)
    }

    configurations.consumable("dist${dialect}Klib") {
        outgoing.artifact(outputKlib) {
            builtBy(compileStdlib)
        }
    }
}

registerStdlib("Lua51", "5.1")
registerStdlib("Lua53", "5.3")
registerStdlib("Luau", "luau")
