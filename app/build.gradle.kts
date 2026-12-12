import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Version: one source of truth. The version code follows from it (1.2.3 → 10203), so every release installs
// over the previous one and the in-app update check can compare versions.
val tepVersionName = "1.17.0"
val tepVersionCode = tepVersionName.split(".").map { it.toInt() }.let { (a, b, c) -> a * 10_000 + b * 100 + c }

// Release signing comes from keystore.properties (local) or environment variables (CI secrets).
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun signingValue(key: String, env: String): String? = keystoreProps.getProperty(key) ?: System.getenv(env)

android {
    namespace = "nl.constantdynamics.tep"
    compileSdk = 35

    defaultConfig {
        applicationId = "nl.constantdynamics.tep"
        minSdk = 26
        targetSdk = 35
        versionCode = tepVersionCode
        versionName = tepVersionName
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
        }
    }
}

dependencies {
    implementation(project(":core"))
    // The Tijdlijn screen: events of the web app Geschiedeniskanalen, with its timeline, filters and details.
    implementation(project(":geschiedenis"))
    // Memorytrimmert's challenge screens ("Onthoud dit", "Wat was het?") and their plan.
    implementation(project(":geheugen"))
    // Ffeerder's screen: a life lesson from your subjects, with Bewaar and Niet interessant.
    implementation(project(":lessen"))
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // QR scanning (camera) for pairing.
    implementation("com.journeyapps:zxing-android-embedded:4.3.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation(composeBom)
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation(composeBom)
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

// Screenshots of the dashboard (./gradlew :app:testDebugUnitTest -Pshots): Robolectric draws them on the JVM into
// build/shots. Without -Pshots they are skipped, so the normal test run downloads no Android images.
tasks.withType<Test>().configureEach {
    if (project.hasProperty("shots")) {
        systemProperty("tep.shots", layout.buildDirectory.dir("shots").get().asFile.absolutePath)
        systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
        maxHeapSize = "3g"
    } else {
        exclude("**/shots/**")
    }
}
