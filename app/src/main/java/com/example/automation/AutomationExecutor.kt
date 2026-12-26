package com.example.automation

import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.provider.Settings
import android.util.Log
import com.example.data.AutomationCommand
import com.example.data.InstalledAppShortcut
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AutomationExecutionResult(
    val success: Boolean,
    val message: String,
    val openAccessibilitySettings: Boolean = false
)

/**
 * Executes real Android automation actions using standard system APIs and scoped Intents.
 */
class AutomationExecutor(context: Context) {

    private val appContext = context.applicationContext
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val cameraManager = appContext.getSystemService(Context.CAMERA_SERVICE) as CameraManager

    private var torchEnabled = false

    val quickApps: List<InstalledAppShortcut> = listOf(
        InstalledAppShortcut("YouTube", "com.google.android.youtube", "https://www.youtube.com"),
        InstalledAppShortcut("WhatsApp", "com.whatsapp", "https://api.whatsapp.com"),
        InstalledAppShortcut("Chrome", "com.android.chrome", "https://www.google.com"),
        InstalledAppShortcut("Maps", "com.google.android.apps.maps", "https://maps.google.com"),
        InstalledAppShortcut("Spotify", "com.spotify.music", "https://open.spotify.com"),
        InstalledAppShortcut("Instagram", "com.instagram.android", "https://www.instagram.com"),
        InstalledAppShortcut("Gmail", "com.google.android.gm"),
        InstalledAppShortcut("Calendar", "com.google.android.calendar"),
        InstalledAppShortcut("Calculator", "com.google.android.calculator"),
        InstalledAppShortcut("Clock", "com.google.android.deskclock")
    )

    fun isTorchEnabled(): Boolean = torchEnabled

    fun getVolumePercent(): Int {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        return ((current * 100f) / max).toInt().coerceIn(0, 100)
    }

    fun execute(command: AutomationCommand): AutomationExecutionResult = when (command) {
        is AutomationCommand.Flashlight -> setFlashlight(command.turnOn)
        is AutomationCommand.Volume -> setVolumePercent(command.percent)
        is AutomationCommand.OpenApp -> openAppByName(command.appName)
        is AutomationCommand.YouTubeSearch -> searchYouTube(command.query)
        is AutomationCommand.SetAlarm -> setAlarm(command.hour, command.minute, command.label)
        is AutomationCommand.CreateReminder -> createReminder(command.title, command.minutesFromNow)
        is AutomationCommand.WhatsAppDraft -> openWhatsAppDraft(command.phoneDigits, command.message)
        is AutomationCommand.ReadDateTime -> readDateTime()
        is AutomationCommand.AccessibilityAction -> performAccessibility(command.actionType)
        AutomationCommand.FetchWeather -> AutomationExecutionResult(true, "Refreshing live weather...")
    }

    fun setFlashlight(turnOn: Boolean): AutomationExecutionResult {
        return try {
            val cameraId = cameraManager.cameraIdList.firstOrNull { id ->
                val chars = cameraManager.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facingBack = chars.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
                hasFlash && facingBack
            } ?: cameraManager.cameraIdList.firstOrNull { id ->
                cameraManager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }

            if (cameraId == null) {
                AutomationExecutionResult(false, "Flashlight hardware is not available on this device.")
            } else {
                cameraManager.setTorchMode(cameraId, turnOn)
                torchEnabled = turnOn
                AutomationExecutionResult(
                    true,
                    if (turnOn) "Flashlight turned ON." else "Flashlight turned OFF."
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Flashlight toggle failed", e)
            AutomationExecutionResult(false, "Could not toggle flashlight: ${e.localizedMessage ?: "error"}")
        }
    }

    fun setVolumePercent(percent: Int): AutomationExecutionResult {
        return try {
            val clamped = percent.coerceIn(0, 100)
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
            val target = ((clamped / 100f) * max).toInt().coerceIn(0, max)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
            AutomationExecutionResult(true, "Media volume set to $clamped%.")
        } catch (e: Exception) {
            Log.e(TAG, "Volume adjustment failed", e)
            AutomationExecutionResult(false, "Could not adjust volume.")
        }
    }

    fun openAppByName(name: String): AutomationExecutionResult {
        val query = name.trim().lowercase(Locale.ROOT)
        if (query == "settings") {
            return launchIntent(Intent(Settings.ACTION_SETTINGS), "Opened Settings.")
        }
        val match = quickApps.firstOrNull { it.name.lowercase(Locale.ROOT).contains(query) }
        if (match != null) {
            val launch = appContext.packageManager.getLaunchIntentForPackage(match.packageName)
            if (launch != null) {
                return launchIntent(launch, "Opened ${match.name}.")
            }
            if (!match.fallbackUrl.isNullOrBlank()) {
                return launchIntent(
                    Intent(Intent.ACTION_VIEW, Uri.parse(match.fallbackUrl)),
                    "Opened ${match.name} in browser."
                )
            }
        }
        // Check clock / alarm / camera standard intents
        if ("camera" in query) {
            return launchIntent(Intent("android.media.action.STILL_IMAGE_CAMERA"), "Opened Camera.")
        }
        return AutomationExecutionResult(
            false,
            "$name isn't installed or visible yet."
        )
    }

    fun searchYouTube(query: String): AutomationExecutionResult {
        val clean = query.trim()
        if (clean.isEmpty()) return AutomationExecutionResult(false, "Enter a song or video name.")
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val ytAppIntent = Intent(Intent.ACTION_SEARCH).apply {
            setPackage("com.google.android.youtube")
            putExtra("query", clean)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            appContext.startActivity(ytAppIntent)
            AutomationExecutionResult(true, "Searching YouTube for \"$clean\".")
        } catch (_: Exception) {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://www.youtube.com/results?search_query=$encoded")
            )
            launchIntent(webIntent, "Opened YouTube search for \"$clean\".")
        }
    }

    fun setAlarm(hour: Int, minute: Int, label: String): AutomationExecutionResult {
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour.coerceIn(0, 23))
            putExtra(AlarmClock.EXTRA_MINUTES, minute.coerceIn(0, 59))
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Ruby AI Alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(
            intent,
            String.format(Locale.getDefault(), "Alarm prepared for %02d:%02d (%s).", hour, minute, label)
        )
    }

    fun createReminder(title: String, minutesFromNow: Int): AutomationExecutionResult {
        val beginMillis = System.currentTimeMillis() + minutesFromNow.coerceAtLeast(1) * 60_000L
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.ifBlank { "Ruby AI Reminder" })
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, beginMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, beginMillis + 30 * 60_000L)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return launchIntent(intent, "Reminder draft ready for \"$title\" in $minutesFromNow min.")
    }

    fun openWhatsAppDraft(phoneDigits: String, message: String): AutomationExecutionResult {
        val encodedText = URLEncoder.encode(message.trim(), "UTF-8")
        val cleanPhone = phoneDigits.filter { it.isDigit() }
        val uri = if (cleanPhone.length >= 8) {
            Uri.parse("https://api.whatsapp.com/send?phone=$cleanPhone&text=$encodedText")
        } else {
            Uri.parse("https://api.whatsapp.com/send?text=$encodedText")
        }
        return launchIntent(Intent(Intent.ACTION_VIEW, uri), "Opened WhatsApp message draft.")
    }

    fun readDateTime(): AutomationExecutionResult {
        val now = Date()
        val timeFmt = SimpleDateFormat("h:mm a", Locale.getDefault()).format(now)
        val dateFmt = SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(now)
        return AutomationExecutionResult(true, "It's $timeFmt • $dateFmt")
    }

    fun performAccessibility(actionType: String): AutomationExecutionResult {
        if (!RubyAccessibilityService.isConnected.value) {
            return AutomationExecutionResult(
                success = false,
                message = "Enable Ruby AI Screen Navigation in Accessibility Settings first.",
                openAccessibilitySettings = true
            )
        }
        val ok = RubyAccessibilityService.executeAction(actionType)
        return if (ok) {
            AutomationExecutionResult(true, "Executed navigation: ${actionType.lowercase().replace('_', ' ')}.")
        } else {
            AutomationExecutionResult(false, "Could not perform screen action right now.")
        }
    }

    fun openAccessibilitySettings() {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            appContext.startActivity(intent)
        } catch (e: Exception) {
            Log.e(TAG, "Unable to open Accessibility Settings", e)
        }
    }

    private fun launchIntent(intent: Intent, successMessage: String): AutomationExecutionResult {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            appContext.startActivity(intent)
            AutomationExecutionResult(true, successMessage)
        } catch (e: Exception) {
            Log.e(TAG, "Intent launch failed", e)
            AutomationExecutionResult(false, "No app available to handle this action.")
        }
    }

    private companion object {
        const val TAG = "AutomationExecutor"
    }
}
