package com.example

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.automation.AutomationExecutor
import com.example.automation.RubyAccessibilityService
import com.example.core.RubySettings
import com.example.core.SecurePreferences
import com.example.data.AssistantTheme
import com.example.data.AutomationCommand
import com.example.data.ChatMessage
import com.example.data.CodeLanguage
import com.example.data.CodeProjectFile
import com.example.data.Conversation
import com.example.data.DataUiState
import com.example.data.MemoryCategory
import com.example.data.MessageRole
import com.example.data.PendingAutomationConfirmation
import com.example.data.PendingCodeApproval
import com.example.data.PendingMemoryProposal
import com.example.data.RubyAiService
import com.example.data.RubyEmotion
import com.example.data.RubyLanguage
import com.example.data.RubyMemory
import com.example.data.RubyModelOption
import com.example.data.VoiceProvider
import com.example.data.WeatherService
import com.example.data.WeatherSnapshot
import com.example.voice.RubyVoiceManager
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Central MVVM ViewModel scoped to the authenticated userId (`viewModel(key = uid)`).
 * Coordinates Firebase AI Logic, Firestore streams (two-tier CancellationException unwrap),
 * natural voice STT/TTS + optional ElevenLabs, live weather, and Android automation.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val context: Context,
    private val currentUserId: String,
    private val repository: com.example.data.RubyRepository,
    private val aiService: RubyAiService,
    private val securePreferences: SecurePreferences,
    private val weatherService: WeatherService
) : ViewModel() {

    val automationExecutor = AutomationExecutor(context)
    val voiceManager = RubyVoiceManager(context, securePreferences, viewModelScope)

    val settings: StateFlow<RubySettings> = securePreferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), RubySettings())

    private val _activeConversationId = MutableStateFlow<String?>(null)
    val activeConversationId: StateFlow<String?> = _activeConversationId.asStateFlow()

    private val _currentEmotion = MutableStateFlow(RubyEmotion.IDLE)
    val currentEmotion: StateFlow<RubyEmotion> = _currentEmotion.asStateFlow()

    private val _isThinking = MutableStateFlow(false)
    val isThinking: StateFlow<Boolean> = _isThinking.asStateFlow()

    private val _streamingReply = MutableStateFlow("")
    val streamingReply: StateFlow<String> = _streamingReply.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _assistantError = MutableStateFlow<String?>(null)
    val assistantError: StateFlow<String?> = _assistantError.asStateFlow()

    private val _pendingMemory = MutableStateFlow<PendingMemoryProposal?>(null)
    val pendingMemory: StateFlow<PendingMemoryProposal?> = _pendingMemory.asStateFlow()

    private val _pendingConfirmation = MutableStateFlow<PendingAutomationConfirmation?>(null)
    val pendingConfirmation: StateFlow<PendingAutomationConfirmation?> = _pendingConfirmation.asStateFlow()

    private val _pendingCodeApproval = MutableStateFlow<PendingCodeApproval?>(null)
    val pendingCodeApproval: StateFlow<PendingCodeApproval?> = _pendingCodeApproval.asStateFlow()

    private val _codingIssues = MutableStateFlow<List<String>>(emptyList())
    val codingIssues: StateFlow<List<String>> = _codingIssues.asStateFlow()

    private val _isCodingLoading = MutableStateFlow(false)
    val isCodingLoading: StateFlow<Boolean> = _isCodingLoading.asStateFlow()

    private val _codingError = MutableStateFlow<String?>(null)
    val codingError: StateFlow<String?> = _codingError.asStateFlow()

    private val _weather = MutableStateFlow<WeatherSnapshot?>(null)
    val weather: StateFlow<WeatherSnapshot?> = _weather.asStateFlow()

    private val _weatherLoading = MutableStateFlow(false)
    val weatherLoading: StateFlow<Boolean> = _weatherLoading.asStateFlow()

    private val _torchOn = MutableStateFlow(false)
    val torchOn: StateFlow<Boolean> = _torchOn.asStateFlow()

    private val _volumePercent = MutableStateFlow(automationExecutor.getVolumePercent())
    val volumePercent: StateFlow<Int> = _volumePercent.asStateFlow()

    val accessibilityConnected: StateFlow<Boolean> = RubyAccessibilityService.isConnected

    // Two-tier Firestore flow unwrapping (preserves pure CancellationException)
    val conversationsState: StateFlow<DataUiState<List<Conversation>>> =
        repository.observeConversations(currentUserId)
            .map<List<Conversation>, DataUiState<List<Conversation>>> { DataUiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                emit(DataUiState.Error((fsError ?: error).message ?: "Failed to load history."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), DataUiState.Loading)

    val messagesState: StateFlow<DataUiState<List<ChatMessage>>> =
        _activeConversationId
            .flatMapLatest { convId ->
                if (convId.isNullOrBlank()) {
                    flowOf(DataUiState.Success(emptyList()))
                } else {
                    repository.observeMessages(currentUserId, convId)
                        .map<List<ChatMessage>, DataUiState<List<ChatMessage>>> { DataUiState.Success(it) }
                        .catch { error ->
                            val fsError = generateSequence(error) { it.cause }
                                .filterIsInstance<FirebaseFirestoreException>()
                                .firstOrNull()
                            if (fsError == null && error is CancellationException) throw error
                            emit(DataUiState.Error((fsError ?: error).message ?: "Failed to load messages."))
                        }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), DataUiState.Success(emptyList()))

    val memoriesState: StateFlow<DataUiState<List<RubyMemory>>> =
        repository.observeMemories(currentUserId)
            .map<List<RubyMemory>, DataUiState<List<RubyMemory>>> { DataUiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                emit(DataUiState.Error((fsError ?: error).message ?: "Failed to load memories."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), DataUiState.Loading)

    val codeFilesState: StateFlow<DataUiState<List<CodeProjectFile>>> =
        repository.observeCodeFiles(currentUserId)
            .map<List<CodeProjectFile>, DataUiState<List<CodeProjectFile>>> { DataUiState.Success(it) }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                emit(DataUiState.Error((fsError ?: error).message ?: "Failed to load project files."))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000L), DataUiState.Loading)

    init {
        refreshWeather(settings.value.weatherCity)
    }

    fun startNewConversation() {
        _activeConversationId.value = null
        _streamingReply.value = ""
        _assistantError.value = null
        _currentEmotion.value = RubyEmotion.IDLE
        _pendingMemory.value = null
    }

    fun openConversation(conversationId: String) {
        _activeConversationId.value = conversationId
        _assistantError.value = null
        _streamingReply.value = ""
    }

    fun deleteConversation(conversationId: String) {
        viewModelScope.launch {
            val result = repository.deleteConversation(currentUserId, conversationId)
            if (result.isSuccess && _activeConversationId.value == conversationId) {
                _activeConversationId.value = null
            }
        }
    }

    fun sendMessage(rawText: String) {
        val text = rawText.trim()
        if (text.isEmpty() || _isThinking.value) return

        voiceManager.stopSpeaking()
        _assistantError.value = null
        _isThinking.value = true
        _currentEmotion.value = RubyEmotion.THINKING
        _streamingReply.value = ""

        viewModelScope.launch {
            try {
                // Ensure we have an active conversation document
                val convId = _activeConversationId.value ?: run {
                    val created = repository.createConversation(currentUserId, text)
                    val newId = created.getOrElse { err ->
                        _assistantError.value = err.localizedMessage ?: "Unable to start conversation."
                        _isThinking.value = false
                        _currentEmotion.value = RubyEmotion.IDLE
                        return@launch
                    }
                    _activeConversationId.value = newId
                    newId
                }

                // Persist user turn
                val historySnapshot = (messagesState.value as? DataUiState.Success)?.data.orEmpty()
                repository.appendMessage(
                    userId = currentUserId,
                    conversationId = convId,
                    role = MessageRole.USER,
                    content = text,
                    emotion = RubyEmotion.IDLE
                )

                val currentSettings = settings.value
                val memories = (memoriesState.value as? DataUiState.Success)?.data.orEmpty()
                val weatherSummary = _weather.value?.let {
                    "${it.city}: ${it.temperatureC}°C, ${it.condition}, humidity ${it.humidityPercent}%"
                }

                val aiResult = aiService.sendConversationTurn(
                    userMessage = text,
                    historyMessages = historySnapshot,
                    selectedModel = currentSettings.selectedModel,
                    language = currentSettings.language,
                    memories = memories,
                    weatherSummary = weatherSummary,
                    onStreamingText = { partial ->
                        _streamingReply.value = partial
                    }
                )

                val turn = aiResult.getOrElse { err ->
                    _assistantError.value = err.localizedMessage ?: "Ruby could not reach Gemini AI right now."
                    _currentEmotion.value = RubyEmotion.SURPRISED
                    _streamingReply.value = ""
                    _isThinking.value = false
                    return@launch
                }

                val actionSummary = handleAutomationFromAi(turn.automationCommand)

                repository.appendMessage(
                    userId = currentUserId,
                    conversationId = convId,
                    role = MessageRole.ASSISTANT,
                    content = turn.replyText,
                    emotion = turn.emotion,
                    actionSummary = actionSummary
                )

                _currentEmotion.value = turn.emotion
                _streamingReply.value = ""

                if (turn.memoryProposal != null && currentSettings.askMemoryPermission) {
                    _pendingMemory.value = turn.memoryProposal
                }

                if (currentSettings.autoSpeak) {
                    voiceManager.speak(turn.replyText, currentSettings)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "sendMessage failed", e)
                _assistantError.value = e.localizedMessage ?: "Something went wrong."
                _currentEmotion.value = RubyEmotion.IDLE
            } finally {
                _isThinking.value = false
                _streamingReply.value = ""
            }
        }
    }

    private fun handleAutomationFromAi(command: AutomationCommand?): String? {
        if (command == null) return null
        return when (command) {
            is AutomationCommand.WhatsAppDraft -> {
                _pendingConfirmation.value = PendingAutomationConfirmation(
                    title = "Confirm WhatsApp Draft",
                    description = "Open WhatsApp draft${if (command.recipientName.isNotBlank()) " for ${command.recipientName}" else ""}?\n\n\"${command.message}\"\n\nYou will still review before pressing Send.",
                    confirmLabel = "Open Draft",
                    command = command,
                    sensitive = true
                )
                "Awaiting confirmation for WhatsApp draft"
            }
            is AutomationCommand.AccessibilityAction -> {
                _pendingConfirmation.value = PendingAutomationConfirmation(
                    title = "Confirm Screen Action",
                    description = "Allow Ruby to perform ${command.actionType.lowercase().replace('_', ' ')} on your screen?",
                    confirmLabel = "Run Action",
                    command = command,
                    sensitive = true
                )
                "Awaiting confirmation for screen navigation"
            }
            AutomationCommand.FetchWeather -> {
                refreshWeather(settings.value.weatherCity)
                "Refreshing live weather"
            }
            else -> {
                val res = automationExecutor.execute(command)
                if (command is AutomationCommand.Flashlight && res.success) {
                    _torchOn.value = command.turnOn
                }
                if (command is AutomationCommand.Volume && res.success) {
                    _volumePercent.value = automationExecutor.getVolumePercent()
                }
                _statusBanner.value = res.message
                res.message
            }
        }
    }

    fun confirmPendingAction() {
        val pending = _pendingConfirmation.value ?: return
        _pendingConfirmation.value = null
        val res = automationExecutor.execute(pending.command)
        _statusBanner.value = res.message
        if (res.openAccessibilitySettings) {
            automationExecutor.openAccessibilitySettings()
        }
    }

    fun dismissPendingAction() {
        _pendingConfirmation.value = null
        _statusBanner.value = "Action cancelled."
    }

    fun requestSensitiveAction(title: String, description: String, confirmLabel: String, command: AutomationCommand) {
        _pendingConfirmation.value = PendingAutomationConfirmation(
            title = title,
            description = description,
            confirmLabel = confirmLabel,
            command = command,
            sensitive = true
        )
    }

    fun toggleVoiceListening() {
        if (voiceManager.isListening.value) {
            voiceManager.stopListening()
        } else {
            _assistantError.value = null
            voiceManager.startListening(settings.value.language) { transcript ->
                sendMessage(transcript)
            }
        }
    }

    fun speakLastAssistantMessage() {
        val last = (messagesState.value as? DataUiState.Success)
            ?.data
            ?.lastOrNull { it.parsedRole == MessageRole.ASSISTANT }
            ?: return
        voiceManager.speak(last.content, settings.value)
    }

    fun previewEmotion(emotion: RubyEmotion) {
        _currentEmotion.value = emotion
    }

    // --- Memory actions (always user-approved) ---

    fun approvePendingMemory() {
        val proposal = _pendingMemory.value ?: return
        _pendingMemory.value = null
        addMemory(proposal.fact, proposal.category)
    }

    fun dismissPendingMemory() {
        _pendingMemory.value = null
    }

    fun addMemory(fact: String, category: MemoryCategory) {
        viewModelScope.launch {
            val res = repository.addMemory(currentUserId, fact, category)
            if (res.isSuccess) {
                _statusBanner.value = "Saved to Ruby's memory."
            } else {
                _assistantError.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save memory."
            }
        }
    }

    fun deleteMemory(memoryId: String) {
        viewModelScope.launch {
            repository.deleteMemory(currentUserId, memoryId)
        }
    }

    fun clearAllMemories() {
        viewModelScope.launch {
            val res = repository.clearAllMemories(currentUserId)
            if (res.isSuccess) {
                _statusBanner.value = "All memories cleared."
            }
        }
    }

    // --- Coding Assistant (Preview & Approval before saving) ---

    fun runCodingAssistant(
        prompt: String,
        targetLanguage: CodeLanguage,
        existingFile: CodeProjectFile?
    ) {
        val cleanPrompt = prompt.trim()
        if (cleanPrompt.isEmpty() || _isCodingLoading.value) return

        _isCodingLoading.value = true
        _codingError.value = null
        _codingIssues.value = emptyList()

        viewModelScope.launch {
            try {
                val res = aiService.runCodingTask(
                    prompt = cleanPrompt,
                    targetLanguage = targetLanguage,
                    existingFileName = existingFile?.fileName,
                    existingCode = existingFile?.content,
                    selectedModel = settings.value.selectedModel,
                    replyLanguage = settings.value.language
                )
                val output = res.getOrElse { err ->
                    _codingError.value = err.localizedMessage ?: "Coding assistant failed."
                    return@launch
                }
                _codingIssues.value = output.issuesFound
                _pendingCodeApproval.value = PendingCodeApproval(
                    existingFileId = existingFile?.id,
                    fileName = output.fileName,
                    language = output.language,
                    originalContent = existingFile?.content,
                    proposedContent = output.code,
                    explanation = output.explanation
                )
            } catch (e: CancellationException) {
                throw e
            } finally {
                _isCodingLoading.value = false
            }
        }
    }

    fun approvePendingCodeChange() {
        val pending = _pendingCodeApproval.value ?: return
        _pendingCodeApproval.value = null
        viewModelScope.launch {
            val res = if (pending.existingFileId.isNullOrBlank()) {
                repository.createCodeFile(
                    userId = currentUserId,
                    fileName = pending.fileName,
                    language = pending.language,
                    content = pending.proposedContent,
                    explanation = pending.explanation
                ).map { Unit }
            } else {
                repository.updateCodeFile(
                    userId = currentUserId,
                    fileId = pending.existingFileId,
                    fileName = pending.fileName,
                    language = pending.language,
                    content = pending.proposedContent,
                    explanation = pending.explanation
                )
            }
            if (res.isSuccess) {
                _statusBanner.value = "Saved ${pending.fileName} to workspace."
            } else {
                _codingError.value = res.exceptionOrNull()?.localizedMessage ?: "Failed to save file."
            }
        }
    }

    fun rejectPendingCodeChange() {
        _pendingCodeApproval.value = null
        _statusBanner.value = "Code change discarded."
    }

    fun createManualCodeFile(fileName: String, language: CodeLanguage, content: String) {
        viewModelScope.launch {
            repository.createCodeFile(
                userId = currentUserId,
                fileName = fileName,
                language = language,
                content = content,
                explanation = "Created manually in Ruby Coding Studio."
            )
        }
    }

    fun deleteCodeFile(fileId: String) {
        viewModelScope.launch {
            repository.deleteCodeFile(currentUserId, fileId)
        }
    }

    // --- Automation Controls ---

    fun toggleFlashlight() {
        val next = !_torchOn.value
        val res = automationExecutor.setFlashlight(next)
        if (res.success) _torchOn.value = next
        _statusBanner.value = res.message
    }

    fun setVolume(percent: Int) {
        val res = automationExecutor.setVolumePercent(percent)
        if (res.success) _volumePercent.value = percent
    }

    fun refreshVolume() {
        _volumePercent.value = automationExecutor.getVolumePercent()
    }

    fun executeDirectAutomation(command: AutomationCommand) {
        val res = automationExecutor.execute(command)
        _statusBanner.value = res.message
        if (res.openAccessibilitySettings) {
            automationExecutor.openAccessibilitySettings()
        }
    }

    fun refreshWeather(city: String) {
        viewModelScope.launch {
            _weatherLoading.value = true
            val res = weatherService.fetchWeatherByCity(city)
            res.onSuccess {
                _weather.value = it
                securePreferences.setWeatherCity(city)
            }.onFailure { err ->
                _statusBanner.value = err.localizedMessage ?: "Weather unavailable."
            }
            _weatherLoading.value = false
        }
    }

    fun refreshWeatherByLocation(lat: Double, lon: Double) {
        viewModelScope.launch {
            _weatherLoading.value = true
            val res = weatherService.fetchWeatherByCoordinates(lat, lon)
            res.onSuccess { _weather.value = it }
                .onFailure { _statusBanner.value = "Could not load local weather." }
            _weatherLoading.value = false
        }
    }

    // --- Settings Updates ---

    fun setModel(model: RubyModelOption) = viewModelScope.launch { securePreferences.setModel(model) }
    fun setLanguage(language: RubyLanguage) = viewModelScope.launch { securePreferences.setLanguage(language) }
    fun setTheme(theme: AssistantTheme) = viewModelScope.launch { securePreferences.setTheme(theme) }
    fun setVoiceProvider(provider: VoiceProvider) = viewModelScope.launch { securePreferences.setVoiceProvider(provider) }
    fun setElevenLabsVoiceId(voiceId: String) = viewModelScope.launch { securePreferences.setElevenLabsVoiceId(voiceId) }
    fun setSpeechRate(rate: Float) = viewModelScope.launch { securePreferences.setSpeechRate(rate) }
    fun setSpeechPitch(pitch: Float) = viewModelScope.launch { securePreferences.setSpeechPitch(pitch) }
    fun setAutoSpeak(enabled: Boolean) = viewModelScope.launch { securePreferences.setAutoSpeak(enabled) }
    fun setAskMemoryPermission(enabled: Boolean) = viewModelScope.launch { securePreferences.setAskMemoryPermission(enabled) }

    fun saveElevenLabsApiKey(key: String) {
        viewModelScope.launch {
            securePreferences.saveElevenLabsApiKey(key)
            _statusBanner.value = "ElevenLabs API key encrypted securely."
        }
    }

    fun clearElevenLabsApiKey() {
        viewModelScope.launch {
            securePreferences.clearElevenLabsApiKey()
            _statusBanner.value = "ElevenLabs key removed."
        }
    }

    fun testVoiceSample() {
        val sample = when (settings.value.language) {
            RubyLanguage.HINGLISH -> "Hello! Main Ruby hoon, aapki AI assistant. Bataiye aaj main aapki kya help kar sakti hoon?"
            RubyLanguage.HINDI -> "नमस्ते! मैं रूबी हूँ, आपकी एआई असिस्टेंट। बताइए आज मैं आपकी क्या मदद कर सकती हूँ?"
            RubyLanguage.ENGLISH -> "Hello! I am Ruby, your personal AI assistant. How can I help you today?"
        }
        voiceManager.speak(sample, settings.value)
    }

    fun clearStatusBanner() {
        _statusBanner.value = null
    }

    fun clearAssistantError() {
        _assistantError.value = null
    }

    override fun onCleared() {
        super.onCleared()
        voiceManager.release()
    }

    private companion object {
        const val TAG = "MainViewModel"
    }
}
