/*
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.compose.about

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp

@Composable
internal fun AnimatedMatrixxWordmark(bitmap: ImageBitmap, modifier: Modifier = Modifier) {
    val phase = rememberInfiniteTransition(label = "Matrixx wordmark").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 8000, easing = LinearEasing)),
        label = "Neon sweep",
    )

    Box(modifier) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier
                .matchParentSize()
                .alpha(0.45f)
                .blur(4.dp, BlurredEdgeTreatment.Unbounded)
                .neonSweep(phase, tintAlpha = 1f),
            contentScale = ContentScale.Fit,
        )
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier.matchParentSize().neonSweep(phase, tintAlpha = 0.27f),
            contentScale = ContentScale.Fit,
        )
    }
}

private fun Modifier.neonSweep(phase: State<Float>, tintAlpha: Float): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val emerald = Color(0xFF52FFC4)
        val sweep = Brush.horizontalGradient(
            colors = listOf(emerald, Color(0xFF75C9FF), Color(0xFFB699FF), emerald),
            endX = size.width,
            tileMode = TileMode.Repeated,
        )
        val sweepSize = Size(size.width * 2, size.height)
        onDrawWithContent {
            drawContent()
            // Paint only on the logo's alpha mask. Read the phase during drawing to avoid relayout.
            translate(left = -phase.value * size.width) {
                drawRect(sweep, size = sweepSize, alpha = tintAlpha, blendMode = BlendMode.SrcAtop)
            }
        }
    }
