import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// -PplayStore=true is the Google Play build (Release-G.cmd). Same package name and signing key, so either installs over
// the other. Play forbids apps that update themselves and requires a newer target.
val playStore = project.findProperty("playStore") == "true"

android {
    namespace = "com.crescendo.cindertime"
    compileSdk = if (playStore) 36 else 35
    defaultConfig {
        applicationId = "com.crescendotime.cindercreamtime"
        minSdk = 29
        targetSdk = if (playStore) 36 else 35
        versionCode = 1000000 // 1.2.3 is 1020300: every upload to Play needs a higher one
        versionName = "1.0.0"
        buildConfigField("boolean", "PLAY_STORE", "$playStore")
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true; buildConfig = true }
    // takes the install permission out of the Play build
    if (playStore) sourceSets.getByName("release").manifest.srcFile("src/play/AndroidManifest.xml")
    // the records are read straight out of the package
    androidResources { noCompress += listOf("m4a") }
    // one APK for phones and tablets; x86_64 is there for emulators, and -PphoneOnly leaves it out
    defaultConfig { ndk { abiFilters += if (hasProperty("phoneOnly")) listOf("arm64-v8a") else listOf("arm64-v8a", "x86_64") } }
    // the release key is named in signing.properties, which stays out of git; without one, this computer's debug key signs
    val key = rootProject.file("signing.properties").takeIf { it.exists() }?.let { file -> Properties().apply { file.inputStream().use { load(it) } } }
    if (key != null) signingConfigs.create("release") {
        storeFile = rootProject.file(key.getProperty("storeFile"))
        storePassword = key.getProperty("storePassword")
        keyAlias = key.getProperty("keyAlias")
        keyPassword = key.getProperty("keyPassword")
    }
    buildTypes.getByName("release").signingConfig = signingConfigs.getByName(if (key != null) "release" else "debug")
    lint { checkReleaseBuilds = false }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.1")

    // the camera reads the pairing code, as in TailPrint Time
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    testImplementation("junit:junit:4.13.2")
}
