package com.recall.app.feature.snap

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.recall.app.core.ai.GarmentAttributes
import com.recall.app.core.ai.TryOnResult
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.InferenceSource
import com.recall.app.core.ui.components.InferenceBadge
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnapScreen(
    viewModel: SnapViewModel,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingTryOnAfterPersonPick by remember { mutableStateOf(false) }
    var selectedMatchIndex by remember(uiState.matchedPhotos) { mutableIntStateOf(0) }
    var localError by remember { mutableStateOf<String?>(null) }

    val triggerTryOnWithUri: (Uri) -> Unit = { uri ->
        scope.launch {
            val personBitmap = withContext(Dispatchers.IO) {
                decodeBitmapFromUri(context, uri, maxDim = 1024)
            }
            if (personBitmap != null) {
                localError = null
                viewModel.runVirtualTryOn(personBitmap)
            } else {
                localError = "Could not load your try-on photo. Please pick another photo."
            }
        }
    }

    val personPhotoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val shouldRun = pendingTryOnAfterPersonPick
        pendingTryOnAfterPersonPick = false
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.setReferencePersonUri(uri.toString())
            if (shouldRun && uiState.snappedBitmap != null) {
                triggerTryOnWithUri(uri)
            }
        }
    }

    val launchPersonPicker: (Boolean) -> Unit = { runAfterPick ->
        pendingTryOnAfterPersonPick = runAfterPick
        personPhotoPicker.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground
                ),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                title = {
                    Column {
                        Text(
                            text = "Snap",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Snap an item to check your closet",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                actions = {
                    if (uiState.snappedBitmap != null) {
                        FilledTonalButton(
                            onClick = {
                                localError = null
                                viewModel.resetSnap()
                            },
                            shape = RoundedCornerShape(999.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.padding(end = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                            Text(
                                text = "New Snap",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Error banner
            val displayError = uiState.errorMessage ?: localError
            if (displayError != null) {
                item(key = "snap_error") {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = displayError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    localError = null
                                    viewModel.clearError()
                                }
                            ) {
                                Text("Dismiss")
                            }
                        }
                    }
                }
            }

            // Step 1: Capture
            val snappedBitmap = uiState.snappedBitmap
            if (snappedBitmap == null) {
                item(key = "snap_capture") {
                    CameraCaptureSection(
                        onBitmapCaptured = { bitmap ->
                            localError = null
                            viewModel.analyzeSnappedBitmap(bitmap)
                        },
                        onGalleryUriSelected = { uri ->
                            scope.launch {
                                val decoded = withContext(Dispatchers.IO) {
                                    decodeBitmapFromUri(context, uri, maxDim = 1024)
                                }
                                if (decoded != null) {
                                    localError = null
                                    viewModel.analyzeSnappedBitmap(decoded)
                                } else {
                                    localError = "Could not load the selected image."
                                }
                            }
                        }
                    )
                }

                item(key = "snap_hybrid_hint") {
                    HybridFlowHintCard()
                }
            } else {
                // Step 2: Snapped Garment + Extracted Attributes
                item(key = "snap_attributes") {
                    SnappedGarmentAnalysisCard(
                        snappedBitmap = snappedBitmap,
                        isAnalyzing = uiState.isAnalyzing,
                        attributes = uiState.garmentAttributes,
                        analysisSource = uiState.analysisSource,
                        analysisLatencyMs = uiState.analysisLatencyMs
                    )
                }

                // AI Verdict ("Do I already own this?")
                if (uiState.comparisonVerdict != null || uiState.isAnalyzing) {
                    item(key = "snap_verdict") {
                        WardrobeVerdictCard(
                            isAnalyzing = uiState.isAnalyzing,
                            verdict = uiState.comparisonVerdict,
                            source = uiState.comparisonSource,
                            latencyMs = uiState.comparisonLatencyMs
                        )
                    }
                }

                // Side-by-Side Comparison Row
                item(key = "snap_comparison") {
                    SideBySideComparisonSection(
                        snappedBitmap = snappedBitmap,
                        matchedPhotos = uiState.matchedPhotos,
                        selectedMatchIndex = selectedMatchIndex.coerceIn(
                            0,
                            (uiState.matchedPhotos.size - 1).coerceAtLeast(0)
                        ),
                        onSelectMatch = { selectedMatchIndex = it },
                        isAnalyzing = uiState.isAnalyzing
                    )
                }

                // Step 3: Virtual Try-On CTA & Result
                item(key = "snap_try_on") {
                    VirtualTryOnSection(
                        referencePersonUri = uiState.referencePersonUri,
                        isGenerating = uiState.isGeneratingTryOn,
                        tryOnResult = uiState.tryOnResult,
                        tryOnSource = uiState.tryOnSource,
                        tryOnLatencyMs = uiState.tryOnLatencyMs,
                        onTryOnClick = {
                            val savedUri = uiState.referencePersonUri
                            if (savedUri.isNullOrBlank()) {
                                launchPersonPicker(true)
                            } else {
                                triggerTryOnWithUri(Uri.parse(savedUri))
                            }
                        },
                        onChangePersonPhotoClick = { launchPersonPicker(false) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HybridFlowHintCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Shop smarter with your closet",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "1. Snap any item in-store to privately check if you already own something similar.\n2. Love it? Tap \"Try it on me\" to preview how it looks on you.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                InferenceBadge(source = InferenceSource.ON_DEVICE_NANO)
                InferenceBadge(source = InferenceSource.CLOUD_STUDIO)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SnappedGarmentAnalysisCard(
    snappedBitmap: Bitmap,
    isAnalyzing: Boolean,
    attributes: GarmentAttributes?,
    analysisSource: InferenceSource?,
    analysisLatencyMs: Long?
) {
    val imageBitmap = remember(snappedBitmap) { snappedBitmap.asImageBitmap() }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Snapped item",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(96.dp)
                        .clip(RoundedCornerShape(16.dp))
                )

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Snapped Item",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    if (analysisSource != null) {
                        InferenceBadge(
                            source = analysisSource,
                            latencyMs = analysisLatencyMs
                        )
                    }

                    if (attributes != null && attributes.description.isNotBlank()) {
                        Text(
                            text = attributes.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    } else if (isAnalyzing) {
                        Text(
                            text = "Noting color, style, and pattern…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (isAnalyzing) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(999.dp))
                )
            }

            if (attributes != null) {
                val chips = listOfNotNull(
                    attributes.type.takeIf { it.isNotBlank() },
                    attributes.color.takeIf { it.isNotBlank() },
                    attributes.pattern.takeIf { it.isNotBlank() },
                    attributes.style.takeIf { it.isNotBlank() }
                )
                if (chips.isNotEmpty()) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        chips.forEach { label ->
                            AssistChip(
                                onClick = {},
                                label = {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WardrobeVerdictCard(
    isAnalyzing: Boolean,
    verdict: String?,
    source: InferenceSource?,
    latencyMs: Long?
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.22f))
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Checkroom,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Do I already own this?",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                }

                if (source != null) {
                    InferenceBadge(
                        source = source,
                        latencyMs = latencyMs
                    )
                }
            }

            if (verdict != null) {
                Text(
                    text = verdict,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            } else if (isAnalyzing) {
                Text(
                    text = "Checking your closet…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun SideBySideComparisonSection(
    snappedBitmap: Bitmap,
    matchedPhotos: List<IndexedPhoto>,
    selectedMatchIndex: Int,
    onSelectMatch: (Int) -> Unit,
    isAnalyzing: Boolean
) {
    val imageBitmap = remember(snappedBitmap) { snappedBitmap.asImageBitmap() }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = "In Your Closet",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )

        if (matchedPhotos.isEmpty()) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Text(
                    text = if (isAnalyzing) {
                        "Looking through your closet photos…"
                    } else {
                        "No close matches found in your closet yet — looks like something new!"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp)
                )
            }
            return
        }

        val activeMatch = matchedPhotos[selectedMatchIndex]

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Left: Snapped Item
            Card(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column {
                    Image(
                        bitmap = imageBitmap,
                        contentDescription = "Snapped item",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.85f)
                    )
                    Text(
                        text = "In-Store Snap",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }

            // Right: Top Matched Closet Photo
            Card(
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.65f))
            ) {
                Column {
                    AsyncImage(
                        model = Uri.parse(activeMatch.contentUri),
                        contentDescription = activeMatch.summary.ifBlank { "Closet match" },
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.85f)
                    )
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "In Your Closet",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        if (activeMatch.summary.isNotBlank()) {
                            Text(
                                text = activeMatch.summary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (matchedPhotos.size > 1) {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                itemsIndexed(
                    items = matchedPhotos,
                    key = { _, item -> item.mediaStoreId }
                ) { index, photo ->
                    val isSelected = index == selectedMatchIndex
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        border = if (isSelected) {
                            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            null
                        },
                        modifier = Modifier
                            .size(width = 76.dp, height = 76.dp)
                            .clickable { onSelectMatch(index) }
                    ) {
                        AsyncImage(
                            model = Uri.parse(photo.contentUri),
                            contentDescription = photo.summary.ifBlank { photo.displayName },
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VirtualTryOnSection(
    referencePersonUri: String?,
    isGenerating: Boolean,
    tryOnResult: TryOnResult?,
    tryOnSource: InferenceSource?,
    tryOnLatencyMs: Long?,
    onTryOnClick: () -> Unit,
    onChangePersonPhotoClick: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var showAfter by remember(tryOnResult) { mutableStateOf(true) }
    var isSavingLook by remember(tryOnResult) { mutableStateOf(false) }
    var isSharingLook by remember(tryOnResult) { mutableStateOf(false) }
    var savedLookToGallery by remember(tryOnResult) { mutableStateOf(false) }
    var saveLookError by remember(tryOnResult) { mutableStateOf<String?>(null) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary
                    )
                    Text(
                        text = "Virtual Try-On",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }

                InferenceBadge(
                    source = tryOnSource ?: InferenceSource.CLOUD_STUDIO,
                    latencyMs = tryOnLatencyMs
                )
            }

            // Saved "Me" reference photo preview right above Try-On CTA
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                    .padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!referencePersonUri.isNullOrBlank()) {
                    AsyncImage(
                        model = Uri.parse(referencePersonUri),
                        contentDescription = "Your saved photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .border(
                                width = 1.5.dp,
                                color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f),
                                shape = CircleShape
                            )
                    )
                } else {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (!referencePersonUri.isNullOrBlank()) {
                            "Using your saved photo"
                        } else {
                            "Add a Photo of You"
                        },
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = if (!referencePersonUri.isNullOrBlank()) {
                            "Ready for instant try-on"
                        } else {
                            "Pick a clear photo of yourself to try this on"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                TextButton(onClick = onChangePersonPhotoClick) {
                    Text(if (!referencePersonUri.isNullOrBlank()) "Change" else "Choose")
                }
            }

            // Primary Try-On CTA button
            Button(
                onClick = onTryOnClick,
                enabled = !isGenerating,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
            ) {
                if (isGenerating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onSecondary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Fitting garment in Cloud Studio…")
                } else {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Try it on me ✨",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            // Smooth pulsing loading status while generating Try-On
            AnimatedVisibility(visible = isGenerating) {
                TryOnGeneratingPulseBanner()
            }

            // Generated Result or Blaze Upgrade / Error Card
            if (tryOnResult != null && !isGenerating) {
                val generatedBitmap = tryOnResult.generatedBitmap
                if (generatedBitmap != null) {
                    val generatedImageBitmap = remember(generatedBitmap) {
                        generatedBitmap.asImageBitmap()
                    }

                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = showAfter,
                            onClick = { showAfter = true },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            label = { Text("Try-On") }
                        )
                        SegmentedButton(
                            selected = !showAfter,
                            onClick = { showAfter = false },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            label = { Text("Original") }
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.8f)
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.Black.copy(alpha = 0.08f))
                    ) {
                        if (showAfter) {
                            Image(
                                bitmap = generatedImageBitmap,
                                contentDescription = "Virtual try-on result",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else if (!referencePersonUri.isNullOrBlank()) {
                            AsyncImage(
                                model = Uri.parse(referencePersonUri),
                                contentDescription = "Original photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        InferenceBadge(
                            source = tryOnSource ?: InferenceSource.CLOUD_STUDIO,
                            latencyMs = tryOnLatencyMs,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(10.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                if (isSavingLook || savedLookToGallery) return@FilledTonalButton
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    isSavingLook = true
                                    saveLookError = null
                                    val saved = withContext(Dispatchers.IO) {
                                        saveTryOnBitmapToGallery(context, generatedBitmap)
                                    }
                                    isSavingLook = false
                                    if (saved) {
                                        savedLookToGallery = true
                                    } else {
                                        saveLookError = "Could not save look to Gallery. Please try again."
                                    }
                                }
                            },
                            enabled = !isSavingLook && !savedLookToGallery,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            when {
                                isSavingLook -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Saving…")
                                }
                                savedLookToGallery -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Saved ✓",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                                else -> {
                                    Icon(
                                        imageVector = Icons.Rounded.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Save Look",
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                if (isSharingLook) return@OutlinedButton
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                scope.launch {
                                    isSharingLook = true
                                    saveLookError = null
                                    val shareUri = withContext(Dispatchers.IO) {
                                        writeTryOnShareFile(context, generatedBitmap)
                                    }
                                    isSharingLook = false
                                    if (shareUri != null) {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "image/png"
                                            putExtra(Intent.EXTRA_STREAM, shareUri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching {
                                            context.startActivity(
                                                Intent.createChooser(shareIntent, "Share Look")
                                            )
                                        }.onFailure {
                                            saveLookError = "No app available to share this image."
                                        }
                                    } else {
                                        saveLookError = "Could not prepare look for sharing."
                                    }
                                }
                            },
                            enabled = !isSharingLook,
                            shape = RoundedCornerShape(999.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (isSharingLook) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Preparing…")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Share Look",
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    saveLookError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    if (!tryOnResult.caption.isNullOrBlank()) {
                        Text(
                            text = tryOnResult.caption,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else if (tryOnResult.requiresBlazeUpgrade) {
                    BlazeQuotaInfoCard(message = tryOnResult.errorMessage)
                } else if (!tryOnResult.errorMessage.isNullOrBlank()) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = tryOnResult.errorMessage,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                            OutlinedButton(onClick = onTryOnClick) {
                                Text("Try Again")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TryOnGeneratingPulseBanner() {
    val infiniteTransition = rememberInfiniteTransition(label = "tryon_generating_pulse")
    val pulseAlpha by infiniteTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tryon_generating_alpha"
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.3f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 11.dp)
                .graphicsLayer { alpha = pulseAlpha },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = "Fitting garment in Cloud Studio…",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun BlazeQuotaInfoCard(message: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = "Cloud Try-On Quota Needed",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Text(
                text = message?.takeIf { it.isNotBlank() }
                    ?: "Virtual Try-On uses Cloud Studio image generation, which requires Firebase Blaze or cloud quota activation. Your private on-device closet matching continues to work offline!",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

private fun decodeBitmapFromUri(
    context: Context,
    uri: Uri,
    maxDim: Int = 1024
): Bitmap? {
    return runCatching {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }

        val rawWidth = boundsOptions.outWidth
        val rawHeight = boundsOptions.outHeight
        if (rawWidth <= 0 || rawHeight <= 0) return null

        var inSampleSize = 1
        while ((rawWidth / inSampleSize) > maxDim * 2 || (rawHeight / inSampleSize) > maxDim * 2) {
            inSampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val decoded = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        val longest = maxOf(decoded.width, decoded.height)
        if (longest <= maxDim) {
            decoded
        } else {
            val ratio = maxDim.toFloat() / longest.toFloat()
            val targetW = (decoded.width * ratio).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(decoded, targetW, targetH, true).also {
                if (it !== decoded) decoded.recycle()
            }
        }
    }.getOrNull()
}

private fun saveTryOnBitmapToGallery(
    context: Context,
    bitmap: Bitmap
): Boolean {
    val resolver = context.contentResolver
    val filename = "Recall_TryOn_${System.currentTimeMillis()}.png"
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, filename)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/RecallTryOn"
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }

    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return false
    return runCatching {
        val written = resolver.openOutputStream(uri)?.use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        } ?: false
        if (!written) {
            resolver.delete(uri, null, null)
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val completeValues = ContentValues().apply {
                put(MediaStore.Images.Media.IS_PENDING, 0)
            }
            resolver.update(uri, completeValues, null, null)
        }
        true
    }.getOrElse {
        runCatching { resolver.delete(uri, null, null) }
        false
    }
}

private fun writeTryOnShareFile(
    context: Context,
    bitmap: Bitmap
): Uri? {
    return runCatching {
        val shareFile = File(context.cacheDir, "tryon_share.png")
        FileOutputStream(shareFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            shareFile
        )
    }.getOrNull()
}
