plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// The contract between the app and the Tsundoku server: request and
// response types plus the limits both sides agree on. The app and the server
// compile against the same classes, so a change that breaks one fails the build.
kotlin {
    // Java 17 bytecode, which both the Android app and the server can load
    jvm {
        compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
    }
    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")
        }
    }
}
