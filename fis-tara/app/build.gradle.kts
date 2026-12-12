plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.hasan.fistara"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.hasan.fistara"
        minSdk = 24
        targetSdk = 34
        versionCode = 3
        versionName = "2.1"
        // Sadece 64 bit telefonlar: APK yarı yarıya küçülür
        ndk { abiFilters += listOf("arm64-v8a") }
    }

    // Sabit imza: güncellemeler eski sürümün üstüne kurulabilsin
    signingConfigs {
        getByName("debug") {
            storeFile = file("sabit.keystore")
            storePassword = "fistara123"
            keyAlias = "fistara"
            keyPassword = "fistara123"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    // tessdata sıkıştırılmasın
    androidResources { noCompress += "traineddata" }
}

dependencies {
    // Tesseract OCR (telefonda, internetsiz, yapay zeka servisi yok)
    implementation("cz.adaptech.tesseract4android:tesseract4android:4.7.0")
    implementation("androidx.activity:activity-ktx:1.9.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
}
