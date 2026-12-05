
package com.droidmind.assistant.core.security

import android.util.Log
import com.google.firebase.appcheck.FirebaseAppCheck
import com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory

object AppCheckInitializer {

    fun initialize() {

        FirebaseAppCheck.getInstance()
            .installAppCheckProviderFactory(
                DebugAppCheckProviderFactory.getInstance()
            )

        Log.d(
            "DroidMindAppCheck",
            "Debug App Check provider initialized"
        )
    }
}
