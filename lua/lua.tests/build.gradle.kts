plugins {
    id("common-configuration")
    id("com.autonomousapps.dependency-analysis")
    kotlin("jvm")
    id("java-test-fixtures")
    id("test-inputs-check")
}

dependencies {
    testFixturesApi(project(":lua:lua.config"))
    testFixturesApi(testFixtures(project(":compiler:tests-common")))
    testFixturesApi(testFixtures(project(":compiler:tests-common-new")))
    testFixturesImplementation(testFixtures(project(":generators:test-generator")))
    testFixturesImplementation(project(":compiler:cli-lua"))
    testFixturesImplementation(project(":compiler:cli-base"))
    testFixturesImplementation(intellijCore())
    testFixturesApi(platform(libs.junit.bom))
    testFixturesApi(libs.junit.jupiter.api)
    testRuntimeOnly(libs.junit.jupiter.engine)
}

sourceSets {
    "testFixtures" { projectDefault() }
    "main" { projectDefault() }
    "test" { projectDefault() }
}

// Compile the portable kotlin.test assertions for box tests only. The Wasm actuals
// are Kotlin sources with no VM dependencies. No Wasm binary is linked.
fun registerBoxLibraries(platform: String, dialect: String): FileCollection {
    val libraries = configurations.create("box${platform}Libraries") {
        isCanBeConsumed = false
    }
    dependencies { add(libraries.name, project(":kotlin-stdlib", configuration = "commonMainMetadataElements")) }
    dependencies { add(libraries.name, project(":kotlin-stdlib-lua", configuration = "dist${platform}Klib")) }

    val kotlinTest = rootProject.isolated.projectDirectory.dir("libraries/kotlin.test")
    val common = kotlinTest.dir("common/src/main/kotlin/kotlin/test").asFileTree.matching { include("*.kt") } +
            files(kotlinTest.file("annotations-common/src/main/kotlin/kotlin.test/Annotations.kt"))
    val actuals = kotlinTest.dir("wasm/src/main/kotlin/kotlin/test").asFileTree.matching {
        include("Annotations.kt", "DefaultWasmAsserter.kt", "WasmImpl.kt")
    }
    val output = layout.buildDirectory.file("libs/kotlin-test-${platform.lowercase()}.klib")
    val compile = tasks.register<JavaExec>("compile${platform}BoxAssertions") {
        javaLauncher.set(project.getToolchainLauncherFor(DEFAULT_JAVA_LAUNCHER_FOR_TESTS))
        val classpathFiles = libraries.incoming.files
        classpath(sourceSets["testFixtures"].runtimeClasspath)
        mainClass.set("org.jetbrains.kotlin.cli.lua.K2LuaCompiler")
        inputs.files(classpathFiles).withPathSensitivity(PathSensitivity.NONE)
        inputs.files(common, actuals).withPathSensitivity(PathSensitivity.RELATIVE)
        outputs.file(output)
        args("-lua-target", dialect, "-Xallow-kotlin-package", "-Xmulti-platform", "-Xexpect-actual-classes", "-Xverify-ir=error")
        args("-opt-in=kotlin.contracts.ExperimentalContracts", "-opt-in=kotlin.ExperimentalMultiplatform", "-opt-in=kotlin.ExperimentalUnsignedTypes")
        args("-Xcommon-sources=${common.files.joinToString(",")}")
        args(common.files)
        args(actuals.files)
        argumentProviders.add {
            listOf("-libraries", classpathFiles.asPath, "-output", output.get().asFile.path)
        }
    }
    return libraries + files(compile)
}

val luaLibraries = registerBoxLibraries("Lua", "5.1")
val luauLibraries = registerBoxLibraries("Luau", "luau")

projectTests {
    testGenerator(
        "org.jetbrains.kotlin.generators.tests.GenerateLuaTestsKt",
        generateTestsInBuildDirectory = true,
    )

    testTask(maxHeapSize = testMaxHeapSizeLarge) {
        workingDir = rootDir
        useJUnitPlatform()
        addClasspathProperty(luaLibraries, "lua.test.libraries.lua")
        addClasspathProperty(luauLibraries, "lua.test.libraries.luau")
        providers.gradleProperty("luaTestTools").orNull?.let { directory ->
            for (tool in listOf("lua5.1", "lua5.3", "luau")) {
                addFileProperty(File(directory, tool), "lua.test.$tool")
            }
        }
    }

    testData(project(":compiler").isolated, "testData/codegen")
    testData(rootProject.isolated, "libraries/stdlib/test")
}
