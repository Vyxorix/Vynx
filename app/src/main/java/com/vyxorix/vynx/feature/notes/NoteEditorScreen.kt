package com.vyxorix.vynx.feature.notes

import com.vyxorix.vynx.core.ui.VynxIcons
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Favorite
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Share
import androidx.core.content.FileProvider
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    var showCollectionPicker by remember { mutableStateOf(false) }
    var tagDraft by remember { mutableStateOf("") }

    val committedTags = remember(state.tagsInput) {
        state.tagsInput
            .split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    val appendTagTokens: (String) -> Unit = { raw ->
        val parts = raw
            .split(',', ' ', '\n')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (parts.isNotEmpty()) {
            val updated = (committedTags + parts).distinct()
            viewModel.updateTagsInput(updated.joinToString(", "))
        }
        tagDraft = ""
    }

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
        if (tagDraft.isNotBlank()) appendTagTokens(tagDraft)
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
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier
                    .navigationBarsPadding()
                    .imePadding()
            )
        },
        topBar = {
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) {
                val topBarTitle = if (state.itemId == null) {
                    "New note"
                } else {
                    state.title.trim().take(20).ifEmpty { "New note" }
                }
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    ),
                    navigationIcon = {
                        IconButton(
                            onClick = {
                                if (tagDraft.isNotBlank()) appendTagTokens(tagDraft)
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
                                text = topBarTitle,
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (state.content.isNotEmpty() || state.autosaveStatus.label.isNotEmpty()) {
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (state.content.isNotEmpty()) {
                                        Text(
                                            text = "${state.content.length} chars",
                                            fontSize = 11.sp,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (state.autosaveStatus.label.isNotEmpty()) {
                                        Text(
                                            text = state.autosaveStatus.label,
                                            fontSize = 11.sp,
                                            color = if (state.autosaveStatus == AutosaveStatus.ERROR) {
                                                MaterialTheme.colorScheme.error
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            }
                                        )
                                    }
                                }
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
                                tint = if (state.pinned) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                        IconButton(onClick = viewModel::toggleFavorite) {
                            Icon(
                                imageVector = if (state.favorite) {
                                    Icons.Outlined.Favorite
                                } else {
                                    Icons.Outlined.FavoriteBorder
                                },
                                contentDescription = if (state.favorite) "Unfavorite" else "Favorite",
                                tint = if (state.favorite) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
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
        }
    ) { innerPadding ->
        if (state.isLoading) {
            VynxLoadingState(
                label = "Loading note…",
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(innerPadding)
            )
        } else {
            val fieldColors = TextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.8f),
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                disabledContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                unfocusedIndicatorColor = Color.Transparent,
                focusedIndicatorColor = MaterialTheme.colorScheme.primary,
                cursorColor = MaterialTheme.colorScheme.primary,
                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val fieldShape = RoundedCornerShape(12.dp)

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .padding(top = innerPadding.calculateTopPadding())
            ) {
                // ContentTypeSelector (fixed height, scrollable row)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NoteFormat.entries.forEach { format ->
                        NoteSelectorChip(
                            label = format.label,
                            selected = state.contentFormat == format,
                            onClick = { viewModel.selectFormat(format) }
                        )
                    }
                }

                // Language selector for Code Snippets
                if (state.contentFormat == NoteFormat.CODE) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(start = 8.dp, end = 8.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        SUPPORTED_CODE_LANGUAGES.forEach { lang ->
                            NoteSelectorChip(
                                label = lang,
                                selected = state.languageLabel == lang,
                                onClick = { viewModel.updateLanguage(lang) }
                            )
                        }
                    }
                }

                // TitleTextField (fixed height, single line)
                TextField(
                    value = state.title,
                    onValueChange = viewModel::updateTitle,
                    placeholder = {
                        Text(
                            text = "Title",
                            style = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                        )
                    },
                    textStyle = TextStyle(
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // NoteBodyTextField (weight = 1f) expands to fill all remaining vertical space
                if (state.isPreviewMode) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        VynxCard(modifier = Modifier.fillMaxWidth()) {
                            VynxMarkdownPreview(
                                markdown = state.content,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                } else {
                    TextField(
                        value = state.content,
                        onValueChange = viewModel::updateContent,
                        placeholder = {
                            Text(
                                text = if (state.contentFormat == NoteFormat.CODE) {
                                    "Code (${state.languageLabel})"
                                } else {
                                    "Write your note…"
                                },
                                style = TextStyle(fontSize = 15.sp, lineHeight = 24.sp)
                            )
                        },
                        textStyle = TextStyle(
                            fontSize = 15.sp,
                            lineHeight = 24.sp,
                            fontFamily = if (state.contentFormat == NoteFormat.CODE) {
                                FontFamily.Monospace
                            } else {
                                FontFamily.Default
                            },
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        minLines = 10,
                        maxLines = Int.MAX_VALUE,
                        shape = fieldShape,
                        colors = fieldColors,
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .padding(horizontal = 16.dp)
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // BottomMetadataBar (tags, collection, attachments, copy/share)
                val selectedCollectionName = remember(state.collectionId, state.collections) {
                    state.collections.firstOrNull { it.id == state.collectionId }?.name ?: "Unassigned"
                }

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 3.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // Tag chip input row
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ) {
                                FlowRow(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 84.dp)
                                        .verticalScroll(rememberScrollState())
                                        .padding(horizontal = 10.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    committedTags.forEach { tag ->
                                        InputChip(
                                            selected = true,
                                            onClick = {
                                                val updated = committedTags.filterNot { it == tag }
                                                viewModel.updateTagsInput(updated.joinToString(", "))
                                            },
                                            modifier = Modifier.height(28.dp),
                                            label = {
                                                Text(
                                                    text = tag,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            trailingIcon = {
                                                Icon(
                                                    imageVector = Icons.Outlined.Close,
                                                    contentDescription = "Remove tag $tag",
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            },
                                            colors = InputChipDefaults.inputChipColors(
                                                containerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                                selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
                                                labelColor = MaterialTheme.colorScheme.primary,
                                                selectedLabelColor = MaterialTheme.colorScheme.primary,
                                                trailingIconColor = MaterialTheme.colorScheme.primary,
                                                selectedTrailingIconColor = MaterialTheme.colorScheme.primary
                                            ),
                                            border = InputChipDefaults.inputChipBorder(
                                                enabled = true,
                                                selected = true,
                                                borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f),
                                                selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)
                                            )
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .heightIn(min = 28.dp)
                                            .widthIn(min = 96.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        if (tagDraft.isEmpty()) {
                                            Text(
                                                text = if (committedTags.isEmpty()) "Add tags…" else "Add tag…",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                                            )
                                        }
                                        BasicTextField(
                                            value = tagDraft,
                                            onValueChange = { next ->
                                                if (next.contains(',') || next.contains(' ') || next.contains('\n')) {
                                                    appendTagTokens(next)
                                                } else {
                                                    tagDraft = next
                                                }
                                            },
                                            singleLine = true,
                                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                                color = MaterialTheme.colorScheme.onSurface
                                            ),
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                                            keyboardActions = KeyboardActions(
                                                onDone = { appendTagTokens(tagDraft) }
                                            ),
                                            modifier = Modifier
                                                .width(IntrinsicSize.Min)
                                                .widthIn(min = 84.dp)
                                                .onFocusChanged { focusState ->
                                                    if (!focusState.isFocused && tagDraft.isNotBlank()) {
                                                        appendTagTokens(tagDraft)
                                                    }
                                                }
                                        )
                                    }
                                }
                            }

                            // Collection row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AssistChip(
                                    onClick = { showCollectionPicker = true },
                                    modifier = Modifier.weight(1f, fill = false),
                                    leadingIcon = {
                                        Icon(
                                            imageVector = VynxIcons.Folder,
                                            contentDescription = null,
                                            modifier = Modifier.size(AssistChipDefaults.IconSize)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = selectedCollectionName,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = launchAttachmentPicker,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = VynxIcons.AttachFile,
                                            contentDescription = "Attach file",
                                            tint = if (state.attachments.isNotEmpty()) {
                                                MaterialTheme.colorScheme.primary
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            },
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    TextButton(
                                        onClick = { showCreateCollectionDialog = true },
                                        colors = ButtonDefaults.textButtonColors(
                                            contentColor = MaterialTheme.colorScheme.primary
                                        ),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Add,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("New collection")
                                    }
                                }
                            }

                            // Compact attachments strip (visible only when files are attached)
                            if (state.attachments.isNotEmpty()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    state.attachments.forEach { attachment ->
                                        InputChip(
                                            selected = false,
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
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    imageVector = VynxIcons.OpenInNew,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = attachment.originalFileName,
                                                    fontSize = 12.sp,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            trailingIcon = {
                                                Icon(
                                                    imageVector = Icons.Outlined.Close,
                                                    contentDescription = "Remove ${attachment.originalFileName}",
                                                    modifier = Modifier
                                                        .size(16.dp)
                                                        .clickable { viewModel.removeAttachment(attachment.id) }
                                                )
                                            },
                                            modifier = Modifier.height(30.dp)
                                        )
                                    }
                                }
                            }

                            // Action row: Copy & Share
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                val buttonShape = RoundedCornerShape(10.dp)
                                val buttonBorder = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                OutlinedButton(
                                    onClick = {
                                        if (state.content.isNotBlank() &&
                                            AndroidClipboardHelper.copyText(context, state.title, state.content)
                                        ) {
                                            scope.launch { snackbarHostState.showSnackbar("Copied to clipboard") }
                                        }
                                    },
                                    enabled = state.content.isNotBlank(),
                                    shape = buttonShape,
                                    border = buttonBorder,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                ) {
                                    Icon(
                                        imageVector = VynxIcons.ContentCopy,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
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
                                    shape = buttonShape,
                                    border = buttonBorder,
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(40.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.Share,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Share")
                                }
                            }
                        }
                    }
                }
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

    if (showCollectionPicker) {
        AlertDialog(
            onDismissRequest = { showCollectionPicker = false },
            title = { Text("Select collection") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 320.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    CollectionPickerOption(
                        name = "Unassigned",
                        selected = state.collectionId == null,
                        onClick = {
                            viewModel.selectCollection(null)
                            showCollectionPicker = false
                        }
                    )
                    state.collections.forEach { collection ->
                        CollectionPickerOption(
                            name = collection.name,
                            selected = state.collectionId == collection.id,
                            onClick = {
                                viewModel.selectCollection(collection.id)
                                showCollectionPicker = false
                            }
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showCollectionPicker = false
                        showCreateCollectionDialog = true
                    }
                ) {
                    Text("+ New collection")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCollectionPicker = false }) {
                    Text("Close")
                }
            }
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

@Composable
private fun NoteSelectorChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.height(32.dp),
        leadingIcon = if (selected) {
            {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            null
        },
        label = {
            Text(
                text = label,
                fontSize = 13.sp,
                maxLines = 1
            )
        },
        colors = FilterChipDefaults.filterChipColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
            selectedLabelColor = MaterialTheme.colorScheme.primary,
            selectedLeadingIconColor = MaterialTheme.colorScheme.primary
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = selected,
            borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            selectedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
        )
    )
}

@Composable
private fun CollectionPickerOption(
    name: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                } else {
                    Color.Transparent
                }
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.weight(1f)
        ) {
            Icon(
                imageVector = VynxIcons.Folder,
                contentDescription = null,
                tint = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = name,
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (selected) {
            Icon(
                imageVector = Icons.Default.Check,
                contentDescription = "Selected",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
