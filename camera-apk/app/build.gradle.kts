plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Build number GitHub se aata hai (-PvCode=..)
val vCode = (project.findProperty("vCode") as String?)?.toIntOrNull() ?: 1
val ksFile = System.getenv("CAM_KEYSTORE_FILE")

android {
    namespace = "com.bharti.shopcam"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.bharti.shopcam"
        minSdk = 24
        targetSdk = 34
        versionCode = vCode
        versionName = "1.$vCode"
        // purane aur naye dono Android phone; computer (x86) wale hata ke APK chhoti
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
    }

    signingConfigs {
        create("release") {
            if (ksFile != null && file(ksFile).exists()) {
                storeFile = file(ksFile)
                storePassword = System.getenv("CAM_KEYSTORE_PASS")
                keyAlias = System.getenv("CAM_KEY_ALIAS") ?: "bjoffline"
                keyPassword = System.getenv("CAM_KEYSTORE_PASS")
            } else {
                // Sirf TEST ke liye
                storeFile = file("test-only.keystore")
                storePassword = "testonly"
                keyAlias = "bjoffline"
                keyPassword = "testonly"
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName("release")
        }
    }
    buildFeatures { buildConfig = true }
    androidResources { noCompress += listOf("tflite") }
    // .so files APK me dabi hui (download chhota), install par khulti hain
    packaging { jniLibs { useLegacyPackaging = true } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    val cx = "1.3.4"
    implementation("androidx.camera:camera-core:$cx")
    implementation("androidx.camera:camera-camera2:$cx")
    implementation("androidx.camera:camera-lifecycle:$cx")
    implementation("androidx.camera:camera-video:$cx")
    implementation("androidx.camera:camera-view:$cx")
    implementation("androidx.lifecycle:lifecycle-service:2.8.4")
    // Phone par hi chalne wali AI (aadmi pehchanna). Internet nahi lagta.
    implementation("com.google.mediapipe:tasks-vision:0.10.14")
    // Phone ke andar Hindi shabd pehchanna (Vosk). Internet nahi, beep nahi.
    implementation("net.java.dev.jna:jna:5.13.0@aar")
    implementation("com.alphacephei:vosk-android:0.3.47@aar")
}
