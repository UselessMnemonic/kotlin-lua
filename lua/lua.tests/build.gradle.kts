plugins {
    id("common-configuration")
    id("com.autonomousapps.dependency-analysis")
    kotlin("jvm")
    id("java-test-fixtures")
}

dependencies {
    testFixturesApi(project(":lua:lua.config"))
}

sourceSets {
    "testFixtures" { projectDefault() }
    "main" { projectDefault() }
    "test" {}
}
