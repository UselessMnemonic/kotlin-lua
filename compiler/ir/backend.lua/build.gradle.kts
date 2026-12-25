plugins {
    id("common-configuration")
    id("com.autonomousapps.dependency-analysis")
    kotlin("jvm")
    id("require-explicit-types")
}

dependencies {
    api(project(":compiler:ir.backend.common"))
    implementation(project(":core:descriptors"))
    implementation(project(":lua:lua.ast"))
}

sourceSets {
    "main" { projectDefault() }
    "test" {}
}
