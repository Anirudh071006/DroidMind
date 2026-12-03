
package com.droidmind.assistant

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

import com.droidmind.assistant.presentation.navigation.DroidMindNavigation
import com.droidmind.assistant.ui.theme.DroidMindTheme

import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {

            DroidMindTheme {

                DroidMindNavigation()

            }
        }
    }
}
