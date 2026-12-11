plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Lessen: the life lessons of Ffeerder (the tips, what you liked, your actions) and their screens. Shared by the
// phone app Ffeerder (:ffeerder) and Tep's screen "Ffeerder" (:app). The tips themselves come from the web app
// Ffeerder (data/tips/*.json, see tools/ffeerder-data.mjs) and ship in assets/lessen/tips.json.
android {
    namespace = "nl.constantdynamics.lessen"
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

// Screenshots of the screens (./gradlew :lessen:testDebugUnitTest -Pshots): Robolectric draws them on the JVM into
// build/shots. Without -Pshots they are skipped, so the normal test run downloads no Android images.
tasks.withType<Test>().configureEach {
    if (project.hasProperty("shots")) {
        systemProperty("lessen.shots", layout.buildDirectory.dir("shots").get().asFile.absolutePath)
        systemProperty("robolectric.dependency.repo.url", "https://maven-central.storage-download.googleapis.com/maven2")
        maxHeapSize = "3g"
    } else {
        exclude("**/shots/**")
    }
}

dependencies {
    api(project(":core"))
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    api(composeBom)
    api("androidx.compose.ui:ui")
    api("androidx.compose.foundation:foundation")
    api("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation(composeBom)
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation(composeBom)
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
