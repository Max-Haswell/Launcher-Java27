java {
    sourceCompatibility = JavaVersion.toVersion(27)
    targetCompatibility = JavaVersion.toVersion(27)
}

repositories {
    mavenCentral()
}

dependencies {
    api(project(":components:launcher-core"))
}