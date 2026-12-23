plugins {
    id("common-configuration")
    id("com.autonomousapps.dependency-analysis")
    kotlin("jvm")
    id("require-explicit-types")
}

dependencies {
    api(project(":compiler:ir.serialization.common"))
    implementation(project(":compiler:ir.backend.common"))
    implementation(project(":core:descriptors"))
    implementation(project(":compiler:cli-base"))
    implementation(project(":lua:lua.config"))
}

sourceSets {
    "main" { projectDefault() }
    "test" {}
}
