package com.recall.app.core.ui.components

import androidx.compose.foundation.isSystemInDarkTheme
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
import java.util.Locale

@Composable
fun InferenceBadge(
    source: InferenceSource,
    modifier: Modifier = Modifier,
    latencyMs: Long? = null
) {
    val isDark = isSystemInDarkTheme()

    val (container, content) = when (source) {
        InferenceSource.ON_DEVICE_NANO -> if (isDark) {
            Color(0xFF17362B) to Color(0xFF6EE7B7)
        } else {
            Color(0xFFE3F1EC) to Color(0xFF1E473B)
        }
        InferenceSource.CLOUD_FALLBACK -> if (isDark) {
            Color(0xFF232830) to Color(0xFFCBD5E1)
        } else {
            Color(0xFFECEFF3) to Color(0xFF334155)
        }
        InferenceSource.CLOUD_STUDIO -> if (isDark) {
            Color(0xFF3F2319) to Color(0xFFF59E7A)
        } else {
            Color(0xFFF8E5DD) to Color(0xFF8C3B22)
        }
        InferenceSource.LOCAL_OCR_ONLY -> if (isDark) {
            Color(0xFF2E2A22) to Color(0xFFE7D3A7)
        } else {
            Color(0xFFF3EEE3) to Color(0xFF5C4B2C)
        }
    }

    val consumerLabel = when (source) {
        InferenceSource.ON_DEVICE_NANO -> "🔒 Private"
        InferenceSource.CLOUD_FALLBACK -> "☁️ Cloud"
        InferenceSource.CLOUD_STUDIO -> "✨ Cloud Studio"
        InferenceSource.LOCAL_OCR_ONLY -> "📱 On-Device"
    }

    val label = if (latencyMs != null && latencyMs > 0L) {
        "$consumerLabel · ${formatLatency(latencyMs)}"
    } else {
        consumerLabel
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
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
        )
    }
}

private fun formatLatency(latencyMs: Long): String {
    return if (latencyMs < 1_000L) {
        "${latencyMs}ms"
    } else {
        String.format(Locale.US, "%.1fs", latencyMs / 1000.0)
    }
}
