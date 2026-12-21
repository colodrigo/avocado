// A tool for the PC, not part of the app: it runs the second reader (PaddleOCR) on photos, to measure it.
plugins { id("org.jetbrains.kotlin.jvm"); application }

java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    // Shared with the app, which has its own build of ONNX Runtime.
    sourceSets["main"].kotlin.srcDir("src/shared/kotlin")
}

application { mainClass.set("com.nutrigym.paddle.MainKt") }

dependencies {
    implementation(project(":labelreader"))
    // A copy already on the PC (onnxJar in ~/.gradle/gradle.properties), or the one on Maven Central.
    val jar = providers.gradleProperty("onnxJar").orNull
    if (jar != null) implementation(files(jar)) else implementation("com.microsoft.onnxruntime:onnxruntime:1.32.0")
}
