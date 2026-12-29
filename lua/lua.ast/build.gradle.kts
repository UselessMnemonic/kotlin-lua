plugins {
    id("common-configuration")
    id("com.autonomousapps.dependency-analysis")
    kotlin("jvm")
    id("require-explicit-types")
    id("test-inputs-check")
}

dependencies {
    api(project(":lua:lua.config"))
    testImplementation(kotlinTest("junit5"))
}

projectTests {
    testTask {
        providers.gradleProperty("luaTestTools").orNull?.let { directory ->
            for (tool in listOf("lua5.1", "lua5.3", "luac5.1", "luau", "luau-compile")) {
                addFileProperty(File(directory, tool), "lua.test.$tool")
            }
        }
    }
}

sourceSets {
    "main" { projectDefault() }
    "test" { projectDefault() }
}
