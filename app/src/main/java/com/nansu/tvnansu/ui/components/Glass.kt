package com.nansu.tvnansu.ui.components

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.nansu.tvnansu.ui.theme.Palette
import com.nansu.tvnansu.ui.theme.Type

/**
 * Glass, the Apple TV way: translucent white over a blurred, dimmed picture.
 * Android TV can't blur what is behind a view, so the picture itself is blurred
 * ([AmbientBackdrop]) and the panels on top are translucent with a fine edge.
 */
object Glass {
    val Fill = Color.White.copy(alpha = 0.07f)
    val FillStrong = Color.White.copy(alpha = 0.14f)
    val Edge = Color.White.copy(alpha = 0.12f)
    val Shape = RoundedCornerShape(16.dp)
}

/** Glass panel background: fill and edge. */
fun Modifier.glass(shape: androidx.compose.ui.graphics.Shape = Glass.Shape, strong: Boolean = false): Modifier =
    this
        .clip(shape)
        .background(if (strong) Glass.FillStrong else Glass.Fill)
        .border(BorderStroke(1.dp, Glass.Edge), shape)

/**
 * The screen's background: the current artwork, very blurred and dimmed, so the
 * colours of what is in focus wash behind everything. The image is asked for tiny
 * (so it is already soft on any TV) and blurred again where Android allows it.
 */
@Composable
fun AmbientBackdrop(image: String?, modifier: Modifier = Modifier, strength: Float = 0.5f) {
    val ctx = LocalContext.current
    Box(modifier.fillMaxSize().background(Palette.Bg)) {
        Crossfade(targetState = image, animationSpec = tween(900), label = "ambient") { img ->
            if (!img.isNullOrBlank()) {
                val request = remember(img) { ImageRequest.Builder(ctx).data(img).size(160, 90).build() }
                AsyncImage(
                    model = request,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = strength }
                        .blur(48.dp, BlurredEdgeTreatment.Rectangle),
                )
            }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Palette.Bg.copy(alpha = 0.30f),
                        0.5f to Palette.Bg.copy(alpha = 0.72f),
                        1f to Palette.Bg.copy(alpha = 0.96f),
                    )
                )
        )
    }
}

/** An empty place in Mis canales: a glass card with a plus. */
@Composable
fun EmptySlotArt(label: String?, plusSize: Dp = 40.dp) {
    Box(
        Modifier
            .fillMaxSize()
            .background(Glass.Fill)
            .border(BorderStroke(1.5.dp, Color.White.copy(alpha = 0.16f)), CardShape),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                Modifier
                    .size(plusSize)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Text("+", style = Type.Title, color = Palette.Text, textAlign = TextAlign.Center)
            }
            if (label != null) {
                Spacer(Modifier.height(8.dp))
                Text(label, style = Type.Caption, color = Palette.TextDim)
            }
        }
    }
}
