package com.droidmind.assistant.core.processing

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AssistantProcessingPreferences @Inject constructor(@ApplicationContext context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("droidmind_processing_preferences", Context.MODE_PRIVATE)

    fun mode(): AssistantProcessingMode = AssistantProcessingPolicy.modeFromStored(prefs.getString("mode", null))
    fun setMode(mode: AssistantProcessingMode) { prefs.edit().putString("mode", mode.name).apply() }

    // This is a connectivity hint, not proof that the Gemini endpoint is reachable.
    fun connectivity(): AssistantConnectivity = try {
        val manager = app.getSystemService(ConnectivityManager::class.java)
        if (manager == null) AssistantConnectivity.UNKNOWN
        else {
            val network = manager.activeNetwork
            if (network == null) AssistantConnectivity.UNAVAILABLE
            else {
                val caps = manager.getNetworkCapabilities(network)
                when {
                    caps == null -> AssistantConnectivity.UNKNOWN
                    !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) -> AssistantConnectivity.UNAVAILABLE
                    else -> AssistantConnectivity.AVAILABLE
                }
            }
        }
    } catch (_: RuntimeException) { AssistantConnectivity.UNKNOWN }
}
