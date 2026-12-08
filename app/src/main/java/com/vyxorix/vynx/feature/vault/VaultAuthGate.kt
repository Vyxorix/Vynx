/*
 * Vynx — Private Workspace for Android
 * Copyright (C) 2026 Vyxorix (https://github.com/Vyxorix)
 *
 * This program is free software: you can redistribute it
 * and/or modify it under the terms of the GNU General
 * Public License as published by the Free Software
 * Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * https://github.com/Vyxorix/Vynx
 */

package com.vyxorix.vynx.feature.vault

import com.vyxorix.vynx.core.ui.VynxIcons
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.vyxorix.vynx.core.ui.VynxCard
import com.vyxorix.vynx.domain.model.VaultLockState

/**
 * Shared authentication gate protecting both App Lock and Private Vault access.
 */
@Composable
fun VaultAuthGate(
    title: String,
    subtitle: String,
    lockState: VaultLockState,
    authError: String?,
    isBusy: Boolean,
    showBiometricButton: Boolean,
    onSetupCredential: (CharArray, CharArray) -> Unit,
    onUnlockWithPassword: (CharArray) -> Unit,
    onUnlockWithBiometrics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isResumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    var promptedForThisSession by remember(lockState) { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isResumed = true
                Lifecycle.Event.ON_PAUSE -> isResumed = false
                Lifecycle.Event.ON_STOP -> promptedForThisSession = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(isResumed, lockState, showBiometricButton, isBusy) {
        if (isResumed &&
            showBiometricButton &&
            lockState == VaultLockState.LOCKED &&
            !isBusy &&
            !promptedForThisSession
        ) {
            promptedForThisSession = true
            onUnlockWithBiometrics()
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
            modifier = Modifier.size(64.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .padding(16.dp)
                    .size(32.dp)
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(text = title, style = MaterialTheme.typography.headlineMedium)
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(18.dp))

        if (isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Spacer(modifier = Modifier.height(12.dp))
        }

        if (lockState == VaultLockState.UNCONFIGURED) {
            SetupCredentialCard(
                authError = authError,
                isBusy = isBusy,
                onSubmit = onSetupCredential
            )
        } else {
            UnlockCredentialCard(
                authError = authError,
                isBusy = isBusy,
                showBiometricButton = showBiometricButton,
                onUnlockWithPassword = onUnlockWithPassword,
                onUnlockWithBiometrics = onUnlockWithBiometrics
            )
        }
    }
}

@Composable
private fun SetupCredentialCard(
    authError: String?,
    isBusy: Boolean,
    onSubmit: (CharArray, CharArray) -> Unit
) {
    var credential by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var obscure by remember { mutableStateOf(true) }
    var acknowledgedWarning by remember { mutableStateOf(false) }

    VynxCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Set Vault & App Lock Password / PIN",
                style = MaterialTheme.typography.titleMedium
            )

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Icon(
                        imageVector = VynxIcons.WarningAmber,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Recovery limitation: Vynx works offline with zero cloud accounts. If you forget your password/PIN without an exported encrypted backup, Vault data cannot be recovered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            OutlinedTextField(
                value = credential,
                onValueChange = { credential = it },
                label = { Text("Password or PIN (min 4 chars)") },
                singleLine = true,
                visualTransformation = if (obscure) PasswordVisualTransformation() else VisualTransformation.None,
                trailingIcon = {
                    IconButton(onClick = { obscure = !obscure }) {
                        Icon(
                            imageVector = if (obscure) VynxIcons.Visibility else VynxIcons.VisibilityOff,
                            contentDescription = "Toggle password visibility"
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Next
                ),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = confirm,
                onValueChange = { confirm = it },
                label = { Text("Confirm password or PIN") },
                singleLine = true,
                visualTransformation = if (obscure) PasswordVisualTransformation() else VisualTransformation.None,
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = acknowledgedWarning,
                    onCheckedChange = { acknowledgedWarning = it }
                )
                Text(
                    text = "I understand there is no password reset or recovery.",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            if (authError != null) {
                Text(
                    text = authError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    val c1 = credential.toCharArray()
                    val c2 = confirm.toCharArray()
                    credential = ""
                    confirm = ""
                    onSubmit(c1, c2)
                },
                enabled = !isBusy && credential.length >= 4 && confirm.isNotEmpty() && acknowledgedWarning,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Create Encrypted Vault")
            }
        }
    }
}

@Composable
private fun UnlockCredentialCard(
    authError: String?,
    isBusy: Boolean,
    showBiometricButton: Boolean,
    onUnlockWithPassword: (CharArray) -> Unit,
    onUnlockWithBiometrics: () -> Unit
) {
    var credential by remember { mutableStateOf("") }
    var obscure by remember { mutableStateOf(true) }

    val submitUnlock: () -> Unit = {
        if (credential.isNotEmpty() && !isBusy) {
            val chars = credential.toCharArray()
            credential = ""
            onUnlockWithPassword(chars)
        }
    }

    VynxCard {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedTextField(
                value = credential,
                onValueChange = { credential = it },
                label = { Text("Password or PIN") },
                singleLine = true,
                visualTransformation = if (obscure) PasswordVisualTransformation() else VisualTransformation.None,
                trailingIcon = {
                    IconButton(onClick = { obscure = !obscure }) {
                        Icon(
                            imageVector = if (obscure) VynxIcons.Visibility else VynxIcons.VisibilityOff,
                            contentDescription = "Toggle password visibility"
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                keyboardActions = KeyboardActions(onDone = { submitUnlock() }),
                modifier = Modifier.fillMaxWidth()
            )

            if (authError != null) {
                Text(
                    text = authError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = submitUnlock,
                enabled = !isBusy && credential.isNotEmpty(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Unlock")
            }

            if (showBiometricButton) {
                OutlinedButton(
                    onClick = onUnlockWithBiometrics,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = VynxIcons.Fingerprint,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Unlock with Biometrics")
                }
            }
        }
    }
}
