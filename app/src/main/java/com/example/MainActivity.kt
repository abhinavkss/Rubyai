package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.core.SecurePreferences
import com.example.core.configureAppCheck
import com.example.data.RubyAiService
import com.example.data.RubyRepository
import com.example.data.WeatherService
import com.example.ui.auth.AuthScreen
import com.example.ui.components.RubyBackgroundCanvas
import com.example.ui.components.RubyBottomNavBar
import com.example.ui.components.RubyNavRail
import com.example.ui.components.RubyTab
import com.example.ui.screens.AssistantScreen
import com.example.ui.screens.AutomationScreen
import com.example.ui.screens.CodingStudioScreen
import com.example.ui.screens.MemoryHistoryScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.RubyAITheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent BEFORE UI or ViewModels.
        configureAppCheck(this, intent)

        // STEP 2: Enable edge-to-edge layout
        enableEdgeToEdge()

        setContent {
            RubyAppRoot()
        }
    }
}

@Composable
private fun RubyAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        RubyAITheme {
            AuthScreen(
                onAuthSuccess = { currentUser = Firebase.auth.currentUser }
            )
        }
    } else {
        key(user.uid) {
            RubyAuthenticatedShell(
                currentUserId = user.uid,
                onSignedOut = { currentUser = null }
            )
        }
    }
}

@Composable
private fun RubyAuthenticatedShell(
    currentUserId: String,
    onSignedOut: () -> Unit
) {
    val viewModel: MainViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                MainViewModel(
                    context = app,
                    currentUserId = currentUserId,
                    repository = RubyRepository(db),
                    aiService = RubyAiService(),
                    securePreferences = SecurePreferences(app),
                    weatherService = WeatherService()
                )
            }
        }
    )

    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val statusBanner by viewModel.statusBanner.collectAsStateWithLifecycle()
    var currentTab by remember { mutableStateOf(RubyTab.ASSISTANT) }

    LaunchedEffect(statusBanner) {
        if (!statusBanner.isNullOrBlank()) {
            delay(3800L)
            viewModel.clearStatusBanner()
        }
    }

    RubyAITheme(assistantTheme = settings.theme) {
        RubyBackgroundCanvas(modifier = Modifier.fillMaxSize()) {
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavRail = maxWidth >= 600.dp

                if (useNavRail) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .safeDrawingPadding()
                    ) {
                        RubyNavRail(
                            currentTab = currentTab,
                            onSelectTab = { currentTab = it }
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            StatusToastBanner(
                                message = statusBanner,
                                onDismiss = { viewModel.clearStatusBanner() }
                            )
                            TabContent(
                                currentTab = currentTab,
                                viewModel = viewModel,
                                onNavigateTab = { currentTab = it },
                                onSignedOut = onSignedOut,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                } else {
                    Scaffold(
                        containerColor = Color.Transparent,
                        bottomBar = {
                            RubyBottomNavBar(
                                currentTab = currentTab,
                                onSelectTab = { currentTab = it }
                            )
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .statusBarsPadding()
                                .padding(bottom = innerPadding.calculateBottomPadding())
                        ) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                StatusToastBanner(
                                    message = statusBanner,
                                    onDismiss = { viewModel.clearStatusBanner() }
                                )
                                TabContent(
                                    currentTab = currentTab,
                                    viewModel = viewModel,
                                    onNavigateTab = { currentTab = it },
                                    onSignedOut = onSignedOut,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabContent(
    currentTab: RubyTab,
    viewModel: MainViewModel,
    onNavigateTab: (RubyTab) -> Unit,
    onSignedOut: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (currentTab) {
        RubyTab.ASSISTANT -> AssistantScreen(
            viewModel = viewModel,
            onOpenCodeTab = { onNavigateTab(RubyTab.CODE) },
            modifier = modifier
        )
        RubyTab.CODE -> CodingStudioScreen(
            viewModel = viewModel,
            modifier = modifier
        )
        RubyTab.MEMORY -> MemoryHistoryScreen(
            viewModel = viewModel,
            onResumeConversation = { convId ->
                viewModel.openConversation(convId)
                onNavigateTab(RubyTab.ASSISTANT)
            },
            modifier = modifier
        )
        RubyTab.AUTOMATION -> AutomationScreen(
            viewModel = viewModel,
            modifier = modifier
        )
        RubyTab.SETTINGS -> SettingsScreen(
            viewModel = viewModel,
            onSignedOut = onSignedOut,
            modifier = modifier
        )
    }
}

@Composable
private fun StatusToastBanner(
    message: String?,
    onDismiss: () -> Unit
) {
    AnimatedVisibility(visible = !message.isNullOrBlank()) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = NeonCyan.copy(alpha = 0.16f),
            border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = message.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = "Dismiss", tint = NeonCyan)
                }
            }
        }
    }
}
