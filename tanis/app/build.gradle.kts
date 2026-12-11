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
        versionCode = 2
        versionName = "2.0"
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
    // Görünüm: Material 3 (kartlar, çipler, düğmeler)
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    // Konum (GPS) — 50 m ile 1 km arası için
    implementation("com.google.android.gms:play-services-location:21.3.0")
    // İnternet üzerinden buluşma + sohbet (MQTT)
    implementation("org.eclipse.paho:org.eclipse.paho.client.mqttv3:1.2.5")
}
