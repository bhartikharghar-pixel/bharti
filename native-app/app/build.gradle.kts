plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.bharti.pro"
    compileSdk = 35

    defaultConfig {
        // Alag applicationId: purana app (com.bharti.jewellers) bhi phone me saath rahega
        applicationId = "com.bharti.jewellers.pro"
        minSdk = 26
        targetSdk = 35
        versionCode = 145
        versionName = "1.145"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("bharti-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    // v143: ek hi code (src/main) se do app. live = Firebase (src/live), offline = data isi phone me, bina Firebase (src/offline)
    flavorDimensions += "data"
    productFlavors {
        create("live") { dimension = "data" }
        create("offline") { dimension = "data"; applicationId = "com.bharti.pro.offline" }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures { compose = true }
    composeOptions { kotlinCompilerExtensionVersion = "1.5.14" }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.09.03")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.navigation:navigation-compose:2.8.2")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("com.google.android.gms:play-services-auth:21.2.0") // Google login (Drive backup)

    "liveImplementation"(platform("com.google.firebase:firebase-bom:33.4.0"))
    "liveImplementation"("com.google.firebase:firebase-auth")
    "liveImplementation"("com.google.firebase:firebase-firestore")
    "offlineImplementation"("com.google.android.gms:play-services-tasks:18.2.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")
}
