plugins {
    id("common-configuration")
    id("com.autonomousapps.dependency-analysis")
    kotlin("jvm")
    id("gradle-plugin-compiler-dependency-configuration")
}

dependencies {
    implementation(project(":compiler:cli"))
    implementation(project(":compiler:cli-base"))
    implementation(project(":lua:lua.config"))
    implementation(project(":core:descriptors"))
}

sourceSets {
    "main" { projectDefault() }
}

optInToExperimentalCompilerApi()
