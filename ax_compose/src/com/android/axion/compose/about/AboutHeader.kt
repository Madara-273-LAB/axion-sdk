/*
 * Copyright (C) 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.compose.about

import android.text.format.DateFormat
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.axion.compose.rim.FlowingRim
import com.android.axion.deviceinfo.BuildInfo
import java.util.Date

private val HeaderHeight = 246.dp

/** The clock, the middle of the wallpaper and the icons stand on this line. */
private val PhoneCenter = 71.dp
private val PhoneWidth = 180.dp
private val WallpaperWidth = 218.dp
private val TextStart = 148.dp

/** Hardly less than the rim is wide, so that there is no gap between them. */
private val RimInset = 1.dp

private const val FADE_STEPS = 12
private const val READABLE = 7f

/**
 * The phone of the user melts into the card: its wallpaper reaches the rim on three sides, and
 * dissolves towards the texts.
 */
@Composable
internal fun AboutHeader(build: BuildInfo, now: Long, rim: FlowingRim) {
    val scheme = MaterialTheme.colorScheme
    val wallpaper by rememberWallpaper()
    AboutCard(rim, Modifier.fillMaxWidth().padding(bottom = CardGap)) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Box {
                Crossfade(
                    targetState = wallpaper,
                    // The rim is not opaque, the picture would shine through
                    modifier =
                        Modifier.matchParentSize()
                            .padding(RimInset)
                            .clip(RoundedCornerShape(CardCorner - RimInset)),
                    label = "Wallpaper",
                ) {
                    if (it != null) HomeScreen(it, now)
                }
                Column(
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(min = HeaderHeight)
                            .padding(start = TextStart, top = 16.dp, end = 10.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    MatrixxLogo()
                    Text(
                        text = build.version,
                        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
                        style =
                            MaterialTheme.typography.displayMedium.copy(
                                fontSize = 42.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                        color = scheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text =
                            listOf(build.codename, "Android ${build.androidVersion}")
                                .filter { it.isNotEmpty() }
                                .joinToString(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text =
                            listOf(build.type, build.maintainer)
                                .filter { it.isNotEmpty() }
                                .joinToString(" · "),
                        modifier =
                            Modifier.padding(top = 14.dp)
                                .clip(CircleShape)
                                .background(scheme.primary.copy(alpha = 0.16f))
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                        style =
                            MaterialTheme.typography.labelMedium.copy(
                                fontWeight = FontWeight.SemiBold
                            ),
                        color = scheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** The edge of the wallpaper goes on as a long shade below the texts, no end can be seen. */
@Composable
private fun HomeScreen(wallpaper: Wallpaper, now: Long) {
    // As high as the header at least, also on a wide screen
    val width = maxOf(WallpaperWidth, HeaderHeight * wallpaper.shape)
    val height = width / wallpaper.shape
    val text = MaterialTheme.colorScheme.onSurface
    val shade = remember(wallpaper, text) { wallpaper.edge.readableBelow(text) }
    Box(Modifier.fillMaxSize().shade(shade)) {
        Box(
            Modifier.width(PhoneWidth).fillMaxHeight().clipToBounds().dissolve(from = 88.dp),
            contentAlignment = Alignment.Center,
        ) {
            wallpaper.picture?.let {
                Image(
                    bitmap = it,
                    contentDescription = null,
                    modifier =
                        Modifier.offset(x = PhoneCenter - PhoneWidth / 2)
                            .requiredSize(width, height),
                    contentScale = ContentScale.Crop,
                )
            }
        }
        Clock(now)
        Dots()
    }
}

/** The same color, only as dark or as bright as the texts on it need. */
private fun Color.readableBelow(text: Color): Color {
    val end = if (text.luminance() > 0.5f) Color.Black else Color.White
    return (0..10).map { lerp(this, end, it / 10f) }.firstOrNull { contrast(it, text) >= READABLE }
        ?: end
}

private fun contrast(one: Color, other: Color): Float {
    val bright = maxOf(one.luminance(), other.luminance())
    val dark = minOf(one.luminance(), other.luminance())
    return (bright + 0.05f) / (dark + 0.05f)
}

@Composable
private fun BoxScope.Clock(now: Long) {
    val context = LocalContext.current
    Text(
        text = remember(now) { DateFormat.getTimeFormat(context).format(Date(now)) },
        modifier =
            Modifier.align(Alignment.TopStart).width(PhoneCenter * 2).padding(top = 20.dp),
        color = Color.White,
        // A part of the picture, it does not grow with the font of the system
        fontSize = with(LocalDensity.current) { 31.dp.toSp() },
        fontWeight = FontWeight.Medium,
        textAlign = TextAlign.Center,
        maxLines = 1,
        style = TextStyle(shadow = Shadow(Color.Black.copy(alpha = 0.4f), blurRadius = 12f)),
    )
}

@Composable
private fun BoxScope.Dots() {
    Column(
        modifier =
            Modifier.align(Alignment.BottomStart).width(PhoneCenter * 2).padding(bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        repeat(2) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                repeat(4) {
                    Spacer(
                        Modifier.size(16.dp)
                            .background(Color.White.copy(alpha = 0.32f), CircleShape)
                    )
                }
            }
        }
    }
}

/** Takes the content away towards the end. */
private fun Modifier.dissolve(from: Dp) =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
        .drawWithCache {
            val mask = softBrush(Color.Black, from.toPx(), size.width)
            onDrawWithContent {
                drawContent()
                drawRect(mask, blendMode = BlendMode.DstIn)
            }
        }

private fun Modifier.shade(color: Color) = drawWithCache {
    val brush = softBrush(color, PhoneCenter.toPx(), size.width)
    onDrawBehind { drawRect(brush) }
}

/** An even gradient looks like an edge where it starts and ends, this one eases in and out. */
private fun softBrush(color: Color, from: Float, to: Float): Brush {
    val stops =
        Array(FADE_STEPS + 1) { step ->
            val x = step / FADE_STEPS.toFloat()
            val gone = x * x * x * (x * (6 * x - 15) + 10)
            x to color.copy(alpha = color.alpha * (1 - gone))
        }
    return Brush.horizontalGradient(*stops, startX = from, endX = to)
}
