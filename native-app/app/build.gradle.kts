import java.security.KeyStore
import java.util.Base64
import java.util.Properties

// v149: SunarSaathi (offline app) ki apni signing key. GitHub Secret SUNARSAATHI_KEY = "password.base64(p12)", repo me kabhi nahi.
// Key na ho / galat ho to app debug key se banta hai (sirf jaanch ke liye); native-apk.yml use client wale link par nahi daalta.
val sunar: Pair<String, ByteArray>? = System.getenv("SUNARSAATHI_KEY")?.filterNot { it.isWhitespace() }?.takeIf { it.contains('.') }?.let { k ->
    runCatching {
        val p = k.substringBefore('.'); val b = Base64.getDecoder().decode(k.substringAfter('.'))
        KeyStore.getInstance("PKCS12").apply { load(b.inputStream(), p.toCharArray()); check(isKeyEntry("sunarsaathi")) }
        p to b
    }.onFailure { println("SUNARSAATHI_KEY sahi nahi hai") }.getOrNull()
}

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
        versionCode = 169
        versionName = "1.169"
    }

    signingConfigs {
        getByName("debug") {
            storeFile = file("bharti-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    if (sunar != null) signingConfigs.create("sunar") {
        storeFile = layout.buildDirectory.file("sunar.p12").get().asFile.also { it.parentFile.mkdirs(); it.writeBytes(sunar.second) }
        storeType = "PKCS12"; storePassword = sunar.first; keyAlias = "sunarsaathi"; keyPassword = sunar.first
    }

    // v143: ek hi code (src/main) se do app. live = Firebase (src/live), offline = data isi phone me, bina Firebase (src/offline)
    flavorDimensions += "data"
    productFlavors {
        create("live") { dimension = "data"; signingConfig = signingConfigs.getByName("debug") }
        create("offline") {
            dimension = "data"; applicationId = "com.bharti.pro.offline"
            signingConfig = signingConfigs.getByName(if (sunar != null) "sunar" else "debug")
            // account / plan: license.properties (jaanch ke liye -Plic.apiKey=... se bhi)
            val lp = Properties().apply { rootProject.file("license.properties").inputStream().use { load(it) } }
            fun lic(k: String, d: String = "") = ((project.findProperty("lic.$k") as String?) ?: lp.getProperty(k)?.trim().orEmpty()).ifEmpty { d }
            buildConfigField("String", "LIC_KEY", "\"${lic("apiKey")}\""); buildConfigField("String", "LIC_PROJECT", "\"${lic("projectId")}\"")
            buildConfigField("String", "LIC_CONTACT", "\"${lic("contact")}\""); buildConfigField("int", "LIC_TRIAL", lic("trialDays", "120"))
            buildConfigField("String", "LIC_AUTH", "\"${lic("auth", "https://identitytoolkit.googleapis.com")}\"")
            buildConfigField("String", "LIC_TOKEN", "\"${lic("token", "https://securetoken.googleapis.com")}\"")
            buildConfigField("String", "LIC_FS", "\"${lic("fs", "https://firestore.googleapis.com")}\"")
            // v157 Google se login: Web client ID (khali = app Firebase se khud le leta hai)
            buildConfigField("String", "LIC_GOOGLE", "\"${lic("googleClientId")}\"")
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = null // har app ki apni key (upar flavor me)
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    buildFeatures { compose = true; buildConfig = true }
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
    // v157: offline app me "Google se login" (Credential Manager)
    "offlineImplementation"("androidx.credentials:credentials:1.3.0")
    "offlineImplementation"("androidx.credentials:credentials-play-services-auth:1.3.0")
    "offlineImplementation"("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")
}
