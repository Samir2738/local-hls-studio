plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "com.local.hlsstudio"
    compileSdk = 36
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.local.hlsstudio"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"

        // Target arm64-v8a exclusively to minimize APK size and keep installs lean on 4 GB RAM phones.
        ndk {
            abiFilters += "arm64-v8a"
        }

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ""
            isDebuggable = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Signed with the local debug keystore for convenient personal-use sideloading.
            // Replace with your own release keystore before distributing externally.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        jniLibs {
            // Uncompressed, 16 KB page-aligned native libraries for Android 15/16+ devices.
            useLegacyPackaging = false
            pickFirsts += "lib/arm64-v8a/libc++_shared.so"
        }
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    implementation(libs.kotlinx.coroutines.android)

    // -------------------------------------------------------------------------
    // FFmpeg Engine (behind com.local.hlsstudio.media.MediaEngine interface)
    // Option A (Active default): Maintained community fork on Maven Central
    //   dev.ffmpegkit-maintained:ffmpeg-kit-min-gpl:8.1.9 (GPL-3.0, libx264, NDK r27c, 16 KB)
    // Option B (Local AAR override): Place your own arm64-v8a FFmpegKit AAR in app/libs/
    //   and replace the line below with:
    //   implementation(files("libs/ffmpeg-kit-min-gpl-arm64-v8a.aar"))
    //   implementation("com.arthenica:smart-exception-java:0.2.1")
    // -------------------------------------------------------------------------
    implementation(libs.ffmpeg.kit.min.gpl)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.kotlinx.coroutines.test)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
