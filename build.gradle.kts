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
    testImplementation(libs.bundles.test.ui)
}

tasks.test {
    useJUnitPlatform()
    // Headless JavaFX (Monocle) so TestFX UI tests can run without a display
    systemProperty("testfx.headless", "true")
    systemProperty("testfx.robot", "glass")
    systemProperty("glass.platform", "Monocle")
    systemProperty("monocle.platform", "Headless")
    systemProperty("prism.order", "sw")
    systemProperty("prism.text", "t2k")
    systemProperty("java.awt.headless", "true")
}

// Expose the project version in the jar manifest so the About dialog
// can display it (read via Package.getImplementationVersion).
tasks.jar {
    manifest.attributes["Implementation-Version"] = project.version.toString()
}