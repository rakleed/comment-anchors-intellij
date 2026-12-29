import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    java
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "io.github.rakleed"
version = "0.1.6"

repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    intellijPlatform {
        val localIde = providers.gradleProperty("localIdePath").orNull
        if (localIde == null) intellijIdea("2026.3") else local(localIde)
        testFramework(TestFrameworkType.Platform)
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

tasks.withType<JavaCompile>().configureEach { options.release.set(21) }

intellijPlatform {
    pluginConfiguration {
        ideaVersion { sinceBuild.set("263") }
    }
}

tasks.test { useJUnit() }
