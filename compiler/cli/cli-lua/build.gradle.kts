plugins {
    id("common-configuration")
    id("com.autonomousapps.dependency-analysis")
    kotlin("jvm")
    id("gradle-plugin-compiler-dependency-configuration")
}

dependencies {
    implementation(project(":compiler:backend.lua"))
    implementation(project(":js:js.config"))
    implementation(project(":compiler:cli"))
    implementation(project(":compiler:cli-base"))
    implementation(project(":compiler:fir:entrypoint"))
    implementation(project(":compiler:ir.backend.common"))
    implementation(project(":compiler:ir.serialization.js"))
    implementation(project(":compiler:ir.serialization.lua"))
    implementation(project(":kotlin-util-klib-metadata"))
    implementation(project(":lua:lua.config"))
    implementation(project(":core:descriptors"))

    compileOnly(intellijCore())
}

sourceSets {
    "main" { projectDefault() }
}

optInToExperimentalCompilerApi()
