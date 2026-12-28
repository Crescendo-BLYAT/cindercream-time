import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.crescendo.cindertime"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.crescendo.cindertime"
        minSdk = 29
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    // the models and instrument sounds are mapped or copied as they are
    androidResources { noCompress += listOf("sf2", "m4a") }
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

    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    // the camera reads the pairing code, as in TailPrint Time
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    testImplementation("junit:junit:4.13.2")
    // the same model runtime for the computer the tests run on
    testImplementation("com.microsoft.onnxruntime:onnxruntime:1.32.0")
}
