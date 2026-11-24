package com.recall.app.core.ui.components

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.recall.app.core.model.InferenceSource

@Composable
fun InferenceBadge(
    source: InferenceSource,
    modifier: Modifier = Modifier,
    latencyMs: Long? = null
) {
    val (container, content) = when (source) {
        InferenceSource.ON_DEVICE_NANO -> Color(0xFF0D3B2E) to Color(0xFF5EEAD4)
        InferenceSource.CLOUD_FALLBACK -> Color(0xFF1E293B) to Color(0xFF93C5FD)
        InferenceSource.CLOUD_STUDIO -> Color(0xFF2E1065) to Color(0xFFD8B4FE)
        InferenceSource.LOCAL_OCR_ONLY -> Color(0xFF3B2F1E) to Color(0xFFFCD34D)
    }

    val label = if (latencyMs != null && latencyMs > 0) {
        "${source.badgeLabel} · ${latencyMs}ms"
    } else {
        source.badgeLabel
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = container,
        contentColor = content
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}
