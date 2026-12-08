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

package com.vyxorix.vynx

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.content.IntentCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vyxorix.vynx.core.designsystem.VynxAmber
import com.vyxorix.vynx.core.designsystem.VynxTheme
import com.vyxorix.vynx.core.designsystem.DarkBackground
import com.vyxorix.vynx.domain.model.VynxQuickAction
import com.vyxorix.vynx.domain.model.SharedFilePayload
import com.vyxorix.vynx.domain.model.SharedIntakePayload
import com.vyxorix.vynx.domain.model.ThemeMode
import com.vyxorix.vynx.domain.model.UserPreferences
import com.vyxorix.vynx.domain.model.VaultLockState
import com.vyxorix.vynx.platform.integration.VynxIntents
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

data class WidgetItemOpenRequest(
    val itemId: String,
    val contentTypeName: String,
    val collectionId: String?
)

/**
 * Single-activity host for Vynx, managing Share Sheet intake, shortcuts/widgets quick actions,
 * lifecycle auto-lock, inactivity locking, and `FLAG_SECURE` screen protection.
 */
class MainActivity : FragmentActivity() {

    private val pendingSharedIntake = MutableStateFlow<SharedIntakePayload?>(null)
    private val pendingQuickAction = MutableStateFlow<VynxQuickAction?>(null)
    private val pendingOpenItem = MutableStateFlow<WidgetItemOpenRequest?>(null)
    @Volatile
    private var keepSplashOnScreen: Boolean = true

    override fun onCreate(savedInstanceState: Bundle?) {
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        splashScreen.setKeepOnScreenCondition { keepSplashOnScreen }
        enableEdgeToEdge()

        if (savedInstanceState == null) {
            dispatchIncomingIntent(intent)
        }

        val app = application as VynxApplication

        setContent {
            var container by remember { mutableStateOf(app.appContainerOrNull) }
            var initialPreferences by remember { mutableStateOf<UserPreferences?>(null) }
            val preferencesReady = container != null && initialPreferences != null

            LaunchedEffect(app) {
                val resolved = app.containerDeferred.await()
                container = resolved
                val loadedPrefs = resolved.userPreferencesRepository.userPreferences.first()
                initialPreferences = loadedPrefs
                keepSplashOnScreen = false
            }

            val activeContainer = container
            val seedPreferences = initialPreferences
            if (!preferencesReady || activeContainer == null || seedPreferences == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(DarkBackground),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Vynx",
                        color = VynxAmber,
                        fontSize = 28.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 4.sp
                    )
                }
                return@setContent
            }

            val preferences by activeContainer.userPreferencesRepository.userPreferences
                .collectAsStateWithLifecycle(initialValue = seedPreferences)
            val lockState by activeContainer.vaultSessionManager.lockState
                .collectAsStateWithLifecycle()
            val sharedPayload by pendingSharedIntake.collectAsStateWithLifecycle()
            val quickAction by pendingQuickAction.collectAsStateWithLifecycle()
            val openItemRequest by pendingOpenItem.collectAsStateWithLifecycle()
            var secureWindowRequired by remember { mutableStateOf(false) }

            LaunchedEffect(secureWindowRequired) {
                if (secureWindowRequired) {
                    window.setFlags(
                        WindowManager.LayoutParams.FLAG_SECURE,
                        WindowManager.LayoutParams.FLAG_SECURE
                    )
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            DisposableEffect(preferences.autoLockOnBackground, preferences.inactivityLockTimeoutSeconds) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> {
                            activeContainer.vaultSessionManager.checkInactivityTimeout(
                                preferences.inactivityLockTimeoutSeconds
                            )
                        }
                        Lifecycle.Event.ON_STOP -> {
                            com.vyxorix.vynx.platform.widget.VynxWidgetUpdater.refresh(this@MainActivity)
                            if (!isChangingConfigurations) {
                                activeContainer.vaultSessionManager.onAppBackgrounded(
                                    preferences.autoLockOnBackground
                                )
                            }
                        }
                        else -> Unit
                    }
                }
                lifecycle.addObserver(observer)
                onDispose { lifecycle.removeObserver(observer) }
            }

            LaunchedEffect(lockState, preferences.inactivityLockTimeoutSeconds) {
                if (lockState == VaultLockState.UNLOCKED && preferences.inactivityLockTimeoutSeconds > 0) {
                    while (true) {
                        delay(5_000L)
                        activeContainer.vaultSessionManager.checkInactivityTimeout(
                            preferences.inactivityLockTimeoutSeconds
                        )
                    }
                }
            }

            val useDarkBars = when (preferences.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            LaunchedEffect(useDarkBars) {
                if (useDarkBars) {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
                        navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    )
                } else {
                    enableEdgeToEdge(
                        statusBarStyle = SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        ),
                        navigationBarStyle = SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    )
                }
            }

            VynxTheme(themeMode = preferences.themeMode) {
                VynxApp(
                    container = activeContainer,
                    pendingSharedIntake = sharedPayload,
                    onSharedIntakeConsumed = { pendingSharedIntake.value = null },
                    pendingQuickAction = quickAction,
                    onQuickActionConsumed = { pendingQuickAction.value = null },
                    pendingOpenItem = openItemRequest,
                    onOpenItemConsumed = { pendingOpenItem.value = null },
                    onSecureWindowRequiredChanged = { required -> secureWindowRequired = required }
                )
            }
        }
    }

    override fun onUserInteraction() {
        super.onUserInteraction()
        val container = (application as? VynxApplication)?.appContainerOrNull
        container?.vaultSessionManager?.recordUserActivity()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchIncomingIntent(intent)
    }

    private fun dispatchIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            VynxIntents.ACTION_QUICK_CAPTURE -> pendingQuickAction.value = VynxQuickAction.QUICK_CAPTURE
            VynxIntents.ACTION_NEW_NOTE -> pendingQuickAction.value = VynxQuickAction.NEW_NOTE
            VynxIntents.ACTION_OPEN_SEARCH -> pendingQuickAction.value = VynxQuickAction.OPEN_SEARCH
            VynxIntents.ACTION_OPEN_TOOLS -> pendingQuickAction.value = VynxQuickAction.OPEN_TOOLS
            VynxIntents.ACTION_OPEN_BACKUP -> pendingQuickAction.value = VynxQuickAction.OPEN_BACKUP
            VynxIntents.ACTION_OPEN_ITEM -> {
                val itemId = intent.getStringExtra(VynxIntents.EXTRA_ITEM_ID) ?: return
                val typeName = intent.getStringExtra(VynxIntents.EXTRA_CONTENT_TYPE) ?: "NOTE"
                val colId = intent.getStringExtra(VynxIntents.EXTRA_COLLECTION_ID)
                pendingOpenItem.value = WidgetItemOpenRequest(
                    itemId = itemId,
                    contentTypeName = typeName,
                    collectionId = colId
                )
            }
            Intent.ACTION_SEND, Intent.ACTION_SEND_MULTIPLE -> {
                extractSharedIntake(intent)?.let { payload ->
                    pendingSharedIntake.value = payload
                }
            }
        }
    }

    private fun extractSharedIntake(intent: Intent): SharedIntakePayload? {
        val textParts = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(intent.getStringExtra(Intent.EXTRA_TEXT))
            Intent.ACTION_SEND_MULTIPLE -> intent.getStringArrayListExtra(Intent.EXTRA_TEXT).orEmpty()
            else -> emptyList()
        }.map { it.trim() }.filter { it.isNotEmpty() }

        val text = textParts.joinToString("\n\n").takeIf { it.isNotBlank() }
        val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() }

        val streamUris: List<Uri> = when (intent.action) {
            Intent.ACTION_SEND -> listOfNotNull(
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            )
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(
                intent,
                Intent.EXTRA_STREAM,
                Uri::class.java
            ).orEmpty()
            else -> emptyList()
        }

        val acceptedFiles = mutableListOf<SharedFilePayload>()
        var rejectedVideos = 0
        for (uri in streamUris) {
            val mimeType = contentResolver.getType(uri) ?: intent.type ?: "application/octet-stream"
            if (mimeType.lowercase().startsWith("video/")) {
                rejectedVideos++
                continue
            }
            val fileName = resolveDisplayName(uri) ?: "shared_file"
            acceptedFiles += SharedFilePayload(
                uriString = uri.toString(),
                fileName = fileName,
                mimeType = mimeType
            )
        }

        if (text == null && acceptedFiles.isEmpty() && rejectedVideos == 0) {
            return null
        }

        return SharedIntakePayload(
            text = text,
            title = subject,
            files = acceptedFiles,
            rejectedVideoCount = rejectedVideos
        )
    }

    private fun resolveDisplayName(uri: Uri): String? {
        runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    return c.getString(0)?.takeIf { it.isNotBlank() }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
