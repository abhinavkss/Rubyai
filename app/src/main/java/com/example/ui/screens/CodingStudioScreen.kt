package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.data.CodeLanguage
import com.example.data.CodeProjectFile
import com.example.data.DataUiState
import com.example.ui.components.RubyGlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.CodeBackground
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalRubyAccents
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonViolet

@Composable
fun CodingStudioScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val accents = LocalRubyAccents.current

    val filesState by viewModel.codeFilesState.collectAsStateWithLifecycle()
    val pendingApproval by viewModel.pendingCodeApproval.collectAsStateWithLifecycle()
    val isLoading by viewModel.isCodingLoading.collectAsStateWithLifecycle()
    val codingError by viewModel.codingError.collectAsStateWithLifecycle()
    val codingIssues by viewModel.codingIssues.collectAsStateWithLifecycle()

    val files = (filesState as? DataUiState.Success)?.data.orEmpty()
    var selectedFileId by remember { mutableStateOf<String?>(null) }
    val activeFile: CodeProjectFile? = files.firstOrNull { it.id == selectedFileId }

    var selectedLang by remember { mutableStateOf(CodeLanguage.PYTHON) }
    var prompt by remember { mutableStateOf("") }
    var showNewFileDialog by remember { mutableStateOf(false) }
    var copiedNotice by remember { mutableStateOf(false) }

    // Mandatory Preview & Approval Dialog before saving any file changes
    pendingApproval?.let { proposal ->
        AlertDialog(
            onDismissRequest = { viewModel.rejectPendingCodeChange() },
            containerColor = accents.surfaceGlass,
            title = {
                Column {
                    Text(
                        text = if (proposal.existingFileId == null) "Approve New File" else "Review & Approve Changes",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    StatusPill(
                        label = "${proposal.fileName} • ${proposal.language.label}",
                        dotColor = NeonCyan
                    )
                }
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    if (proposal.explanation.isNotBlank()) {
                        Text(
                            text = proposal.explanation,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    if (!proposal.originalContent.isNullOrBlank()) {
                        Text(
                            text = "PREVIOUS (${proposal.originalContent.lines().size} lines)",
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonAmber
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(CodeBackground)
                                .padding(10.dp)
                        ) {
                            Text(
                                text = proposal.originalContent.take(600),
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    Text(
                        text = "PROPOSED (${proposal.proposedContent.lines().size} lines)",
                        style = MaterialTheme.typography.labelSmall,
                        color = NeonEmerald
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(CodeBackground)
                            .horizontalScroll(rememberScrollState())
                            .padding(10.dp)
                    ) {
                        Text(
                            text = proposal.proposedContent,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.approvePendingCodeChange() },
                    colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = CodeBackground),
                    modifier = Modifier.testTag("approve_code_button")
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Approve & Save")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.rejectPendingCodeChange() },
                    modifier = Modifier.testTag("reject_code_button")
                ) {
                    Text("Discard")
                }
            }
        )
    }

    if (showNewFileDialog) {
        NewCodeFileDialog(
            defaultLang = selectedLang,
            onDismiss = { showNewFileDialog = false },
            onCreate = { name, lang, content ->
                viewModel.createManualCodeFile(name, lang, content)
                showNewFileDialog = false
            }
        )
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Coding Studio",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Generate, explain, debug & approve before saving",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                OutlinedButton(
                    onClick = { showNewFileDialog = true },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("new_code_file_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("New File")
                }
            }
        }

        // Language chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(CodeLanguage.entries) { lang ->
                    FilterChip(
                        selected = selectedLang == lang,
                        onClick = { selectedLang = lang },
                        label = { Text(lang.label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accents.primaryGlow.copy(alpha = 0.25f),
                            selectedLabelColor = MaterialTheme.colorScheme.onSurface
                        )
                    )
                }
            }
        }

        // Prompt composer card
        item {
            RubyGlassCard(accentBorder = accents.secondaryGlow.copy(alpha = 0.5f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (activeFile != null) "Editing: ${activeFile.fileName}" else "New ${selectedLang.label} Code Task",
                        style = MaterialTheme.typography.labelLarge,
                        color = NeonCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (activeFile != null) {
                        TextButton(onClick = { selectedFileId = null }) {
                            Text("Clear", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    placeholder = {
                        Text(
                            "e.g., Create a responsive neon login page in HTML/CSS or fix bugs in this Python script...",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonCyan,
                        unfocusedBorderColor = accents.cardBorder
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("coding_prompt_field")
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickCodeActionChip(Icons.Rounded.AutoAwesome, "Generate") {
                        val task = prompt.ifBlank { "Create a clean starter ${selectedLang.label} example" }
                        viewModel.runCodingAssistant(task, selectedLang, activeFile)
                    }
                    QuickCodeActionChip(Icons.Rounded.Description, "Explain") {
                        val task = if (activeFile != null) "Explain this code clearly line by line and keep the clean code."
                        else prompt.ifBlank { "Explain how async/await works with a clean ${selectedLang.label} example" }
                        viewModel.runCodingAssistant(task, selectedLang, activeFile)
                    }
                    QuickCodeActionChip(Icons.Rounded.BugReport, "Find Errors") {
                        val task = if (activeFile != null) "Audit this file for bugs, syntax issues, and security improvements, then return the fixed code."
                        else prompt.ifBlank { "Show common mistakes in ${selectedLang.label} with corrected code" }
                        viewModel.runCodingAssistant(task, selectedLang, activeFile)
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = {
                        viewModel.runCodingAssistant(prompt, selectedLang, activeFile)
                    },
                    enabled = prompt.isNotBlank() && !isLoading,
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = accents.primaryGlow),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("run_coding_assistant_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ruby is coding...")
                    } else {
                        Icon(Icons.Rounded.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Run Ruby Coding Assistant")
                    }
                }
            }
        }

        // Error notice
        if (!codingError.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = codingError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        // Identified issues panel
        if (codingIssues.isNotEmpty()) {
            item {
                RubyGlassCard(accentBorder = NeonAmber.copy(alpha = 0.55f)) {
                    Text(
                        text = "ISSUES & IMPROVEMENTS FOUND",
                        style = MaterialTheme.typography.labelMedium,
                        color = NeonAmber
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    codingIssues.forEach { issue ->
                        Text(
                            text = "• $issue",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                    }
                }
            }
        }

        // Project files list
        item {
            Text(
                text = "WORKSPACE FILES (${files.size})",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (files.isEmpty()) {
            item {
                RubyGlassCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Code,
                            contentDescription = null,
                            tint = NeonViolet,
                            modifier = Modifier.size(36.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No project files yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Ask Ruby to build HTML, CSS, JavaScript, or Python code — every file waits for your approval before saving.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(files, key = { it.id }) { file ->
                        val selected = file.id == selectedFileId
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (selected) NeonCyan.copy(alpha = 0.22f) else accents.surfaceGlass,
                            border = BorderStroke(
                                1.dp,
                                if (selected) NeonCyan else accents.cardBorder
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .clickable {
                                    selectedFileId = file.id
                                    selectedLang = file.parsedLanguage
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = file.fileName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = file.parsedLanguage.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonCyan
                                )
                            }
                        }
                    }
                }
            }

            activeFile?.let { file ->
                item {
                    RubyGlassCard(accentBorder = NeonCyan.copy(alpha = 0.45f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = file.fileName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${file.parsedLanguage.label} • ${file.content.lines().size} lines",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = NeonCyan
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(file.content))
                                        copiedNotice = true
                                    }
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy code", tint = NeonCyan)
                                }
                                IconButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, file.fileName)
                                            putExtra(Intent.EXTRA_TEXT, file.content)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share ${file.fileName}"))
                                    }
                                ) {
                                    Icon(Icons.Rounded.Share, contentDescription = "Share code", tint = MaterialTheme.colorScheme.onSurface)
                                }
                                IconButton(
                                    onClick = {
                                        viewModel.deleteCodeFile(file.id)
                                        selectedFileId = null
                                    }
                                ) {
                                    Icon(Icons.Rounded.Delete, contentDescription = "Delete file", tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                        AnimatedVisibility(visible = copiedNotice) {
                            Text(
                                text = "Copied to clipboard!",
                                style = MaterialTheme.typography.labelSmall,
                                color = NeonEmerald,
                                modifier = Modifier.padding(bottom = 4.dp)
                            )
                        }
                        if (!file.explanation.isNullOrBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = file.explanation,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(CodeBackground)
                                .horizontalScroll(rememberScrollState())
                                .padding(12.dp)
                        ) {
                            Text(
                                text = file.content,
                                fontFamily = JetBrainsMonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFE2E8F0)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickCodeActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val accents = LocalRubyAccents.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = accents.surfaceGlass,
        border = BorderStroke(1.dp, accents.cardBorder),
        modifier = Modifier
            .height(48.dp)
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(icon, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun NewCodeFileDialog(
    defaultLang: CodeLanguage,
    onDismiss: () -> Unit,
    onCreate: (String, CodeLanguage, String) -> Unit
) {
    val accents = LocalRubyAccents.current
    var name by remember { mutableStateOf("main.${defaultLang.extension}") }
    var lang by remember { mutableStateOf(defaultLang) }
    var code by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = accents.surfaceGlass,
        title = { Text("Create Project File") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("File name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(CodeLanguage.entries) { item ->
                        FilterChip(
                            selected = lang == item,
                            onClick = { lang = item },
                            label = { Text(item.label) }
                        )
                    }
                }
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("Initial code (optional)") },
                    minLines = 3,
                    maxLines = 6,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onCreate(name, lang, code) },
                enabled = name.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
