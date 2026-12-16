package com.parallax.player.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import androidx.media3.common.text.Cue
import com.parallax.player.data.settings.SubtitleStyle

/** Renders the player's current text cues with the user's subtitle style. */
@Composable
fun SubtitleOverlay(cues: List<Cue>, style: SubtitleStyle, liftForControls: Boolean, modifier: Modifier = Modifier) {
    val text = cues.mapNotNull { it.text?.toString()?.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
    if (text.isEmpty()) return
    BoxWithConstraints(modifier.fillMaxSize()) {
        val bottom = maxHeight * style.bottomPaddingFraction + if (liftForControls) 96.dp else 0.dp
        Box(Modifier.align(Alignment.BottomCenter).padding(bottom = bottom, start = 24.dp, end = 24.dp)) {
            Text(
                text,
                textAlign = TextAlign.Center,
                style = TextStyle(
                    color = Color(style.textColor),
                    fontSize = style.sizeSp.sp,
                    fontWeight = if (style.bold) FontWeight.Bold else FontWeight.Medium,
                    lineHeight = (style.sizeSp * 1.25f).sp,
                    shadow = if (style.outline) Shadow(Color.Black, blurRadius = 6f) else null,
                ),
                modifier = Modifier
                    .background(Color.Black.copy(alpha = style.backgroundOpacity), RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}
