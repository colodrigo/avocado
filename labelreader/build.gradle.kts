plugins {
    id("org.jetbrains.kotlin.jvm")
    application
}

// Any JDK from 17 up: the code is made for 17.
java { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

application { mainClass.set("com.nutrigym.label.BenchKt") }

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test { useJUnitPlatform() }

// The words of each language live in /diccionarios, where anybody can find and correct them.
tasks.processResources { from("../diccionarios") { include("*.txt"); into("labels") } }
