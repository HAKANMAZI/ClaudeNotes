plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.hasan.tanis"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.hasan.tanis"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
    }

    // Sabit imza: güncellemeler eski sürümün üstüne kurulabilsin
    signingConfigs {
        getByName("debug") {
            storeFile = file("sabit.keystore")
            storePassword = "tanis123"
            keyAlias = "tanis"
            keyPassword = "tanis123"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    // Google Nearby: yakındaki telefonları bulur, karşılıklı onayla bağlanır
    implementation("com.google.android.gms:play-services-nearby:19.3.0")
}
