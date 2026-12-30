import org.jetbrains.intellij.platform.gradle.TestFrameworkType

plugins {
    java
    id("org.jetbrains.intellij.platform") version "2.20.1"
}

group = "io.github.rakleed"
version = "0.1.8"

val localIdePath = providers.gradleProperty("localIdePath")
val verificationIdePath = providers.gradleProperty("verificationIdePath").orElse(localIdePath)

repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    intellijPlatform {
        if (localIdePath.isPresent) local(localIdePath) else intellijIdea("2026.1")
        testFramework(TestFrameworkType.Platform)
        pluginVerifier()
    }
}

java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(21)) }
}

tasks.withType<JavaCompile>().configureEach { options.release.set(21) }
tasks.processResources {
    from("LICENSE") { into("META-INF") }
}

intellijPlatform {
    pluginConfiguration {
        ideaVersion {
            sinceBuild.set("261")
            // Future IDE versions remain eligible; verify binary compatibility separately.
            untilBuild.set(provider { null })
        }
    }
    pluginVerification {
        ides {
            if (verificationIdePath.isPresent) local(verificationIdePath) else {
                current()
                recommended()
            }
        }
    }
}

tasks.test { useJUnit() }
