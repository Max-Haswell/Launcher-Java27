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
    api("com.gravitlauncher.launcher:socketbridge:1.0.1-SNAPSHOT")
    api(project(":components:launcher-api"))
}