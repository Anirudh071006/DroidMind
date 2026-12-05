
plugins {

    alias(libs.plugins.android.application)

    alias(libs.plugins.kotlin.compose)

    alias(libs.plugins.kotlin.serialization)

    alias(libs.plugins.hilt)

    alias(libs.plugins.ksp)

    // Firebase
    alias(libs.plugins.google.services)

    alias(libs.plugins.androidx.room)
}

android {

    namespace = "com.droidmind.assistant"

    compileSdk {
        version = release(37)
    }

    defaultConfig {

        applicationId = "com.droidmind.assistant"

        minSdk = 26
        targetSdk = 37

        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner =
            "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {

        release {

            optimization {
                enable = false
            }
        }
    }

    compileOptions {

        sourceCompatibility = JavaVersion.VERSION_11

        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {

        compose = true
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {

    // =====================================
    // ANDROID CORE
    // =====================================

    implementation(libs.androidx.core.ktx)

    implementation(libs.androidx.activity.compose)

    // =====================================
    // JETPACK COMPOSE
    // =====================================

    implementation(platform(libs.androidx.compose.bom))

    implementation(libs.androidx.compose.material3)

    implementation(libs.androidx.compose.ui)

    implementation(libs.androidx.compose.ui.graphics)

    implementation(libs.androidx.compose.ui.tooling.preview)

    // =====================================
    // LIFECYCLE & VIEWMODEL
    // =====================================

    implementation(libs.androidx.lifecycle.runtime.ktx)

    implementation(libs.androidx.lifecycle.runtime.compose)

    implementation(libs.androidx.lifecycle.viewmodel.ktx)

    implementation(libs.androidx.lifecycle.viewmodel.compose)

    // =====================================
    // NAVIGATION
    // =====================================

    implementation(libs.androidx.navigation.compose)

    // =====================================
    // HILT
    // =====================================

    implementation(libs.hilt.android)

    ksp(libs.hilt.compiler)

    // =====================================
    // ROOM DATABASE
    // =====================================

    implementation(libs.androidx.room.runtime)

    implementation(libs.androidx.room.ktx)

    ksp(libs.androidx.room.compiler)

    // =====================================
    // DATASTORE
    // =====================================

    implementation(libs.androidx.datastore.preferences)

    // =====================================
    // WORKMANAGER
    // =====================================

    implementation(libs.androidx.work.runtime.ktx)

    // =====================================
    // COROUTINES
    // =====================================

    implementation(libs.kotlinx.coroutines.core)

    implementation(libs.kotlinx.coroutines.android)

    // =====================================
    // KOTLIN SERIALIZATION
    // =====================================

    implementation(libs.kotlinx.serialization.json)

    // =====================================
    // FIREBASE AI LOGIC
    // =====================================

    implementation(platform(libs.firebase.bom))

    implementation(libs.firebase.ai)

    // =====================================
    // FIREBASE APP CHECK
    // =====================================

    implementation(libs.firebase.appcheck)

    // Emulator and debug builds
    debugImplementation(libs.firebase.appcheck.debug)

    // Release builds
    releaseImplementation(libs.firebase.appcheck.playintegrity)

    // =====================================
    // UNIT TESTING
    // =====================================

    testImplementation(libs.junit)

    testImplementation(libs.kotlinx.coroutines.test)

    // =====================================
    // ANDROID UI TESTING
    // =====================================

    androidTestImplementation(
        platform(libs.androidx.compose.bom)
    )

    androidTestImplementation(
        libs.androidx.compose.ui.test.junit4
    )

    androidTestImplementation(libs.androidx.espresso.core)

    androidTestImplementation(libs.androidx.junit)

    // =====================================
    // DEBUG TOOLS
    // =====================================

    debugImplementation(libs.androidx.compose.ui.test.manifest)

    debugImplementation(libs.androidx.compose.ui.tooling)

// =====================================
// MARKDOWN AND CODE RENDERING
// =====================================

    implementation(libs.markdown.core)

    implementation(libs.markdown.material3)

    implementation(libs.markdown.code)

}
