plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "il.co.offline.hebrewassistant"
    compileSdk = 36
    ndkVersion = "27.2.12479018"

    packaging {
        jniLibs {
            pickFirsts += setOf("**/libggml-base.so", "**/libggml-cpu.so", "**/libggml*.so")
            excludes += setOf("lib/arm64-v8a/**", "lib/x86/**", "lib/x86_64/**")
        }
    }

    defaultConfig {
        applicationId = "il.co.offline.hebrewassistant"
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        ndk {
            abiFilters += listOf("armeabi-v7a")
        }
    }

    buildTypes {
        debug {
            isJniDebuggable = false
        }
        release {
            isMinifyEnabled = false
        }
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
    implementation(project(":smollm"))
    implementation(project(":whisper"))
    implementation(libs.androidx.core.ktx)
    implementation("androidx.activity:activity-ktx:1.10.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.1")
}
