plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.geba.app"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.geba.app"
        minSdk = 24
        targetSdk = 34
        versionCode = 12
        versionName = "0.12"
    }
    signingConfigs {
        getByName("debug") {
            // The key is NOT in the repo. The build workflow writes it from the GitHub secret KEYSTORE_B64 and reads KS_PASS.
            storeFile = file("geba-release.keystore"); storePassword = System.getenv("KS_PASS")
            keyAlias = "geba"; keyPassword = System.getenv("KS_PASS")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
}
