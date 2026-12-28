plugins {
    id("common-configuration")
    id("com.autonomousapps.dependency-analysis")
    kotlin("jvm")
    id("require-explicit-types")
}

dependencies {
    api(project(":compiler:ir.backend.common"))
    api(project(":js:js.config"))
    implementation(project(":compiler:ir.inline"))
    implementation(project(":core:descriptors"))
    implementation(project(":kotlin-util-klib"))
    implementation(project(":lua:lua.ast"))
}

sourceSets {
    "main" { projectDefault() }
    "test" {}
}
