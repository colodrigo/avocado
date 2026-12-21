import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The key that signs the public versions: keystore.properties, made by tools/crear-clave.ps1, kept off GitHub.
// Without it (anybody else who builds the app) the release is signed with the test key.
val keys = rootProject.file("keystore.properties").takeIf { it.exists() }?.let { f -> Properties().apply { f.inputStream().use { load(it) } } }

android {
    namespace = "com.nutrigym"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.nutrigym"
        minSdk = 26
        targetSdk = 35
        versionCode = 20
        versionName = "0.20"
        // -Pemu: for the emulator of the PC.
        ndk { abiFilters += if (project.hasProperty("emu")) "x86_64" else "arm64-v8a" }
    }
    signingConfigs {
        if (keys != null) create("own") {
            storeFile = file(keys.getProperty("storeFile")); storePassword = keys.getProperty("storePassword")
            keyAlias = keys.getProperty("keyAlias"); keyPassword = keys.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.getByName(if (keys != null) "own" else "debug")
        }
    }
    buildFeatures { compose = true }
    sourceSets["main"].kotlin.srcDir("../paddle/src/shared/kotlin")
    // Compressed libraries: a much smaller download.
    packaging { jniLibs.useLegacyPackaging = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            it.maxHeapSize = "2g"
            it.systemProperty("roborazzi.test.record", "true")
            it.systemProperty("robolectric.graphicsMode", "NATIVE")
        }
    }
}

composeCompiler { stabilityConfigurationFile = layout.projectDirectory.file("stable.txt") }

dependencies {
    implementation(project(":labelreader"))
    implementation(project(":training"))
    // The bundled model: it ships inside the app and never downloads anything.
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // Runs the second OCR engine (PaddleOCR, models in assets/paddle), also offline.
    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.32.0")
    // Live reading with the camera.
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.camera:camera-camera2:1.4.1")
    implementation("androidx.camera:camera-lifecycle:1.4.1")
    implementation("androidx.camera:camera-view:1.4.1")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    // Screens.
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.activity:activity-compose:1.9.3")

    implementation("androidx.profileinstaller:profileinstaller:1.4.1")

    testImplementation(platform("androidx.compose:compose-bom:2024.12.01"))
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.39.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.39.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
