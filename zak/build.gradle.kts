import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Tep op zak: the phone companion of Tep (PROTOCOL.md §6.5). Same version scheme as the tablet app: the version
// code follows from the name (1.2.3 → 10203), so every release installs over the previous one.
val zakVersionName = "1.2.5"
val zakVersionCode = zakVersionName.split(".").map { it.toInt() }.let { (a, b, c) -> a * 10_000 + b * 100 + c }

// Release signing comes from keystore.properties (local) or environment variables (CI secrets), like the tablet app.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(key: String, env: String): String? = keystoreProps.getProperty(key) ?: System.getenv(env)

android {
    namespace = "nl.constantdynamics.tep.zak"
    compileSdk = 35

    defaultConfig {
        applicationId = "nl.constantdynamics.tep.zak"
        minSdk = 26
        targetSdk = 35
        versionCode = zakVersionCode
        versionName = zakVersionName
    }

    signingConfigs {
        val storePath = signingValue("storeFile", "TEP_KEYSTORE_FILE")
        if (storePath != null && file(storePath).exists()) {
            create("release") {
                storeFile = file(storePath)
                storePassword = signingValue("storePassword", "TEP_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "TEP_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "TEP_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            // The text recogniser ships a native library per processor type; phones are ARM. (Debug keeps all, for emulators.)
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
        }
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core"))
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Background sync (queued photos go when wifi comes).
    implementation("androidx.work:work-runtime-ktx:2.10.5")
    // Photo orientation below Android 9 (ImageDecoder does it by itself from 9 on).
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    // QR: scanning an app's pairing code with the camera, and drawing Tep op zak's own code.
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")
    // Reading text from a photo, on the phone itself (bundled Latin model, nothing leaves the phone).
    implementation("com.google.mlkit:text-recognition:16.0.1")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
}
