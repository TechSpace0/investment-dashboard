plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.java.fx)
    `java-library`
}

group = "investment.dashboard"
version = "1.0.0-SNAPSHOT"

kotlin {
    jvmToolchain(26)
}

javafx {
    version = libs.versions.java.fx.asProvider().get()
    modules = listOf("javafx.controls", "javafx.fxml")
}

dependencies {
    implementation(libs.bundles.log4j.api)
    implementation(libs.bundles.json.api)

    runtimeOnly(libs.bundles.log4j.runtime)
    runtimeOnly(libs.bundles.json.runtime)

    testImplementation(libs.bundles.test.impl)
}

tasks.test {
    useJUnitPlatform()
}