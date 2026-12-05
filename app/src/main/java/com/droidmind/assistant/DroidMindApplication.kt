package com.droidmind.assistant

import android.app.Application
import com.google.firebase.FirebaseApp
import com.droidmind.assistant.core.security.AppCheckInitializer
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class DroidMindApplication : Application() {

    override fun onCreate() {

        super.onCreate()

        // Initialize Firebase
        FirebaseApp.initializeApp(this)

        // Initialize build-specific App Check provider
        AppCheckInitializer.initialize()
    }
}
