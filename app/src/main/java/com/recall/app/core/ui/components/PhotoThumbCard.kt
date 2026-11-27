package com.recall.app.core.ui.components

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.recall.app.core.model.IndexedPhoto
import com.recall.app.core.model.PhotoCategory

@Composable
fun PhotoThumbCard(
    photo: IndexedPhoto,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val imageUri = remember(photo.contentUri) { Uri.parse(photo.contentUri) }
    val subtleHighlight = remember(photo.extractedPrice, photo.orderNumber) {
        val displayPrice = photo.extractedPrice.toNonZeroPriceOrNull()
        when {
            displayPrice != null -> displayPrice
            !photo.orderNumber.isNullOrBlank() -> {
                val raw = photo.orderNumber.trim()
                if (raw.startsWith("#")) raw else "#$raw"
            }
            else -> null
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .aspectRatio(0.82f)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
    ) {
        AsyncImage(
            model = imageUri,
            contentDescription = photo.summary.ifBlank { photo.displayName },
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        if (subtleHighlight != null) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(8.dp),
                shape = RoundedCornerShape(999.dp),
                color = Color.Black.copy(alpha = 0.56f),
                contentColor = Color.White
            ) {
                Text(
                    text = subtleHighlight,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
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
