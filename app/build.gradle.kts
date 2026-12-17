plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.visibly.phonecam"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.visibly.phonecam"
        // Dev target is a Galaxy F22 on Android 13 (API 33); 26 covers the FOREGROUND_SERVICE
        // basics comfortably while FOREGROUND_SERVICE_CAMERA (API 29+) is checked at runtime.
        minSdk = 26
        targetSdk = 34
        versionCode = 1
        versionName = "0.1.0-phase1"
    }

    buildTypes {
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
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")

    // CameraX
    implementation("androidx.camera:camera-core:1.3.4")
    implementation("androidx.camera:camera-camera2:1.3.4")
    implementation("androidx.camera:camera-lifecycle:1.3.4")

    // WebRTC Android library (hardware H.264 via MediaCodec under the hood)
    implementation("io.getstream:stream-webrtc-android:1.1.1")

    // Lightweight embedded HTTP/WebSocket server for local signaling
    implementation("org.nanohttpd:nanohttpd-websocket:2.3.1")

    // JSON for the signaling envelope
    implementation("org.json:json:20240303")
}
