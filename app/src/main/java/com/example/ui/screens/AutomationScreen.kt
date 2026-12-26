package com.example.ui.screens

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewCarousel
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.MainViewModel
import com.example.data.AutomationCommand
import com.example.ui.components.RubyGlassCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.LocalRubyAccents
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonViolet
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AutomationScreen(
    viewModel: MainViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val accents = LocalRubyAccents.current

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val weather by viewModel.weather.collectAsStateWithLifecycle()
    val weatherLoading by viewModel.weatherLoading.collectAsStateWithLifecycle()
    val torchOn by viewModel.torchOn.collectAsStateWithLifecycle()
    val volumePercent by viewModel.volumePercent.collectAsStateWithLifecycle()
    val accessibilityConnected by viewModel.accessibilityConnected.collectAsStateWithLifecycle()

    var cityInput by remember(settings.weatherCity) { mutableStateOf(settings.weatherCity) }
    var ytQuery by remember { mutableStateOf("") }
    var waPhone by remember { mutableStateOf("") }
    var waMessage by remember { mutableStateOf("") }
    var alarmHour by remember { mutableIntStateOf(7) }
    var alarmMinute by remember { mutableIntStateOf(30) }
    var alarmLabel by remember { mutableStateOf("Morning Routine") }
    var reminderTitle by remember { mutableStateOf("Drink Water") }
    var currentTimeLabel by remember { mutableStateOf(formatCurrentTime()) }
    var currentDateLabel by remember { mutableStateOf(formatCurrentDate()) }

    LaunchedEffect(Unit) {
        viewModel.refreshVolume()
        while (true) {
            currentTimeLabel = formatCurrentTime()
            currentDateLabel = formatCurrentDate()
            delay(15_000L)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            fetchLastCoarseLocation(context) { lat, lon ->
                viewModel.refreshWeatherByLocation(lat, lon)
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Automation Deck",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Real Android hardware controls, intents & screen navigation",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Live Time, Date & Weather Card
        item {
            RubyGlassCard(accentBorder = NeonCyan.copy(alpha = 0.5f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = currentTimeLabel,
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = currentDateLabel,
                            style = MaterialTheme.typography.bodyMedium,
                            color = NeonCyan
                        )
                    }
                    Icon(Icons.Rounded.WbSunny, contentDescription = null, tint = NeonAmber, modifier = Modifier.size(38.dp))
                }
                Spacer(modifier = Modifier.height(12.dp))
                weather?.let { snap ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${snap.temperatureC}°C • ${snap.condition}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${snap.city} • Humidity ${snap.humidityPercent}% • Wind ${snap.windKmh} km/h",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = snap.updatedAtLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = NeonEmerald
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = cityInput,
                        onValueChange = { cityInput = it },
                        label = { Text("City") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { viewModel.refreshWeather(cityInput) },
                        modifier = Modifier.testTag("refresh_weather_button")
                    ) {
                        if (weatherLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh weather", tint = NeonCyan)
                        }
                    }
                    IconButton(
                        onClick = {
                            val granted = ContextCompat.checkSelfPermission(
                                context,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            ) == PackageManager.PERMISSION_GRANTED
                            if (granted) {
                                fetchLastCoarseLocation(context) { lat, lon ->
                                    viewModel.refreshWeatherByLocation(lat, lon)
                                }
                            } else {
                                locationPermissionLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = "Use approximate location", tint = NeonEmerald)
                    }
                }
            }
        }

        // Flashlight & Volume Control Card
        item {
            RubyGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (torchOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                            contentDescription = null,
                            tint = if (torchOn) NeonAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(26.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text("Flashlight", style = MaterialTheme.typography.titleMedium)
                            Text(
                                if (torchOn) "Torch active" else "Tap to turn ON",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = torchOn,
                        onCheckedChange = { viewModel.toggleFlashlight() },
                        modifier = Modifier.testTag("flashlight_switch")
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.VolumeUp, contentDescription = null, tint = NeonCyan)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Media Volume", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text("$volumePercent%", style = MaterialTheme.typography.labelLarge, color = NeonCyan)
                }
                Slider(
                    value = volumePercent.toFloat(),
                    onValueChange = { viewModel.setVolume(it.toInt()) },
                    valueRange = 0f..100f,
                    colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = accents.primaryGlow),
                    modifier = Modifier.testTag("volume_slider")
                )
            }
        }

        // YouTube Song Search
        item {
            RubyGlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = accents.primaryGlow)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("YouTube Song Search", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ytQuery,
                        onValueChange = { ytQuery = it },
                        placeholder = { Text("Song or video name...") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { viewModel.executeDirectAutomation(AutomationCommand.YouTubeSearch(ytQuery)) },
                        enabled = ytQuery.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = accents.primaryGlow),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Play")
                    }
                }
            }
        }

        // WhatsApp Draft (ALWAYS user confirmed before opening!)
        item {
            RubyGlassCard(accentBorder = NeonEmerald.copy(alpha = 0.45f)) {
                Text("WhatsApp Message Draft", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Ruby prepares the draft and asks your confirmation before opening WhatsApp.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = waPhone,
                    onValueChange = { waPhone = it },
                    label = { Text("Phone with country code (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = waMessage,
                    onValueChange = { waMessage = it },
                    label = { Text("Message text") },
                    minLines = 2,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.requestSensitiveAction(
                            title = "Confirm WhatsApp Draft",
                            description = "Open WhatsApp with this message draft?\n\n\"$waMessage\"",
                            confirmLabel = "Open Draft",
                            command = AutomationCommand.WhatsAppDraft("", waPhone, waMessage)
                        )
                    },
                    enabled = waMessage.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = NeonEmerald, contentColor = Color.Black),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Review & Draft in WhatsApp")
                }
            }
        }

        // Alarm & Reminder
        item {
            RubyGlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Alarm, contentDescription = null, tint = NeonViolet)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Alarm & Reminders", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = alarmLabel,
                    onValueChange = { alarmLabel = it },
                    label = { Text("Alarm label") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { alarmHour = (alarmHour + 1) % 24 },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(String.format(Locale.getDefault(), "Hr: %02d", alarmHour))
                    }
                    OutlinedButton(
                        onClick = { alarmMinute = (alarmMinute + 15) % 60 },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(String.format(Locale.getDefault(), "Min: %02d", alarmMinute))
                    }
                    Button(
                        onClick = {
                            viewModel.executeDirectAutomation(
                                AutomationCommand.SetAlarm(alarmHour, alarmMinute, alarmLabel)
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Set Alarm")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = reminderTitle,
                        onValueChange = { reminderTitle = it },
                        label = { Text("Reminder") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            viewModel.executeDirectAutomation(
                                AutomationCommand.CreateReminder(reminderTitle, 30)
                            )
                        },
                        enabled = reminderTitle.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Rounded.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("+30m")
                    }
                }
            }
        }

        // Installed Apps Launcher
        item {
            RubyGlassCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.OpenInNew, contentDescription = null, tint = NeonCyan)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Quick App Launcher", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    viewModel.automationExecutor.quickApps.forEach { app ->
                        AppShortcutChip(app.name) {
                            viewModel.executeDirectAutomation(AutomationCommand.OpenApp(app.name))
                        }
                    }
                    AppShortcutChip("Settings", Icons.Rounded.Settings) {
                        viewModel.executeDirectAutomation(AutomationCommand.OpenApp("Settings"))
                    }
                }
            }
        }

        // Accessibility Screen Navigation Deck
        item {
            RubyGlassCard(accentBorder = (if (accessibilityConnected) NeonEmerald else NeonAmber).copy(alpha = 0.55f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, tint = NeonCyan)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Screen Navigation", style = MaterialTheme.typography.titleMedium)
                    }
                    StatusPill(
                        label = if (accessibilityConnected) "ENABLED" else "OFF",
                        dotColor = if (accessibilityConnected) NeonEmerald else NeonAmber
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Uses Android Accessibility Service only when you explicitly permit it for Back, Home, Recents & scrolling.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                if (!accessibilityConnected) {
                    OutlinedButton(
                        onClick = { viewModel.automationExecutor.openAccessibilitySettings() },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Text("Enable in Accessibility Settings")
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NavActionButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back") {
                        viewModel.executeDirectAutomation(AutomationCommand.AccessibilityAction("BACK"))
                    }
                    NavActionButton(Icons.Rounded.Home, "Home") {
                        viewModel.executeDirectAutomation(AutomationCommand.AccessibilityAction("HOME"))
                    }
                    NavActionButton(Icons.Rounded.ViewCarousel, "Recents") {
                        viewModel.executeDirectAutomation(AutomationCommand.AccessibilityAction("RECENTS"))
                    }
                    NavActionButton(Icons.Rounded.ArrowUpward, "Scroll Up") {
                        viewModel.executeDirectAutomation(AutomationCommand.AccessibilityAction("SCROLL_UP"))
                    }
                    NavActionButton(Icons.Rounded.ArrowDownward, "Scroll Down") {
                        viewModel.executeDirectAutomation(AutomationCommand.AccessibilityAction("SCROLL_DOWN"))
                    }
                }
            }
        }
    }
}

@Composable
private fun AppShortcutChip(
    label: String,
    icon: ImageVector? = null,
    onClick: () -> Unit
) {
    val accents = LocalRubyAccents.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accents.surfaceGlass,
        border = BorderStroke(1.dp, accents.cardBorder),
        modifier = Modifier
            .height(48.dp)
            .clickable { onClick() }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun NavActionButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val accents = LocalRubyAccents.current
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, accents.cardBorder),
        modifier = Modifier.height(48.dp)
    ) {
        Icon(icon, contentDescription = null, tint = NeonCyan, modifier = Modifier.size(18.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(label)
    }
}

private fun formatCurrentTime(): String =
    SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date())

private fun formatCurrentDate(): String =
    SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(Date())

@SuppressLint("MissingPermission")
private fun fetchLastCoarseLocation(context: Context, onResult: (Double, Double) -> Unit) {
    try {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc = manager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
            ?: manager.getLastKnownLocation(LocationManager.PASSIVE_PROVIDER)
        if (loc != null) {
            onResult(loc.latitude, loc.longitude)
        }
    } catch (_: Exception) {
    }
}
