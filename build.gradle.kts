
// Top-level build configuration for DroidMind

plugins {

    alias(libs.plugins.android.application) apply false

    alias(libs.plugins.kotlin.compose) apply false

    alias(libs.plugins.kotlin.serialization) apply false

    alias(libs.plugins.hilt) apply false

    alias(libs.plugins.ksp) apply false

    // Firebase Google Services
    alias(libs.plugins.google.services) apply false

    alias(libs.plugins.androidx.room) apply false
}
