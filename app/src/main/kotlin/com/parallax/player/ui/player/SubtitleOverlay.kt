package com.parallax.player.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.parallax.player.data.settings.SubtitleStyle

/**
 * Renders the current subtitle lines with the user's style. A second subtitle, when loaded, sits
 * just above the main one in a smaller size.
 */
@Composable
fun SubtitleOverlay(text: OverlayText, style: SubtitleStyle, liftForControls: Boolean, modifier: Modifier = Modifier) {
    if (text.primary.isEmpty() && text.secondary.isEmpty()) return
    BoxWithConstraints(modifier.fillMaxSize()) {
        val bottom = maxHeight * style.bottomPaddingFraction + if (liftForControls) 96.dp else 0.dp
        Column(
            Modifier.align(Alignment.BottomCenter).padding(bottom = bottom, start = 24.dp, end = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (text.secondary.isNotEmpty()) Line(text.secondary, style, style.sizeSp * 0.8f, Color(0xFFFFE082))
            if (text.primary.isNotEmpty()) Line(text.primary, style, style.sizeSp, Color(style.textColor))
        }
    }
}

@Composable
private fun Line(text: String, style: SubtitleStyle, sizeSp: Float, color: Color) {
    Text(
        text,
        textAlign = TextAlign.Center,
        style = TextStyle(
            color = color,
            fontSize = sizeSp.sp,
            fontWeight = if (style.bold) FontWeight.Bold else FontWeight.Medium,
            lineHeight = (sizeSp * 1.25f).sp,
            shadow = if (style.outline) Shadow(Color.Black, blurRadius = 6f) else null,
        ),
        modifier = Modifier
            .background(Color.Black.copy(alpha = style.backgroundOpacity), RoundedCornerShape(6.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}
