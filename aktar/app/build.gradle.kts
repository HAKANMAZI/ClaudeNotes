plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.hasan.aktar"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.hasan.aktar"
        minSdk = 29
        targetSdk = 34
        versionCode = 2
        versionName = "2.0"
    }

    // Sabit imza: güncellemeler eski sürümün üstüne kurulabilsin
    signingConfigs {
        getByName("debug") {
            storeFile = file("sabit.keystore")
            storePassword = "aktar123"
            keyAlias = "aktar"
            keyPassword = "aktar123"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // Google Nearby: Bluetooth ile bulur, Wi-Fi Direct / aynı Wi-Fi ile hızlı aktarır
    implementation("com.google.android.gms:play-services-nearby:19.3.0")
}
