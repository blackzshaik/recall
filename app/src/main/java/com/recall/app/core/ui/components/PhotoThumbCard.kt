package com.recall.app.core.ui.components

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.PhotoCategory
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val CompactDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d")

@Composable
fun PhotoThumbCard(
    photo: IndexedPhoto,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val imageUri = remember(photo.contentUri) { Uri.parse(photo.contentUri) }
    val dateLabel = remember(photo.dateTakenMillis) { formatCompactDate(photo.dateTakenMillis) }
    val highlightChip = remember(photo.extractedPrice, photo.orderNumber, photo.merchant) {
        when {
            !photo.extractedPrice.isNullOrBlank() -> photo.extractedPrice
            !photo.orderNumber.isNullOrBlank() -> {
                val raw = photo.orderNumber.trim()
                if (raw.startsWith("#")) raw else "#$raw"
            }
            !photo.merchant.isNullOrBlank() -> photo.merchant
            else -> null
        }
    }

    Card(
        onClick = onClick,
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        ),
        border = BorderStroke(
            width = 1.dp,
            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.05f)
                    .clip(RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                AsyncImage(
                    model = imageUri,
                    contentDescription = photo.summary.ifBlank { photo.displayName },
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Top scrim for category & date readability
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)
                            )
                        )
                )

                // Category pill (top-start)
                CategoryPill(
                    category = photo.category,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(8.dp)
                )

                // Date badge (top-end)
                if (dateLabel.isNotEmpty()) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                        shape = RoundedCornerShape(999.dp),
                        color = Color.Black.copy(alpha = 0.55f),
                        contentColor = Color.White
                    ) {
                        Text(
                            text = dateLabel,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }

                // Highlight price / order chip (bottom-start)
                if (highlightChip != null) {
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(8.dp),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.94f),
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ) {
                        Text(
                            text = highlightChip,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = photo.summary.ifBlank { photo.displayName },
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    minLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InferenceBadge(source = photo.inferenceSource)
                }
            }
        }
    }
}

@Composable
fun CategoryPill(
    category: PhotoCategory,
    modifier: Modifier = Modifier
) {
    val (container, content) = when (category) {
        PhotoCategory.PRESCRIPTION -> Color(0xFF7F1D1D).copy(alpha = 0.88f) to Color(0xFFFECACA)
        PhotoCategory.ORDER_SCREENSHOT -> Color(0xFF1E3A8A).copy(alpha = 0.88f) to Color(0xFFBFDBFE)
        PhotoCategory.PRODUCT_PRICE -> Color(0xFF064E3B).copy(alpha = 0.88f) to Color(0xFFA7F3D0)
        PhotoCategory.WARDROBE -> Color(0xFF581C87).copy(alpha = 0.88f) to Color(0xFFE9D5FF)
        PhotoCategory.RECEIPT -> Color(0xFF78350F).copy(alpha = 0.88f) to Color(0xFFFDE68A)
        PhotoCategory.GENERAL -> Color(0xFF1F2937).copy(alpha = 0.85f) to Color(0xFFE5E7EB)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = container,
        contentColor = content
    ) {
        Text(
            text = category.label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

private fun formatCompactDate(millis: Long): String {
    if (millis <= 0L) return ""
    return runCatching {
        Instant.ofEpochMilli(millis)
            .atZone(ZoneId.systemDefault())
            .format(CompactDateFormatter)
    }.getOrDefault("")
}
