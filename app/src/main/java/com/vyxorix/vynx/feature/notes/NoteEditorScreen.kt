package com.vyxorix.vynx.feature.notes

import com.vyxorix.vynx.core.ui.VynxIcons
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.core.content.FileProvider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vyxorix.vynx.core.ui.VynxCard
import com.vyxorix.vynx.core.ui.VynxConfirmationDialog
import com.vyxorix.vynx.core.ui.VynxLoadingState
import com.vyxorix.vynx.core.ui.VynxMarkdownPreview
import com.vyxorix.vynx.domain.model.NoteFormat
import com.vyxorix.vynx.feature.clipboard.CreateCollectionDialog
import com.vyxorix.vynx.platform.clipboard.AndroidClipboardHelper
import com.vyxorix.vynx.platform.files.SafUriReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val SUPPORTED_CODE_LANGUAGES = listOf(
    "Kotlin", "Python", "JavaScript", "TypeScript", "SQL", "JSON", "Bash", "HTML/CSS", "Other"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NoteEditorScreen(
    viewModel: NoteEditorViewModel,
    onNavigateBack: () -> Unit,
    onBeforeExternalPicker: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var showDeleteDialog by remember { mutableStateOf(false) }
    var showCreateCollectionDialog by remember { mutableStateOf(false) }

    val handlePickedUri: (android.net.Uri?) -> Unit = { uri ->
        if (uri != null) {
            scope.launch {
                runCatching {
                    withContext(Dispatchers.IO) {
                        SafUriReader.readBounded(context, uri)
                    }
                }.onSuccess { payload ->
                    viewModel.attachFile(payload.fileName, payload.mimeType, payload.bytes)
                }.onFailure { err ->
                    snackbarHostState.showSnackbar(err.message ?: "Unable to attach file.")
                }
            }
        }
    }

    val openDocumentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
        onResult = handlePickedUri
    )

    val fallbackGetContentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent(),
        onResult = handlePickedUri
    )

    val launchAttachmentPicker: () -> Unit = {
        onBeforeExternalPicker()
        val launchedOpenDoc = runCatching {
            openDocumentLauncher.launch(arrayOf("image/*", "application/*", "text/*"))
        }.isSuccess
        if (!launchedOpenDoc) {
            val launchedFallback = runCatching {
                fallbackGetContentLauncher.launch("*/*")
            }.isSuccess
            if (!launchedFallback) {
                scope.launch {
                    snackbarHostState.showSnackbar("No compatible file picker app is available on this device.")
                }
            }
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
        viewModel.flushAutosave()
    }

    DisposableEffect(Unit) {
        onDispose {
            viewModel.flushAutosave()
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is NoteEditorEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                NoteEditorEvent.DeletedAndExit -> onNavigateBack()
            }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            Column {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                viewModel.flushAutosave()
                                onNavigateBack()
                            }
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                                contentDescription = "Save and go back"
                            )
                        }
                    },
                    title = {
                        Column {
                            Text(
                                text = if (state.contentFormat == NoteFormat.CODE) {
                                    "Code snippet"
                                } else {
                                    "Note editor"
                                },
                                style = MaterialTheme.typography.titleMedium
                            )
                            if (state.autosaveStatus.label.isNotEmpty()) {
                                Text(
                                    text = state.autosaveStatus.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    },
                    actions = {
                        if (state.contentFormat == NoteFormat.MARKDOWN || state.contentFormat == NoteFormat.RICH_TEXT) {
                            IconButton(onClick = viewModel::togglePreview) {
                                Icon(
                                    imageVector = if (state.isPreviewMode) {
                                        Icons.Outlined.Edit
                                    } else {
                                        VynxIcons.Visibility
                                    },
                                    contentDescription = if (state.isPreviewMode) "Edit mode" else "Preview Markdown"
                                )
                            }
                        }
                        IconButton(onClick = viewModel::togglePinned) {
                            Icon(
                                imageVector = VynxIcons.PushPin,
                                contentDescription = if (state.pinned) "Unpin" else "Pin",
                                tint = if (state.pinned) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = viewModel::toggleFavorite) {
                            Icon(
                                imageVector = if (state.favorite) Icons.Outlined.Favorite else Icons.Outlined.FavoriteBorder,
                                contentDescription = if (state.favorite) "Unfavorite" else "Favorite",
                                tint = if (state.favorite) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (state.itemId != null) {
                            IconButton(onClick = { showDeleteDialog = true }) {
                                Icon(
                                    imageVector = VynxIcons.DeleteOutline,
                                    contentDescription = "Move to Trash",
                                    tint = MaterialTheme.colorScheme.error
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
        },
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 0.dp
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (state.content.isNotBlank() &&
                                    AndroidClipboardHelper.copyText(context, state.title, state.content)
                                ) {
                                    scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
                                }
                            },
                            enabled = state.content.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minHeight = 44.dp)
                        ) {
                            Icon(imageVector = VynxIcons.ContentCopy, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copy")
                        }
                        OutlinedButton(
                            onClick = {
                                if (state.content.isNotBlank()) {
                                    AndroidClipboardHelper.shareText(context, state.title, state.content)
                                }
                            },
                            enabled = state.content.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .sizeIn(minHeight = 44.dp)
                        ) {
                            Icon(imageVector = Icons.Outlined.Share, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Share")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (state.isLoading) {
            VynxLoadingState(
                label = "Loading note…",
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .imePadding()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Format selector
                LazyRow(
                    contentPadding = PaddingValues(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(NoteFormat.entries, key = { it.name }, contentType = { "filter_chip" }) { format ->
                        FilterChip(
                            selected = state.contentFormat == format,
                            onClick = { viewModel.selectFormat(format) },
                            label = { Text(format.label) }
                        )
                    }
                }

                // Language selector for Code Snippets
                if (state.contentFormat == NoteFormat.CODE) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(SUPPORTED_CODE_LANGUAGES, key = { it }, contentType = { "filter_chip" }) { lang ->
                            FilterChip(
                                selected = state.languageLabel == lang,
                                onClick = { viewModel.updateLanguage(lang) },
                                label = { Text(lang) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = state.title,
                    onValueChange = viewModel::updateTitle,
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (state.isPreviewMode) {
                    VynxCard {
                        VynxMarkdownPreview(
                            markdown = state.content,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = state.content,
                        onValueChange = viewModel::updateContent,
                        label = {
                            Text(
                                if (state.contentFormat == NoteFormat.CODE) {
                                    "Code (${state.languageLabel})"
                                } else {
                                    "Write your note…"
                                }
                            )
                        },
                        textStyle = if (state.contentFormat == NoteFormat.CODE) {
                            MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace)
                        } else {
                            MaterialTheme.typography.bodyLarge
                        },
                        minLines = 8,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = state.tagsInput,
                    onValueChange = viewModel::updateTagsInput,
                    label = { Text("Tags (comma-separated)") },
                    placeholder = { Text("e.g. architecture, kotlin, ideas") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Collection",
                        style = MaterialTheme.typography.labelLarge
                    )
                    TextButton(
                        onClick = { showCreateCollectionDialog = true },
                        modifier = Modifier.sizeIn(minHeight = 48.dp)
                    ) {
                        Icon(imageVector = Icons.Outlined.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("New folder")
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.collectionId == null,
                        onClick = { viewModel.selectCollection(null) },
                        label = { Text("Unassigned") }
                    )
                    state.collections.forEach { collection ->
                        FilterChip(
                            selected = state.collectionId == collection.id,
                            onClick = { viewModel.selectCollection(collection.id) },
                            label = { Text(collection.name) }
                        )
                    }
                }

                // Attachments section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Attachments (${state.attachments.size})",
                        style = MaterialTheme.typography.labelLarge
                    )
                    TextButton(
                        onClick = launchAttachmentPicker,
                        modifier = Modifier.sizeIn(minHeight = 48.dp)
                    ) {
                        Icon(imageVector = VynxIcons.AttachFile, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Attach file")
                    }
                }

                if (state.attachments.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.attachments.forEach { attachment ->
                            VynxCard {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = attachment.originalFileName,
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                        Text(
                                            text = "${attachment.mimeType} · ${attachment.sizeBytes} bytes",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val file = viewModel.resolveAttachmentFile(attachment)
                                            if (file != null && file.exists()) {
                                                runCatching {
                                                    val uri = FileProvider.getUriForFile(
                                                        context,
                                                        "${context.packageName}.fileprovider",
                                                        file
                                                    )
                                                    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                        setDataAndType(uri, attachment.mimeType)
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    context.startActivity(
                                                        Intent.createChooser(viewIntent, attachment.originalFileName)
                                                    )
                                                }.onFailure {
                                                    scope.launch {
                                                        snackbarHostState.showSnackbar("No installed app can open ${attachment.mimeType}.")
                                                    }
                                                }
                                            }
                                        }
                                    ) {
                                        Icon(
                                            imageVector = VynxIcons.OpenInNew,
                                            contentDescription = "Open attachment"
                                        )
                                    }
                                    IconButton(onClick = { viewModel.removeAttachment(attachment.id) }) {
                                        Icon(
                                            imageVector = VynxIcons.DeleteOutline,
                                            contentDescription = "Remove attachment"
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showDeleteDialog) {
        VynxConfirmationDialog(
            title = "Move to Trash?",
            message = "This item will be moved to Trash and can be restored anytime.",
            confirmLabel = "Move to Trash",
            onConfirm = {
                showDeleteDialog = false
                viewModel.moveToTrash()
            },
            onDismiss = { showDeleteDialog = false }
        )
    }

    if (showCreateCollectionDialog) {
        CreateCollectionDialog(
            onCreate = { name ->
                viewModel.createCollection(name)
                showCreateCollectionDialog = false
            },
            onDismiss = { showCreateCollectionDialog = false }
        )
    }
}
