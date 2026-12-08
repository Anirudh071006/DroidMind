package com.droidmind.assistant.presentation.assistant

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer

import androidx.compose.material3.*

import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable

import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import com.droidmind.assistant.ui.theme.DroidMindNeutralPalette
import androidx.compose.ui.platform.LocalContext
import com.droidmind.assistant.core.voice.SpeechInputState
import com.droidmind.assistant.core.voice.SpeechOutputState
import com.droidmind.assistant.presentation.assistant.voice.AssistantVoiceController
import com.droidmind.assistant.presentation.assistant.voice.AssistantVoiceControls
import com.droidmind.assistant.presentation.assistant.voice.VoiceSettingsDialog
import com.droidmind.assistant.presentation.assistant.voice.VoiceInteractionPolicy
import com.droidmind.assistant.core.memory.MemoryPolicy
import com.droidmind.assistant.presentation.assistant.memory.PersonalMemoryDialog
import com.droidmind.assistant.core.notification.NotificationChatQuery
import com.droidmind.assistant.presentation.assistant.notification.NotificationChatDialog
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.droidmind.assistant.presentation.assistant.agent.AgentChatPolicy
import com.droidmind.assistant.presentation.assistant.agent.UnifiedAgentApprovalCard

import com.droidmind.assistant.domain.model.ChatMessage
import com.droidmind.assistant.domain.model.MessageRole
import com.droidmind.assistant.presentation.home.HomeOrb
import com.droidmind.assistant.presentation.home.AssistantOrbState
import com.droidmind.assistant.presentation.navigation.NavigationIcons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.droidmind.assistant.core.designsystem.DroidMindMarkdown

import com.droidmind.assistant.presentation.history.ConversationHistoryDrawer
import com.droidmind.assistant.presentation.history.ConversationHistoryViewModel
import kotlinx.coroutines.launch

// ============================================
// MAIN ASSISTANT SCREEN
// ============================================



@Composable
fun AssistantScreen(
    assistantViewModel: AssistantViewModel,
    historyViewModel: ConversationHistoryViewModel
) {

    val uiState by assistantViewModel.uiState
        .collectAsStateWithLifecycle()

    val historyState by historyViewModel.uiState
        .collectAsStateWithLifecycle()

    val conversationCount by historyViewModel.conversationCount
        .collectAsStateWithLifecycle()

    val searchQuery by historyViewModel.searchQuery
        .collectAsStateWithLifecycle()

    val listState = rememberLazyListState()

    val drawerState = rememberDrawerState(
        initialValue = DrawerValue.Closed
    )

    val scope = rememberCoroutineScope()

    val notificationContext = LocalContext.current
    val notificationDarkTheme = DroidMindNeutralPalette.isDark(MaterialTheme.colorScheme)
    val voiceContext = LocalContext.current.applicationContext
    val voice = remember(voiceContext) { AssistantVoiceController(voiceContext) }
    val voiceInput by voice.input.collectAsStateWithLifecycle()
    val voiceOutput by voice.output.collectAsStateWithLifecycle()
    val voiceNotice by voice.notice.collectAsStateWithLifecycle()
    val voiceSettings by voice.preferences.collectAsStateWithLifecycle()
    var showVoiceSettings by remember { mutableStateOf(false) }
    var notificationQuery by remember { mutableStateOf<NotificationChatQuery.Request?>(null) }
    var memoryRequest by remember { mutableStateOf<MemoryPolicy.Request?>(null) }
    DisposableEffect(voice) { onDispose { voice.close() } }

    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var assistantForeground by remember(lifecycle) {
        mutableStateOf(lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycle, assistantViewModel, voice) {
        fun syncForeground() {
            assistantForeground = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
            if (!assistantForeground) {
                voice.setEnabled(false)
                showVoiceSettings = false
                notificationQuery = null
                memoryRequest = null
            }
            assistantViewModel.setAssistantForeground(assistantForeground)
        }
        val observer = LifecycleEventObserver { _, _ -> syncForeground() }
        lifecycle.addObserver(observer)
        syncForeground()
        onDispose {
            lifecycle.removeObserver(observer)
            voice.setEnabled(false)
            assistantViewModel.setAssistantForeground(false)
        }
    }



    var showNewChatDialog by rememberSaveable {
        mutableStateOf(false)
    }
    var pendingConversationId by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    val displayedConversationId = uiState.conversationId
    fun voiceCanInteractNow(): Boolean {
        val current = assistantViewModel.uiState.value
        if (current.conversationId != displayedConversationId) return false
        return VoiceInteractionPolicy.canInteract(
            foreground = lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED),
            busy = current.isBusy || current.isAgentRequest,
            overlayOpen = drawerState.currentValue != DrawerValue.Closed ||
                drawerState.targetValue != DrawerValue.Closed || showNewChatDialog ||
                pendingConversationId != null || showVoiceSettings || notificationQuery != null || memoryRequest != null || current.conversationSwitchError != null
        )
    }

    val voiceEnabled = VoiceInteractionPolicy.canInteract(
        foreground = assistantForeground,
        busy = uiState.isBusy || uiState.isAgentRequest,
        overlayOpen = drawerState.currentValue != DrawerValue.Closed ||
            drawerState.targetValue != DrawerValue.Closed || showNewChatDialog ||
            pendingConversationId != null || showVoiceSettings || notificationQuery != null || memoryRequest != null || uiState.conversationSwitchError != null
    )
    SideEffect { voice.setEnabled(voiceEnabled) }
    LaunchedEffect(uiState.conversationId) { voice.cancelAll(); notificationQuery = null; memoryRequest = null }
    val voiceCanRead = voiceEnabled && voiceSettings.value != null && !voiceSettings.busy && voiceInput !is SpeechInputState.Listening &&
        voiceInput !is SpeechInputState.Processing && voiceInput !is SpeechInputState.Result
    // ========================================
    // NEW CONVERSATION ACTION
    // ========================================

    fun requestNewChat() {
        voice.cancelAll()

        if (uiState.isLoading || uiState.isSaving || uiState.isAgentRequest) {
            return
        }

        if (
            uiState.messages.isNotEmpty() ||
            uiState.inputText.isNotBlank()
        ) {

            showNewChatDialog = true

        } else {

            assistantViewModel.startNewConversation()
        }
    }

    // ========================================
    // AUTOMATIC SCROLLING
    // ========================================

    LaunchedEffect(
        uiState.conversationId,
        uiState.isLoading,
        uiState.messages.size,
        uiState.isGenerating,
        uiState.isSaving,
        uiState.streamingText,
        uiState.errorMessage,
        uiState.isStopped,
        uiState.agentApproval?.id,
        uiState.agentPreviousOutcomes
    ) {

        if (
            uiState.messages.isNotEmpty() &&
            !uiState.isLoading
        ) {

            val hasStatusItem =
                uiState.isGenerating ||
                        uiState.isSaving ||
                        uiState.errorMessage != null ||
                        uiState.isStopped

            val endIndex =
                uiState.messages.size +
                        if (hasStatusItem) 1 else 0

            listState.scrollToItem(endIndex)
        }
    }

    // ========================================
    // MODAL HISTORY DRAWER
    // ========================================

    ModalNavigationDrawer(

        drawerState = drawerState,

        gesturesEnabled = true,

        drawerContent = {



            ConversationHistoryDrawer(

                drawerState = drawerState,

                uiState = historyState,

                conversationCount = conversationCount,

                activeConversationId =
                    uiState.conversationId,

                searchQuery = searchQuery,

                canStartNewChat =
                    !uiState.isLoading &&
                            !uiState.isSaving && !uiState.isAgentRequest,

                canOpenConversation =
                    !uiState.isBusy,

                onSearchQueryChange =
                    historyViewModel::updateSearchQuery,

                onClearSearch =
                    historyViewModel::clearSearch,

                onNewChat = {

                    scope.launch {

                        drawerState.close()

                        requestNewChat()
                    }
                },

                onClose = {

                    scope.launch {

                        drawerState.close()
                    }
                },

                onRetry =
                    historyViewModel::retryLoading,

                onConversationClick = { conversationId ->

                    if (!uiState.isBusy) {

                        if (
                            conversationId !=
                            uiState.conversationId
                        ) {

                            if (
                                uiState.inputText.isNotBlank() ||
                                uiState.canRetry
                            ) {

                                pendingConversationId =
                                    conversationId

                            } else {

                                assistantViewModel.openConversation(
                                    conversationId
                                )
                            }
                        }

                        scope.launch {

                            drawerState.close()
                        }
                    }
                },

                onRenameConversation =
                    assistantViewModel::renameConversation,

                onDeleteConversation =
                    assistantViewModel::deleteConversation,

                onClearAllHistory =
                    assistantViewModel::clearConversationHistory
            )


        }

    ) {

        // ====================================
        // EXISTING ASSISTANT INTERFACE
        // ====================================

        Column(
            modifier = Modifier
                .fillMaxSize()
                .imePadding()
        ) {

            AssistantHeader(

                enabled =
                    !uiState.isLoading &&
                            !uiState.isSaving && !uiState.isAgentRequest,

                onOpenHistory = {
                    voice.cancelAll()
                    scope.launch {
                        drawerState.open()
                    }
                },

                onNewChat = {
                    requestNewChat()
                }
            )


            HorizontalDivider(
                color =
                    MaterialTheme.colorScheme.outlineVariant
            )

            LazyColumn(
                state = listState,

                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),

                contentPadding = PaddingValues(
                    horizontal = 14.dp,
                    vertical = 9.dp
                ),

                verticalArrangement =
                    Arrangement.spacedBy(9.dp)
            ) {

                if (uiState.isLoading) {

                    item(key = "restore-status") {

                        PersistenceIndicator(
                            text = "Restoring conversation..."
                        )
                    }

                } else {

                    if (
                        uiState.messages.isEmpty() &&
                        !uiState.isSaving &&
                        uiState.errorMessage == null
                    ) {

                        item(key = "welcome") {

                            AssistantWelcomeSection(
                                onSuggestionClick =
                                    assistantViewModel::selectSuggestion
                            )
                        }
                    }

                    items(
                        items = uiState.messages,

                        key = { message -> message.id }

                    ) { message ->

                        val isAssistant =
                            message.role ==
                                    MessageRole.ASSISTANT

                        val canRegenerate =
                            isAssistant &&
                                    !uiState.isBusy &&
                                    uiState.errorMessage == null &&
                                    !uiState.isStopped &&
                                    !AgentChatPolicy.isAgentOutcome(message.content) &&
                                    message.id ==
                                    uiState.messages.lastOrNull()?.id

                        Column(
                            modifier = Modifier.fillMaxWidth()
                        ) {

                            ChatMessageBubble(
                                message = message
                            )

                            if (isAssistant) {

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(Modifier.weight(1f)) {
                                        ResponseActionBar(

                                            content = AgentChatPolicy.displayText(message.content),

                                            canRegenerate =
                                                canRegenerate,

                                            onRegenerate = {
                                                voice.cancelAll()
                                                assistantViewModel.regenerateLastResponse()
                                            },

                                            modifier = Modifier
                                        )
                                    }
                                    TextButton(
                                        enabled = voiceCanRead && voiceOutput != SpeechOutputState.Initializing,
                                        onClick = {
                                            val current = assistantViewModel.uiState.value
                                            if (voiceCanInteractNow() && current.conversationId == uiState.conversationId &&
                                                current.messages.any { it.id == message.id && it.content == message.content }) {
                                                voice.readAloud(AgentChatPolicy.displayText(message.content))
                                            }
                                        }
                                    ) { Text("Read aloud", style = MaterialTheme.typography.labelMedium) }
                                }
                            }
                        }
                    }

                    // =============================
                    // DATABASE SAVING STATE
                    // =============================

                    if (uiState.isSaving) {

                        item(key = "request-status") {

                            Column(
                                verticalArrangement =
                                    Arrangement.spacedBy(10.dp)
                            ) {

                                if (
                                    uiState.streamingText.isNotBlank()
                                ) {

                                    ChatMessageBubble(

                                        message = ChatMessage(
                                            id = "saving-response",

                                            content =
                                                uiState.streamingText,

                                            role =
                                                MessageRole.ASSISTANT,

                                            timestamp = 0L
                                        ),

                                        isStreaming = true
                                    )
                                }

                                PersistenceIndicator(
                                    text = "Saving conversation..."
                                )
                            }
                        }

                    } else if (uiState.isAgentRequest) {
                        item(key = "request-status") {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (uiState.agentPreviousOutcomes.isNotBlank()) {
                                    Text("Previous tool outcomes", style = MaterialTheme.typography.titleSmall)
                                    SelectionContainer { Text(uiState.agentPreviousOutcomes) }
                                }
                                val approval = uiState.agentApproval
                                if (approval != null) {
                                    UnifiedAgentApprovalCard(
                                        approval = approval,
                                        enabled = assistantForeground,
                                        onDecision = { approved ->
                                            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                                                assistantViewModel.respondToAgentApproval(approval.id, approved)
                                            }
                                        }
                                    )
                                } else {
                                    PersistenceIndicator("Preparing or processing action...")
                                }
                            }
                        }
                    } else if (uiState.isGenerating) {

                        item(key = "request-status") {

                            if (
                                uiState.streamingText.isEmpty()
                            ) {

                                ThinkingIndicator()

                            } else {

                                StreamingResponse(
                                    text =
                                        uiState.streamingText
                                )
                            }
                        }

                    } else if (
                        uiState.errorMessage != null
                    ) {

                        item(key = "request-status") {

                            AiErrorCard(

                                message =
                                    uiState.errorMessage.orEmpty(),

                                onRetry = {
                                    voice.cancelAll()
                                    assistantViewModel.retryLastMessage()
                                },

                                canRetry =
                                    uiState.canRetry
                            )
                        }

                    } else if (uiState.isStopped) {

                        item(key = "request-status") {

                            GenerationStoppedCard(
                                onRetry = {
                                    voice.cancelAll()
                                    assistantViewModel.retryLastMessage()
                                }
                            )
                        }
                    }

                    item(key = "chat-end") {

                        Spacer(
                            modifier = Modifier.height(1.dp)
                        )
                    }
                }
            }

            // =================================
            // MESSAGE COMPOSER
            // =================================

            AssistantVoiceControls(
                controller = voice,
                input = voiceInput,
                output = voiceOutput,
                notice = voiceNotice,
                enabled = voiceEnabled,
                canInteractNow = ::voiceCanInteractNow,
                settings = voiceSettings,
                onOpenNotifications = {
                    if (voiceCanInteractNow()) {
                        voice.cancelAll()
                        notificationContext.startActivity(android.content.Intent(
                            notificationContext,
                            com.droidmind.assistant.presentation.notification.NotificationSetupActivity::class.java
                        ).putExtra(DroidMindNeutralPalette.EXTRA_DARK_THEME, notificationDarkTheme))
                    }
                },
                onOpenMemory = {
                    if (voiceCanInteractNow()) {
                        voice.cancelAll()
                        memoryRequest = MemoryPolicy.Request.Manage
                    }
                },
                onOpenSettings = {
                    if (voiceCanInteractNow()) {
                        voice.setEnabled(false)
                        showVoiceSettings = true
                    }
                },
                onAcceptTranscript = { transcript ->
                    if (voiceCanInteractNow()) {
                        val draft = assistantViewModel.uiState.value.inputText
                        voice.acceptTranscript(draft, transcript)?.let(assistantViewModel::updateInput)
                    }
                }
            ) { voiceActions ->
                MessageComposer(
                    voiceActions = voiceActions,
                    text = uiState.inputText,

                    isGenerating = uiState.isGenerating,

                    isLocked =
                        uiState.isLoading ||
                                uiState.isSaving || !assistantForeground,

                    onTextChange =
                        assistantViewModel::updateInput,

                    onSend = {
                        if (voiceCanInteractNow()) {
                            voice.cancelAll()
                            val draft = assistantViewModel.uiState.value.inputText
                            val memory = MemoryPolicy.parse(draft)
                            val request = if (memory == null) NotificationChatQuery.parse(draft) else null
                            if (memory != null) {
                                memoryRequest = memory
                                assistantViewModel.updateInput("")
                            } else if (request != null) {
                                // Intercept before the ViewModel saves the message or invokes a model.
                                notificationQuery = request
                                assistantViewModel.updateInput("")
                            } else assistantViewModel.sendMessage()
                        }
                    },

                    onStop =
                        assistantViewModel::stopGeneration
                )
            }
        }
    }

    // ========================================
    // VOICE SETTINGS
    // ========================================
    if (assistantForeground) memoryRequest?.let { request ->
        PersonalMemoryDialog(request, onDismiss = { memoryRequest = null })
    }
    if (assistantForeground) notificationQuery?.let { query ->
        NotificationChatDialog(query, onDismiss = { notificationQuery = null })
    }
    if (showVoiceSettings && assistantForeground) {
        VoiceSettingsDialog(
            state = voiceSettings,
            onSave = { settings ->
                if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) && !assistantViewModel.uiState.value.isBusy) {
                    voice.savePreferences(settings)
                }
            },
            onRetry = voice::reloadPreferences,
            onDismiss = { showVoiceSettings = false }
        )
    }

    // ========================================
    // NEW CHAT CONFIRMATION
    // ========================================

    if (showNewChatDialog) {

        AlertDialog(

            onDismissRequest = {
                showNewChatDialog = false
            },

            title = {
                Text("Start new conversation?")
            },

            text = {

                Text(
                    "Your saved conversation will remain " +
                            "in chat history. Unsent drafts and " +
                            "incomplete responses will be discarded."
                )
            },

            confirmButton = {

                TextButton(

                    enabled =
                        !uiState.isLoading &&
                                !uiState.isSaving && !uiState.isAgentRequest,

                    onClick = {

                        assistantViewModel
                            .startNewConversation()

                        showNewChatDialog = false
                    }
                ) {

                    Text("New chat")
                }
            },

            dismissButton = {

                TextButton(

                    onClick = {
                        showNewChatDialog = false
                    }
                ) {

                    Text("Cancel")
                }
            }
        )

// ============================================
// SWITCH CONVERSATION CONFIRMATION
// ============================================

        pendingConversationId?.let { conversationId ->

            AlertDialog(

                onDismissRequest = {

                    pendingConversationId = null
                },

                title = {

                    Text("Switch conversation?")
                },

                text = {

                    Text(
                        "Your saved messages will remain available. " +
                                "Unsent drafts and pending unsaved " +
                                "responses will be discarded."
                    )
                },

                confirmButton = {

                    TextButton(

                        enabled = !uiState.isBusy,

                        onClick = {

                            assistantViewModel.openConversation(
                                conversationId
                            )

                            pendingConversationId = null
                        }
                    ) {

                        Text("Switch")
                    }
                },

                dismissButton = {

                    TextButton(

                        onClick = {

                            pendingConversationId = null
                        }
                    ) {

                        Text("Cancel")
                    }
                }
            )
        }

// ============================================
// CONVERSATION SWITCH ERROR
// ============================================

        uiState.conversationSwitchError?.let { message ->

            AlertDialog(

                onDismissRequest = {

                    assistantViewModel
                        .dismissConversationSwitchError()
                },

                title = {

                    Text("Conversation action failed")
                },

                text = {

                    Text(message)
                },

                confirmButton = {

                    TextButton(

                        onClick = {

                            assistantViewModel
                                .dismissConversationSwitchError()
                        }
                    ) {

                        Text("OK")
                    }
                }
            )
        }

    }
}


// ============================================
// ASSISTANT HEADER
// ============================================

@Composable
private fun AssistantHeader(
    onNewChat: () -> Unit,
    onOpenHistory: () -> Unit,
    enabled: Boolean = true
) {
    val iconColor = MaterialTheme.colorScheme.primary

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onOpenHistory,
            modifier = Modifier.semantics {
                contentDescription = "Open conversation history"
            }
        ) {
            Canvas(modifier = Modifier.size(22.dp)) {
                val w = size.width
                val h = size.height
                val stroke = 2.dp.toPx()

                drawLine(
                    color = iconColor,
                    start = Offset(w * 0.12f, h * 0.24f),
                    end = Offset(w * 0.88f, h * 0.24f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = iconColor,
                    start = Offset(w * 0.12f, h * 0.50f),
                    end = Offset(w * 0.68f, h * 0.50f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = iconColor,
                    start = Offset(w * 0.12f, h * 0.76f),
                    end = Offset(w * 0.46f, h * 0.76f),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }

        Spacer(modifier = Modifier.width(4.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "DroidMind AI",
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 17.sp),
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Local tools + Gemini",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        TextButton(
            onClick = onNewChat,
            enabled = enabled
        ) {
            Text(
                text = "+ New chat",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

// ============================================
// WELCOME SECTION
// ============================================

@Composable
private fun AssistantWelcomeSection(
    onSuggestionClick: (String) -> Unit
) {

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {

        HomeOrb(
            state = AssistantOrbState.IDLE
        )

        Text(
            text = "How can I help you?",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = "Think smarter. Accomplish more.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(28.dp))

        Column(
            modifier = Modifier.fillMaxWidth()
        ) {

            Text(
                text = "TRY ASKING",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(12.dp))

            val suggestions = listOf(
                "Check my battery",
                "Calculate 125 × 8",
                "Set a timer for 10 minutes",
                "Explain Kotlin coroutines"
            )

            suggestions.forEach { suggestion ->

                SuggestionCard(
                    text = suggestion,
                    onClick = {
                        onSuggestionClick(suggestion)
                    }
                )

                Spacer(modifier = Modifier.height(10.dp))
            }
        }
    }
}

// ============================================
// SUGGESTION CARD
// ============================================

@Composable
private fun SuggestionCard(
    text: String,
    onClick: () -> Unit
) {

    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,

        colors = CardDefaults.cardColors(
            containerColor =
                MaterialTheme.colorScheme.surface
        )
    ) {

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),

            verticalAlignment = Alignment.CenterVertically
        ) {

            Icon(
                imageVector = NavigationIcons.Assistant,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )

            Text(
                text = "↗",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

// ============================================
// CHAT MESSAGE BUBBLE
// ============================================


// ============================================
// CHAT MESSAGE BUBBLE
// ============================================

@Composable
private fun ChatMessageBubble(
    message: ChatMessage,
    isStreaming: Boolean = false
) {

    val isUser =
        message.role == MessageRole.USER

    Box(

        modifier = Modifier.fillMaxWidth(),

        contentAlignment = if (isUser) {
            Alignment.CenterEnd
        } else {
            Alignment.CenterStart
        }

    ) {

        Column(

            modifier = Modifier.fillMaxWidth(
                if (isUser) 0.86f else 1f
            ),

            horizontalAlignment = if (isUser) {
                Alignment.End
            } else {
                Alignment.Start
            }

        ) {

            // =================================
            // MESSAGE AUTHOR
            // =================================

            Text(

                text = if (isUser) {
                    "You"
                } else {
                    "DroidMind"
                },

                style = MaterialTheme.typography.labelSmall,

                color = if (isUser) {

                    MaterialTheme
                        .colorScheme.onSurfaceVariant

                } else {

                    MaterialTheme
                        .colorScheme.primary
                }
            )

            Spacer(
                modifier = Modifier.height(6.dp)
            )

            // =================================
            // MESSAGE CONTENT
            // =================================

            Surface(

                shape = MaterialTheme.shapes.large,
                border = if (isUser) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),

                color = if (isUser) {

                    MaterialTheme
                        .colorScheme.primaryContainer

                } else {

                    MaterialTheme
                        .colorScheme.surface
                },

                contentColor = if (isUser) {

                    MaterialTheme
                        .colorScheme.onPrimaryContainer

                } else {

                    MaterialTheme
                        .colorScheme.onSurface
                }

            ) {

                if (isUser || isStreaming || AgentChatPolicy.isAgentOutcome(message.content)) {

                    // Plain text for user messages
                    // and incomplete streaming responses

                    SelectionContainer {

                        Text(

                            text = if (isUser) message.content else AgentChatPolicy.displayText(message.content),

                            modifier = Modifier.padding(
                                horizontal = 12.dp,
                                vertical = 8.dp
                            ),

                            style = MaterialTheme
                                .typography.bodyLarge.copy(fontSize = 15.sp)
                        )
                    }

                } else {

                    // Rich Markdown for completed
                    // AI-generated responses

                    DroidMindMarkdown(

                        content = message.content,

                        modifier = Modifier.padding(
                            horizontal = 12.dp,
                            vertical = 8.dp
                        )
                    )
                }
            }
        }
    }
}


// ============================================
// AI THINKING INDICATOR
// ============================================

@Composable
private fun ThinkingIndicator() {

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface
    ) {

        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {

            CircularProgressIndicator(
                modifier = Modifier.size(22.dp),
                strokeWidth = 2.dp,
                color = MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.width(12.dp))

            Text(
                text = "DroidMind is thinking...",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}


// ============================================
// STREAMING AI RESPONSE
// ============================================

@Composable
private fun StreamingResponse(
    text: String
) {

    Column(
        modifier = Modifier.fillMaxWidth()
    ) {

        ChatMessageBubble(

            message = ChatMessage(

                id = "streaming-response",

                content = text,

                role = MessageRole.ASSISTANT,

                timestamp = 0L
            ),

            isStreaming = true
        )

        Spacer(
            modifier = Modifier.height(10.dp)
        )

        Row(

            modifier = Modifier.padding(
                horizontal = 4.dp
            ),

            verticalAlignment =
                Alignment.CenterVertically

        ) {

            CircularProgressIndicator(

                modifier = Modifier.size(14.dp),

                strokeWidth = 2.dp,

                color =
                    MaterialTheme.colorScheme.primary
            )

            Spacer(
                modifier = Modifier.width(8.dp)
            )

            Text(

                text = "Generating response...",

                style =
                    MaterialTheme.typography.labelSmall,

                color =
                    MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}


// ============================================
// AI ERROR CARD
// ============================================

@Composable
private fun AiErrorCard(
    message: String,
    onRetry: () -> Unit,
    canRetry: Boolean = true
) {

    Surface(
        modifier = Modifier.fillMaxWidth(),

        shape = MaterialTheme.shapes.large,

        color = MaterialTheme.colorScheme.surface
    ) {

        Column(
            modifier = Modifier.padding(16.dp)
        ) {

            Text(
                text = "Unable to complete request",

                style = MaterialTheme.typography.titleSmall,

                color = MaterialTheme.colorScheme.error
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                text = message,

                style = MaterialTheme.typography.bodyMedium,

                color =
                    MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (canRetry) {

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(onClick = onRetry) {

                    Text("↻ Retry")
                }
            }
        }
    }
}


// ============================================
// GENERATION STOPPED CARD
// ============================================

@Composable
private fun GenerationStoppedCard(
    onRetry: () -> Unit
) {

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {

        Column(
            modifier = Modifier.padding(16.dp)
        ) {

            Text(
                text = "Generation stopped",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "You stopped the response. " +
                        "You can retry or send another message.",

                style = MaterialTheme.typography.bodyMedium,

                color =
                    MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(6.dp))

            TextButton(onClick = onRetry) {
                Text("↻ Retry")
            }
        }
    }
}

// ============================================
// MESSAGE COMPOSER
// ============================================


// ============================================
// COMPACT MESSAGE COMPOSER
// ============================================


@Composable
private fun MessageComposer(
    text: String,
    isGenerating: Boolean,
    isLocked: Boolean,
    onTextChange: (String) -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit,
    voiceActions: @Composable () -> Unit
) {
    val canSend = text.isNotBlank() && !isGenerating && !isLocked
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 3.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = colors.surfaceContainerHigh,
            border = BorderStroke(1.dp, colors.outlineVariant)
        ) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 3.dp)) {
                // A full-width draft above the compact controls keeps long text readable.
                BasicTextField(
                    value = text,
                    onValueChange = onTextChange,
                    enabled = !isLocked,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 40.dp)
                        .semantics { contentDescription = "Message draft" },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 15.sp, color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    singleLine = false,
                    minLines = 1,
                    maxLines = 5,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
                    decorationBox = { innerTextField ->
                        Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), contentAlignment = Alignment.CenterStart) {
                            if (text.isEmpty()) Text("Ask DroidMind...", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                            innerTextField()
                        }
                    }
                )
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
                    voiceActions()
                    // Keep the target 48dp even though the visible button is smaller.
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        IconButton(
                            onClick = { if (isGenerating) onStop() else if (canSend) onSend() },
                            enabled = !isLocked && (isGenerating || canSend),
                            modifier = Modifier.fillMaxSize().semantics {
                                contentDescription = if (isGenerating) "Stop generation" else "Send message"
                            }
                        ) {
                            Surface(
                                modifier = Modifier.size(36.dp),
                                shape = CircleShape,
                                color = when {
                                    isGenerating -> colors.errorContainer
                                    canSend -> colors.primary
                                    else -> colors.onSurface.copy(alpha = .12f)
                                },
                                contentColor = when {
                                    isGenerating -> colors.onErrorContainer
                                    canSend -> colors.onPrimary
                                    else -> colors.onSurface.copy(alpha = .38f)
                                }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    ComposerActionIcon(isGenerating = isGenerating)
                                }
                            }
                        }
                    }
                }
            }
        }
        Text("AI can make mistakes.", Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
            color = colors.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

// ============================================
// CUSTOM SEND / STOP VECTOR ICON
// ============================================

@Composable
private fun ComposerActionIcon(
    isGenerating: Boolean
) {

    val iconColor = LocalContentColor.current

    Canvas(
        modifier = Modifier.size(24.dp)
    ) {

        val w = size.width
        val h = size.height

        if (isGenerating) {

            // STOP SQUARE

            drawRect(
                color = iconColor,

                topLeft = Offset(
                    x = w * 0.25f,
                    y = h * 0.25f
                ),

                size = Size(
                    width = w * 0.50f,
                    height = h * 0.50f
                )
            )

        } else {

            // UPWARD SEND ARROW

            val stroke = 2.4.dp.toPx()

            drawLine(
                color = iconColor,

                start = Offset(
                    w * 0.50f,
                    h * 0.82f
                ),

                end = Offset(
                    w * 0.50f,
                    h * 0.20f
                ),

                strokeWidth = stroke,
                cap = StrokeCap.Round
            )

            // LEFT ARROW HEAD

            drawLine(
                color = iconColor,

                start = Offset(
                    w * 0.22f,
                    h * 0.47f
                ),

                end = Offset(
                    w * 0.50f,
                    h * 0.20f
                ),

                strokeWidth = stroke,
                cap = StrokeCap.Round
            )

            // RIGHT ARROW HEAD

            drawLine(
                color = iconColor,

                start = Offset(
                    w * 0.50f,
                    h * 0.20f
                ),

                end = Offset(
                    w * 0.78f,
                    h * 0.47f
                ),

                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}

// ============================================
// DATABASE OPERATION INDICATOR
// ============================================

@Composable
private fun PersistenceIndicator(
    text: String
) {

    Surface(
        modifier = Modifier.fillMaxWidth(),

        shape = MaterialTheme.shapes.large,

        color = MaterialTheme.colorScheme.surface
    ) {

        Row(
            modifier = Modifier.padding(16.dp),

            verticalAlignment = Alignment.CenterVertically,

            horizontalArrangement =
                Arrangement.spacedBy(12.dp)
        ) {

            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),

                strokeWidth = 2.dp,

                color = MaterialTheme.colorScheme.primary
            )

            Text(
                text = text,

                style = MaterialTheme.typography.bodyMedium,

                color =
                    MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
