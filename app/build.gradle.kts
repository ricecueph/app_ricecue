plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services")
}

android {
    namespace = "com.example.ricecue"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.example.ricecue"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
}


dependencies {
    // Core AndroidX and UI
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)


    // Firebase
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.auth)
    implementation(libs.firebase.firestore)
    implementation(libs.firebase.messaging)
    implementation(libs.firebase.storage)
    implementation(libs.firebase.inappmessaging)

    // GIF support
    implementation(libs.android.gif.drawable)

    // CameraX
    implementation(libs.camera.core)
    implementation(libs.camera.camera2)
    implementation(libs.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.camera.extensions)

    // Guava for ListenableFuture (required by CameraX)
    implementation(libs.guava)

    // EXIF data handling
    implementation(libs.androidx.exifinterface)

    // Image loading
    implementation(libs.glide)
    annotationProcessor(libs.compiler)

    // OTP/Pin Input Views
    implementation(libs.otpview)
    implementation(libs.pinview)

    implementation(libs.androidx.viewpager2)

    // Room Database for local storage
    implementation("androidx.room:room-runtime:2.8.2")
    annotationProcessor("androidx.room:room-compiler:2.8.2")

    // WorkManager for background sync
    implementation("androidx.work:work-runtime:2.10.5")

    // MPAndroidChart for creating charts (ADD THIS)
    implementation(libs.mpandroidchart)

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)

    implementation(libs.tensorflow.lite)
    implementation(libs.tensorflow.lite.support)
}