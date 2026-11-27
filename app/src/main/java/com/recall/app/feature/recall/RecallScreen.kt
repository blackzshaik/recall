package com.recall.app.feature.recall

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.PhotoCategory
import com.recall.app.core.ui.components.InferenceBadge
import com.recall.app.core.ui.components.PhotoThumbCard
import com.recall.app.core.ui.components.rememberIsOffline

private data class CategoryFilterOption(
    val category: PhotoCategory?,
    val label: String
)

private val FilterOptions: List<CategoryFilterOption> = listOf(
    CategoryFilterOption(null, "All"),
    CategoryFilterOption(PhotoCategory.PRESCRIPTION, "Rx"),
    CategoryFilterOption(PhotoCategory.ORDER_SCREENSHOT, "Orders"),
    CategoryFilterOption(PhotoCategory.PRODUCT_PRICE, "Price Watch"),
    CategoryFilterOption(PhotoCategory.WARDROBE, "Closet"),
    CategoryFilterOption(PhotoCategory.RECEIPT, "Receipts")
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecallScreen(
    viewModel: RecallViewModel,
    isIndexing: Boolean,
    indexingStatusText: String?,
    hasMediaPermission: Boolean,
    onRequestMediaPermission: () -> Unit,
    onTriggerScan: () -> Unit,
    onOpenSnap: () -> Unit,
    onOpenLibrary: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val keyboardController = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    @Suppress("DEPRECATION")
    val clipboardManager = LocalClipboardManager.current
    val haptic = LocalHapticFeedback.current
    val isOffline by rememberIsOffline()

    var lastQaAnswer by remember { mutableStateOf<QaAnswer?>(null) }
    if (uiState.qaAnswer != null) {
        lastQaAnswer = uiState.qaAnswer
    }
    val qaVisibilityState = remember { MutableTransitionState(false) }
    qaVisibilityState.targetState = uiState.qaAnswer != null

    val voiceSearchLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrEmpty()) {
                keyboardController?.hide()
                viewModel.onQueryChange(spoken)
                viewModel.askRecall(spoken)
            }
        }
    }

    val launchVoiceSearch: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask Recall…")
        }
        runCatching {
            voiceSearchLauncher.launch(intent)
        }.onFailure {
            Toast.makeText(
                context,
                "Voice input unavailable on this device",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val activePhoto = uiState.selectedPhoto
    var lastViewedPhoto by remember { mutableStateOf<IndexedPhoto?>(null) }
    if (activePhoto != null) {
        lastViewedPhoto = activePhoto
    }
    var showDetailSheet by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(activePhoto == null) {
        if (activePhoto == null) {
            showDetailSheet = false
        }
    }

    val viewerPhotos = remember(uiState.photos, lastViewedPhoto) {
        val current = lastViewedPhoto
        when {
            current == null -> uiState.photos
            uiState.photos.any { it.mediaStoreId == current.mediaStoreId } -> uiState.photos
            else -> listOf(current) + uiState.photos
        }
    }

    BackHandler(enabled = activePhoto != null && !showDetailSheet) {
        showDetailSheet = false
        viewModel.selectPhoto(null)
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                ),
                title = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Recall",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        if (isIndexing) {
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(11.dp),
                                        strokeWidth = 1.8.dp,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                    Text(
                                        text = indexingStatusText?.takeIf { it.isNotBlank() } ?: "Indexing…",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onOpenLibrary) {
                        Icon(
                            imageVector = Icons.Rounded.PhotoLibrary,
                            contentDescription = "Library & Tidy Up"
                        )
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = "Privacy & AI Engine"
                        )
                    }
                }
            )
        },
        bottomBar = {
            BottomAskAndSnapBar(
                query = uiState.query,
                isAskingAi = uiState.isAskingAi,
                onQueryChange = viewModel::onQueryChange,
                onClear = viewModel::clearQuery,
                onVoiceSearch = launchVoiceSearch,
                onAsk = {
                    keyboardController?.hide()
                    viewModel.askRecall()
                },
                onOpenSnap = onOpenSnap
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            AnimatedVisibility(
                visible = isOffline,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                OfflineStatusPill(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp)
                )
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 16.dp
                ),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
            // Optional compact category filter row when library has photos
            if (uiState.totalIndexedCount > 0) {
                item(
                    key = "recall_category_chips",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "category_chips"
                ) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(bottom = 4.dp)
                    ) {
                        items(
                            items = FilterOptions,
                            key = { it.category?.name ?: "ALL" },
                            contentType = { "category_chip" }
                        ) { option ->
                            val selected = uiState.selectedCategory == option.category
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.onCategorySelected(option.category) },
                                label = {
                                    Text(
                                        text = option.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                },
                                shape = RoundedCornerShape(999.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surface,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = selected,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)
                                )
                            )
                        }
                    }
                }
            }

            // Permission Banner (when missing)
            if (!hasMediaPermission) {
                item(
                    key = "recall_permission_banner",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "banner"
                ) {
                    MediaPermissionBanner(onRequestPermission = onRequestMediaPermission)
                }
            }

            // Error Banner
            uiState.errorMessage?.let { error ->
                item(
                    key = "recall_error_banner",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "error_banner"
                ) {
                    ErrorBanner(
                        message = error,
                        onDismiss = viewModel::dismissError
                    )
                }
            }

            // AI Asking Progress Card
            if (uiState.isAskingAi) {
                item(
                    key = "recall_ai_loading",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "ai_loading"
                ) {
                    AiThinkingCard()
                }
            }

            // Sleek AI Answer Card with smooth enter/exit animation
            if (uiState.qaAnswer != null || !qaVisibilityState.isIdle || qaVisibilityState.currentState) {
                item(
                    key = "recall_qa_answer",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "qa_answer"
                ) {
                    AnimatedVisibility(
                        visibleState = qaVisibilityState,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        val answer = uiState.qaAnswer ?: lastQaAnswer
                        if (answer != null) {
                            QaAnswerCard(
                                qaAnswer = answer,
                                onPhotoClick = viewModel::selectPhoto,
                                onCopyAnswer = {
                                    clipboardManager.setText(AnnotatedString(answer.answer))
                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    Toast.makeText(
                                        context,
                                        "Copied answer",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                onDismiss = viewModel::dismissQaAnswer
                            )
                        }
                    }
                }
            }

            // Empty States or 2-Column Clean Photo Grid
            if (uiState.totalIndexedCount == 0 && hasMediaPermission) {
                item(
                    key = "recall_empty_library",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "empty_state"
                ) {
                    EmptyMemoryStateCard(
                        isIndexing = isIndexing,
                        onTriggerScan = onTriggerScan
                    )
                }
            } else if (uiState.photos.isEmpty() && uiState.totalIndexedCount > 0) {
                item(
                    key = "recall_no_matches",
                    span = { GridItemSpan(maxLineSpan) },
                    contentType = "empty_matches"
                ) {
                    NoMatchesCard(
                        query = uiState.query,
                        onReset = {
                            viewModel.clearQuery()
                            viewModel.onCategorySelected(null)
                        }
                    )
                }
            } else {
                items(
                    items = uiState.photos,
                    key = { it.mediaStoreId },
                    contentType = { "photo_thumb_card" }
                ) { photo ->
                    PhotoThumbCard(
                        photo = photo,
                        onClick = { viewModel.selectPhoto(photo) },
                        modifier = Modifier.animateItem()
                    )
                }
            }
        }
        }
        }

        // Full-Screen In-Window Zoomable & Swipeable Photo Viewer Overlay
        AnimatedVisibility(
            visible = activePhoto != null,
            enter = fadeIn(tween(220)) + scaleIn(
                initialScale = 0.92f,
                animationSpec = tween(240)
            ),
            exit = fadeOut(tween(180)) + scaleOut(
                targetScale = 0.94f,
                animationSpec = tween(180)
            ),
            modifier = Modifier.fillMaxSize()
        ) {
            val displayPhoto = activePhoto ?: lastViewedPhoto
            if (displayPhoto != null && viewerPhotos.isNotEmpty()) {
                PhotoViewerOverlay(
                    photos = viewerPhotos,
                    initialPhotoId = displayPhoto.mediaStoreId,
                    onActivePhotoChanged = { updatedPhoto ->
                        if (uiState.selectedPhoto != null &&
                            uiState.selectedPhoto?.mediaStoreId != updatedPhoto.mediaStoreId
                        ) {
                            viewModel.selectPhoto(updatedPhoto)
                        }
                    },
                    onDismiss = {
                        showDetailSheet = false
                        viewModel.selectPhoto(null)
                    },
                    onOpenDetails = { photo ->
                        if (uiState.selectedPhoto?.mediaStoreId != photo.mediaStoreId) {
                            viewModel.selectPhoto(photo)
                        }
                        showDetailSheet = true
                    }
                )
            }
        }

        // Detail Modal Bottom Sheet mounted right on top of PhotoViewerOverlay
        if (showDetailSheet && activePhoto != null) {
            PhotoDetailSheet(
                photo = activePhoto,
                onDismiss = { showDetailSheet = false }
            )
        }
    }
}

@Composable
private fun BottomAskAndSnapBar(
    query: String,
    isAskingAi: Boolean,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onVoiceSearch: () -> Unit,
    onAsk: () -> Unit,
    onOpenSnap: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(
                            text = "Ask or search photos…",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    },
                    trailingIcon = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(end = 6.dp)
                        ) {
                            if (query.isNotEmpty() && !isAskingAi) {
                                IconButton(
                                    onClick = onClear,
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Clear",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }

                            if (!isAskingAi) {
                                IconButton(
                                    onClick = onVoiceSearch,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Mic,
                                        contentDescription = "Voice search",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }

                            if (query.isNotBlank() || isAskingAi) {
                                Surface(
                                    onClick = onAsk,
                                    enabled = query.isNotBlank() && !isAskingAi,
                                    shape = CircleShape,
                                    color = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isAskingAi) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = MaterialTheme.colorScheme.onPrimary
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowUpward,
                                                contentDescription = "Ask Recall",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(28.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        if (query.isNotBlank() && !isAskingAi) onAsk()
                    }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )

                // Prominent Snap Camera Button right alongside Ask bar
                Surface(
                    onClick = onOpenSnap,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 2.dp,
                    modifier = Modifier.size(52.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = "Snap an item",
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OfflineStatusPill(
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
        )
    ) {
        Text(
            text = "✈️ Offline · Local search & OCR active",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun AiThinkingCard() {
    val infiniteTransition = rememberInfiniteTransition(label = "ai_thinking_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "ai_thinking_alpha"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .padding(16.dp)
                .graphicsLayer { alpha = pulseAlpha },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.2.dp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Searching your memories…",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun QaAnswerCard(
    qaAnswer: QaAnswer,
    onPhotoClick: (IndexedPhoto) -> Unit,
    onCopyAnswer: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                InferenceBadge(
                    source = qaAnswer.source,
                    latencyMs = qaAnswer.latencyMs
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    IconButton(
                        onClick = onCopyAnswer,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy answer",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss answer",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Text(
                text = "“${qaAnswer.query}”",
                style = MaterialTheme.typography.labelMedium,
                fontStyle = FontStyle.Italic,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = qaAnswer.answer,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )

            if (qaAnswer.matchedPhotos.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(top = 2.dp)
                ) {
                    items(
                        items = qaAnswer.matchedPhotos,
                        key = { it.mediaStoreId },
                        contentType = { "cited_photo" }
                    ) { photo ->
                        CitedPhotoThumb(
                            photo = photo,
                            onClick = { onPhotoClick(photo) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CitedPhotoThumb(
    photo: IndexedPhoto,
    onClick: () -> Unit
) {
    val imageUri = remember(photo.contentUri) { Uri.parse(photo.contentUri) }

    AsyncImage(
        model = imageUri,
        contentDescription = photo.summary.ifBlank { photo.displayName },
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
    )
}

@Composable
private fun MediaPermissionBanner(
    onRequestPermission: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "Allow Photo Access",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = "Recall privately organizes your recent photos and screenshots right on your device so you can find prescriptions, orders, prices, and outfits in seconds.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = onRequestPermission,
                shape = RoundedCornerShape(999.dp)
            ) {
                Text("Allow Access")
            }
        }
    }
}

@Composable
private fun ErrorBanner(
    message: String,
    onDismiss: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.size(28.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Dismiss error",
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun EmptyMemoryStateCard(
    isIndexing: Boolean,
    onTriggerScan: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.DocumentScanner,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(28.dp)
                )
            }

            Text(
                text = "Your Photo Memory Starts Here",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Scan your last 30 days of photos and screenshots to search them privately and ask questions anytime.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(4.dp))

            FilledTonalButton(
                onClick = onTriggerScan,
                enabled = !isIndexing,
                shape = RoundedCornerShape(999.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(if (isIndexing) "Scanning Photos…" else "Scan Recent Photos")
            }
        }
    }
}

@Composable
private fun NoMatchesCard(
    query: String,
    onReset: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (query.isNotBlank()) "No matches for “$query”" else "No photos here yet",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Text(
                text = "Tap the arrow in the search bar to ask Recall, or clear your filter.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            TextButton(onClick = onReset) {
                Text("Clear filters")
            }
        }
    }
}
