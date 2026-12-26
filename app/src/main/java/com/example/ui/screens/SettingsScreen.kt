package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.data.AssistantTheme
import com.example.data.ElevenLabsVoicePreset
import com.example.data.RubyLanguage
import com.example.data.RubyModelOption
import com.example.data.VoiceProvider
import com.example.ui.auth.signOutUser
import com.example.ui.components.RubyGlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalRubyAccents
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonViolet
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun SettingsScreen(
    viewModel: MainViewModel,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val accents = LocalRubyAccents.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val activeVoiceName by viewModel.voiceManager.activeVoiceName.collectAsStateWithLifecycle()
    val accessibilityConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()
    val currentUser = Firebase.auth.currentUser

    var elevenKeyInput by remember { mutableStateOf("") }
    var showElevenKey by remember { mutableStateOf(false) }

    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var locGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val micLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        micGranted = it
    }
    val locLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        locGranted = it
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Settings Dashboard",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "AI brain, natural voice, security, theme & permissions",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Account Card
        item {
            RubyGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = currentUser?.displayName ?: "Google Account",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = currentUser?.email ?: "Synced securely",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            signOutUser(credentialManager, scope, onSignedOut)
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Sign Out")
                    }
                }
            }
        }

        // Gemini AI Brain & Model Selection
        item {
            RubyGlassCard(accentBorder = accents.primaryGlow.copy(alpha = 0.45f)) {
                SectionHeader(Icons.Rounded.AutoAwesome, "Gemini AI Brain", accents.primaryGlow)
                Spacer(modifier = Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shield, contentDescription = null, tint = NeonEmerald, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Secured via Firebase AI Logic & App Check (no Gemini API key required).",
                        style = MaterialTheme.typography.bodySmall,
                        color = NeonEmerald
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                RubyModelOption.entries.forEach { model ->
                    SelectableOptionRow(
                        selected = settings.selectedModel == model,
                        title = model.label,
                        subtitle = model.subtitle,
                        onClick = { viewModel.setModel(model) }
                    )
                }
            }
        }

        // Language Selection
        item {
            RubyGlassCard {
                SectionHeader(Icons.Rounded.Language, "Conversation Language", NeonCyan)
                Spacer(modifier = Modifier.height(8.dp))
                RubyLanguage.entries.forEach { lang ->
                    SelectableOptionRow(
                        selected = settings.language == lang,
                        title = lang.label,
                        subtitle = "Speech locale: ${lang.speechLocale}",
                        onClick = { viewModel.setLanguage(lang) }
                    )
                }
            }
        }

        // Natural Female Voice & Optional ElevenLabs Configuration
        item {
            RubyGlassCard(accentBorder = NeonViolet.copy(alpha = 0.45f)) {
                SectionHeader(Icons.Rounded.RecordVoiceOver, "Natural Female Voice", NeonViolet)
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Active engine: $activeVoiceName",
                    style = MaterialTheme.typography.labelSmall,
                    color = NeonCyan
                )
                Spacer(modifier = Modifier.height(8.dp))
                VoiceProvider.entries.forEach { provider ->
                    SelectableOptionRow(
                        selected = settings.voiceProvider == provider,
                        title = provider.label,
                        subtitle = provider.subtitle,
                        onClick = { viewModel.setVoiceProvider(provider) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-speak replies", style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = settings.autoSpeak, onCheckedChange = { viewModel.setAutoSpeak(it) })
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Speech Speed: ${String.format("%.2fx", settings.speechRate)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.speechRate,
                    onValueChange = { viewModel.setSpeechRate(it) },
                    valueRange = 0.7f..1.4f
                )

                Text(
                    text = "Voice Pitch: ${String.format("%.2fx", settings.speechPitch)}",
                    style = MaterialTheme.typography.bodyMedium
                )
                Slider(
                    value = settings.speechPitch,
                    onValueChange = { viewModel.setSpeechPitch(it) },
                    valueRange = 0.8f..1.3f
                )

                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = { viewModel.testVoiceSample() },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonViolet),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("test_voice_button")
                ) {
                    Text("Test Ruby's Voice")
                }

                // ElevenLabs encrypted API key setup
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Key, contentDescription = null, tint = NeonAmber, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ElevenLabs API (Encrypted)", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(
                        label = if (settings.hasElevenLabsKey) "STORED" else "OPTIONAL",
                        dotColor = if (settings.hasElevenLabsKey) NeonEmerald else NeonAmber
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = elevenKeyInput,
                    onValueChange = { elevenKeyInput = it },
                    label = { Text(if (settings.hasElevenLabsKey) "Replace ElevenLabs API key" else "Paste ElevenLabs API key") },
                    visualTransformation = if (showElevenKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showElevenKey = !showElevenKey }) {
                            Icon(
                                if (showElevenKey) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Toggle key visibility"
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            viewModel.saveElevenLabsApiKey(elevenKeyInput)
                            elevenKeyInput = ""
                        },
                        enabled = elevenKeyInput.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Encrypt & Save")
                    }
                    if (settings.hasElevenLabsKey) {
                        TextButton(onClick = { viewModel.clearElevenLabsApiKey() }) {
                            Icon(Icons.Rounded.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Remove")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("ElevenLabs Female Voice Preset", style = MaterialTheme.typography.labelLarge)
                ElevenLabsVoicePreset.entries.forEach { preset ->
                    SelectableOptionRow(
                        selected = settings.elevenLabsVoiceId == preset.voiceId,
                        title = preset.label,
                        subtitle = preset.voiceId,
                        onClick = { viewModel.setElevenLabsVoiceId(preset.voiceId) }
                    )
                }
            }
        }

        // Theme Selection
        item {
            RubyGlassCard {
                SectionHeader(Icons.Rounded.Palette, "HUD Accent Theme", accents.tertiaryGlow)
                Spacer(modifier = Modifier.height(8.dp))
                AssistantTheme.entries.forEach { theme ->
                    SelectableOptionRow(
                        selected = settings.theme == theme,
                        title = theme.label,
                        subtitle = theme.subtitle,
                        onClick = { viewModel.setTheme(theme) }
                    )
                }
            }
        }

        // Memory Management
        item {
            RubyGlassCard {
                SectionHeader(Icons.Rounded.Psychology, "Memory Management", NeonViolet)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Ask before saving memory", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Ruby will always ask permission before storing personal facts.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.askMemoryPermission,
                        onCheckedChange = { viewModel.setAskMemoryPermission(it) }
                    )
                }
            }
        }

        // Automation & System Permissions
        item {
            RubyGlassCard {
                SectionHeader(Icons.Rounded.Shield, "Automation Permissions", NeonEmerald)
                Spacer(modifier = Modifier.height(8.dp))
                PermissionRow(
                    icon = Icons.Rounded.Mic,
                    title = "Microphone (Voice STT)",
                    granted = micGranted,
                    actionLabel = "Grant",
                    onAction = { micLauncher.launch(Manifest.permission.RECORD_AUDIO) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                PermissionRow(
                    icon = Icons.Rounded.LocationOn,
                    title = "Approximate Location (Weather)",
                    granted = locGranted,
                    actionLabel = "Grant",
                    onAction = { locLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                PermissionRow(
                    icon = Icons.Rounded.AccessibilityNew,
                    title = "Accessibility (Back & Scroll)",
                    granted = accessibilityConnected,
                    actionLabel = "Open",
                    onAction = { viewModel.automationExecutor.openAccessibilitySettings() }
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(icon: ImageVector, title: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SelectableOptionRow(
    selected: Boolean,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val accents = LocalRubyAccents.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accents.primaryGlow.copy(alpha = 0.16f) else Color.Transparent,
        border = BorderStroke(1.dp, if (selected) accents.primaryGlow.copy(alpha = 0.55f) else Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioButton(selected = selected, onClick = onClick)
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun PermissionRow(
    icon: ImageVector,
    title: String,
    granted: Boolean,
    actionLabel: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(icon, contentDescription = null, tint = if (granted) NeonEmerald else NeonAmber, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(10.dp))
            Text(title, style = MaterialTheme.typography.bodyMedium)
        }
        if (granted) {
            Icon(Icons.Rounded.CheckCircle, contentDescription = "Granted", tint = NeonEmerald, modifier = Modifier.size(22.dp))
        } else {
            OutlinedButton(onClick = onAction, shape = RoundedCornerShape(12.dp)) {
                Text(actionLabel)
            }
        }
    }
}
