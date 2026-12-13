plugins {
    id("java")
    id("org.jetbrains.kotlin.jvm") version "1.9.25"
    id("org.jetbrains.intellij") version "1.17.4"
}

group = "com.leakinspector"
version = "1.0.0"

repositories {
    mavenCentral()
}

dependencies {
    // JSON parsing for .codeguardian/config.json
    implementation("org.json:json:20240303")
}

intellij {
    version.set("2024.2.1")
    type.set("IC")
    plugins.set(listOf("git4idea"))
}

kotlin {
    jvmToolchain(17)
}

tasks {
    buildSearchableOptions {
        enabled = false
    }

    patchPluginXml {
        sinceBuild.set("242")
        untilBuild.set("251.*")
    }
}
