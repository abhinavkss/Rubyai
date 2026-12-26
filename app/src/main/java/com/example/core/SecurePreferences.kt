package com.example.core

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.data.AssistantTheme
import com.example.data.RubyLanguage
import com.example.data.RubyModelOption
import com.example.data.VoiceProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val Context.rubyDataStore by preferencesDataStore(name = "ruby_settings")

data class RubySettings(
    val selectedModel: RubyModelOption = RubyModelOption.GEMINI_4_HYDROGEN,
    val language: RubyLanguage = RubyLanguage.HINGLISH,
    val theme: AssistantTheme = AssistantTheme.RUBY_CRIMSON,
    val voiceProvider: VoiceProvider = VoiceProvider.ANDROID_FEMALE,
    val elevenLabsVoiceId: String = "21m00Tcm4TlvDq8ikWAM", // Rachel (natural female)
    val speechRate: Float = 1.0f,
    val speechPitch: Float = 1.06f,
    val autoSpeak: Boolean = true,
    val askMemoryPermission: Boolean = true,
    val weatherCity: String = "New Delhi",
    val hasElevenLabsKey: Boolean = false
)

/**
 * Manages non-secret assistant preferences via DataStore and encrypts the optional
 * ElevenLabs API key locally using Android Keystore AES-256-GCM (never plaintext, never logged).
 */
class SecurePreferences(private val context: Context) {

    private object Keys {
        val MODEL = stringPreferencesKey("model_option")
        val LANGUAGE = stringPreferencesKey("language_option")
        val THEME = stringPreferencesKey("theme_option")
        val VOICE_PROVIDER = stringPreferencesKey("voice_provider")
        val ELEVEN_VOICE_ID = stringPreferencesKey("eleven_voice_id")
        val SPEECH_RATE = floatPreferencesKey("speech_rate")
        val SPEECH_PITCH = floatPreferencesKey("speech_pitch")
        val AUTO_SPEAK = booleanPreferencesKey("auto_speak")
        val ASK_MEMORY = booleanPreferencesKey("ask_memory_permission")
        val WEATHER_CITY = stringPreferencesKey("weather_city")
        val HAS_ELEVEN_KEY = booleanPreferencesKey("has_eleven_key")
    }

    private val encryptedPrefs = context.applicationContext.getSharedPreferences(
        "ruby_secure_keys",
        Context.MODE_PRIVATE
    )

    val settingsFlow: Flow<RubySettings> = context.rubyDataStore.data.map { prefs ->
        RubySettings(
            selectedModel = enumValues<RubyModelOption>()
                .firstOrNull { it.name == prefs[Keys.MODEL] }
                ?: RubyModelOption.GEMINI_4_HYDROGEN,
            language = enumValues<RubyLanguage>()
                .firstOrNull { it.name == prefs[Keys.LANGUAGE] }
                ?: RubyLanguage.HINGLISH,
            theme = enumValues<AssistantTheme>()
                .firstOrNull { it.name == prefs[Keys.THEME] }
                ?: AssistantTheme.RUBY_CRIMSON,
            voiceProvider = enumValues<VoiceProvider>()
                .firstOrNull { it.name == prefs[Keys.VOICE_PROVIDER] }
                ?: VoiceProvider.ANDROID_FEMALE,
            elevenLabsVoiceId = prefs[Keys.ELEVEN_VOICE_ID] ?: "21m00Tcm4TlvDq8ikWAM",
            speechRate = (prefs[Keys.SPEECH_RATE] ?: 1.0f).coerceIn(0.6f, 1.6f),
            speechPitch = (prefs[Keys.SPEECH_PITCH] ?: 1.06f).coerceIn(0.7f, 1.4f),
            autoSpeak = prefs[Keys.AUTO_SPEAK] ?: true,
            askMemoryPermission = prefs[Keys.ASK_MEMORY] ?: true,
            weatherCity = prefs[Keys.WEATHER_CITY] ?: "New Delhi",
            hasElevenLabsKey = (prefs[Keys.HAS_ELEVEN_KEY] ?: false) || !getElevenLabsApiKey().isNullOrBlank()
        )
    }

    suspend fun setModel(model: RubyModelOption) {
        context.rubyDataStore.edit { it[Keys.MODEL] = model.name }
    }

    suspend fun setLanguage(language: RubyLanguage) {
        context.rubyDataStore.edit { it[Keys.LANGUAGE] = language.name }
    }

    suspend fun setTheme(theme: AssistantTheme) {
        context.rubyDataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun setVoiceProvider(provider: VoiceProvider) {
        context.rubyDataStore.edit { it[Keys.VOICE_PROVIDER] = provider.name }
    }

    suspend fun setElevenLabsVoiceId(voiceId: String) {
        val clean = voiceId.trim().take(64)
        if (clean.isNotEmpty()) {
            context.rubyDataStore.edit { it[Keys.ELEVEN_VOICE_ID] = clean }
        }
    }

    suspend fun setSpeechRate(rate: Float) {
        context.rubyDataStore.edit { it[Keys.SPEECH_RATE] = rate.coerceIn(0.6f, 1.6f) }
    }

    suspend fun setSpeechPitch(pitch: Float) {
        context.rubyDataStore.edit { it[Keys.SPEECH_PITCH] = pitch.coerceIn(0.7f, 1.4f) }
    }

    suspend fun setAutoSpeak(enabled: Boolean) {
        context.rubyDataStore.edit { it[Keys.AUTO_SPEAK] = enabled }
    }

    suspend fun setAskMemoryPermission(enabled: Boolean) {
        context.rubyDataStore.edit { it[Keys.ASK_MEMORY] = enabled }
    }

    suspend fun setWeatherCity(city: String) {
        val clean = city.trim().take(80)
        if (clean.isNotEmpty()) {
            context.rubyDataStore.edit { it[Keys.WEATHER_CITY] = clean }
        }
    }

    suspend fun saveElevenLabsApiKey(apiKey: String) {
        val trimmed = apiKey.trim()
        if (trimmed.isEmpty()) {
            clearElevenLabsApiKey()
            return
        }
        val encrypted = encrypt(trimmed)
        if (encrypted != null) {
            encryptedPrefs.edit()
                .putString(PREF_ELEVEN_CIPHER, encrypted.first)
                .putString(PREF_ELEVEN_IV, encrypted.second)
                .apply()
            context.rubyDataStore.edit { it[Keys.HAS_ELEVEN_KEY] = true }
        }
    }

    suspend fun clearElevenLabsApiKey() {
        encryptedPrefs.edit()
            .remove(PREF_ELEVEN_CIPHER)
            .remove(PREF_ELEVEN_IV)
            .apply()
        context.rubyDataStore.edit {
            it[Keys.HAS_ELEVEN_KEY] = false
            it[Keys.VOICE_PROVIDER] = VoiceProvider.ANDROID_FEMALE.name
        }
    }

    fun getElevenLabsApiKey(): String? {
        val cipherText = encryptedPrefs.getString(PREF_ELEVEN_CIPHER, null) ?: return null
        val ivText = encryptedPrefs.getString(PREF_ELEVEN_IV, null) ?: return null
        return decrypt(cipherText, ivText)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    private fun encrypt(plainText: String): Pair<String, String>? {
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
            val encrypted = cipher.doFinal(plainText.toByteArray(StandardCharsets.UTF_8))
            val cipherB64 = Base64.encodeToString(encrypted, Base64.NO_WRAP)
            val ivB64 = Base64.encodeToString(cipher.iv, Base64.NO_WRAP)
            cipherB64 to ivB64
        } catch (e: Exception) {
            Log.e(TAG, "Keystore encryption failed", e)
            null
        }
    }

    private fun decrypt(cipherB64: String, ivB64: String): String? {
        return try {
            val cipherBytes = Base64.decode(cipherB64, Base64.NO_WRAP)
            val ivBytes = Base64.decode(ivB64, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            val spec = GCMParameterSpec(128, ivBytes)
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), spec)
            val plain = cipher.doFinal(cipherBytes)
            String(plain, StandardCharsets.UTF_8)
        } catch (e: Exception) {
            Log.e(TAG, "Keystore decryption failed", e)
            null
        }
    }

    private companion object {
        const val TAG = "SecurePreferences"
        const val ANDROID_KEYSTORE = "AndroidKeyStore"
        const val KEY_ALIAS = "ruby_ai_secret_aes_key"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREF_ELEVEN_CIPHER = "eleven_cipher"
        const val PREF_ELEVEN_IV = "eleven_iv"
    }
}
