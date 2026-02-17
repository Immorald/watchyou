plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val signalingServerUrl = (project.findProperty("SIGNALING_SERVER_URL") as String?)
    ?.trim()
    ?.ifBlank { null }
    ?: "ws://10.0.2.2:8080"
val turnServerUrl = (project.findProperty("TURN_SERVER_URL") as String?)
    ?.trim()
    ?.ifBlank { null }
    ?: ""
val turnServerUsername = (project.findProperty("TURN_SERVER_USERNAME") as String?)
    ?.trim()
    ?.ifBlank { null }
    ?: ""
val turnServerPassword = (project.findProperty("TURN_SERVER_PASSWORD") as String?)
    ?.trim()
    ?.ifBlank { null }
    ?: ""

android {
    namespace = "com.watchyou.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.watchyou.app"
        minSdk = 29
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "SIGNALING_SERVER_URL", "\"$signalingServerUrl\"")
        buildConfigField("String", "TURN_SERVER_URL", "\"$turnServerUrl\"")
        buildConfigField("String", "TURN_SERVER_USERNAME", "\"$turnServerUsername\"")
        buildConfigField("String", "TURN_SERVER_PASSWORD", "\"$turnServerPassword\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.02"))
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.5")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.5")
    implementation("androidx.lifecycle:lifecycle-service:2.8.5")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Prebuilt WebRTC AAR from Maven Central that keeps org.webrtc package names.
    implementation("io.github.webrtc-sdk:android:137.7151.05")
    implementation("org.java-websocket:Java-WebSocket:1.5.6")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
