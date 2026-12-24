package com.strata.remote.ui

import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.activity.compose.LocalActivity
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/**
 * Gate in front of the chat when the server session uses an API key. The key
 * itself stays encrypted in the Keystore (ServerConfigStore); this adds a
 * possession check before the session opens: biometrics, or the device PIN as
 * fallback. Once unlocked the session stays open until "Disconnetti".
 */
@Composable
fun BiometricGate(
    onUnlocked: () -> Unit,
    onCancel: () -> Unit,
) {
    // LocalActivity, not LocalContext-as-Activity (lint: ContextCastToActivity).
    val activity = LocalActivity.current as? FragmentActivity

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            "Questa sessione usa una API key.",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            "Conferma la tua identità per aprire la chat.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(
            onClick = {
                val act = activity ?: return@Button
                val prompt = BiometricPrompt(
                    act,
                    ContextCompat.getMainExecutor(act),
                    object : BiometricPrompt.AuthenticationCallback() {
                        override fun onAuthenticationSucceeded(
                            result: BiometricPrompt.AuthenticationResult,
                        ) {
                            onUnlocked()
                        }

                        override fun onAuthenticationError(code: Int, errString: CharSequence) {
                            // Dismissed, or nothing to authenticate with: back to connect.
                            onCancel()
                        }
                    },
                )
                prompt.authenticate(
                    BiometricPrompt.PromptInfo.Builder()
                        .setTitle("Strata Remote")
                        .setSubtitle("Sblocca per aprire la chat")
                        .setAllowedAuthenticators(
                            BiometricManager.Authenticators.BIOMETRIC_STRONG or
                                BiometricManager.Authenticators.DEVICE_CREDENTIAL
                        )
                        // No setNegativeButtonText: Android forbids it when
                        // DEVICE_CREDENTIAL is allowed (the system sheet has its
                        // own dismiss/cancel path).
                        .build()
                )
            },
            modifier = Modifier.padding(top = 16.dp),
        ) { Text("Sblocca") }
    }
}