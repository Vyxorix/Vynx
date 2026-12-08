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

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import android.net.Uri
import com.vyxorix.vynx.core.common.DefaultDispatcherProvider
import com.vyxorix.vynx.core.common.DispatcherProvider
import com.vyxorix.vynx.core.common.SystemTimeProvider
import com.vyxorix.vynx.core.common.TimeProvider
import com.vyxorix.vynx.core.navigation.VynxRoute
import com.vyxorix.vynx.core.navigation.TopLevelDestination
import com.vyxorix.vynx.core.security.VaultSessionManager
import com.vyxorix.vynx.core.ui.VynxBottomNavigationBar
import com.vyxorix.vynx.domain.model.CaptureSource
import com.vyxorix.vynx.domain.model.VynxQuickAction
import com.vyxorix.vynx.domain.model.ContentType
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.domain.model.SharedIntakePayload
import com.vyxorix.vynx.domain.model.SharedTextPayload
import com.vyxorix.vynx.domain.model.UserPreferences
import com.vyxorix.vynx.domain.model.VaultEntryLocation
import com.vyxorix.vynx.domain.model.VaultGestureShortcut
import com.vyxorix.vynx.domain.model.VaultLockState
import com.vyxorix.vynx.domain.repository.AutomationRepository
import com.vyxorix.vynx.domain.repository.BackupRepository
import com.vyxorix.vynx.domain.repository.ClipboardRepository
import com.vyxorix.vynx.domain.repository.SearchRepository
import com.vyxorix.vynx.domain.repository.StorageManagementRepository
import com.vyxorix.vynx.domain.repository.UserPreferencesRepository
import com.vyxorix.vynx.domain.repository.VaultRepository
import com.vyxorix.vynx.domain.repository.WorkspaceAttachmentRepository
import com.vyxorix.vynx.domain.repository.WorkspaceOrganizationRepository
import com.vyxorix.vynx.domain.repository.WorkspaceRepository
import com.vyxorix.vynx.feature.backup.BackupViewModel
import com.vyxorix.vynx.feature.clipboard.ClipboardScreen
import com.vyxorix.vynx.feature.clipboard.ClipboardViewModel
import com.vyxorix.vynx.feature.clipboard.ShareDestination
import com.vyxorix.vynx.feature.clipboard.ShareIntakeSheet
import com.vyxorix.vynx.platform.widget.VynxWidgetUpdater
import com.vyxorix.vynx.feature.collections.CollectionsScreen
import com.vyxorix.vynx.feature.collections.CollectionsViewModel
import com.vyxorix.vynx.feature.home.HomeScreen
import com.vyxorix.vynx.feature.home.HomeViewModel
import com.vyxorix.vynx.feature.notes.NoteEditorScreen
import com.vyxorix.vynx.feature.notes.NoteEditorViewModel
import com.vyxorix.vynx.feature.search.SearchScreen
import com.vyxorix.vynx.feature.search.SearchViewModel
import com.vyxorix.vynx.feature.settings.SettingsScreen
import com.vyxorix.vynx.feature.settings.SettingsViewModel
import com.vyxorix.vynx.feature.tools.AutomationViewModel
import com.vyxorix.vynx.feature.tools.ToolsScreen
import com.vyxorix.vynx.feature.tools.ToolsViewModel
import com.vyxorix.vynx.feature.vault.VaultAuthGate
import com.vyxorix.vynx.feature.vault.VaultScreen
import com.vyxorix.vynx.feature.vault.VaultViewModel
import com.vyxorix.vynx.platform.clipboard.AndroidClipboardHelper
import com.vyxorix.vynx.platform.security.BiometricPromptHelper
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun VynxApp(
    container: AppContainer,
    pendingSharedText: SharedTextPayload? = null,
    onSharedTextConsumed: () -> Unit = {},
    pendingSharedIntake: SharedIntakePayload? = null,
    onSharedIntakeConsumed: () -> Unit = {},
    pendingQuickAction: VynxQuickAction? = null,
    onQuickActionConsumed: () -> Unit = {},
    pendingOpenItem: WidgetItemOpenRequest? = null,
    onOpenItemConsumed: () -> Unit = {},
    onSecureWindowRequiredChanged: (Boolean) -> Unit = {},
    navController: NavHostController = rememberNavController()
) {
    VynxAppContent(
        workspaceRepositoryProvider = { container.workspaceRepository },
        clipboardRepositoryProvider = { container.clipboardRepository },
        organizationRepositoryProvider = { container.organizationRepository },
        searchRepositoryProvider = { container.searchRepository },
        automationRepositoryProvider = { container.automationRepository },
        vaultSessionManager = container.vaultSessionManager,
        vaultRepositoryProvider = { container.vaultRepository },
        preferencesRepository = container.userPreferencesRepository,
        workspaceAttachmentRepositoryProvider = { container.workspaceAttachmentRepository },
        backupRepositoryProvider = { container.backupRepository },
        storageManagementRepositoryProvider = { container.storageManagementRepository },
        timeProviderProvider = { container.timeProvider },
        dispatchersProvider = { container.dispatchers },
        pendingSharedText = pendingSharedText,
        onSharedTextConsumed = onSharedTextConsumed,
        pendingSharedIntake = pendingSharedIntake,
        onSharedIntakeConsumed = onSharedIntakeConsumed,
        pendingQuickAction = pendingQuickAction,
        onQuickActionConsumed = onQuickActionConsumed,
        pendingOpenItem = pendingOpenItem,
        onOpenItemConsumed = onOpenItemConsumed,
        onSecureWindowRequiredChanged = onSecureWindowRequiredChanged,
        navController = navController
    )
}

@Composable
fun VynxApp(
    workspaceRepository: WorkspaceRepository,
    clipboardRepository: ClipboardRepository,
    organizationRepository: WorkspaceOrganizationRepository,
    searchRepository: SearchRepository,
    automationRepository: AutomationRepository,
    vaultSessionManager: VaultSessionManager,
    vaultRepository: VaultRepository,
    preferencesRepository: UserPreferencesRepository,
    workspaceAttachmentRepository: WorkspaceAttachmentRepository? = null,
    backupRepository: BackupRepository? = null,
    storageManagementRepository: StorageManagementRepository? = null,
    timeProvider: TimeProvider = SystemTimeProvider(),
    dispatchers: DispatcherProvider = DefaultDispatcherProvider(),
    pendingSharedText: SharedTextPayload? = null,
    onSharedTextConsumed: () -> Unit = {},
    pendingSharedIntake: SharedIntakePayload? = null,
    onSharedIntakeConsumed: () -> Unit = {},
    pendingQuickAction: VynxQuickAction? = null,
    onQuickActionConsumed: () -> Unit = {},
    pendingOpenItem: WidgetItemOpenRequest? = null,
    onOpenItemConsumed: () -> Unit = {},
    onSecureWindowRequiredChanged: (Boolean) -> Unit = {},
    navController: NavHostController = rememberNavController()
) {
    VynxAppContent(
        workspaceRepositoryProvider = { workspaceRepository },
        clipboardRepositoryProvider = { clipboardRepository },
        organizationRepositoryProvider = { organizationRepository },
        searchRepositoryProvider = { searchRepository },
        automationRepositoryProvider = { automationRepository },
        vaultSessionManager = vaultSessionManager,
        vaultRepositoryProvider = { vaultRepository },
        preferencesRepository = preferencesRepository,
        workspaceAttachmentRepositoryProvider = { workspaceAttachmentRepository },
        backupRepositoryProvider = { backupRepository },
        storageManagementRepositoryProvider = { storageManagementRepository },
        timeProviderProvider = { timeProvider },
        dispatchersProvider = { dispatchers },
        pendingSharedText = pendingSharedText,
        onSharedTextConsumed = onSharedTextConsumed,
        pendingSharedIntake = pendingSharedIntake,
        onSharedIntakeConsumed = onSharedIntakeConsumed,
        pendingQuickAction = pendingQuickAction,
        onQuickActionConsumed = onQuickActionConsumed,
        pendingOpenItem = pendingOpenItem,
        onOpenItemConsumed = onOpenItemConsumed,
        onSecureWindowRequiredChanged = onSecureWindowRequiredChanged,
        navController = navController
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun VynxAppContent(
    workspaceRepositoryProvider: () -> WorkspaceRepository,
    clipboardRepositoryProvider: () -> ClipboardRepository,
    organizationRepositoryProvider: () -> WorkspaceOrganizationRepository,
    searchRepositoryProvider: () -> SearchRepository,
    automationRepositoryProvider: () -> AutomationRepository,
    vaultSessionManager: VaultSessionManager,
    vaultRepositoryProvider: () -> VaultRepository,
    preferencesRepository: UserPreferencesRepository,
    workspaceAttachmentRepositoryProvider: () -> WorkspaceAttachmentRepository?,
    backupRepositoryProvider: () -> BackupRepository?,
    storageManagementRepositoryProvider: () -> StorageManagementRepository?,
    timeProviderProvider: () -> TimeProvider,
    dispatchersProvider: () -> DispatcherProvider,
    pendingSharedText: SharedTextPayload?,
    onSharedTextConsumed: () -> Unit,
    pendingSharedIntake: SharedIntakePayload?,
    onSharedIntakeConsumed: () -> Unit,
    pendingQuickAction: VynxQuickAction?,
    onQuickActionConsumed: () -> Unit,
    pendingOpenItem: WidgetItemOpenRequest?,
    onOpenItemConsumed: () -> Unit,
    onSecureWindowRequiredChanged: (Boolean) -> Unit,
    navController: NavHostController
) {
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val hostViewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)
    val scope = rememberCoroutineScope()

    val preferences by preferencesRepository.userPreferences
        .collectAsStateWithLifecycle(initialValue = UserPreferences())
    val vaultLockState by vaultSessionManager.lockState
        .collectAsStateWithLifecycle()

    val resolveVaultViewModel: @Composable () -> VaultViewModel = {
        viewModel(
            viewModelStoreOwner = hostViewModelStoreOwner,
            factory = VaultViewModel.Factory(
                sessionManager = vaultSessionManager,
                vaultRepository = vaultRepositoryProvider(),
                organizationRepository = organizationRepositoryProvider(),
                preferencesRepository = preferencesRepository,
                dispatchers = dispatchersProvider()
            )
        )
    }

    val snackbarHostState = remember { SnackbarHostState() }
    var openManualCaptureOnClipboard by remember { mutableStateOf(false) }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    val isSettingsRoute = currentDestination?.hasRoute(VynxRoute.Settings::class) == true
    val isVaultRoute = currentDestination?.hasRoute(VynxRoute.Vault::class) == true
    val isNoteEditorRoute = currentDestination?.hasRoute(VynxRoute.NoteEditor::class) == true

    val appLockedByGate = preferences.appLockEnabled && vaultLockState != VaultLockState.UNLOCKED
    LaunchedEffect(appLockedByGate, isVaultRoute, preferences.secureScreenInVault) {
        onSecureWindowRequiredChanged(appLockedByGate || (isVaultRoute && preferences.secureScreenInVault))
    }

    if (appLockedByGate) {
        val vaultViewModel = resolveVaultViewModel()
        val vaultState by vaultViewModel.uiState.collectAsStateWithLifecycle()
        var biometricGateError by remember { mutableStateOf<String?>(null) }
        val biometricReady = activity != null &&
            preferences.biometricUnlockEnabled &&
            vaultState.hasBiometricKeyWrapped &&
            BiometricPromptHelper.isStrongBiometricAvailable(context)

        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            VaultAuthGate(
                title = "Vynx Locked",
                subtitle = "Authenticate to unlock Vynx and access your workspace.",
                lockState = vaultState.lockState,
                authError = vaultState.authError ?: biometricGateError,
                isBusy = vaultState.isBusy,
                showBiometricButton = biometricReady,
                onSetupCredential = { c1, c2 ->
                    vaultViewModel.setupCredential(c1, c2, forVaultDoor = false)
                },
                onUnlockWithPassword = { chars ->
                    biometricGateError = null
                    vaultViewModel.unlockWithPassword(chars, forVaultDoor = false)
                },
                onUnlockWithBiometrics = {
                    biometricGateError = null
                    val cipher = vaultViewModel.prepareBiometricUnlockCipher()
                    if (activity != null && cipher != null) {
                        BiometricPromptHelper.authenticateWithCipher(
                            activity = activity,
                            title = "Unlock Vynx",
                            subtitle = "Verify biometrics to unlock",
                            cipher = cipher,
                            onSuccess = { unlockedCipher ->
                                vaultViewModel.completeBiometricUnlock(unlockedCipher, forVaultDoor = false)
                            },
                            onFailure = { msg -> biometricGateError = msg }
                        )
                    } else {
                        biometricGateError = "Biometric unlock unavailable. Use your password or PIN."
                    }
                }
            )
        }
        return
    }

    val activeTopLevel = TopLevelDestination.entries.firstOrNull { destination ->
        currentDestination?.hasRoute(destination.route::class) == true
    } ?: TopLevelDestination.HOME

    val navigateToTopLevel: (VynxRoute) -> Unit = remember(navController) {
        { route ->
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val openSettings: () -> Unit = remember(navController) {
        {
            navController.navigate(VynxRoute.Settings) {
                launchSingleTop = true
            }
        }
    }

    val openVault: () -> Unit = remember(navController) {
        {
            navController.navigate(VynxRoute.Vault) {
                launchSingleTop = true
            }
        }
    }

    val openNoteEditor: (String?, ContentType, String?) -> Unit = remember(navController) {
        { itemId, contentType, collectionId ->
            navController.navigate(
                VynxRoute.NoteEditor(
                    itemId = itemId,
                    initialContentType = contentType.name,
                    initialCollectionId = collectionId
                )
            ) {
                launchSingleTop = true
            }
        }
    }

    val showAppSnackbar: suspend (String, String?, (() -> Unit)?) -> Unit = remember(snackbarHostState) {
        { message, actionLabel, onAction ->
            val result = snackbarHostState.showSnackbar(
                message = message,
                actionLabel = actionLabel,
                duration = SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                onAction?.invoke()
            }
        }
    }

    LaunchedEffect(pendingSharedText) {
        if (pendingSharedText != null) {
            navigateToTopLevel(VynxRoute.Clipboard)
        }
    }

    LaunchedEffect(pendingQuickAction) {
        val action = pendingQuickAction ?: return@LaunchedEffect
        when (action) {
            VynxQuickAction.QUICK_CAPTURE -> {
                openManualCaptureOnClipboard = true
                navigateToTopLevel(VynxRoute.Clipboard)
            }
            VynxQuickAction.NEW_NOTE -> openNoteEditor(null, ContentType.NOTE, null)
            VynxQuickAction.OPEN_SEARCH -> navigateToTopLevel(VynxRoute.Search)
            VynxQuickAction.OPEN_TOOLS -> navigateToTopLevel(VynxRoute.Tools)
            VynxQuickAction.OPEN_BACKUP -> openSettings()
        }
        onQuickActionConsumed()
    }

    LaunchedEffect(pendingOpenItem) {
        val req = pendingOpenItem ?: return@LaunchedEffect
        val contentType = runCatching { ContentType.valueOf(req.contentTypeName) }
            .getOrDefault(ContentType.NOTE)
        if (contentType == ContentType.CLIPBOARD) {
            navigateToTopLevel(VynxRoute.Clipboard)
        } else {
            openNoteEditor(req.itemId, contentType, req.collectionId)
        }
        onOpenItemConsumed()
    }

    var waitingForVaultUnlock by remember(pendingSharedIntake) { mutableStateOf(false) }

    LaunchedEffect(vaultLockState, waitingForVaultUnlock) {
        if (waitingForVaultUnlock && vaultLockState == VaultLockState.UNLOCKED) {
            waitingForVaultUnlock = false
        }
    }

    if (pendingSharedIntake != null && !waitingForVaultUnlock) {
        val orgRepo = remember { organizationRepositoryProvider() }
        val collectionsForShare by remember(orgRepo) {
            orgRepo.observeCollectionSummaries()
        }.collectAsStateWithLifecycle(initialValue = emptyList())
        ShareIntakeSheet(
            payload = pendingSharedIntake,
            collections = collectionsForShare.map { it.collection },
            vaultUnlocked = vaultLockState == VaultLockState.UNLOCKED,
            onSave = { destination, title, text, collectionId, saveAsUrl ->
                if (destination == ShareDestination.PRIVATE_VAULT &&
                    vaultLockState != VaultLockState.UNLOCKED
                ) {
                    waitingForVaultUnlock = true
                    openVault()
                    scope.launch {
                        snackbarHostState.showSnackbar("Unlock Private Vault to finish saving")
                    }
                    return@ShareIntakeSheet
                }
                scope.launch {
                    runCatching {
                        when (destination) {
                            ShareDestination.CLIPBOARD -> {
                                clipboardRepositoryProvider().captureText(
                                    text = text,
                                    title = title.ifBlank { null },
                                    source = CaptureSource.SHARE_SHEET,
                                    retentionDays = preferences.clipboardRetentionDays
                                )
                            }
                            ShareDestination.WORKSPACE_NOTE -> {
                                val resolvedType = if (saveAsUrl && pendingSharedIntake.files.isEmpty()) {
                                    ContentType.URL
                                } else {
                                    ContentType.NOTE
                                }
                                val attRepo = workspaceAttachmentRepositoryProvider()
                                val ioDispatcher = dispatchersProvider().io
                                if (text.isNotBlank()) {
                                    val savedId = orgRepo.saveNoteOrSnippet(
                                        id = null,
                                        title = title,
                                        content = text,
                                        contentType = resolvedType,
                                        contentFormat = NoteFormat.PLAIN,
                                        languageLabel = null,
                                        collectionId = collectionId,
                                        tagNames = emptyList()
                                    )
                                    for (file in pendingSharedIntake.files) {
                                        val uri = Uri.parse(file.uriString)
                                        val bytes = withContext(ioDispatcher) {
                                            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                        }
                                        if (bytes != null) {
                                            attRepo?.attachBytesToItem(
                                                itemId = savedId,
                                                fileName = file.fileName,
                                                mimeType = file.mimeType,
                                                bytes = bytes
                                            )
                                        }
                                    }
                                } else {
                                    for (file in pendingSharedIntake.files) {
                                        val uri = Uri.parse(file.uriString)
                                        val bytes = withContext(ioDispatcher) {
                                            context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                        }
                                        if (bytes != null) {
                                            attRepo?.saveSharedFileAsNewItem(
                                                title = title.ifBlank { null },
                                                fileName = file.fileName,
                                                mimeType = file.mimeType,
                                                bytes = bytes,
                                                collectionId = collectionId
                                            )
                                        }
                                    }
                                }
                            }
                            ShareDestination.PRIVATE_VAULT -> {
                                val vaultRepo = vaultRepositoryProvider()
                                val ioDispatcher = dispatchersProvider().io
                                if (text.isNotBlank()) {
                                    vaultRepo.saveVaultItem(
                                        id = null,
                                        title = title,
                                        textContent = text,
                                        contentType = if (saveAsUrl) ContentType.URL else ContentType.NOTE,
                                        contentFormat = NoteFormat.PLAIN,
                                        languageLabel = null,
                                        pinned = false
                                    )
                                }
                                for (file in pendingSharedIntake.files) {
                                    val uri = Uri.parse(file.uriString)
                                    val bytes = withContext(ioDispatcher) {
                                        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                                    }
                                    if (bytes != null) {
                                        vaultRepo.importVaultAttachment(
                                            fileName = file.fileName,
                                            mimeType = file.mimeType,
                                            bytes = bytes,
                                            title = title.ifBlank { file.fileName }
                                        )
                                    }
                                }
                            }
                        }
                    }.onSuccess {
                        onSharedIntakeConsumed()
                        VynxWidgetUpdater.refresh(context)
                        snackbarHostState.showSnackbar("Saved shared content to ${destination.label}")
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(err.message ?: "Unable to save shared content")
                    }
                }
            },
            onDismiss = onSharedIntakeConsumed
        )
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = if (isNoteEditorRoute) {
            WindowInsets(0, 0, 0, 0)
        } else {
            ScaffoldDefaults.contentWindowInsets
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            if (!isNoteEditorRoute) {
                val titleInteraction = remember { MutableInteractionSource() }
                Column {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        title = {
                            val titleText = when {
                                isSettingsRoute -> "Settings"
                                isVaultRoute -> "Private Vault"
                                activeTopLevel == TopLevelDestination.HOME -> "Vynx"
                                else -> activeTopLevel.label
                            }
                            val gestureModifier = when {
                                isVaultRoute -> Modifier
                                preferences.vaultGestureShortcut == VaultGestureShortcut.DOUBLE_TAP_TITLE ->
                                    Modifier.combinedClickable(
                                        interactionSource = titleInteraction,
                                        indication = null,
                                        onClick = {},
                                        onDoubleClick = openVault
                                    )
                                preferences.vaultGestureShortcut == VaultGestureShortcut.LONG_PRESS_TITLE ->
                                    Modifier.combinedClickable(
                                        interactionSource = titleInteraction,
                                        indication = null,
                                        onClick = {},
                                        onLongClick = openVault
                                    )
                                else -> Modifier
                            }
                            Text(
                                text = titleText,
                                maxLines = 1,
                                softWrap = false,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                modifier = gestureModifier
                            )
                        },
                        navigationIcon = {
                            if (isSettingsRoute || isVaultRoute) {
                                IconButton(onClick = { navController.popBackStack() }) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                        contentDescription = "Navigate back"
                                    )
                                }
                            }
                        },
                        actions = {
                            if (!isSettingsRoute && !isVaultRoute &&
                                preferences.vaultEntryLocation == VaultEntryLocation.TOP_BAR_DISCREET
                            ) {
                                IconButton(onClick = openVault) {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = "Open Private Vault",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.78f),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            if (!isSettingsRoute) {
                                IconButton(onClick = openSettings) {
                                    Icon(
                                        imageVector = Icons.Outlined.Settings,
                                        contentDescription = "Open settings"
                                    )
                                }
                            }
                        }
                    )
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                }
            }
        },
        bottomBar = {
            if (!isSettingsRoute && !isNoteEditorRoute && !isVaultRoute) {
                VynxBottomNavigationBar(
                    destinations = TopLevelDestination.entries,
                    activeDestination = activeTopLevel,
                    onSelect = { destination ->
                        navigateToTopLevel(destination.route)
                    }
                )
            }
        }
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = VynxRoute.Home,
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None },
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            composable<VynxRoute.Home> {
                val homeViewModel: HomeViewModel = viewModel(
                    viewModelStoreOwner = hostViewModelStoreOwner,
                    factory = HomeViewModel.Factory(
                        workspaceRepository = workspaceRepositoryProvider(),
                        preferencesRepository = preferencesRepository
                    )
                )
                HomeScreen(
                    viewModel = homeViewModel,
                    onSearchClick = { navigateToTopLevel(VynxRoute.Search) },
                    onQuickCapture = {
                        openManualCaptureOnClipboard = true
                        navigateToTopLevel(VynxRoute.Clipboard)
                    },
                    onCreateNote = { openNoteEditor(null, ContentType.NOTE, null) },
                    onOpenClipboard = { navigateToTopLevel(VynxRoute.Clipboard) },
                    onOpenCollections = { navigateToTopLevel(VynxRoute.Collections) },
                    onItemClick = { item ->
                        if (item.contentType == ContentType.CLIPBOARD) {
                            navigateToTopLevel(VynxRoute.Clipboard)
                        } else {
                            openNoteEditor(item.id, item.contentType, item.collectionId)
                        }
                    },
                    onCopyItem = { item ->
                        if (AndroidClipboardHelper.copyText(context, item.title, item.textContent)) {
                            scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
                        }
                    }
                )
            }

            composable<VynxRoute.Clipboard> {
                val clipboardViewModel: ClipboardViewModel = viewModel(
                    viewModelStoreOwner = hostViewModelStoreOwner,
                    factory = ClipboardViewModel.Factory(
                        clipboardRepository = clipboardRepositoryProvider(),
                        preferencesRepository = preferencesRepository
                    )
                )
                ClipboardScreen(
                    viewModel = clipboardViewModel,
                    pendingSharedText = pendingSharedText,
                    onSharedTextConsumed = onSharedTextConsumed,
                    openManualCaptureSignal = openManualCaptureOnClipboard,
                    onManualCaptureConsumed = { openManualCaptureOnClipboard = false },
                    onShowSnackbar = showAppSnackbar
                )
            }

            composable<VynxRoute.Collections> {
                val collectionsViewModel: CollectionsViewModel = viewModel(
                    viewModelStoreOwner = hostViewModelStoreOwner,
                    factory = CollectionsViewModel.Factory(
                        organizationRepository = organizationRepositoryProvider(),
                        preferencesRepository = preferencesRepository
                    )
                )
                CollectionsScreen(
                    viewModel = collectionsViewModel,
                    onCreateNote = { collectionId ->
                        openNoteEditor(null, ContentType.NOTE, collectionId)
                    },
                    onCreateSnippet = { collectionId ->
                        openNoteEditor(null, ContentType.CODE_SNIPPET, collectionId)
                    },
                    onOpenItem = { entry ->
                        if (entry.item.contentType == ContentType.CLIPBOARD) {
                            navigateToTopLevel(VynxRoute.Clipboard)
                        } else {
                            openNoteEditor(
                                entry.item.id,
                                entry.item.contentType,
                                entry.item.collectionId
                            )
                        }
                    },
                    onShowSnackbar = showAppSnackbar
                )
            }

            composable<VynxRoute.Tools> {
                val orgRepo = organizationRepositoryProvider()
                val toolsViewModel: ToolsViewModel = viewModel(
                    viewModelStoreOwner = hostViewModelStoreOwner,
                    factory = ToolsViewModel.Factory(
                        organizationRepository = orgRepo,
                        dispatchers = dispatchersProvider()
                    )
                )
                val automationViewModel: AutomationViewModel = viewModel(
                    viewModelStoreOwner = hostViewModelStoreOwner,
                    factory = AutomationViewModel.Factory(
                        automationRepository = automationRepositoryProvider(),
                        organizationRepository = orgRepo
                    )
                )
                ToolsScreen(
                    viewModel = toolsViewModel,
                    automationViewModel = automationViewModel,
                    onShowSnackbar = showAppSnackbar
                )
            }

            composable<VynxRoute.Search> {
                val searchViewModel: SearchViewModel = viewModel(
                    viewModelStoreOwner = hostViewModelStoreOwner,
                    factory = SearchViewModel.Factory(
                        searchRepository = searchRepositoryProvider(),
                        preferencesRepository = preferencesRepository
                    )
                )
                SearchScreen(
                    viewModel = searchViewModel,
                    onOpenNoteItem = { entry ->
                        openNoteEditor(
                            entry.item.id,
                            entry.item.contentType,
                            entry.item.collectionId
                        )
                    },
                    onOpenClipboardTab = { navigateToTopLevel(VynxRoute.Clipboard) },
                    onOpenSettings = openSettings,
                    onShowSnackbar = showAppSnackbar
                )
            }

            composable<VynxRoute.Vault> {
                val vaultViewModel = resolveVaultViewModel()
                DisposableEffect(preferences.appLockEnabled) {
                    onDispose {
                        if (activity?.isChangingConfigurations != true) {
                            vaultViewModel.exitVaultDoor(keepAppSessionUnlocked = preferences.appLockEnabled)
                        }
                    }
                }
                VaultScreen(
                    viewModel = vaultViewModel,
                    onShowSnackbar = showAppSnackbar
                )
            }

            composable<VynxRoute.Settings> {
                val settingsViewModel: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(preferencesRepository)
                )
                val backupViewModel: BackupViewModel? = backupRepositoryProvider()?.let { repo ->
                    viewModel(
                        factory = BackupViewModel.Factory(
                            backupRepository = repo,
                            preferencesRepository = preferencesRepository,
                            timeProvider = timeProviderProvider(),
                            dispatchers = dispatchersProvider()
                        )
                    )
                }
                val vaultRepo = remember { vaultRepositoryProvider() }
                val encryptedVaultCount by remember(vaultRepo) {
                    vaultRepo.observeEncryptedCount()
                }.collectAsStateWithLifecycle(initialValue = 0)
                val vaultViewModel = resolveVaultViewModel()
                val biometricSupported = remember(context) {
                    BiometricPromptHelper.isStrongBiometricAvailable(context)
                }
                SettingsScreen(
                    viewModel = settingsViewModel,
                    backupViewModel = backupViewModel,
                    storageManagementRepository = storageManagementRepositoryProvider(),
                    onClearSearchHistory = {
                        scope.launch {
                            searchRepositoryProvider().clearSearchHistory()
                            snackbarHostState.showSnackbar("Search history cleared")
                        }
                    },
                    isVaultConfigured = vaultLockState != VaultLockState.UNCONFIGURED,
                    isVaultUnlocked = vaultLockState == VaultLockState.UNLOCKED,
                    vaultItemCount = encryptedVaultCount,
                    biometricSupported = biometricSupported,
                    onOpenVault = openVault,
                    onEnableBiometric = {
                        if (vaultLockState != VaultLockState.UNLOCKED) {
                            scope.launch {
                                snackbarHostState.showSnackbar("Unlock Vault first to enroll biometrics")
                            }
                            openVault()
                        } else {
                            val cipher = vaultViewModel.prepareBiometricEnrollmentCipher()
                            if (activity != null && cipher != null) {
                                BiometricPromptHelper.authenticateWithCipher(
                                    activity = activity,
                                    title = "Enable Biometric Unlock",
                                    subtitle = "Confirm biometrics to protect your Vault key",
                                    cipher = cipher,
                                    onSuccess = vaultViewModel::completeBiometricEnrollment,
                                    onFailure = { msg ->
                                        scope.launch { snackbarHostState.showSnackbar(msg) }
                                    }
                                )
                            } else {
                                scope.launch {
                                    snackbarHostState.showSnackbar("Biometric hardware unavailable")
                                }
                            }
                        }
                    },
                    onDisableBiometric = { vaultSessionManager.disableBiometricWrap() },
                    onChangeCredential = { cur, next, confirm ->
                        vaultViewModel.changeCredential(cur, next, confirm)
                    },
                    onRequireVaultSetupMessage = {
                        scope.launch {
                            snackbarHostState.showSnackbar("Create a Vault password or PIN first")
                        }
                    },
                    onShowSnackbar = showAppSnackbar,
                    onRefreshWidgets = { VynxWidgetUpdater.refresh(context) }
                )
            }

            composable<VynxRoute.NoteEditor> { backStackEntry ->
                val route = backStackEntry.toRoute<VynxRoute.NoteEditor>()
                val initialType = runCatching {
                    ContentType.valueOf(route.initialContentType)
                }.getOrDefault(ContentType.NOTE)

                val editorViewModel: NoteEditorViewModel = viewModel(
                    factory = NoteEditorViewModel.Factory(
                        itemId = route.itemId,
                        initialContentType = initialType,
                        initialCollectionId = route.initialCollectionId,
                        organizationRepository = organizationRepositoryProvider(),
                        clipboardRepository = clipboardRepositoryProvider(),
                        attachmentRepository = workspaceAttachmentRepositoryProvider()
                    )
                )
                NoteEditorScreen(
                    viewModel = editorViewModel,
                    onNavigateBack = {
                        VynxWidgetUpdater.refresh(context)
                        navController.popBackStack()
                    },
                    onBeforeExternalPicker = {
                        vaultSessionManager.suppressNextBackgroundAutoLock()
                    }
                )
            }
        }
    }
}
