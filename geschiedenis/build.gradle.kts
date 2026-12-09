plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Geschiedenis: the events of the web app Tijdlijn (Geschiedeniskanalen) with its timeline, details and filters,
// rebuilt in Compose. Shared by the phone app Tijdlijn (:tijdlijn) and Tep's Tijdlijn screen on the tablet (:app).
// The events come from tools/tijdlijn-data.mjs (assets/geschiedenis/events.json).
android {
    namespace = "nl.constantdynamics.geschiedenis"
    compileSdk = 35

    defaultConfig {
        minSdk = 26
        consumerProguardFiles("consumer-rules.pro")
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
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }
}

// Screenshots of the screens (./gradlew :geschiedenis:testDebugUnitTest -Pshots): Robolectric draws them on the JVM
// into build/shots. Without -Pshots they are skipped, so the normal test run downloads no Android images.
tasks.withType<Test>().configureEach {
    if (project.hasProperty("shots")) {
        systemProperty("geschiedenis.shots", layout.buildDirectory.dir("shots").get().asFile.absolutePath)
        systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
        maxHeapSize = "3g"
    } else {
        exclude("**/shots/**")
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    api(composeBom)
    api("androidx.compose.ui:ui")
    api("androidx.compose.foundation:foundation")
    api("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation(composeBom)
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation(composeBom)
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
