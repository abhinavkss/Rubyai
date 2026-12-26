package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AddComment
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.R
import com.example.data.ChatMessage
import com.example.data.DataUiState
import com.example.data.MessageRole
import com.example.data.RubyEmotion
import com.example.ui.components.RubyAvatarStage
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalRubyAccents
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonViolet

@Composable
fun AssistantScreen(
    viewModel: MainViewModel,
    onOpenCodeTab: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accents = LocalRubyAccents.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val currentEmotion by viewModel.currentEmotion.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val streamingReply by viewModel.streamingReply.collectAsStateWithLifecycle()
    val assistantError by viewModel.assistantError.collectAsStateWithLifecycle()
    val pendingMemory by viewModel.pendingMemory.collectAsStateWithLifecycle()
    val pendingConfirmation by viewModel.pendingConfirmation.collectAsStateWithLifecycle()

    val isListening by viewModel.voiceManager.isListening.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceManager.isSpeaking.collectAsStateWithLifecycle()
    val audioLevel by viewModel.voiceManager.audioLevel.collectAsStateWithLifecycle()
    val partialTranscript by viewModel.voiceManager.partialTranscript.collectAsStateWithLifecycle()
    val voiceError by viewModel.voiceManager.voiceError.collectAsStateWithLifecycle()

    var inputText by remember { mutableStateOf("") }
    var micPermissionError by remember { mutableStateOf<String?>(null) }
    val listState = rememberLazyListState()

    val messages = (messagesState as? DataUiState.Success)?.data.orEmpty()

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            micPermissionError = null
            viewModel.toggleVoiceListening()
        } else {
            micPermissionError = context.getString(R.string.error_mic_permission)
        }
    }

    LaunchedEffect(messages.size, streamingReply) {
        if (messages.isNotEmpty() || streamingReply.isNotBlank()) {
            val lastIdx = (messages.size + if (streamingReply.isNotBlank()) 1 else 0).coerceAtLeast(1) - 1
            listState.animateScrollToItem(lastIdx)
        }
    }

    // Confirmation Dialog for sensitive automation actions (WhatsApp draft, Accessibility navigation)
    pendingConfirmation?.let { confirmation ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissPendingAction() },
            containerColor = accents.surfaceGlass,
            title = {
                Text(
                    confirmation.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            },
            text = {
                Text(
                    confirmation.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmPendingAction() },
                    colors = ButtonDefaults.buttonColors(containerColor = accents.primaryGlow),
                    modifier = Modifier.testTag("confirm_automation_button")
                ) {
                    Text(confirmation.confirmLabel)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.dismissPendingAction() },
                    modifier = Modifier.testTag("cancel_automation_button")
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Futuristic Top HUD Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "RUBY AI",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusPill(
                        label = settings.selectedModel.label.uppercase(),
                        dotColor = NeonEmerald
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = settings.language.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        if (isSpeaking) viewModel.voiceManager.stopSpeaking()
                        else viewModel.speakLastAssistantMessage()
                    },
                    modifier = Modifier.testTag("toggle_speak_button")
                ) {
                    Icon(
                        imageVector = if (isSpeaking) Icons.Rounded.Stop else Icons.AutoMirrored.Rounded.VolumeUp,
                        contentDescription = if (isSpeaking) "Stop speaking" else "Replay last reply",
                        tint = if (isSpeaking) accents.primaryGlow else accents.tertiaryGlow
                    )
                }
                IconButton(
                    onClick = { viewModel.startNewConversation() },
                    modifier = Modifier.testTag("new_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddComment,
                        contentDescription = "New conversation",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Center Avatar Stage (scales smoothly when chat has history)
        val avatarSize = if (messages.isEmpty() && streamingReply.isBlank()) 190.dp else 112.dp
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            RubyAvatarStage(
                emotion = currentEmotion,
                isListening = isListening,
                isSpeaking = isSpeaking,
                audioLevel = audioLevel,
                avatarDiameter = avatarSize,
                statusSubtitle = when {
                    isListening -> if (partialTranscript.isNotBlank()) "Listening..." else "Speak now"
                    isThinking -> "Thinking..."
                    isSpeaking -> "Speaking..."
                    else -> currentEmotion.label
                },
                onAvatarTap = {
                    if (isSpeaking) viewModel.voiceManager.stopSpeaking()
                    else {
                        val all = RubyEmotion.entries.filter { it != RubyEmotion.LISTENING && it != RubyEmotion.SPEAKING }
                        val next = all[(all.indexOf(currentEmotion) + 1) % all.size]
                        viewModel.previewEmotion(next)
                    }
                }
            )

            // Live partial STT caption
            AnimatedVisibility(visible = isListening && partialTranscript.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = NeonCyan.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.4f)),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    Text(
                        text = "\"$partialTranscript\"",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NeonCyan,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Long-term memory permission approval banner
        AnimatedVisibility(visible = pendingMemory != null) {
            pendingMemory?.let { proposal ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = NeonViolet.copy(alpha = 0.18f),
                    border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Psychology,
                            contentDescription = null,
                            tint = NeonViolet,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Remember this (${proposal.category.label})?",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = proposal.fact,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { viewModel.approvePendingMemory() },
                            modifier = Modifier.testTag("approve_memory_button")
                        ) {
                            Icon(Icons.Rounded.Check, contentDescription = "Save memory", tint = NeonEmerald)
                        }
                        IconButton(
                            onClick = { viewModel.dismissPendingMemory() },
                            modifier = Modifier.testTag("dismiss_memory_button")
                        ) {
                            Icon(Icons.Rounded.Close, contentDescription = "Dismiss memory", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        // Error notices (transparent error propagation)
        val combinedError = assistantError ?: micPermissionError ?: voiceError
        AnimatedVisibility(visible = !combinedError.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = combinedError.orEmpty(),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            viewModel.clearAssistantError()
                            viewModel.voiceManager.clearError()
                            micPermissionError = null
                        }
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Dismiss error", tint = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }

        // Chat stream or clean welcome starter chips
        if (messages.isEmpty() && streamingReply.isBlank() && !isThinking) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Hey! Main Ruby hoon ✨",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Bolo ya type karo — Hinglish, Hindi ya English mein.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(16.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StarterCommandChip(
                        icon = Icons.Rounded.WbSunny,
                        label = "Aaj ka weather?",
                        color = NeonCyan,
                        onClick = { viewModel.sendMessage("Aaj ka weather kaisa hai?") }
                    )
                    StarterCommandChip(
                        icon = Icons.Rounded.FlashlightOn,
                        label = "Flashlight ON",
                        color = accents.primaryGlow,
                        onClick = { viewModel.sendMessage("Flashlight on kar do") }
                    )
                    StarterCommandChip(
                        icon = Icons.Rounded.PlayArrow,
                        label = "YouTube song",
                        color = NeonViolet,
                        onClick = { viewModel.sendMessage("YouTube pe Lo-fi Hindi songs search karo") }
                    )
                    StarterCommandChip(
                        icon = Icons.Rounded.Bolt,
                        label = "Code Studio",
                        color = NeonEmerald,
                        onClick = onOpenCodeTab
                    )
                }
            }
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentPadding = PaddingValues(vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(messages, key = { it.id.ifBlank { it.hashCode().toString() } }) { msg ->
                    ChatBubble(
                        message = msg,
                        onSpeak = { viewModel.voiceManager.speak(msg.content, settings) }
                    )
                }
                if (isThinking || streamingReply.isNotBlank()) {
                    item(key = "streaming_turn") {
                        StreamingAssistantBubble(
                            text = streamingReply.ifBlank { "Thinking..." },
                            isLoadingOnly = streamingReply.isBlank()
                        )
                    }
                }
            }
        }

        // Composer Row: Glowing Mic Button + Outlined Text Field + Send Button
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Circular voice button
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            if (isListening) listOf(NeonCyan, accents.primaryGlow)
                            else listOf(accents.primaryGlow, accents.secondaryGlow)
                        )
                    )
                    .border(
                        width = if (isListening) 2.dp else 1.dp,
                        color = if (isListening) NeonCyan else Color.White.copy(alpha = 0.25f),
                        shape = CircleShape
                    )
                    .clickable {
                        val granted = ContextCompat.checkSelfPermission(
                            context,
                            Manifest.permission.RECORD_AUDIO
                        ) == PackageManager.PERMISSION_GRANTED
                        if (granted) {
                            micPermissionError = null
                            viewModel.toggleVoiceListening()
                        } else {
                            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }
                    }
                    .testTag("mic_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (isListening) Icons.Rounded.GraphicEq else Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.mic_button_description),
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = {
                    Text(
                        "Ask Ruby anything...",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                singleLine = false,
                maxLines = 3,
                shape = RoundedCornerShape(24.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accents.tertiaryGlow,
                    unfocusedBorderColor = accents.cardBorder,
                    focusedContainerColor = accents.surfaceGlass.copy(alpha = 0.85f),
                    unfocusedContainerColor = accents.surfaceGlass.copy(alpha = 0.65f),
                    focusedTextColor = MaterialTheme.colorScheme.onSurface,
                    unfocusedTextColor = MaterialTheme.colorScheme.onSurface
                ),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(
                    onSend = {
                        if (inputText.isNotBlank()) {
                            val prompt = inputText
                            inputText = ""
                            viewModel.sendMessage(prompt)
                        }
                    }
                ),
                modifier = Modifier
                    .weight(1f)
                    .testTag("chat_input_field")
            )

            Spacer(modifier = Modifier.width(8.dp))

            IconButton(
                onClick = {
                    val prompt = inputText
                    inputText = ""
                    viewModel.sendMessage(prompt)
                },
                enabled = inputText.isNotBlank() && !isThinking,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(
                        if (inputText.isNotBlank() && !isThinking) accents.tertiaryGlow.copy(alpha = 0.22f)
                        else Color.Transparent
                    )
                    .testTag("send_message_button")
            ) {
                if (isThinking) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = accents.tertiaryGlow
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = stringResource(R.string.send_button_description),
                        tint = if (inputText.isNotBlank()) accents.tertiaryGlow else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun ChatBubble(
    message: ChatMessage,
    onSpeak: () -> Unit
) {
    val accents = LocalRubyAccents.current
    val isUser = message.parsedRole == MessageRole.USER
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 20.dp,
                bottomStart = if (isUser) 20.dp else 6.dp,
                bottomEnd = if (isUser) 6.dp else 20.dp
            ),
            color = if (isUser) accents.primaryGlow.copy(alpha = 0.24f) else accents.surfaceGlass.copy(alpha = 0.88f),
            border = BorderStroke(
                width = 1.dp,
                color = if (isUser) accents.primaryGlow.copy(alpha = 0.50f) else accents.cardBorder
            )
        ) {
            Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                if (!isUser) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "RUBY • ${message.parsedEmotion.label.uppercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = accents.tertiaryGlow
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Speak message",
                            tint = accents.tertiaryGlow,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { onSpeak() }
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                }
                Text(
                    text = message.content,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (!message.actionSummary.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    StatusPill(
                        label = message.actionSummary,
                        dotColor = NeonEmerald
                    )
                }
            }
        }
    }
}

@Composable
private fun StreamingAssistantBubble(
    text: String,
    isLoadingOnly: Boolean
) {
    val accents = LocalRubyAccents.current
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
        Surface(
            modifier = Modifier.widthIn(max = 310.dp),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp),
            color = accents.surfaceGlass.copy(alpha = 0.85f),
            border = BorderStroke(1.dp, NeonViolet.copy(alpha = 0.55f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isLoadingOnly) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = NeonViolet
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
private fun StarterCommandChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    color: Color,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.45f)),
        modifier = Modifier
            .height(48.dp)
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
