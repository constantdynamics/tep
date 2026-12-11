import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Ffeerder: a life lesson a day on the phone (the web app "Te Laat Geleerd" as an Android app). The tips, what you
// liked and the screens live in :lessen, which Tep uses too. Same version scheme as Tep (1.2.3 → 10203).
val ffeerderVersionName = "1.1.0"
val ffeerderVersionCode = ffeerderVersionName.split(".").map { it.toInt() }.let { (a, b, c) -> a * 10_000 + b * 100 + c }

// Release signing comes from keystore.properties (local) or environment variables (CI secrets), like Tep.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(key: String, env: String): String? = keystoreProps.getProperty(key) ?: System.getenv(env)

android {
    namespace = "nl.constantdynamics.ffeerder"
    compileSdk = 35

    defaultConfig {
        applicationId = "nl.constantdynamics.ffeerder"
        minSdk = 26
        targetSdk = 35
        versionCode = ffeerderVersionCode
        versionName = ffeerderVersionName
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
        unitTests.isIncludeAndroidResources = true
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
            // The Claude SDK and its JSON library bring licence and version files that clash; none are needed at runtime.
            excludes += "/META-INF/{LICENSE*,NOTICE*,DEPENDENCIES,INDEX.LIST,*.kotlin_module,versions/9/**}"
        }
    }
}

dependencies {
    implementation(project(":lessen"))
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    // Only the encoder, for the QR code Tep scans.
    implementation("com.google.zxing:core:3.5.3")
    // "Vraag Claude" (optional, with the user's own API key): the official Anthropic SDK.
    implementation("com.anthropic:anthropic-java:3.16.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    // A stand-in for the Claude API in ClaudeTest.
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
}
