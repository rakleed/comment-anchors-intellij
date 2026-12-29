import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    java
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "io.github.rakleed"
version = "0.1.7"

val localIdePath = providers.gradleProperty("localIdePath")
val verificationIdePath = providers.gradleProperty("verificationIdePath").orElse(localIdePath)

repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    intellijPlatform {
        if (localIdePath.isPresent) local(localIdePath) else intellijIdea("2026.3")
        testFramework(TestFrameworkType.Platform)
        pluginVerifier()
    }
}

java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(25)) }
}

tasks.withType<JavaCompile>().configureEach { options.release.set(25) }

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild.set("263")
            // Future IDE versions remain eligible; verify binary compatibility separately.
            untilBuild.set(provider { null })
        }
    }
    pluginVerification {
        ides {
            if (verificationIdePath.isPresent) local(verificationIdePath) else recommended()
        }
    }
}

tasks.test { useJUnit() }
