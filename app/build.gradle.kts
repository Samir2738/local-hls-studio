import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

// Optional Play Store upload keystore loaded from untracked keystore.properties.
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.local.hlsstudio"
    compileSdk = 36
    buildToolsVersion = "35.0.0"

    defaultConfig {
        // Unique production application ID ready for Google Play Console.
        applicationId = "io.github.samir2738.localhlsstudio"
        minSdk = 26
        targetSdk = 36
        versionCode = 6
        versionName = "1.4.0"

        // Ship both 64-bit (arm64-v8a) and 32-bit NEON (armeabi-v7a) so both modern
        // 64-bit phones and 32-bit Samsung/budget devices are supported.
        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        getByName("debug") {
            enableV1Signing = true
            enableV2Signing = true
            enableV3Signing = true
        }
        if (keystorePropertiesFile.exists()) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
                enableV1Signing = true
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        debug {
            isDebuggable = true
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            // Uses production upload keystore when keystore.properties is present;
            // falls back to local debug keystore for dev/sideload builds.
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    bundle {
        abi {
            enableSplit = true
        }
        language {
            enableSplit = true
        }
        density {
            enableSplit = true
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
            pickFirsts += "lib/**/libc++_shared.so"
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
    implementation(libs.androidx.datastore.preferences)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)

    // Built-in offline HLS & MP4 preview player (zero INTERNET permission required)
    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.exoplayer.hls)
    implementation(libs.androidx.media3.ui)

    implementation(libs.kotlinx.coroutines.android)

    // -------------------------------------------------------------------------
    // FFmpeg Engine (behind com.local.hlsstudio.media.MediaEngine interface)
    // Current (GPL-3.0, includes libx264 + h264_mediacodec):
    //   com.antonkarpenko:ffmpeg-kit-min-gpl:3.0.1
    // Closed-source LGPL alternative (MediaCodec H.264 encode + FFmpeg HLS mux):
    //   Swap to com.antonkarpenko:ffmpeg-kit-min:3.0.1 in gradle/libs.versions.toml
    //   BEFORE integrating proprietary SDKs such as Google AdMob.
    // -------------------------------------------------------------------------
    implementation(libs.ffmpeg.kit.min.gpl)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    testImplementation(libs.kotlinx.coroutines.test)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
