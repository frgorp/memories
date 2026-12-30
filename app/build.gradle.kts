import java.io.File

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

fun parseDotEnv(file: File): Map<String, String> {
    if (!file.isFile) return emptyMap()
    val result = linkedMapOf<String, String>()
    file.forEachLine { rawLine ->
        val trimmed = rawLine.trim()
        if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEachLine
        val normalized = if (trimmed.startsWith("export ")) {
            trimmed.removePrefix("export ").trim()
        } else {
            trimmed
        }
        val sep = normalized.indexOf('=')
        if (sep <= 0) return@forEachLine
        val key = normalized.substring(0, sep).trim()
        var value = normalized.substring(sep + 1).trim()
        if ((value.startsWith("\"") && value.endsWith("\"") && value.length >= 2) ||
            (value.startsWith("'") && value.endsWith("'") && value.length >= 2)
        ) {
            value = value.substring(1, value.length - 1)
        }
        if (key.isNotEmpty()) {
            result[key] = value
        }
    }
    return result
}

val dotEnv: Map<String, String> = parseDotEnv(rootProject.file(".env"))

/**
 * Resolves a configuration value with priority:
 * 1. Explicit shell environment variables matching primary MEMORIES_* keys
 * 2. `.env` entries matching primary MEMORIES_* keys
 * 3. Explicit shell environment variables matching Penpal-compatible fallback keys
 * 4. `.env` entries matching Penpal-compatible fallback keys
 */
fun resolveConfigValue(
    primaryKeys: List<String>,
    fallbackKeys: List<String> = emptyList(),
): String {
    for (key in primaryKeys) {
        val envVal = System.getenv(key)?.trim()
        if (!envVal.isNullOrEmpty()) return envVal
    }
    for (key in primaryKeys) {
        val fileVal = dotEnv[key]?.trim()
        if (!fileVal.isNullOrEmpty()) return fileVal
    }
    for (key in fallbackKeys) {
        val envVal = System.getenv(key)?.trim()
        if (!envVal.isNullOrEmpty()) return envVal
    }
    for (key in fallbackKeys) {
        val fileVal = dotEnv[key]?.trim()
        if (!fileVal.isNullOrEmpty()) return fileVal
    }
    return ""
}

fun String.toBuildConfigStringLiteral(): String {
    val escaped = this
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "\\r")
    return "\"$escaped\""
}

val geminiApiKey = resolveConfigValue(
    primaryKeys = listOf("MEMORIES_GEMINI_API_KEY"),
    fallbackKeys = listOf("EXPO_PUBLIC_GEMINI_API_KEY"),
)
val firebaseApiKey = resolveConfigValue(
    primaryKeys = listOf("MEMORIES_FIREBASE_ANDROID_API_KEY", "MEMORIES_FIREBASE_API_KEY"),
    fallbackKeys = listOf("EXPO_PUBLIC_FIREBASE_ANDROID_API_KEY", "EXPO_PUBLIC_FIREBASE_API_KEY"),
)
val firebaseProjectId = resolveConfigValue(
    primaryKeys = listOf("MEMORIES_FIREBASE_PROJECT_ID"),
    fallbackKeys = listOf("EXPO_PUBLIC_FIREBASE_PROJECT_ID"),
)
val firebaseAppId = resolveConfigValue(
    primaryKeys = listOf("MEMORIES_FIREBASE_ANDROID_APP_ID", "MEMORIES_FIREBASE_APP_ID"),
    fallbackKeys = listOf("EXPO_PUBLIC_FIREBASE_ANDROID_APP_ID", "EXPO_PUBLIC_FIREBASE_APP_ID"),
)
val firebaseStorageBucket = resolveConfigValue(
    primaryKeys = listOf("MEMORIES_FIREBASE_STORAGE_BUCKET"),
    fallbackKeys = listOf("EXPO_PUBLIC_FIREBASE_STORAGE_BUCKET"),
)
val firebaseMessagingSenderId = resolveConfigValue(
    primaryKeys = listOf("MEMORIES_FIREBASE_MESSAGING_SENDER_ID"),
    fallbackKeys = listOf("EXPO_PUBLIC_FIREBASE_MESSAGING_SENDER_ID"),
)
val googleWebClientId = resolveConfigValue(
    primaryKeys = listOf("MEMORIES_GOOGLE_WEB_CLIENT_ID"),
    fallbackKeys = listOf("EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID"),
)

val resolvedVersionCode = (
    (findProperty("MEMORIES_VERSION_CODE") as? String)
        ?: System.getenv("MEMORIES_VERSION_CODE")
        ?: System.getenv("VERSION_CODE")
)?.trim()?.toIntOrNull()?.takeIf { it > 0 } ?: 1

val resolvedVersionName = (
    (findProperty("MEMORIES_VERSION_NAME") as? String)
        ?: System.getenv("MEMORIES_VERSION_NAME")
        ?: System.getenv("VERSION_NAME")
)?.trim()?.takeIf { it.isNotEmpty() } ?: "1.0.0"

val releaseStoreFilePath = resolveConfigValue(
    primaryKeys = listOf("MEMORIES_RELEASE_STORE_FILE"),
)
val releaseStorePassword = resolveConfigValue(
    primaryKeys = listOf("MEMORIES_RELEASE_STORE_PASSWORD"),
)
val releaseKeyAlias = resolveConfigValue(
    primaryKeys = listOf("MEMORIES_RELEASE_KEY_ALIAS"),
)
val releaseKeyPassword = resolveConfigValue(
    primaryKeys = listOf("MEMORIES_RELEASE_KEY_PASSWORD"),
)
val hasReleaseSigningConfig = releaseStoreFilePath.isNotEmpty() &&
    releaseStorePassword.isNotEmpty() &&
    releaseKeyAlias.isNotEmpty() &&
    releaseKeyPassword.isNotEmpty()

android {
    namespace = "com.frgorp.memories"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.frgorp.memories"
        minSdk = 26
        targetSdk = 35
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables {
            useSupportLibrary = true
        }

        buildConfigField("String", "GEMINI_API_KEY", geminiApiKey.toBuildConfigStringLiteral())
        buildConfigField("String", "FIREBASE_API_KEY", firebaseApiKey.toBuildConfigStringLiteral())
        buildConfigField("String", "FIREBASE_PROJECT_ID", firebaseProjectId.toBuildConfigStringLiteral())
        buildConfigField("String", "FIREBASE_APP_ID", firebaseAppId.toBuildConfigStringLiteral())
        buildConfigField("String", "FIREBASE_STORAGE_BUCKET", firebaseStorageBucket.toBuildConfigStringLiteral())
        buildConfigField("String", "FIREBASE_MESSAGING_SENDER_ID", firebaseMessagingSenderId.toBuildConfigStringLiteral())
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", googleWebClientId.toBuildConfigStringLiteral())
    }

    signingConfigs {
        if (hasReleaseSigningConfig) {
            create("release") {
                storeFile = rootProject.file(releaseStoreFilePath)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            // Use custom release keystore when configured; otherwise sign with the
            // debug keystore so `make apk` / `make distribute` produce a sideloadable APK
            // whose SHA-1 matches local Firebase Google Sign-In registration (Penpal parity).
            signingConfig = if (hasReleaseSigningConfig) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            // Keep applicationId identical to release so Firebase Android app registration
            // and Google Sign-In OAuth SHA-1 bindings work consistently in debug builds.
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
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
            all { test ->
                test.systemProperty(
                    "memories.recordScreenshots",
                    System.getProperty("memories.recordScreenshots") ?: "false",
                )
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.10.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    testImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Firebase Android SDK (BoM 34.9.0 matches Kotlin 2.0.21 + Coroutines 1.9.0; -ktx artifacts removed in 34.x)
    implementation(platform("com.google.firebase:firebase-bom:34.9.0"))
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")

    // Native Google Sign-In via Jetpack Credential Manager
    implementation("androidx.credentials:credentials:1.3.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")

    // CameraX + on-device ML Kit Barcode Scanning for ISBN capture (Kotlin 2.0.21 compatible)
    val cameraxVersion = "1.4.1"
    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")
    implementation("com.google.mlkit:barcode-scanning:17.3.0")
    // Firebase Firestore pulls guava:32.1.3-android at runtime, which promotes listenablefuture to
    // 9999.0-empty-to-avoid-conflict-with-guava on compileClasspath; declare matching guava so
    // CameraX's ProcessCameraProvider ListenableFuture compiles cleanly with 0 extra APK size.
    implementation("com.google.guava:guava:32.1.3-android")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")

    // Headless Compose screenshot capture (libraries only; no roborazzi Gradle plugin needed)
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.50.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.50.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test.ext:junit:1.2.1")
}
