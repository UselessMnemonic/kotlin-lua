plugins {
    id("common-configuration")
    id("com.autonomousapps.dependency-analysis")
    kotlin("jvm")
    id("require-explicit-types")
}

dependencies {
    api(project(":compiler:fir:tree"))
    api(project(":lua:lua.config"))
}

sourceSets {
    "main" { projectDefault() }
    "test" {}
}
