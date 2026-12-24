package com.strata.remote

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.strata.remote.data.ConversationStore
import com.strata.remote.data.FolderGateway
import com.strata.remote.data.ServerConfig
import com.strata.remote.data.ServerConfigStore
import com.strata.remote.data.StrataClient
import com.strata.remote.ui.BiometricGate
import com.strata.remote.ui.ChatScreen
import com.strata.remote.ui.ChatViewModel
import com.strata.remote.ui.ConnectScreen
import com.strata.remote.ui.StrataRemoteTheme
import com.strata.remote.ui.ThemePreference

// FragmentActivity, not plain ComponentActivity: BiometricPrompt requires it
// (BiometricGate casts the context to FragmentActivity).
class MainActivity : FragmentActivity() {

    // Android 13+ hides the keep-alive notification without this; the service
    // still runs without it. Asked once, on start.
    private val requestNotifications =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            requestNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        // Load the saved light/dark preference before the first frame.
        ThemePreference.init(applicationContext)
        // Restore the linked folder (if any) so the folder tools work right away.
        FolderGateway.configure(applicationContext)
        setContent {
            StrataRemoteTheme {
                Surface {
                    AppRoot()
                }
            }
        }
    }
}

@androidx.compose.runtime.Composable
private fun AppRoot() {
    val context = LocalContext.current
    val store = remember { ServerConfigStore(context) }
    val conversationStore = remember { ConversationStore(context) }

    // null = on the connect screen; set = in the chat with this server + model.
    var session by remember { mutableStateOf<Session?>(null) }

    // Sessions that use an API key ask for biometrics (or device PIN) first.
    // Keyed on the session: a new connection or a disconnect re-arms the gate.
    var unlocked by remember(session) { mutableStateOf(false) }

    when (val current = session) {
        null -> ConnectScreen(
            store = store,
            onConnected = { config, modelId ->
                session = Session(config, modelId)
            },
        )

        else -> {
            if (current.config.apiKey != null && !unlocked) {
                BiometricGate(
                    onUnlocked = { unlocked = true },
                    onCancel = { session = null },
                )
            } else {
                val client = remember(current) { StrataClient(current.config) }
                val chatViewModel: ChatViewModel = viewModel(
                    key = "chat",
                    factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T =
                            ChatViewModel(
                                client = client,
                                modelId = current.modelId,
                                store = conversationStore,
                                // One conversation per model: reopening the same model
                                // reopens its last chat.
                                conversationId = "chat-${current.modelId}",
                            ) as T
                    },
                )
                ChatScreen(
                    modelId = current.modelId,
                    serverLabel = current.config.displayUrl,
                    viewModel = chatViewModel,
                    onDisconnect = { session = null },
                )
            }
        }
    }
}

private data class Session(
    val config: ServerConfig,
    val modelId: String,
)