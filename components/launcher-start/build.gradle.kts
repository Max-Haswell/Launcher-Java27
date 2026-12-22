java {
    sourceCompatibility = JavaVersion.toVersion(27)
    targetCompatibility = JavaVersion.toVersion(27)
}

repositories {
    mavenCentral()
    maven {
        url = uri("https://maven.gravitlauncher.com/")
    }
}

dependencies {
    api(project(":components:launcher-client"))
}