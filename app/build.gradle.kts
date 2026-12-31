plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.aboutlibraries)
}

android {
    namespace = "com.bl4ckswordsman.nightjar"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.bl4ckswordsman.nightjar"
        minSdk = 33
        targetSdk = 36
        versionName = "0.1.0" // x-release-please-version
        // Formula: major * 10000 + minor * 100 + patch (synced automatically in Release Please PRs)
        versionCode = 100

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            val keystoreEnv = System.getenv("SIGNING_KEYSTORE_PATH")
            if (keystoreEnv != null) {
                storeFile = file(keystoreEnv)
                storePassword = System.getenv("SIGNING_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("SIGNING_KEY_ALIAS")
                keyPassword = System.getenv("SIGNING_KEY_PASSWORD")
            }
            // If env vars are absent (local dev), release builds remain unsigned.
            // The CI workflow decodes the base64 keystore secret into a temp file
            // and sets SIGNING_KEYSTORE_PATH to that path before running Gradle.
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
            isDebuggable = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            vcsInfo.include = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (System.getenv("SIGNING_KEYSTORE_PATH") != null) {
                signingConfig = signingConfigs.findByName("release")
            }
        }
    }

    dependenciesInfo {
        // Disables Google-signed dependency metadata in APKs (required by F-Droid)
        // and App Bundles for reproducible builds.
        includeInApk = false
        includeInBundle = false
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
        aidl = true
    }

    androidResources {
        generateLocaleConfig = true
        val discoveredLocales = buildList {
            add("en")
            layout.projectDirectory.dir("src/main/res").asFileTree
                .matching { include("values-*/strings.xml") }
                .files
                .map { it.parentFile.name.removePrefix("values-") }
                .filter { qualifier ->
                    qualifier.startsWith("b+") ||
                        Regex("^[a-z]{2,3}(-r[A-Z]{2})?$").matches(qualifier)
                }
                .distinct()
                .sorted()
                .let(::addAll)
        }
        localeFilters += discoveredLocales
    }

    lint {
        error += setOf(
            "ExtraTranslation",
            "StringFormatInvalid",
            "StringFormatMatches",
            "ImpliedQuantity",
        )
        warning += setOf("MissingTranslation")
    }

    testOptions {
        unitTests {
            isIncludeAndroidResources = true
        }
    }
}

tasks.withType<Test>().configureEach {
    jvmArgs(
        "--add-opens=java.base/jdk.internal.access=ALL-UNNAMED",
        "--add-opens=java.base/java.lang=ALL-UNNAMED",
        "--add-opens=java.base/java.lang.reflect=ALL-UNNAMED",
        "--add-opens=java.base/java.util=ALL-UNNAMED"
    )
}

dependencies {
    // Core
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)

    // Compose BOM (manages all compose versions)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)

    // Lifecycle + ViewModel
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)

    // Hilt DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    // DataStore
    implementation(libs.datastore.preferences)

    // Coroutines
    implementation(libs.coroutines.android)

    // AppCompat for per-app language support (AppCompatDelegate)
    implementation(libs.appcompat)

    // Dependencies Listing
    implementation(libs.aboutlibraries.compose)
    implementation(libs.aboutlibraries.core)

    // Shizuku (optional automatic app unpinning on timer expiry)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)


    // Unit tests
    testImplementation(libs.junit)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.mockito.kotlin)
    testImplementation(libs.mockito.core)
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)

    // Instrumented tests
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)

    // Debug
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
