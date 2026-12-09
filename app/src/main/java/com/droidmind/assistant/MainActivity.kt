package com.droidmind.assistant

import android.os.Bundle

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels

import com.droidmind.assistant.presentation.assistant.AssistantViewModel
import com.droidmind.assistant.presentation.navigation.DroidMindNavigation
import com.droidmind.assistant.ui.theme.DroidMindTheme

import dagger.hilt.android.AndroidEntryPoint
import com.droidmind.assistant.presentation.history.ConversationHistoryViewModel
@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val assistantViewModel:
            AssistantViewModel by viewModels()

    private val historyViewModel: ConversationHistoryViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {

        super.onCreate(savedInstanceState)

        enableEdgeToEdge()

        setContent {

            DroidMindTheme {

                DroidMindNavigation(
                    getAssistantViewModel = { assistantViewModel },
                    getHistoryViewModel = { historyViewModel }
                )
            }
        }
    }
}
