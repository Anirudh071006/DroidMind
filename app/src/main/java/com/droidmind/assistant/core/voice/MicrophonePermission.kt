package com.droidmind.assistant.core.voice

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager

object MicrophonePermission {
    const val NAME = Manifest.permission.RECORD_AUDIO
    fun isGranted(context: Context): Boolean =
        context.checkSelfPermission(NAME) == PackageManager.PERMISSION_GRANTED
}
