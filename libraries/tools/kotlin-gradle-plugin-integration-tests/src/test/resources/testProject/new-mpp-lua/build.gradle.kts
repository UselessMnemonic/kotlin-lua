import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.LuaTarget

plugins {
    kotlin("multiplatform")
}

repositories {
    mavenLocal()
    mavenCentral()
}

@OptIn(ExperimentalKotlinGradlePluginApi::class)
kotlin {
    sourceSets.commonTest.dependencies { implementation(kotlin("test")) }
    lua {
        binaries {
            executable("legacy")
            executable("modern") {
                compilerOptions {
                    luaTarget.set(LuaTarget.LUA_5_3)
                    freeCompilerArgs.add("-Xlua-integer-width=64")
                }
            }
        }
    }
    luau {
        binaries { executable("game") }
    }
}
