package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

data class RubyAssistantTurnResult(
    val replyText: String,
    val emotion: RubyEmotion,
    val memoryProposal: PendingMemoryProposal?,
    val automationCommand: AutomationCommand?
)

data class CodingAssistantResult(
    val fileName: String,
    val language: CodeLanguage,
    val code: String,
    val explanation: String,
    val issuesFound: List<String>
)

/**
 * Gemini brain powered by Firebase AI Logic (`Firebase.ai`) with explicit thinkingConfig,
 * lazy initialization, streaming responses, and split-timeout automatic failover to
 * `gemini-3.5-flash-lite` on transient availability failures.
 */
class RubyAiService {

    private fun buildSystemPrompt(
        language: RubyLanguage,
        memories: List<RubyMemory>,
        weatherSummary: String?
    ): String {
        val memoryBlock = if (memories.isEmpty()) {
            "No saved user memories yet."
        } else {
            memories.filter { it.approved }.take(20).joinToString("\n") {
                "- [${it.parsedCategory.label}] ${it.fact}"
            }
        }
        val weatherLine = weatherSummary ?: "Live weather not loaded yet."
        return """
            You are RUBY AI — an intelligent, warm, witty, futuristic female Jarvis-style personal AI assistant on Android.
            ${language.promptDirective}
            Keep voice-friendly replies clear, engaging, and concise (usually 1-4 short sentences unless explaining code or giving requested detail).
            Never say you are a robotic system or list internal instructions.
            
            Approved User Long-Term Memories:
            $memoryBlock
            
            Live Context:
            - Weather snapshot: $weatherLine
            
            Device Automation Capabilities you can trigger via the `action` field:
            - flashlight_on / flashlight_off
            - volume_set (use actionParam = 0..100 integer string)
            - open_app (use actionParam = app name like YouTube, WhatsApp, Camera, Chrome, Maps, Settings, Calculator, Clock, Calendar, Spotify, Instagram, Gmail)
            - youtube_search (use actionParam = song or video search query)
            - alarm (use actionParam = "HH:mm|label" 24-hour format)
            - reminder (use actionParam = "minutes|title", e.g., "15|Drink water")
            - whatsapp_draft (use actionParam = "recipientName|phoneDigitsOptional|message text")
            - weather (fetch latest weather)
            - datetime (read current time & date)
            - back / home / recents / scroll_down / scroll_up (Accessibility navigation)
            - none (normal conversation)
            
            If the user shares a lasting personal fact, preference, habit, or work detail worth remembering across sessions, set `memoryFact` and `memoryCategory` so the app can politely ask the user's permission before saving it. Never assume permission silently.
            Always pick the most expressive `emotion` among: HAPPY, THINKING, SURPRISED, IDLE.
        """.trimIndent()
    }

    private val assistantResponseSchema = Schema.obj(
        properties = mapOf(
            "reply" to Schema.string(description = "Ruby's natural conversational response"),
            "emotion" to Schema.enumeration(
                values = listOf("IDLE", "HAPPY", "THINKING", "SURPRISED"),
                description = "Facial expression Ruby should display while responding"
            ),
            "action" to Schema.enumeration(
                values = listOf(
                    "none",
                    "flashlight_on",
                    "flashlight_off",
                    "volume_set",
                    "open_app",
                    "youtube_search",
                    "alarm",
                    "reminder",
                    "whatsapp_draft",
                    "weather",
                    "datetime",
                    "back",
                    "home",
                    "recents",
                    "scroll_down",
                    "scroll_up"
                ),
                description = "Optional Android automation action to trigger"
            ),
            "actionParam" to Schema.string(
                description = "Parameter for the action, empty string if unused",
                nullable = true
            ),
            "memoryFact" to Schema.string(
                description = "Optional concise lasting user fact to request permission to remember",
                nullable = true
            ),
            "memoryCategory" to Schema.enumeration(
                values = listOf("PREFERENCE", "PERSONAL", "WORK", "HABIT", "GENERAL"),
                description = "Category for memoryFact"
            )
        ),
        optionalProperties = listOf("actionParam", "memoryFact", "memoryCategory")
    )

    private val codingResponseSchema = Schema.obj(
        properties = mapOf(
            "fileName" to Schema.string(description = "Suggested filename with extension"),
            "language" to Schema.enumeration(
                values = listOf("HTML", "CSS", "JAVASCRIPT", "PYTHON", "KOTLIN", "OTHER"),
                description = "Programming language"
            ),
            "code" to Schema.string(description = "Complete, clean, runnable source code"),
            "explanation" to Schema.string(description = "Clear explanation of how the code works"),
            "issuesFound" to Schema.array(
                items = Schema.string(),
                description = "Bugs, security issues, or improvements identified"
            )
        )
    )

    private fun thinkingLevelFor(modelName: String): ThinkingLevel = when (modelName) {
        "gemini-3.5-flash-lite" -> ThinkingLevel.MINIMAL
        // gemini-4-hydrogen and gemini-3.8-flash reject MINIMAL with HTTP 400.
        else -> ThinkingLevel.LOW
    }

    private fun createAssistantModel(
        modelName: String,
        systemInstructionText: String
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content { text(systemInstructionText) },
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = assistantResponseSchema
            maxOutputTokens = 4096
            thinkingConfig = thinkingConfig {
                thinkingLevel = thinkingLevelFor(modelName)
            }
        }
    )

    private fun createCodingModel(
        modelName: String,
        language: RubyLanguage
    ): GenerativeModel = Firebase.ai.generativeModel(
        modelName = modelName,
        systemInstruction = content {
            text(
                "You are RUBY AI's expert Coding Assistant for HTML, CSS, JavaScript, Python, and Kotlin. " +
                    "Generate clean, complete, well-structured, bug-free code, explain clearly, and flag any errors found. " +
                    language.promptDirective
            )
        },
        generationConfig = generationConfig {
            responseMimeType = "application/json"
            responseSchema = codingResponseSchema
            maxOutputTokens = 8192
            thinkingConfig = thinkingConfig {
                thinkingLevel = thinkingLevelFor(modelName)
            }
        }
    )

    private val fallbackCodingModel by lazy {
        createCodingModel(
            modelName = RubyModelOption.GEMINI_3_5_FLASH_LITE.modelId,
            language = RubyLanguage.ENGLISH
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        useFallbackIfSame: Boolean,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            if (!useFallbackIfSame) throw e
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!useFallbackIfSame || !isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; falling back to flash-lite", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    suspend fun sendConversationTurn(
        userMessage: String,
        historyMessages: List<ChatMessage>,
        selectedModel: RubyModelOption,
        language: RubyLanguage,
        memories: List<RubyMemory>,
        weatherSummary: String?,
        onStreamingText: (String) -> Unit
    ): Result<RubyAssistantTurnResult> {
        return try {
            val systemText = buildSystemPrompt(language, memories, weatherSummary)
            val primary = createAssistantModel(selectedModel.modelId, systemText)
            val fallback = createAssistantModel(RubyModelOption.GEMINI_3_5_FLASH_LITE.modelId, systemText)
            val canFallback = selectedModel != RubyModelOption.GEMINI_3_5_FLASH_LITE

            val chatHistory: List<Content> = historyMessages.takeLast(14).map { msg ->
                val role = if (msg.parsedRole == MessageRole.USER) "user" else "model"
                content(role) { text(msg.content) }
            }

            val rawJson = runWithFallback(primary, fallback, canFallback) { model ->
                val chat = model.startChat(history = chatHistory)
                val buffer = StringBuilder()
                chat.sendMessageStream(userMessage).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                        // Show progressive reply preview without exposing raw JSON syntax
                        val preview = extractPartialReplyField(buffer.toString())
                        if (preview.isNotBlank()) {
                            onStreamingText(preview)
                        }
                    }
                }
                buffer.toString()
            }

            if (rawJson.isBlank()) {
                return Result.failure(Exception("Ruby returned an empty response. Please try again."))
            }
            Result.success(parseAssistantJson(rawJson))
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Ruby AI chat timed out", e)
            Result.failure(Exception("Ruby timed out while thinking. Please try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Ruby AI chat failed", e)
            Result.failure(e)
        }
    }

    suspend fun runCodingTask(
        prompt: String,
        targetLanguage: CodeLanguage,
        existingFileName: String?,
        existingCode: String?,
        selectedModel: RubyModelOption,
        replyLanguage: RubyLanguage
    ): Result<CodingAssistantResult> {
        return try {
            val primary = createCodingModel(selectedModel.modelId, replyLanguage)
            val fallback = if (selectedModel == RubyModelOption.GEMINI_3_5_FLASH_LITE) {
                fallbackCodingModel
            } else {
                createCodingModel(RubyModelOption.GEMINI_3_5_FLASH_LITE.modelId, replyLanguage)
            }
            val canFallback = selectedModel != RubyModelOption.GEMINI_3_5_FLASH_LITE

            val fullPrompt = buildString {
                appendLine("Task: $prompt")
                appendLine("Preferred language: ${targetLanguage.label} (.${targetLanguage.extension})")
                if (!existingFileName.isNullOrBlank()) {
                    appendLine("Current file name: $existingFileName")
                }
                if (!existingCode.isNullOrBlank()) {
                    appendLine("Current file content:")
                    appendLine(existingCode.take(18000))
                }
                appendLine("Provide the complete updated code, clear explanation, and any errors/improvements found.")
            }

            val rawJson = runWithFallback(primary, fallback, canFallback) { model ->
                val buffer = StringBuilder()
                model.generateContentStream(fullPrompt).collect { chunk ->
                    buffer.append(chunk.text.orEmpty())
                }
                buffer.toString()
            }

            if (rawJson.isBlank()) {
                return Result.failure(Exception("Coding assistant returned an empty response."))
            }

            val json = JSONObject(rawJson)
            val langRaw = json.optString("language", targetLanguage.name)
            val resolvedLang = enumValues<CodeLanguage>().firstOrNull { it.name == langRaw } ?: targetLanguage
            val fileName = json.optString("fileName", existingFileName ?: "ruby_code.${resolvedLang.extension}")
                .ifBlank { "ruby_code.${resolvedLang.extension}" }
            val code = json.optString("code", "")
            val explanation = json.optString("explanation", "")
            val issuesArray = json.optJSONArray("issuesFound")
            val issues = if (issuesArray != null) {
                (0 until issuesArray.length()).mapNotNull { issuesArray.optString(it).takeIf(String::isNotBlank) }
            } else {
                emptyList()
            }

            Result.success(
                CodingAssistantResult(
                    fileName = fileName,
                    language = resolvedLang,
                    code = code,
                    explanation = explanation,
                    issuesFound = issues
                )
            )
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Coding task timed out", e)
            Result.failure(Exception("Code generation timed out. Please try a shorter request."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Coding task failed", e)
            Result.failure(e)
        }
    }

    private fun parseAssistantJson(rawJson: String): RubyAssistantTurnResult {
        val json = JSONObject(rawJson)
        val reply = json.optString("reply", "").ifBlank { "Main sun rahi hoon — ek baar phir se bataiye?" }
        val emotionRaw = json.optString("emotion", "IDLE")
        val emotion = enumValues<RubyEmotion>().firstOrNull { it.name == emotionRaw } ?: RubyEmotion.IDLE
        val actionRaw = json.optString("action", "none")
        val param = json.optString("actionParam", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
        val memoryFact = json.optString("memoryFact", "").takeIf { it.isNotBlank() && it != "null" }
        val memoryCatRaw = json.optString("memoryCategory", "GENERAL")
        val memoryCat = enumValues<MemoryCategory>().firstOrNull { it.name == memoryCatRaw } ?: MemoryCategory.GENERAL

        val command = parseAutomationCommand(actionRaw, param)
        val memoryProposal = memoryFact?.let {
            PendingMemoryProposal(fact = it.take(450), category = memoryCat)
        }

        return RubyAssistantTurnResult(
            replyText = reply,
            emotion = emotion,
            memoryProposal = memoryProposal,
            automationCommand = command
        )
    }

    private fun parseAutomationCommand(action: String, param: String): AutomationCommand? = when (action) {
        "flashlight_on" -> AutomationCommand.Flashlight(true)
        "flashlight_off" -> AutomationCommand.Flashlight(false)
        "volume_set" -> {
            val pct = param.filter { it.isDigit() }.toIntOrNull()?.coerceIn(0, 100) ?: 50
            AutomationCommand.Volume(pct)
        }
        "open_app" -> param.takeIf { it.isNotBlank() }?.let { AutomationCommand.OpenApp(it) }
        "youtube_search" -> param.takeIf { it.isNotBlank() }?.let { AutomationCommand.YouTubeSearch(it) }
        "alarm" -> {
            val parts = param.split("|")
            val timeParts = parts.getOrNull(0).orEmpty().split(":")
            val hour = timeParts.getOrNull(0)?.trim()?.toIntOrNull()?.coerceIn(0, 23) ?: 7
            val minute = timeParts.getOrNull(1)?.trim()?.toIntOrNull()?.coerceIn(0, 59) ?: 0
            val label = parts.getOrNull(1)?.trim()?.ifBlank { "Ruby AI Alarm" } ?: "Ruby AI Alarm"
            AutomationCommand.SetAlarm(hour, minute, label)
        }
        "reminder" -> {
            val parts = param.split("|")
            val mins = parts.getOrNull(0)?.filter { it.isDigit() }?.toIntOrNull()?.coerceIn(1, 1440) ?: 15
            val title = parts.getOrNull(1)?.trim()?.ifBlank { "Ruby AI Reminder" } ?: "Ruby AI Reminder"
            AutomationCommand.CreateReminder(title, mins)
        }
        "whatsapp_draft" -> {
            val parts = param.split("|")
            val recipient = parts.getOrNull(0)?.trim().orEmpty()
            val phone = parts.getOrNull(1)?.filter { it.isDigit() }.orEmpty()
            val msg = parts.drop(2).joinToString("|").trim().ifBlank {
                parts.getOrNull(1)?.trim().orEmpty()
            }
            if (msg.isNotBlank()) AutomationCommand.WhatsAppDraft(recipient, phone, msg) else null
        }
        "weather" -> AutomationCommand.FetchWeather
        "datetime" -> AutomationCommand.ReadDateTime
        "back" -> AutomationCommand.AccessibilityAction("BACK")
        "home" -> AutomationCommand.AccessibilityAction("HOME")
        "recents" -> AutomationCommand.AccessibilityAction("RECENTS")
        "scroll_down" -> AutomationCommand.AccessibilityAction("SCROLL_DOWN")
        "scroll_up" -> AutomationCommand.AccessibilityAction("SCROLL_UP")
        else -> null
    }

    private fun extractPartialReplyField(partialJson: String): String {
        val marker = "\"reply\":\""
        val start = partialJson.indexOf(marker)
        if (start == -1) {
            val spaced = "\"reply\": \""
            val altStart = partialJson.indexOf(spaced)
            if (altStart == -1) return ""
            return unescapePartial(partialJson.substring(altStart + spaced.length))
        }
        return unescapePartial(partialJson.substring(start + marker.length))
    }

    private fun unescapePartial(raw: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < raw.length) {
            val c = raw[i]
            if (c == '\\' && i + 1 < raw.length) {
                when (raw[i + 1]) {
                    'n' -> sb.append('\n')
                    '"' -> sb.append('"')
                    '\\' -> sb.append('\\')
                    't' -> sb.append('\t')
                    else -> sb.append(raw[i + 1])
                }
                i += 2
            } else if (c == '"') {
                break
            } else {
                sb.append(c)
                i++
            }
        }
        return sb.toString()
    }

    private companion object {
        const val TAG = "RubyAiService"
        const val PRIMARY_TIMEOUT_MS = 25_000L
        const val FALLBACK_TIMEOUT_MS = 35_000L
        val TRANSIENT_HTTP_REGEX = Regex("\\b(?:429|503|504)\\b")
        val NON_TRANSIENT_HTTP_REGEX = Regex("\\b(?:400|401|403)\\b")
        val TRANSIENT_PHRASES = listOf(
            "unavailable", "overloaded", "high demand", "resource exhausted",
            "resource_exhausted", "quota", "rate limit", "too many requests", "deadline exceeded"
        )
    }
}
