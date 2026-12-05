
package com.droidmind.assistant.presentation.history

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

import com.droidmind.assistant.domain.model.Conversation

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

import kotlinx.coroutines.delay

// ============================================
// DATE GROUPS
// ============================================

private enum class HistorySection(
    val label: String
) {

    TODAY("Today"),

    YESTERDAY("Yesterday"),

    PREVIOUS_7_DAYS("Previous 7 Days"),

    OLDER("Older")
}

// ============================================
// GROUP CONVERSATIONS BY DATE
// ============================================

private fun groupConversations(
    conversations: List<Conversation>,
    today: LocalDate,
    zoneId: ZoneId
): Map<HistorySection, List<Conversation>> {

    return conversations.groupBy { conversation ->

        val conversationDate =
            Instant.ofEpochMilli(conversation.updatedAt)
                .atZone(zoneId)
                .toLocalDate()

        val daysAgo = ChronoUnit.DAYS.between(
            conversationDate,
            today
        )

        when {

            daysAgo <= 0L ->
                HistorySection.TODAY

            daysAgo == 1L ->
                HistorySection.YESTERDAY

            daysAgo <= 7L ->
                HistorySection.PREVIOUS_7_DAYS

            else ->
                HistorySection.OLDER
        }
    }
}

// ============================================
// MAIN HISTORY DRAWER
// ============================================

@Composable
fun ConversationHistoryDrawer(
    drawerState: DrawerState,
    uiState: ConversationHistoryUiState,
    conversationCount: Int?,
    activeConversationId: String?,
    searchQuery: String,
    canStartNewChat: Boolean,
    canOpenConversation: Boolean,
    onSearchQueryChange: (String) -> Unit,
    onClearSearch: () -> Unit,
    onNewChat: () -> Unit,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onConversationClick: (String) -> Unit,
    onRenameConversation: (String, String) -> Unit,
    onDeleteConversation: (String) -> Unit,
    onClearAllHistory: () -> Unit
) {

    val focusManager = LocalFocusManager.current

    // ========================================
    // DIALOG STATES
    // ========================================

    var renameId by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    var renameTitle by rememberSaveable {
        mutableStateOf("")
    }

    var deleteId by rememberSaveable {
        mutableStateOf<String?>(null)
    }

    var deleteTitle by rememberSaveable {
        mutableStateOf("")
    }

    var showClearAllDialog by rememberSaveable {
        mutableStateOf(false)
    }

    // ========================================
    // DATE GROUPING
    // ========================================

    var zoneId by remember {
        mutableStateOf(ZoneId.systemDefault())
    }

    var today by remember {
        mutableStateOf(LocalDate.now(zoneId))
    }

    LaunchedEffect(drawerState.isOpen) {

        if (drawerState.isOpen) {

            while (true) {

                zoneId = ZoneId.systemDefault()

                today = LocalDate.now(zoneId)

                delay(60_000L)
            }

        } else {

            renameId = null
            deleteId = null
            showClearAllDialog = false
        }
    }

    val groupedConversations = remember(
        uiState.conversations,
        today,
        zoneId
    ) {

        groupConversations(
            conversations = uiState.conversations,
            today = today,
            zoneId = zoneId
        )
    }

    val isSearching = searchQuery.isNotBlank()

    ModalDrawerSheet(

        drawerState = drawerState,

        modifier = Modifier.width(320.dp),

        drawerContainerColor =
            MaterialTheme.colorScheme.surface

    ) {

        Column(
            modifier = Modifier
                .fillMaxHeight()
                .imePadding()
                .padding(horizontal = 16.dp)
        ) {

            Spacer(modifier = Modifier.height(20.dp))

            // ====================================
            // HEADER
            // ====================================

            Row(
                modifier = Modifier.fillMaxWidth(),

                verticalAlignment =
                    Alignment.CenterVertically
            ) {

                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    Text(
                        text = "DroidMind",

                        style =
                            MaterialTheme.typography.headlineSmall,

                        fontWeight = FontWeight.Bold,

                        color =
                            MaterialTheme.colorScheme.primary
                    )

                    Text(
                        text = "Conversation history",

                        style =
                            MaterialTheme.typography.bodySmall,

                        color =
                            MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TextButton(
                    onClick = {

                        focusManager.clearFocus()

                        onClose()
                    }
                ) {
                    Text("Close")
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ====================================
            // NEW CHAT
            // ====================================

            Button(
                onClick = {

                    focusManager.clearFocus()

                    onNewChat()
                },

                enabled = canStartNewChat,

                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),

                shape = MaterialTheme.shapes.large
            ) {

                Text(
                    text = "+",

                    style =
                        MaterialTheme.typography.titleLarge
                )

                Spacer(modifier = Modifier.width(10.dp))

                Text(
                    text = "New conversation",

                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(20.dp))

            // ====================================
            // SEARCH BAR
            // ====================================

            OutlinedTextField(

                value = searchQuery,

                onValueChange = onSearchQueryChange,

                modifier = Modifier.fillMaxWidth(),

                placeholder = {
                    Text("Search conversations...")
                },

                leadingIcon = {
                    HistorySearchIcon()
                },

                trailingIcon = {

                    if (searchQuery.isNotEmpty()) {

                        IconButton(

                            onClick = onClearSearch,

                            modifier = Modifier.semantics {
                                contentDescription =
                                    "Clear search"
                            }
                        ) {

                            Text(
                                text = "×",

                                style =
                                    MaterialTheme.typography.headlineSmall
                            )
                        }
                    }
                },

                singleLine = true,

                textStyle =
                    MaterialTheme.typography.bodyMedium,

                shape = MaterialTheme.shapes.large,

                colors = OutlinedTextFieldDefaults.colors(

                    focusedContainerColor =
                        MaterialTheme.colorScheme.surfaceContainer,

                    unfocusedContainerColor =
                        MaterialTheme.colorScheme.surfaceContainer,

                    focusedBorderColor =
                        MaterialTheme.colorScheme.primary,

                    unfocusedBorderColor =
                        MaterialTheme.colorScheme.outlineVariant
                )
            )

            Spacer(modifier = Modifier.height(12.dp))

            // ====================================
            // SEARCH RESULT COUNT
            // ====================================

            if (
                isSearching &&
                !uiState.isLoading &&
                uiState.errorMessage == null
            ) {

                val count = uiState.conversations.size

                Text(
                    text = if (count == 1) {
                        "1 matching conversation"
                    } else {
                        "$count matching conversations"
                    },

                    style =
                        MaterialTheme.typography.labelSmall,

                    color =
                        MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(12.dp))
            }

            HorizontalDivider(
                color =
                    MaterialTheme.colorScheme.outlineVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            // ====================================
            // CONVERSATION LIST
            // ====================================

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {

                when {

                    // LOADING STATE

                    uiState.isLoading -> {

                        CircularProgressIndicator(

                            modifier = Modifier
                                .size(28.dp)
                                .align(Alignment.Center),

                            strokeWidth = 3.dp
                        )
                    }

                    // ERROR STATE

                    uiState.errorMessage != null -> {

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.Center)
                                .padding(12.dp),

                            horizontalAlignment =
                                Alignment.CenterHorizontally
                        ) {

                            Text(
                                text =
                                    uiState.errorMessage.orEmpty(),

                                style =
                                    MaterialTheme.typography.bodyMedium,

                                color =
                                    MaterialTheme.colorScheme.error,

                                textAlign = TextAlign.Center
                            )

                            Spacer(
                                modifier = Modifier.height(12.dp)
                            )

                            OutlinedButton(
                                onClick = onRetry
                            ) {
                                Text("Retry")
                            }
                        }
                    }

                    // EMPTY STATE

                    uiState.conversations.isEmpty() -> {

                        EmptyHistoryState(
                            isSearching = isSearching,

                            onClearSearch = onClearSearch,

                            modifier =
                                Modifier.align(Alignment.Center)
                        )
                    }

                    // DATE GROUPED LIST

                    else -> {

                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),

                            verticalArrangement =
                                Arrangement.spacedBy(8.dp),

                            contentPadding =
                                PaddingValues(bottom = 12.dp)
                        ) {

                            HistorySection.entries.forEach { section ->

                                val conversations =
                                    groupedConversations[section]
                                        .orEmpty()

                                if (conversations.isNotEmpty()) {

                                    item(
                                        key = "section-${section.name}"
                                    ) {

                                        HistorySectionHeader(
                                            title = section.label
                                        )
                                    }

                                    items(

                                        items = conversations,

                                        key = { it.id }

                                    ) { conversation ->

                                        ConversationHistoryItem(

                                            conversation =
                                                conversation,

                                            isSelected =
                                                conversation.id ==
                                                        activeConversationId,

                                            enabled =
                                                canOpenConversation,

                                            onClick = {

                                                focusManager.clearFocus()

                                                onConversationClick(
                                                    conversation.id
                                                )
                                            },

                                            onRename = {

                                                focusManager.clearFocus()

                                                renameTitle =
                                                    conversation.title

                                                renameId =
                                                    conversation.id
                                            },

                                            onDelete = {

                                                focusManager.clearFocus()

                                                deleteTitle =
                                                    conversation.title

                                                deleteId =
                                                    conversation.id
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // ====================================
            // DRAWER FOOTER
            // ====================================

            HorizontalDivider(
                color =
                    MaterialTheme.colorScheme.outlineVariant
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = when (conversationCount) {

                    null ->
                        "Locally saved conversations"

                    1 ->
                        "1 locally saved conversation"

                    else ->
                        "$conversationCount locally saved conversations"
                },

                style =
                    MaterialTheme.typography.labelMedium,

                color =
                    MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(4.dp))

            Text(
                text = "Available offline",

                style =
                    MaterialTheme.typography.bodySmall,

                color =
                    MaterialTheme.colorScheme.primary
            )

            Spacer(modifier = Modifier.height(12.dp))

            // CLEAR ALL HISTORY BUTTON

            OutlinedButton(

                onClick = {

                    focusManager.clearFocus()

                    showClearAllDialog = true
                },

                enabled =
                    canOpenConversation &&
                            (
                                    (conversationCount ?: 0) > 0 ||
                                            uiState.conversations.isNotEmpty()
                                    ),

                modifier = Modifier.fillMaxWidth(),

                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor =
                        MaterialTheme.colorScheme.error
                ),

                shape = MaterialTheme.shapes.large
            ) {

                Text("Clear all history")
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    // ========================================
    // RENAME CONVERSATION DIALOG
    // ========================================

    renameId?.let { conversationId ->

        val cleanTitle = renameTitle.trim()

        val validTitle =
            cleanTitle.isNotBlank() &&
                    cleanTitle.length <= 100

        AlertDialog(

            onDismissRequest = {
                renameId = null
            },

            title = {
                Text("Rename conversation")
            },

            text = {

                Column {

                    Text(
                        text = "Enter a new title for this conversation.",

                        style =
                            MaterialTheme.typography.bodyMedium
                    )

                    Spacer(
                        modifier = Modifier.height(16.dp)
                    )

                    OutlinedTextField(

                        value = renameTitle,

                        onValueChange = {
                            renameTitle = it
                        },

                        modifier = Modifier.fillMaxWidth(),

                        label = {
                            Text("Conversation title")
                        },

                        singleLine = true,

                        isError = cleanTitle.length > 100,

                        supportingText = {

                            Text(
                                "${cleanTitle.length}/100 characters"
                            )
                        },

                        shape = MaterialTheme.shapes.medium
                    )
                }
            },

            confirmButton = {

                TextButton(

                    enabled =
                        validTitle && canOpenConversation,

                    onClick = {

                        onRenameConversation(
                            conversationId,
                            cleanTitle
                        )

                        renameId = null
                    }
                ) {
                    Text("Save")
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        renameId = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // ========================================
    // DELETE CONVERSATION DIALOG
    // ========================================

    deleteId?.let { conversationId ->

        AlertDialog(

            onDismissRequest = {
                deleteId = null
            },

            title = {
                Text("Delete conversation?")
            },

            text = {

                Column {

                    Text(
                        text = deleteTitle,

                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(
                        modifier = Modifier.height(12.dp)
                    )

                    Text(
                        "This conversation and all its messages " +
                                "will be permanently deleted. " +
                                "This action cannot be undone."
                    )

                    if (
                        conversationId ==
                        activeConversationId
                    ) {

                        Spacer(
                            modifier = Modifier.height(8.dp)
                        )

                        Text(
                            text =
                                "This is your current chat. " +
                                        "Its unsent draft and pending " +
                                        "response will also be discarded.",

                            color =
                                MaterialTheme.colorScheme.error
                        )
                    }
                }
            },

            confirmButton = {

                TextButton(

                    enabled = canOpenConversation,

                    onClick = {

                        onDeleteConversation(
                            conversationId
                        )

                        deleteId = null
                    },

                    colors = ButtonDefaults.textButtonColors(
                        contentColor =
                            MaterialTheme.colorScheme.error
                    )
                ) {

                    Text("Delete")
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        deleteId = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // ========================================
    // CLEAR ALL HISTORY DIALOG
    // ========================================

    if (showClearAllDialog) {

        AlertDialog(

            onDismissRequest = {
                showClearAllDialog = false
            },

            title = {
                Text("Clear all history?")
            },

            text = {

                Text(
                    "All saved conversations and messages " +
                            "will be permanently deleted from this " +
                            "device. Your current draft and pending " +
                            "response will also be discarded. " +
                            "This action cannot be undone."
                )
            },

            confirmButton = {

                TextButton(

                    enabled = canOpenConversation,

                    onClick = {

                        onClearAllHistory()

                        showClearAllDialog = false
                    },

                    colors = ButtonDefaults.textButtonColors(
                        contentColor =
                            MaterialTheme.colorScheme.error
                    )
                ) {

                    Text("Clear all")
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        showClearAllDialog = false
                    }
                ) {

                    Text("Cancel")
                }
            }
        )
    }
}

// ============================================
// DATE SECTION HEADER
// ============================================

@Composable
private fun HistorySectionHeader(
    title: String
) {

    Text(
        text = title,

        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = 4.dp,
                top = 12.dp,
                bottom = 4.dp
            ),

        style =
            MaterialTheme.typography.labelMedium,

        fontWeight = FontWeight.SemiBold,

        color =
            MaterialTheme.colorScheme.onSurfaceVariant
    )
}

// ============================================
// CONVERSATION ITEM
// ============================================

@Composable
private fun ConversationHistoryItem(
    conversation: Conversation,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit
) {

    var menuExpanded by remember {
        mutableStateOf(false)
    }

    LaunchedEffect(enabled) {

        if (!enabled) {
            menuExpanded = false
        }
    }

    val containerColor =
        if (isSelected) {

            MaterialTheme.colorScheme.primaryContainer

        } else {

            MaterialTheme.colorScheme.surfaceContainer
        }

    val contentColor =
        if (isSelected) {

            MaterialTheme.colorScheme.onPrimaryContainer

        } else {

            MaterialTheme.colorScheme.onSurface
        }

    Surface(

        modifier = Modifier.fillMaxWidth(),

        shape = MaterialTheme.shapes.large,

        color = containerColor,

        contentColor = contentColor

    ) {

        Row(
            verticalAlignment =
                Alignment.CenterVertically
        ) {

            // CLICKABLE CONVERSATION CONTENT

            Row(
                modifier = Modifier
                    .weight(1f)
                    .clickable(
                        enabled = enabled,
                        onClick = onClick
                    )
                    .padding(14.dp),

                verticalAlignment =
                    Alignment.CenterVertically,

                horizontalArrangement =
                    Arrangement.spacedBy(12.dp)
            ) {

                HistoryMessageIcon(
                    isSelected = isSelected
                )

                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    Text(
                        text = conversation.title,

                        style =
                            MaterialTheme.typography.bodyMedium,

                        fontWeight =
                            if (isSelected) {
                                FontWeight.SemiBold
                            } else {
                                FontWeight.Medium
                            },

                        maxLines = 2,

                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(
                        modifier = Modifier.height(4.dp)
                    )

                    Text(
                        text = if (isSelected) {
                            "Current chat"
                        } else {
                            "Saved conversation"
                        },

                        style =
                            MaterialTheme.typography.labelSmall,

                        color =
                            contentColor.copy(alpha = 0.75f)
                    )
                }
            }

            // =================================
            // THREE-DOT ACTION MENU
            // =================================

            Box {

                IconButton(

                    enabled = enabled,

                    onClick = {
                        menuExpanded = true
                    },

                    modifier = Modifier.semantics {
                        contentDescription =
                            "Options for ${conversation.title}"
                    }
                ) {

                    HistoryMoreIcon()
                }

                DropdownMenu(

                    expanded =
                        menuExpanded && enabled,

                    onDismissRequest = {
                        menuExpanded = false
                    }
                ) {

                    DropdownMenuItem(

                        text = {
                            Text("Rename")
                        },

                        onClick = {

                            menuExpanded = false

                            onRename()
                        }
                    )

                    HorizontalDivider()

                    DropdownMenuItem(

                        text = {

                            Text(
                                text = "Delete",

                                color =
                                    MaterialTheme.colorScheme.error
                            )
                        },

                        onClick = {

                            menuExpanded = false

                            onDelete()
                        }
                    )
                }
            }
        }
    }
}

// ============================================
// EMPTY HISTORY / SEARCH STATE
// ============================================

@Composable
private fun EmptyHistoryState(
    isSearching: Boolean,
    onClearSearch: () -> Unit,
    modifier: Modifier = Modifier
) {

    Column(

        modifier = modifier.padding(16.dp),

        horizontalAlignment =
            Alignment.CenterHorizontally,

        verticalArrangement =
            Arrangement.spacedBy(12.dp)
    ) {

        if (isSearching) {

            HistorySearchIcon(
                modifier = Modifier.size(42.dp)
            )

        } else {

            HistoryMessageIcon(
                isSelected = false,
                modifier = Modifier.size(42.dp)
            )
        }

        Text(
            text = if (isSearching) {
                "No results found"
            } else {
                "No conversations yet"
            },

            style =
                MaterialTheme.typography.titleMedium,

            fontWeight = FontWeight.SemiBold,

            textAlign = TextAlign.Center
        )

        Text(
            text = if (isSearching) {
                "Try searching with another keyword."
            } else {
                "Start a conversation to see it here."
            },

            style =
                MaterialTheme.typography.bodySmall,

            color =
                MaterialTheme.colorScheme.onSurfaceVariant,

            textAlign = TextAlign.Center
        )

        if (isSearching) {

            OutlinedButton(
                onClick = onClearSearch
            ) {
                Text("Clear search")
            }
        }
    }
}

// ============================================
// THREE-DOT ICON
// ============================================

@Composable
private fun HistoryMoreIcon() {

    val iconColor = LocalContentColor.current

    Canvas(
        modifier = Modifier.size(22.dp)
    ) {

        val w = size.width
        val h = size.height

        listOf(
            0.22f,
            0.50f,
            0.78f
        ).forEach { y ->

            drawCircle(
                color = iconColor,

                radius = 1.7.dp.toPx(),

                center = Offset(
                    x = w * 0.5f,
                    y = h * y
                )
            )
        }
    }
}

// ============================================
// SEARCH ICON
// ============================================

@Composable
private fun HistorySearchIcon(
    modifier: Modifier = Modifier.size(22.dp)
) {

    val iconColor =
        MaterialTheme.colorScheme.onSurfaceVariant

    Canvas(modifier = modifier) {

        val w = size.width
        val h = size.height

        val stroke = 1.8.dp.toPx()

        drawCircle(

            color = iconColor,

            radius = w * 0.27f,

            center = Offset(
                w * 0.42f,
                h * 0.42f
            ),

            style = Stroke(width = stroke)
        )

        drawLine(

            color = iconColor,

            start = Offset(
                w * 0.62f,
                h * 0.62f
            ),

            end = Offset(
                w * 0.88f,
                h * 0.88f
            ),

            strokeWidth = stroke,

            cap = StrokeCap.Round
        )
    }
}

// ============================================
// MESSAGE ICON
// ============================================

@Composable
private fun HistoryMessageIcon(
    isSelected: Boolean,
    modifier: Modifier = Modifier.size(22.dp)
) {

    val iconColor =
        if (isSelected) {

            MaterialTheme.colorScheme.onPrimaryContainer

        } else {

            MaterialTheme.colorScheme.primary
        }

    Canvas(modifier = modifier) {

        val w = size.width
        val h = size.height

        val stroke = 1.7.dp.toPx()

        drawRoundRect(

            color = iconColor,

            topLeft = Offset(
                w * 0.12f,
                h * 0.10f
            ),

            size = Size(
                w * 0.76f,
                h * 0.66f
            ),

            cornerRadius =
                CornerRadius(w * 0.13f),

            style = Stroke(width = stroke)
        )

        drawLine(

            color = iconColor,

            start = Offset(
                w * 0.24f,
                h * 0.76f
            ),

            end = Offset(
                w * 0.24f,
                h * 0.94f
            ),

            strokeWidth = stroke,

            cap = StrokeCap.Round
        )

        drawLine(

            color = iconColor,

            start = Offset(
                w * 0.24f,
                h * 0.94f
            ),

            end = Offset(
                w * 0.44f,
                h * 0.76f
            ),

            strokeWidth = stroke,

            cap = StrokeCap.Round
        )
    }
}
