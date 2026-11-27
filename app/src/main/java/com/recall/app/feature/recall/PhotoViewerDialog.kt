package com.recall.app.feature.recall

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.util.LruCache
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.ui.components.toNonZeroPriceOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private val ViewerDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
private val BrightBackdropGlass = Color(0xC214171A)
private val SoftMintHighlight = Color(0xFF7CE8C6)
private val BrightMintHighlight = Color(0xFF8CF2D2)

private val ViewerThumbnailCache = LruCache<String, Bitmap>(24)

private data class AdaptiveBannerPalette(
    val containerColor: Color,
    val borderColor: Color,
    val primaryTextColor: Color,
    val highlightTextColor: Color,
    val secondaryTextColor: Color
)

@Composable
fun PhotoViewerOverlay(
    photos: List<IndexedPhoto>,
    initialPhotoId: Long,
    onActivePhotoChanged: (IndexedPhoto) -> Unit,
    onDismiss: () -> Unit,
    onOpenDetails: (IndexedPhoto) -> Unit,
    modifier: Modifier = Modifier
) {
    if (photos.isEmpty()) return

    val context = LocalContext.current
    val initialPage = remember(initialPhotoId, photos) {
        photos.indexOfFirst { it.mediaStoreId == initialPhotoId }.coerceAtLeast(0)
    }
    val pagerState = rememberPagerState(
        initialPage = initialPage,
        pageCount = { photos.size }
    )

    var currentScale by remember { mutableFloatStateOf(1f) }
    var currentOffset by remember { mutableStateOf(Offset.Zero) }
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var bannerHeightPx by remember { mutableFloatStateOf(0f) }

    val activeIndex = pagerState.currentPage.coerceIn(0, photos.lastIndex)
    val activePhoto = photos[activeIndex]

    LaunchedEffect(pagerState.currentPage, photos) {
        currentScale = 1f
        currentOffset = Offset.Zero
        photos.getOrNull(pagerState.currentPage)?.let(onActivePhotoChanged)
    }

    var sampledBitmap by remember(activePhoto.contentUri) {
        mutableStateOf<Bitmap?>(ViewerThumbnailCache.get(activePhoto.contentUri))
    }
    LaunchedEffect(activePhoto.contentUri) {
        if (sampledBitmap == null) {
            sampledBitmap = loadSmallThumbnailBitmap(context, activePhoto.contentUri, maxDim = 128)
        }
    }

    val scaleBucket = (currentScale * 20f).roundToInt()
    val offsetXBucket = (currentOffset.x / 16f).roundToInt()
    val offsetYBucket = (currentOffset.y / 16f).roundToInt()
    val supportsNativeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    val targetPalette = remember(
        sampledBitmap,
        containerSize,
        bannerHeightPx,
        scaleBucket,
        offsetXBucket,
        offsetYBucket,
        supportsNativeBlur
    ) {
        computeAdaptiveBannerPalette(
            bitmap = sampledBitmap,
            containerSize = containerSize,
            bannerHeightPx = bannerHeightPx,
            scale = currentScale,
            offset = currentOffset,
            supportsNativeBlur = supportsNativeBlur
        )
    }

    val animatedContainerColor by animateColorAsState(
        targetValue = targetPalette.containerColor,
        animationSpec = tween(280),
        label = "banner_container_color"
    )
    val animatedBorderColor by animateColorAsState(
        targetValue = targetPalette.borderColor,
        animationSpec = tween(280),
        label = "banner_border_color"
    )
    val animatedPrimaryTextColor by animateColorAsState(
        targetValue = targetPalette.primaryTextColor,
        animationSpec = tween(280),
        label = "banner_primary_text"
    )
    val animatedHighlightColor by animateColorAsState(
        targetValue = targetPalette.highlightTextColor,
        animationSpec = tween(280),
        label = "banner_highlight_text"
    )
    val animatedSecondaryTextColor by animateColorAsState(
        targetValue = targetPalette.secondaryTextColor,
        animationSpec = tween(280),
        label = "banner_secondary_text"
    )

    val smartHighlight = remember(
        activePhoto.orderNumber,
        activePhoto.merchant,
        activePhoto.extractedPrice,
        activePhoto.garmentColor,
        activePhoto.garmentType,
        activePhoto.garmentStyle,
        activePhoto.category,
        activePhoto.dateTakenMillis
    ) {
        buildSmartHighlight(activePhoto)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged { containerSize = it }
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = currentScale <= 1.02f,
            key = { index -> photos[index].mediaStoreId },
            modifier = Modifier.fillMaxSize()
        ) { page ->
            val pagePhoto = photos[page]
            val pageUri = remember(pagePhoto.contentUri) { Uri.parse(pagePhoto.contentUri) }
            val isCurrentPage = page == pagerState.currentPage
            val pageScale = if (isCurrentPage) currentScale else 1f
            val pageOffset = if (isCurrentPage) currentOffset else Offset.Zero

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(pagePhoto.mediaStoreId, isCurrentPage) {
                        if (!isCurrentPage) return@pointerInput
                        detectTapGestures(
                            onDoubleTap = {
                                if (currentScale > 1.05f) {
                                    currentScale = 1f
                                    currentOffset = Offset.Zero
                                } else {
                                    currentScale = 2.5f
                                    currentOffset = Offset.Zero
                                }
                            }
                        )
                    }
                    .pointerInput(pagePhoto.mediaStoreId, isCurrentPage) {
                        if (!isCurrentPage) return@pointerInput
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                val zoomChange = event.calculateZoom()
                                val panChange = event.calculatePan()

                                val shouldHandle = pressedCount >= 2 ||
                                    currentScale > 1.02f ||
                                    abs(zoomChange - 1f) > 0.01f

                                if (shouldHandle) {
                                    val nextScale = (currentScale * zoomChange).coerceIn(1f, 4f)
                                    if (nextScale <= 1.01f) {
                                        currentScale = 1f
                                        currentOffset = Offset.Zero
                                    } else {
                                        currentScale = nextScale
                                        val maxX = ((containerSize.width * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                        val maxY = ((containerSize.height * (nextScale - 1f)) / 2f).coerceAtLeast(0f)
                                        currentOffset = Offset(
                                            x = (currentOffset.x + panChange.x).coerceIn(-maxX, maxX),
                                            y = (currentOffset.y + panChange.y).coerceIn(-maxY, maxY)
                                        )
                                    }
                                    event.changes.forEach { change ->
                                        if (change.positionChanged()) {
                                            change.consume()
                                        }
                                    }
                                }
                            } while (event.changes.any { it.pressed })
                        }
                    },
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = pageUri,
                    contentDescription = pagePhoto.summary.ifBlank { pagePhoto.displayName },
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = pageScale
                            scaleY = pageScale
                            translationX = pageOffset.x
                            translationY = pageOffset.y
                        }
                )
            }
        }

        // Top bar overlay with subtle gradient scrim, Close button, centered counter pill, and 1x reset
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.68f),
                            Color.Transparent
                        )
                    )
                )
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Surface(
                onClick = onDismiss,
                shape = CircleShape,
                color = Color(0x991A1C1E),
                contentColor = Color.White,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .size(42.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close photo viewer",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(999.dp),
                color = Color(0x8C1A1C1E),
                contentColor = Color.White,
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                modifier = Modifier.align(Alignment.Center)
            ) {
                Text(
                    text = "${activeIndex + 1} / ${photos.size}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp)
                )
            }

            Box(modifier = Modifier.align(Alignment.CenterEnd)) {
                AnimatedVisibility(
                    visible = currentScale > 1.05f,
                    enter = fadeIn(),
                    exit = fadeOut()
                ) {
                    Surface(
                        onClick = {
                            currentScale = 1f
                            currentOffset = Offset.Zero
                        },
                        shape = RoundedCornerShape(999.dp),
                        color = Color(0x991A1C1E),
                        contentColor = Color.White,
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                    ) {
                        Text(
                            text = "1x",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }
        }

        // Bottom floating Adaptive Frosted Blur Glass AI Summary Banner
        val bannerShape = RoundedCornerShape(22.dp)
        val blurredBackdropBitmap = remember(sampledBitmap) { sampledBitmap?.asImageBitmap() }

        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp)
                .onSizeChanged { bannerHeightPx = it.height.toFloat() }
                .clip(bannerShape)
                .border(1.dp, animatedBorderColor, bannerShape)
                .clickable(
                    role = Role.Button,
                    onClick = { onOpenDetails(activePhoto) }
                )
        ) {
            if (supportsNativeBlur && blurredBackdropBitmap != null) {
                Image(
                    bitmap = blurredBackdropBitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .blur(22.dp)
                        .graphicsLayer { alpha = 0.55f }
                )
            }

            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(animatedContainerColor)
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.09f),
                                Color.Transparent
                            )
                        )
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Text(
                        text = activePhoto.summary.ifBlank { activePhoto.displayName },
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = animatedPrimaryTextColor,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = smartHighlight,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = animatedHighlightColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Open photo details",
                        tint = animatedSecondaryTextColor,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Details",
                        style = MaterialTheme.typography.labelSmall,
                        color = animatedSecondaryTextColor
                    )
                }
            }
        }
    }
}

private suspend fun loadSmallThumbnailBitmap(
    context: Context,
    contentUri: String,
    maxDim: Int = 128
): Bitmap? = withContext(Dispatchers.IO) {
    ViewerThumbnailCache.get(contentUri)?.let { return@withContext it }

    val decoded = runCatching {
        val uri = Uri.parse(contentUri)
        val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }
        val rawW = boundsOptions.outWidth
        val rawH = boundsOptions.outHeight
        if (rawW <= 0 || rawH <= 0) return@runCatching null

        var sampleSize = 1
        val largest = max(rawW, rawH)
        while (largest / (sampleSize * 2) >= maxDim) {
            sampleSize *= 2
        }

        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return@runCatching null

        val maxCurrent = max(bitmap.width, bitmap.height)
        if (maxCurrent > maxDim) {
            val ratio = maxDim.toFloat() / maxCurrent.toFloat()
            val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
            val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
            val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
            if (scaled != bitmap) bitmap.recycle()
            scaled
        } else {
            bitmap
        }
    }.getOrNull()

    if (decoded != null) {
        ViewerThumbnailCache.put(contentUri, decoded)
    }
    decoded
}

private fun computeAdaptiveBannerPalette(
    bitmap: Bitmap?,
    containerSize: IntSize,
    bannerHeightPx: Float,
    scale: Float,
    offset: Offset,
    supportsNativeBlur: Boolean
): AdaptiveBannerPalette {
    val defaultDarkGlassAlpha = if (supportsNativeBlur) 0.78f else 0.88f
    if (bitmap == null || bitmap.isRecycled || containerSize.width <= 0 || containerSize.height <= 0) {
        return AdaptiveBannerPalette(
            containerColor = Color(0xFF20242A).copy(alpha = defaultDarkGlassAlpha),
            borderColor = Color.White.copy(alpha = 0.22f),
            primaryTextColor = Color.White,
            highlightTextColor = BrightMintHighlight,
            secondaryTextColor = Color.White.copy(alpha = 0.78f)
        )
    }

    val containerW = containerSize.width.toFloat()
    val containerH = containerSize.height.toFloat()
    val bw = bitmap.width.toFloat().coerceAtLeast(1f)
    val bh = bitmap.height.toFloat().coerceAtLeast(1f)

    // Compute ContentScale.Fit bounds in un-transformed container coordinates
    val fitScale = min(containerW / bw, containerH / bh)
    val fittedW = bw * fitScale
    val fittedH = bh * fitScale
    val baseLeft = (containerW - fittedW) / 2f
    val baseTop = (containerH - fittedH) / 2f

    // Bottom banner screen region
    val effectiveBannerH = bannerHeightPx.coerceAtLeast(containerH * 0.14f)
    val regionTop = (containerH - effectiveBannerH - containerH * 0.03f).coerceIn(0f, containerH)
    val regionBottom = (containerH - containerH * 0.02f).coerceIn(regionTop, containerH)
    val regionLeft = containerW * 0.06f
    val regionRight = containerW * 0.94f

    val cols = 12
    val rows = 6
    var totalLum = 0f
    var sampleCount = 0
    var regionR = 0f
    var regionG = 0f
    var regionB = 0f
    var photoHitCount = 0

    for (rIdx in 0 until rows) {
        val ty = (rIdx + 0.5f) / rows
        val sy = regionTop + (regionBottom - regionTop) * ty
        for (cIdx in 0 until cols) {
            val tx = (cIdx + 0.5f) / cols
            val sx = regionLeft + (regionRight - regionLeft) * tx

            // Inverse graphicsLayer transform (centered pivot)
            val ux = (sx - containerW / 2f - offset.x) / scale + containerW / 2f
            val uy = (sy - containerH / 2f - offset.y) / scale + containerH / 2f

            val nx = (ux - baseLeft) / fittedW
            val ny = (uy - baseTop) / fittedH

            sampleCount++
            if (nx in 0f..1f && ny in 0f..1f) {
                val px = (nx * (bitmap.width - 1)).roundToInt().coerceIn(0, bitmap.width - 1)
                val py = (ny * (bitmap.height - 1)).roundToInt().coerceIn(0, bitmap.height - 1)
                val pixel = bitmap.getPixel(px, py)
                val red = ((pixel shr 16) and 0xFF) / 255f
                val green = ((pixel shr 8) and 0xFF) / 255f
                val blue = (pixel and 0xFF) / 255f
                val lum = 0.2126f * red + 0.7152f * green + 0.0722f * blue
                totalLum += lum
                regionR += red
                regionG += green
                regionB += blue
                photoHitCount++
            }
        }
    }

    val avgLuminance = if (sampleCount > 0) totalLum / sampleCount else 0f

    // Bright/light region behind banner (e.g., white prescription, receipt, or light screenshot)
    if (avgLuminance >= 0.42f) {
        val tintR = if (photoHitCount > 0) regionR / photoHitCount else 0.08f
        val tintG = if (photoHitCount > 0) regionG / photoHitCount else 0.09f
        val tintB = if (photoHitCount > 0) regionB / photoHitCount else 0.10f
        val darkFrosted = Color(
            red = lerpFloat(BrightBackdropGlass.red, tintR * 0.18f, 0.25f),
            green = lerpFloat(BrightBackdropGlass.green, tintG * 0.18f, 0.25f),
            blue = lerpFloat(BrightBackdropGlass.blue, tintB * 0.18f, 0.25f),
            alpha = if (supportsNativeBlur) 0.78f else 0.88f
        )
        return AdaptiveBannerPalette(
            containerColor = darkFrosted,
            borderColor = Color.White.copy(alpha = 0.24f),
            primaryTextColor = Color.White,
            highlightTextColor = SoftMintHighlight,
            secondaryTextColor = Color.White.copy(alpha = 0.82f)
        )
    }

    // Dark region behind banner (including black letterbox bars): elevate to photo-tinted frosted glass
    var photoR = 0f
    var photoG = 0f
    var photoB = 0f
    val grid = 8
    var gridSamples = 0
    for (gy in 0 until grid) {
        val py = ((gy + 0.5f) / grid * (bitmap.height - 1)).roundToInt().coerceIn(0, bitmap.height - 1)
        for (gx in 0 until grid) {
            val px = ((gx + 0.5f) / grid * (bitmap.width - 1)).roundToInt().coerceIn(0, bitmap.width - 1)
            val pixel = bitmap.getPixel(px, py)
            photoR += ((pixel shr 16) and 0xFF) / 255f
            photoG += ((pixel shr 8) and 0xFF) / 255f
            photoB += (pixel and 0xFF) / 255f
            gridSamples++
        }
    }

    val avgR = if (gridSamples > 0) photoR / gridSamples else 0.18f
    val avgG = if (gridSamples > 0) photoG / gridSamples else 0.20f
    val avgB = if (gridSamples > 0) photoB / gridSamples else 0.24f

    val elevatedGlass = Color(
        red = lerpFloat(0.16f, avgR.coerceIn(0.10f, 0.55f), 0.32f),
        green = lerpFloat(0.18f, avgG.coerceIn(0.10f, 0.55f), 0.32f),
        blue = lerpFloat(0.21f, avgB.coerceIn(0.12f, 0.60f), 0.32f),
        alpha = if (supportsNativeBlur) 0.76f else 0.88f
    )

    return AdaptiveBannerPalette(
        containerColor = elevatedGlass,
        borderColor = Color.White.copy(alpha = 0.22f),
        primaryTextColor = Color.White,
        highlightTextColor = BrightMintHighlight,
        secondaryTextColor = Color.White.copy(alpha = 0.78f)
    )
}

private fun lerpFloat(start: Float, end: Float, fraction: Float): Float =
    start + (end - start) * fraction

private fun buildSmartHighlight(photo: IndexedPhoto): String {
    val merchantSuffix = photo.merchant?.trim()?.takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty()

    val order = photo.orderNumber?.trim()?.takeIf { it.isNotEmpty() }
    if (order != null) {
        val cleanOrder = order.removePrefix("#")
        return "Order #$cleanOrder$merchantSuffix"
    }

    val price = photo.extractedPrice.toNonZeroPriceOrNull()
    if (price != null) {
        return "$price$merchantSuffix"
    }

    val colorAndType = listOfNotNull(
        photo.garmentColor?.trim()?.takeIf { it.isNotEmpty() },
        photo.garmentType?.trim()?.takeIf { it.isNotEmpty() }
    ).joinToString(" ")
    if (colorAndType.isNotBlank()) {
        return colorAndType.replaceFirstChar { it.uppercase() }
    }

    val garmentStyle = photo.garmentStyle?.trim()?.takeIf { it.isNotEmpty() }
    if (garmentStyle != null) {
        return garmentStyle.replaceFirstChar { it.uppercase() }
    }

    val formattedDate = formatViewerDate(photo.dateTakenMillis)
    return if (formattedDate.isNotEmpty()) {
        "${photo.category.label} · $formattedDate"
    } else {
        photo.category.label
    }
}

private fun formatViewerDate(millis: Long): String {
    if (millis <= 0L) return ""
    return runCatching {
        Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .format(ViewerDateFormatter)
    }.getOrDefault("")
}
