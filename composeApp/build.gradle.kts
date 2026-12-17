import com.google.firebase.crashlytics.buildtools.gradle.CrashlyticsExtension
import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("app.cash.sqldelight")
    // Reads google-services.json; Crashlytics uploads R8 mapping files so release crashes are readable
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
}

/** Versions are declared inline, as in the rest of our projects **/
val koinVersion = "4.2.2"
val ktorVersion = "3.5.2"
val serializationVersion = "1.11.0"
val coroutinesVersion = "1.11.0"
val settingsVersion = "1.3.0"
val sandwichVersion = "2.4.0"
val navigationVersion = "2.9.2"
val lifecycleVersion = "2.11.0"
val dateTimeVersion = "0.8.0"
val sqlDelightVersion = "2.1.0"
val coilVersion = "3.6.3"

// API keys live in local.properties (git-ignored) and are written into a generated
// source file at build time, so they never appear in the repository. A missing key
// builds fine; the feature that needs it just stays off.
val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val googleBooksApiKey: String = localProperties.getProperty("GOOGLE_BOOKS_API_KEY", "").trim()
// The OpenRouter proxy in server/recommend-proxy: its HTTPS address and shared app token
val recommendProxyUrl: String = localProperties.getProperty("RECOMMEND_PROXY_URL", "").trim().trimEnd('/')
val recommendProxyToken: String = localProperties.getProperty("RECOMMEND_PROXY_TOKEN", "").trim()

// The release signing key, kept outside the repository. Without it, release builds come out unsigned.
fun signingValue(name: String): String? =
    (localProperties.getProperty(name) ?: providers.gradleProperty(name).orNull)?.takeIf { it.isNotBlank() }
val releaseStoreFile = signingValue("RELEASE_STORE_FILE")
val releaseStorePassword = signingValue("RELEASE_STORE_PASSWORD")

val generateApiKeys by tasks.registering {
    val key = googleBooksApiKey
    val proxyUrl = recommendProxyUrl
    val proxyToken = recommendProxyToken
    val outputDir = layout.buildDirectory.dir("generated/apiKeys/commonMain/kotlin")
    inputs.property("googleBooksApiKey", key)
    inputs.property("recommendProxyUrl", proxyUrl)
    inputs.property("recommendProxyToken", proxyToken)
    outputs.dir(outputDir)
    doLast {
        // Declared here, not at script level, so the task doesn't capture the script (configuration cache)
        fun kotlinString(value: String) = value.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")
        val file = outputDir.get().file("app/tsundoku/book/reader/config/ApiKeys.kt").asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            |package app.tsundoku.book.reader.config
            |
            |/** Generated from local.properties. Do not edit or commit. */
            |internal object ApiKeys {
            |    const val GOOGLE_BOOKS: String = "${kotlinString(key)}"
            |    const val RECOMMEND_PROXY_URL: String = "${kotlinString(proxyUrl)}"
            |    const val RECOMMEND_PROXY_TOKEN: String = "${kotlinString(proxyToken)}"
            |}
            |""".trimMargin()
        )
    }
}

kotlin {
    androidTarget {
        @OptIn(ExperimentalKotlinGradlePluginApi::class)
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    // No iosX64: Compose Multiplatform 1.12 dropped the Intel simulator target.
    // iosArm64 is the device, iosSimulatorArm64 the Apple Silicon simulator.
    listOf(iosArm64(), iosSimulatorArm64()).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
            // SQLDelight's native-driver links against the system sqlite3 C API;
            // the static framework doesn't pull it in on its own.
            linkerOpts.add("-lsqlite3")
        }
    }

    sourceSets {
        commonMain {
            kotlin.srcDir(generateApiKeys)
        }
        commonMain.dependencies {
            // Request and response types shared with the Tsundoku server
            implementation(project(":api"))

            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.materialIconsExtended)

            // Navigation & ViewModel
            implementation("org.jetbrains.androidx.navigation:navigation-compose:$navigationVersion")
            // Back interception (the add-book form's unsaved-changes check); navigation-compose already brings this version
            implementation("org.jetbrains.androidx.navigationevent:navigationevent-compose:1.1.0")
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-viewmodel-compose:$lifecycleVersion")
            implementation("org.jetbrains.androidx.lifecycle:lifecycle-runtime-compose:$lifecycleVersion")

            // Koin - dependency injection
            implementation("io.insert-koin:koin-core:$koinVersion")
            implementation("io.insert-koin:koin-compose:$koinVersion")
            implementation("io.insert-koin:koin-compose-viewmodel:$koinVersion")

            // Ktor - networking
            implementation("io.ktor:ktor-client-core:$ktorVersion")
            implementation("io.ktor:ktor-client-content-negotiation:$ktorVersion")
            implementation("io.ktor:ktor-serialization-kotlinx-json:$ktorVersion")

            // Sandwich - sealed API response handling
            implementation("com.github.skydoves:sandwich:$sandwichVersion")
            implementation("com.github.skydoves:sandwich-ktor:$sandwichVersion")

            // Serialization
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:$serializationVersion")

            // Coroutine
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:$coroutinesVersion")

            // Date & time
            implementation("org.jetbrains.kotlinx:kotlinx-datetime:$dateTimeVersion")

            // Multiplatform Settings - shared preference
            implementation("com.russhwolf:multiplatform-settings:$settingsVersion")
            implementation("com.russhwolf:multiplatform-settings-no-arg:$settingsVersion")

            // SQLDelight - local database
            implementation("app.cash.sqldelight:runtime:$sqlDelightVersion")
            implementation("app.cash.sqldelight:coroutines-extensions:$sqlDelightVersion")

            // Coil - book covers, fetched through the same Ktor engines
            implementation("io.coil-kt.coil3:coil-compose:$coilVersion")
            implementation("io.coil-kt.coil3:coil-network-ktor3:$coilVersion")
        }

        androidMain.dependencies {
            implementation(compose.preview)
            implementation("androidx.activity:activity-compose:1.13.0")
            implementation("io.insert-koin:koin-android:$koinVersion")
            implementation("io.ktor:ktor-client-okhttp:$ktorVersion")
            implementation("app.cash.sqldelight:android-driver:$sqlDelightVersion")
            // ISBN scanning: Google's scanner UI via Play services, no camera permission needed
            implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
            // Google Drive backup: Google sign-in and the drive.appdata permission
            implementation("com.google.android.gms:play-services-auth:22.0.0")
            // Firebase: usage analytics and crash reports (iOS gets them through Swift Package Manager)
            implementation(project.dependencies.platform("com.google.firebase:firebase-bom:35.3.0"))
            implementation("com.google.firebase:firebase-analytics")
            implementation("com.google.firebase:firebase-crashlytics")
        }

        iosMain.dependencies {
            implementation("io.ktor:ktor-client-darwin:$ktorVersion")
            implementation("app.cash.sqldelight:native-driver:$sqlDelightVersion")
        }

        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:$coroutinesVersion")
            implementation("io.ktor:ktor-client-mock:$ktorVersion")
            implementation("com.russhwolf:multiplatform-settings-test:$settingsVersion")
        }

        // Repository tests run against a real SQLite database through the JVM
        // driver, which only the Android unit-test source set can load.
        val androidUnitTest by getting {
            dependencies {
                implementation("app.cash.sqldelight:sqlite-driver:$sqlDelightVersion")
            }
        }
    }
}

sqldelight {
    databases {
        create("BookTrackerDatabase") {
            packageName.set("app.tsundoku.book.reader.database")
        }
    }
}

android {
    namespace = "app.tsundoku.book.reader"
    compileSdk = 37
    compileSdkMinor = 1

    defaultConfig {
        applicationId = "app.tsundoku.book.reader"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    sourceSets["main"].manifest.srcFile("src/androidMain/AndroidManifest.xml")
    sourceSets["main"].res.srcDirs("src/androidMain/res")
    // The app's baseline profile (see the file for why it lists the whole package)
    sourceSets["main"].baselineProfiles.directories.add("src/androidMain/baselineProfiles")

    buildFeatures {
        buildConfig = true
    }
    signingConfigs {
        if (releaseStoreFile != null && releaseStorePassword != null) {
            create("release") {
                storeFile = file(releaseStoreFile)
                storePassword = releaseStorePassword
                keyAlias = "tsundoku"
                // keytool's default key store format uses one password for both
                keyPassword = releaseStorePassword
            }
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Release code, debug signing: for measuring performance on a device, since
        // a debuggable build runs Compose far slower than users will ever see it
        create("benchmark") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += listOf("release")
            // Local performance builds have no need to upload their mapping file
            configure<CrashlyticsExtension> { mappingFileUploadEnabled = false }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        resources {
            excludes += setOf(
                "META-INF/LICENSE.md",
                "META-INF/LICENSE",
                "META-INF/LICENSE.txt",
                "META-INF/NOTICE",
                "META-INF/NOTICE.txt",
                "META-INF/DEPENDENCIES"
            )
        }
    }
    dependencies {
        debugImplementation(compose.uiTooling)
    }
}
