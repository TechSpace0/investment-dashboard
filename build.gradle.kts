plugins {
    kotlin("jvm") version "2.4.20"
}

group = "com.kami.kasson"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
}