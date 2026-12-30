plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.astr4.novatransfer"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.astr4.novatransfer"
        minSdk = 29
        targetSdk = 35
        versionCode = 22
        versionName = "2.0.2"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

