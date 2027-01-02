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
    testImplementation(libs.junit.jupiter.params)
    testRuntimeOnly(project(":compiler:fir:plugin-utils"))
    testRuntimeOnly(libs.junit.jupiter.engine)
}

sourceSets {
    "testFixtures" { projectDefault() }
    "main" { projectDefault() }
    "test" { projectDefault() }
}

// Use the same platform KLIBs that are published for KMP consumers.
fun registerBoxLibraries(platform: String): FileCollection {
    val libraries = configurations.create("box${platform}Libraries") {
        isCanBeConsumed = false
    }
    dependencies { add(libraries.name, project(":kotlin-stdlib", configuration = "commonMainMetadataElements")) }
    dependencies { add(libraries.name, project(":kotlin-stdlib-lua", configuration = "dist${platform}Klib")) }

    dependencies { add(libraries.name, project(":kotlin-test", configuration = "dist${platform}Klib")) }
    return libraries
}

val luaLibraries = registerBoxLibraries("Lua")
val luauLibraries = registerBoxLibraries("Luau")

projectTests {
    testGenerator(
        "org.jetbrains.kotlin.generators.tests.GenerateLuaTestsKt",
        generateTestsInBuildDirectory = true,
    )

    testTask(maxHeapSize = testMaxHeapSizeLarge) {
        workingDir = rootDir
        withPluginSandboxJar()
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
    testData(rootProject.isolated, "plugins/plugin-sandbox/testData/box")
    testData(rootProject.isolated, "plugins/plugin-sandbox/plugin-annotations/src/commonMain/kotlin")
    testData(rootProject.isolated, "libraries/stdlib/test")
    testData(rootProject.isolated, "libraries/stdlib/common/test")
    testData(rootProject.isolated, "libraries/stdlib/js/test/collections/ArraysJsTest.kt")
    testData(rootProject.isolated, "libraries/stdlib/lua/test")
}
