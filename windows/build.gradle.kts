import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.1.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.1.21"
    id("org.jetbrains.compose") version "1.8.2"
}

kotlin { jvmToolchain(17) }

// the screen and the sound are the phone's own files; only what touches the machine is written again
val phone = "../app/src/main"
sourceSets.main {
    kotlin.srcDir("$phone/java")
    kotlin.include(
        "*.kt",
        *listOf("Ambience", "Brass", "Deck", "Dsp", "Intro", "Parts", "Radio", "RadioPlates", "Records", "UpdateUi", "Updates").map { "com/crescendo/cindertime/$it.kt" }.toTypedArray(),
    )
    resources.srcDir("$phone/res/drawable-nodpi")
    resources.srcDir("$phone/res/font")
    resources.srcDir("$phone/assets/ambience")
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation("org.json:json:20250517")
    implementation("com.google.zxing:core:3.5.3")
    testImplementation(kotlin("test"))
}

tasks.test {
    systemProperty("cinder.data", layout.buildDirectory.dir("testdata").get().asFile.path)
    outputs.upToDateWhen { false }
}

compose.desktop {
    application {
        mainClass = "com.crescendo.cindertime.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Exe)
            packageName = "CinderCreamTime"
            packageVersion = "1.0.1"
            vendor = "Crescendo_BLYAT"
            copyright = "Copyright \u00A9 2026 Crescendo_BLYAT"
            modules("java.desktop", "java.logging", "jdk.crypto.ec", "jdk.unsupported")
            windows { iconFile.set(project.file("icon.ico")) }
        }
    }
}
