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
        versionCode = 20
        versionName = "2.0.0"
    }
}

