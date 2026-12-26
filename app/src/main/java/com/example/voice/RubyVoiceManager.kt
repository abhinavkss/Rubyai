package com.example.voice

import android.content.Context
import android.content.Intent
import android.media.MediaPlayer
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import android.util.Log
import com.example.core.RubySettings
import com.example.core.SecurePreferences
import com.example.data.RubyLanguage
import com.example.data.VoiceProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Handles real Speech-to-Text (`SpeechRecognizer`) with live RMS amplitude levels,
 * natural female Android neural Text-to-Speech, and optional ElevenLabs cloud voice.
 */
class RubyVoiceManager(
    context: Context,
    private val securePreferences: SecurePreferences,
    private val scope: CoroutineScope
) {
    private val appContext = context.applicationContext
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var mediaPlayer: MediaPlayer? = null
    private var tempAudioFile: File? = null

    private val _isListening = MutableStateFlow(false)
    val isListening: StateFlow<Boolean> = _isListening.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _audioLevel = MutableStateFlow(0f)
    val audioLevel: StateFlow<Float> = _audioLevel.asStateFlow()

    private val _voiceError = MutableStateFlow<String?>(null)
    val voiceError: StateFlow<String?> = _voiceError.asStateFlow()

    private val _partialTranscript = MutableStateFlow("")
    val partialTranscript: StateFlow<String> = _partialTranscript.asStateFlow()

    private val _activeVoiceName = MutableStateFlow("Initializing female voice...")
    val activeVoiceName: StateFlow<String> = _activeVoiceName.asStateFlow()

    init {
        initTts()
    }

    private fun initTts() {
        try {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    ttsReady = true
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                            _audioLevel.value = 0f
                        }

                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                            _audioLevel.value = 0f
                        }
                    })
                    selectBestFemaleVoice(RubyLanguage.HINGLISH)
                } else {
                    _activeVoiceName.value = "TTS unavailable"
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to initialize TextToSpeech", e)
            _activeVoiceName.value = "TTS unavailable"
        }
    }

    private fun selectBestFemaleVoice(language: RubyLanguage) {
        val engine = tts ?: return
        if (!ttsReady) return
        try {
            val preferredLocale = Locale.forLanguageTag(language.speechLocale)
            val fallbackLocales = listOf(
                preferredLocale,
                Locale.forLanguageTag("en-IN"),
                Locale.forLanguageTag("hi-IN"),
                Locale.US
            )
            val allVoices = engine.voices.orEmpty().toList()
            val chosen: Voice? = fallbackLocales.firstNotNullOfOrNull { target ->
                allVoices
                    .filter { it.locale.language.equals(target.language, ignoreCase = true) }
                    .sortedByDescending { scoreFemaleNaturalVoice(it, target) }
                    .firstOrNull()
            }
            if (chosen != null) {
                engine.voice = chosen
                _activeVoiceName.value = chosen.name
            } else {
                engine.language = preferredLocale
                _activeVoiceName.value = preferredLocale.displayName
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not select preferred female voice", e)
        }
    }

    private fun scoreFemaleNaturalVoice(voice: Voice, targetLocale: Locale): Int {
        var score = 0
        val name = voice.name.lowercase(Locale.ROOT)
        if (voice.locale.country.equals(targetLocale.country, ignoreCase = true)) score += 30
        if (voice.quality >= Voice.QUALITY_HIGH) score += 25
        if (voice.quality >= Voice.QUALITY_NORMAL) score += 10
        if (!voice.isNetworkConnectionRequired) score += 5
        // Prefer Google/system female neural voice naming markers
        val femaleHints = listOf("female", "sfg", "ene", "hie", "iob", "iod", "tpf", "wavenet", "neural", "natural")
        if (femaleHints.any { it in name }) score += 20
        val maleHints = listOf("male", "iom", "ioe", "tpd")
        if (maleHints.any { it in name }) score -= 30
        return score
    }

    fun startListening(
        language: RubyLanguage,
        onFinalResult: (String) -> Unit
    ) {
        stopSpeaking()
        _voiceError.value = null
        _partialTranscript.value = ""

        if (!SpeechRecognizer.isRecognitionAvailable(appContext)) {
            _voiceError.value = "Speech recognition service is not available on this device."
            return
        }

        try {
            speechRecognizer?.destroy()
            speechRecognizer = SpeechRecognizer.createSpeechRecognizer(appContext).apply {
                setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        _isListening.value = true
                    }

                    override fun onBeginningOfSpeech() {
                        _isListening.value = true
                    }

                    override fun onRmsChanged(rmsdB: Float) {
                        val normalized = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f)
                        _audioLevel.value = normalized
                    }

                    override fun onBufferReceived(buffer: ByteArray?) = Unit

                    override fun onEndOfSpeech() {
                        _isListening.value = false
                        _audioLevel.value = 0f
                    }

                    override fun onError(error: Int) {
                        _isListening.value = false
                        _audioLevel.value = 0f
                        _voiceError.value = when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH -> "Didn't catch that — try speaking again."
                            SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "No speech detected."
                            SpeechRecognizer.ERROR_AUDIO -> "Audio recording issue."
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT ->
                                "Network needed for voice recognition."
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS ->
                                "Microphone permission required."
                            else -> "Voice recognition interrupted (code $error)."
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        _isListening.value = false
                        _audioLevel.value = 0f
                        val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        val text = matches?.firstOrNull()?.trim().orEmpty()
                        _partialTranscript.value = ""
                        if (text.isNotEmpty()) {
                            onFinalResult(text)
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val matches = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                        _partialTranscript.value = matches?.firstOrNull()?.trim().orEmpty()
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) = Unit
                })
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, language.speechLocale)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            speechRecognizer?.startListening(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start listening", e)
            _isListening.value = false
            _voiceError.value = "Could not start microphone."
        }
    }

    fun stopListening() {
        try {
            speechRecognizer?.stopListening()
        } catch (_: Exception) {
        }
        _isListening.value = false
        _audioLevel.value = 0f
    }

    fun speak(text: String, settings: RubySettings) {
        val cleanText = text
            .replace(Regex("```[\\s\\S]*?```"), "Code ready on screen.")
            .replace(Regex("[*_#`]+"), "")
            .trim()
            .take(1200)
        if (cleanText.isEmpty()) return

        stopSpeaking()
        _voiceError.value = null

        if (settings.voiceProvider == VoiceProvider.ELEVEN_LABS) {
            val apiKey = securePreferences.getElevenLabsApiKey()
            if (!apiKey.isNullOrBlank()) {
                scope.launch {
                    val success = speakWithElevenLabs(
                        text = cleanText,
                        apiKey = apiKey,
                        voiceId = settings.elevenLabsVoiceId,
                        speed = settings.speechRate
                    )
                    if (!success) {
                        speakWithAndroidTts(cleanText, settings)
                    }
                }
                return
            } else {
                _voiceError.value = "Add your ElevenLabs API key in Settings. Using device neural voice."
            }
        }
        speakWithAndroidTts(cleanText, settings)
    }

    private fun speakWithAndroidTts(text: String, settings: RubySettings) {
        val engine = tts
        if (engine == null || !ttsReady) {
            _voiceError.value = "Voice engine is warming up. Please try again."
            return
        }
        selectBestFemaleVoice(settings.language)
        engine.setSpeechRate(settings.speechRate.coerceIn(0.6f, 1.6f))
        engine.setPitch(settings.speechPitch.coerceIn(0.75f, 1.35f))
        _isSpeaking.value = true
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
    }

    private suspend fun speakWithElevenLabs(
        text: String,
        apiKey: String,
        voiceId: String,
        speed: Float
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val safeVoiceId = voiceId.trim().filter { it.isLetterOrDigit() }.ifEmpty { "21m00Tcm4TlvDq8ikWAM" }
            val bodyJson = JSONObject().apply {
                put("text", text)
                put("model_id", "eleven_multilingual_v2")
                put(
                    "voice_settings",
                    JSONObject().apply {
                        put("stability", 0.45)
                        put("similarity_boost", 0.78)
                        put("style", 0.35)
                        put("use_speaker_boost", true)
                        put("speed", speed.coerceIn(0.7f, 1.2f))
                    }
                )
            }
            val request = Request.Builder()
                .url("https://api.elevenlabs.io/v1/text-to-speech/$safeVoiceId")
                .addHeader("xi-api-key", apiKey)
                .addHeader("Content-Type", "application/json")
                .addHeader("Accept", "audio/mpeg")
                .post(bodyJson.toString().toRequestBody("application/json".toMediaType()))
                .build()

            val audioBytes = httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) {
                    Log.w(TAG, "ElevenLabs HTTP ${resp.code}")
                    _voiceError.value = "ElevenLabs voice error (HTTP ${resp.code}). Falling back to device voice."
                    return@withContext false
                }
                resp.body?.bytes()
            } ?: return@withContext false

            val outFile = File(appContext.cacheDir, "ruby_tts_${System.currentTimeMillis()}.mp3")
            FileOutputStream(outFile).use { it.write(audioBytes) }
            tempAudioFile?.delete()
            tempAudioFile = outFile

            withContext(Dispatchers.Main) {
                mediaPlayer?.release()
                mediaPlayer = MediaPlayer().apply {
                    setDataSource(outFile.absolutePath)
                    setOnPreparedListener {
                        _isSpeaking.value = true
                        start()
                    }
                    setOnCompletionListener {
                        _isSpeaking.value = false
                        _audioLevel.value = 0f
                        release()
                        mediaPlayer = null
                    }
                    setOnErrorListener { _, _, _ ->
                        _isSpeaking.value = false
                        _audioLevel.value = 0f
                        true
                    }
                    prepareAsync()
                }
            }
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "ElevenLabs playback failed", e)
            _voiceError.value = "ElevenLabs unavailable. Falling back to device voice."
            false
        }
    }

    fun stopSpeaking() {
        try {
            tts?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.stop()
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _isSpeaking.value = false
        _audioLevel.value = 0f
    }

    fun clearError() {
        _voiceError.value = null
    }

    fun release() {
        stopListening()
        stopSpeaking()
        speechRecognizer?.destroy()
        speechRecognizer = null
        tts?.shutdown()
        tts = null
        tempAudioFile?.delete()
    }

    private companion object {
        const val TAG = "RubyVoiceManager"
    }
}
