plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.serialization")
}

android {
    namespace = "dev.flowtap"
    compileSdk = 34

    defaultConfig {
        applicationId = "dev.flowtap"
        minSdk = 26
        targetSdk = 34
        versionCode = 111
        versionName = "0.9.88"
        // Nur arm64 -> kleinere APK (OpenCV + ML Kit bringen native Libs mit).
        // Fuer Emulator/x86: abiFilters um "x86_64" erweitern.
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    // Feste Debug-Signatur (liegt im Repo): Updates lassen sich ueber die alte Version installieren
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.0")
    implementation(platform("androidx.compose:compose-bom:2024.06.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")

    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")

    // Bilderkennung (Template Matching)
    implementation("org.opencv:opencv:4.9.0")
    // OCR (Modell ist in der App gebuendelt, kein Download noetig)
    implementation("com.google.mlkit:text-recognition:16.0.0")
}
