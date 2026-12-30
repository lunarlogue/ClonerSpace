plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "app.clonespace.container"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.clonespace.container"
        minSdk = 26
        // Targeted at Android 11 (API 30) for reliable BlackBox scoped-storage and hidden-API compatibility
        targetSdk = 30
        versionCode = 2
        versionName = "2.0.0-blackbox"

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a")
            isUniversalApk = true
        }
    }

    packaging {
        jniLibs {
            // Required on AGP 8.x so BlackBox can locate extracted .so binaries on Android 11
            useLegacyPackaging = true
        }
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    // 1. Primary BlackBox virtualization engine (drop Bcore-release.aar into app/libs/)
    implementation(fileTree(mapOf("dir" to "libs", "include" to listOf("*.aar", "*.jar"))))

    // Optional JitPack fallback if your chosen BlackBox fork publishes a working single-module artifact:
    // implementation("com.github.FBlackBox:BlackBox:2.1.0")

    // Hidden API bypass helper commonly needed by modern BlackBox forks on Android 10–15
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")

    // Jetpack Compose Material 3 UI
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
