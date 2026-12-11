package com.example.security

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.core.ui.SfBrandMark

@Composable
fun FullScreenAppLockOverlay(
    pinManager: PinBiometricManager,
    biometricEnabled: Boolean,
    autoPromptBiometric: Boolean = true,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var hasAutoPrompted by remember { mutableStateOf(false) }

    fun launchBiometric() {
        val activity = context.findFragmentActivity()
        if (activity != null) {
            pinManager.authenticateBiometric(
                activity = activity,
                title = "Unlock SF PDF Tools",
                subtitle = "Verify your fingerprint or face to continue",
                negativeButtonText = "Use PIN",
                onSuccess = onUnlocked,
                onCancel = { errorMsg = null },
                onError = { msg -> errorMsg = msg }
            )
        }
    }

    LaunchedEffect(biometricEnabled, autoPromptBiometric) {
        if (autoPromptBiometric && biometricEnabled && !hasAutoPrompted && pinManager.canUseBiometrics()) {
            hasAutoPrompted = true
            launchBiometric()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            SfBrandMark(sizeDp = 64)
            Spacer(Modifier.height(16.dp))
            Text("SF PDF Tools Locked", style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(6.dp))
            Text(
                "Enter your local security PIN to access your documents.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(22.dp))

            OutlinedTextField(
                value = pinInput,
                onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pinInput = it },
                label = { Text("Security PIN") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true,
                isError = errorMsg != null,
                supportingText = { errorMsg?.let { Text(it) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("applock_pin_input")
            )
            Spacer(Modifier.height(14.dp))
            Button(
                onClick = {
                    if (pinManager.verifyPin(pinInput)) {
                        errorMsg = null
                        onUnlocked()
                    } else {
                        errorMsg = "Incorrect PIN. Please try again."
                        pinInput = ""
                    }
                },
                enabled = pinInput.length >= 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("applock_unlock_btn")
            ) {
                Icon(Icons.Filled.Lock, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Unlock")
            }

            if (biometricEnabled && pinManager.canUseBiometrics()) {
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = { launchBiometric() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("applock_biometric_btn")
                ) {
                    Icon(Icons.Filled.Fingerprint, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Unlock with Biometrics")
                }
            }
        }
    }
}

@Composable
fun PinUnlockDialog(
    pinManager: PinBiometricManager,
    title: String,
    biometricEnabled: Boolean = false,
    onDismiss: () -> Unit,
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    var pinInput by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var hasAutoPrompted by remember { mutableStateOf(false) }

    fun launchBiometric() {
        val activity = context.findFragmentActivity()
        if (activity != null) {
            pinManager.authenticateBiometric(
                activity = activity,
                title = title,
                subtitle = "Verify with fingerprint or face",
                negativeButtonText = "Use PIN",
                onSuccess = onUnlocked,
                onCancel = { errorMsg = null },
                onError = { errorMsg = it }
            )
        }
    }

    LaunchedEffect(biometricEnabled) {
        if (biometricEnabled && !hasAutoPrompted && pinManager.canUseBiometrics()) {
            hasAutoPrompted = true
            launchBiometric()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { if (it.length <= 8 && it.all(Char::isDigit)) pinInput = it },
                    label = { Text("Enter Security PIN") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    isError = errorMsg != null,
                    supportingText = { errorMsg?.let { Text(it) } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("pin_unlock_dialog_input")
                )
                if (biometricEnabled && pinManager.canUseBiometrics()) {
                    OutlinedButton(
                        onClick = { launchBiometric() },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pin_unlock_dialog_biometric_btn")
                    ) {
                        Icon(Icons.Filled.Fingerprint, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Use Biometrics")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = pinInput.length >= 4,
                onClick = {
                    if (pinManager.verifyPin(pinInput)) {
                        onUnlocked()
                    } else {
                        errorMsg = "Incorrect PIN. Please try again."
                        pinInput = ""
                    }
                },
                modifier = Modifier.testTag("pin_unlock_dialog_verify_btn")
            ) { Text("Verify") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
