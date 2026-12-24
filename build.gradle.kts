plugins {
    id("com.gradleup.shadow") version "9.6.1" apply false
    id("java")
    id("maven-publish")
}

group = "com.gravitlauncher.launcher"
version = providers.gradleProperty("releaseVersion").orElse("1").get()

// Keep every Java project, including the nested LauncherModules subprojects,
// on the same bytecode/API baseline. The projects-evaluated hook intentionally
// overrides legacy per-module Java 21 settings in the upstream module scripts.
gradle.projectsEvaluated {
    allprojects {
        plugins.withId("java") {
            extensions.configure<JavaPluginExtension> {
                sourceCompatibility = JavaVersion.toVersion(27)
                targetCompatibility = JavaVersion.toVersion(27)
                toolchain.languageVersion.set(JavaLanguageVersion.of(27))
            }
            tasks.withType<JavaCompile>().configureEach {
                options.release.set(27)
            }
        }
    }
}

val myVersion = version
subprojects {
    apply(plugin = "java")
    apply(plugin = "java-library")

    project.version = myVersion

    java {
        withSourcesJar()
        withJavadocJar()
    }
    repositories {
        mavenCentral()
    }
    dependencies {
        testRuntimeOnly("org.junit.platform:junit-platform-launcher")
        testImplementation(platform("org.junit:junit-bom:6.1.3"))
        testImplementation("org.junit.jupiter:junit-jupiter")
    }

    tasks.test {
        useJUnitPlatform()
        testLogging {
            events("failed")
            exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        }
    }

    tasks.javadoc {
        options {
            (this as CoreJavadocOptions).addBooleanOption("Xdoclint:none", true)
        }
    }
}

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
}

tasks.test {
    useJUnitPlatform()
}