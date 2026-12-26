package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class RubyEmotion(val label: String) {
    IDLE("Ready"),
    HAPPY("Happy"),
    THINKING("Thinking"),
    LISTENING("Listening"),
    SPEAKING("Speaking"),
    SURPRISED("Surprised")
}

enum class MessageRole {
    USER,
    ASSISTANT
}

enum class MemoryCategory(val label: String) {
    PREFERENCE("Preference"),
    PERSONAL("Personal"),
    WORK("Work"),
    HABIT("Habit"),
    GENERAL("General")
}

enum class CodeLanguage(val label: String, val extension: String) {
    HTML("HTML", "html"),
    CSS("CSS", "css"),
    JAVASCRIPT("JavaScript", "js"),
    PYTHON("Python", "py"),
    KOTLIN("Kotlin", "kt"),
    OTHER("Code", "txt")
}

enum class RubyModelOption(val modelId: String, val label: String, val subtitle: String) {
    GEMINI_4_HYDROGEN(
        modelId = "gemini-4-hydrogen",
        label = "Gemini 4 Hydrogen",
        subtitle = "Smart, balanced & fast (Recommended)"
    ),
    GEMINI_3_8_FLASH(
        modelId = "gemini-3.8-flash",
        label = "Gemini 3.8 Flash",
        subtitle = "High-capability general reasoning"
    ),
    GEMINI_3_5_FLASH_LITE(
        modelId = "gemini-3.5-flash-lite",
        label = "Gemini 3.5 Flash-Lite",
        subtitle = "Ultra-fast lightweight replies"
    )
}

enum class RubyLanguage(val label: String, val speechLocale: String, val promptDirective: String) {
    HINGLISH(
        label = "Hinglish",
        speechLocale = "en-IN",
        promptDirective = "Speak naturally in warm, modern Hinglish (mix of conversational Hindi in Roman script and clean English) just like a smart Indian friend."
    ),
    HINDI(
        label = "Hindi (हिंदी)",
        speechLocale = "hi-IN",
        promptDirective = "Speak naturally in clear, polite, modern Hindi using Devanagari script."
    ),
    ENGLISH(
        label = "English",
        speechLocale = "en-US",
        promptDirective = "Speak naturally in crisp, friendly, conversational English."
    )
}

enum class AssistantTheme(val label: String, val subtitle: String) {
    RUBY_CRIMSON("Ruby Crimson", "Neon red & violet core"),
    CYBER_VIOLET("Cyber Violet", "Deep purple & magenta"),
    HOLO_CYAN("Holo Cyan", "Jarvis electric blue")
}

enum class VoiceProvider(val label: String, val subtitle: String) {
    ANDROID_FEMALE("Natural Neural TTS", "Device natural female voice (no key needed)"),
    ELEVEN_LABS("ElevenLabs Voice", "Ultra-realistic cloud female voice (API key)")
}

enum class ElevenLabsVoicePreset(val voiceId: String, val label: String) {
    RACHEL("21m00Tcm4TlvDq8ikWAM", "Rachel — Warm & Natural"),
    ARIA("9BWtsMINqrJLrRacOk9x", "Aria — Expressive & Modern"),
    SARAH("EXAVITQu4vr4xnSDxMaL", "Sarah — Soft & Friendly"),
    CHARLOTTE("XB0fDUnXU5powFXDhCwa", "Charlotte — Crisp & Confident")
}

@Keep
@IgnoreExtraProperties
data class Conversation(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "New Conversation",
    val lastMessagePreview: String = "",
    val messageCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ChatMessage(
    @DocumentId val id: String = "",
    val userId: String = "",
    val conversationId: String = "",
    val role: String = MessageRole.USER.name,
    val content: String = "",
    val emotion: String = RubyEmotion.IDLE.name,
    val actionSummary: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val parsedRole: MessageRole
        get() = enumValues<MessageRole>().firstOrNull { it.name == role } ?: MessageRole.USER

    val parsedEmotion: RubyEmotion
        get() = enumValues<RubyEmotion>().firstOrNull { it.name == emotion } ?: RubyEmotion.IDLE
}

@Keep
@IgnoreExtraProperties
data class RubyMemory(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fact: String = "",
    val category: String = MemoryCategory.GENERAL.name,
    val approved: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedCategory: MemoryCategory
        get() = enumValues<MemoryCategory>().firstOrNull { it.name == category } ?: MemoryCategory.GENERAL
}

@Keep
@IgnoreExtraProperties
data class CodeProjectFile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fileName: String = "",
    val language: String = CodeLanguage.PYTHON.name,
    val content: String = "",
    val explanation: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val parsedLanguage: CodeLanguage
        get() = enumValues<CodeLanguage>().firstOrNull { it.name == language } ?: CodeLanguage.OTHER
}

sealed interface DataUiState<out T> {
    data object Loading : DataUiState<Nothing>
    data class Success<T>(val data: T) : DataUiState<T>
    data class Error(val message: String) : DataUiState<Nothing>
}

data class PendingMemoryProposal(
    val fact: String,
    val category: MemoryCategory
)

sealed interface AutomationCommand {
    data class Flashlight(val turnOn: Boolean) : AutomationCommand
    data class Volume(val percent: Int) : AutomationCommand
    data class OpenApp(val appName: String) : AutomationCommand
    data class YouTubeSearch(val query: String) : AutomationCommand
    data class SetAlarm(val hour: Int, val minute: Int, val label: String) : AutomationCommand
    data class CreateReminder(val title: String, val minutesFromNow: Int) : AutomationCommand
    data class WhatsAppDraft(val recipientName: String, val phoneDigits: String, val message: String) : AutomationCommand
    data object FetchWeather : AutomationCommand
    data object ReadDateTime : AutomationCommand
    data class AccessibilityAction(val actionType: String) : AutomationCommand // BACK, HOME, RECENTS, SCROLL_DOWN, SCROLL_UP
}

data class PendingAutomationConfirmation(
    val title: String,
    val description: String,
    val confirmLabel: String,
    val command: AutomationCommand,
    val sensitive: Boolean
)

data class PendingCodeApproval(
    val existingFileId: String?,
    val fileName: String,
    val language: CodeLanguage,
    val originalContent: String?,
    val proposedContent: String,
    val explanation: String
)

data class WeatherSnapshot(
    val city: String,
    val temperatureC: Double,
    val feelsLikeC: Double,
    val humidityPercent: Int,
    val windKmh: Double,
    val condition: String,
    val updatedAtLabel: String
)

data class InstalledAppShortcut(
    val name: String,
    val packageName: String,
    val fallbackUrl: String? = null
)
