plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.bharti.jewellers"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.bharti.jewellers"
        minSdk = 24
        targetSdk = 34
        versionCode = 11
        versionName = "1.10"
    }

    buildFeatures { buildConfig = true }

    // Do app ek hi code se: "owner" = Bharti Jewellers (malik), "sales" = Bharti Sales (salesman: sirf bill + loan)
    flavorDimensions += "app"
    productFlavors {
        create("owner") {
            dimension = "app"
            buildConfigField("String", "HOME_URL", "\"https://bhartikharghar-pixel.github.io/bharti/index.html\"")
            buildConfigField("boolean", "SALES_APP", "false")
        }
        create("sales") {
            dimension = "app"
            applicationIdSuffix = ".sales"
            buildConfigField("String", "HOME_URL", "\"https://bhartikharghar-pixel.github.io/bharti/login.html?app=sales\"")
            buildConfigField("boolean", "SALES_APP", "true")
        }
    }

    signingConfigs {
        // Tay chaabi: har naya APK purane app ke upar update ho jaye (uninstall na karna pade)
        getByName("debug") {
            storeFile = file("bharti-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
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
    implementation("com.google.android.gms:play-services-auth:21.2.0") // Google login (Drive backup)
}
