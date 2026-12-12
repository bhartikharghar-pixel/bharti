plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Build number GitHub se aata hai (-PvCode=..), har naya APK purane ke upar update hota hai
val vCode = (project.findProperty("vCode") as String?)?.toIntOrNull() ?: 1
val ksFile = System.getenv("OFFLINE_KEYSTORE_FILE")

android {
    namespace = "com.bharti.jewellers"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.bharti.jewellers.offline"
        minSdk = 24
        targetSdk = 34
        versionCode = vCode
        versionName = "1.$vCode"
    }

    signingConfigs {
        // Pakki chaabi (GitHub Secret se). Isi se har update purane app ke upar chadhta hai.
        create("release") {
            if (ksFile != null && file(ksFile).exists()) {
                storeFile = file(ksFile)
                storePassword = System.getenv("OFFLINE_KEYSTORE_PASS")
                keyAlias = System.getenv("OFFLINE_KEY_ALIAS") ?: "bjoffline"
                keyPassword = System.getenv("OFFLINE_KEYSTORE_PASS")
            } else {
                // Sirf TEST ke liye. Customers ko dene wale APK me asli chaabi (GitHub Secret) honi chahiye.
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
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.webkit:webkit:1.11.0")
    implementation("com.google.android.gms:play-services-auth:21.2.0") // Google login (Drive backup)
}
