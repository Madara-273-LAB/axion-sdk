/*
 * Copyright (C) 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.compose.about

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.android.axion.compose.rim.FlowingRim
import com.android.axion.compose.rim.flowingRim

internal val CardCorner = 24.dp
internal val CardPadding = 16.dp
internal val CardGap = 6.dp
private val CardShadow = 2.dp

private val NUMBER_WITH_UNIT = Regex("^([\\d.,]+)[\\s\u00A0\u202F]+(\\D+)$")

/** Closer to the page in the dark than the cards of the theme, which looked too bright here. */
@Composable
private fun cardColor(): Color {
    val color = MaterialTheme.colorScheme.surfaceBright
    return if (isSystemInDarkTheme()) lerp(color, pageColor(), 0.45f) else color
}

/**
 * The ground of every card, in one even color. Only the card with a [rim], the one of the
 * wallpaper, is shaded: it gets a little darker away from the light in the top corner, and the rim
 * flows on a layer of its own above the content.
 */
@Composable
internal fun AboutCard(
    modifier: Modifier = Modifier,
    rim: FlowingRim? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val color = cardColor()
    val shape = RoundedCornerShape(CardCorner)
    val dark = isSystemInDarkTheme()
    val shade =
        remember(color, dark) {
            Brush.linearGradient(
                0f to lerp(color, Color.White, if (dark) 0.035f else 0f),
                0.45f to color,
                1f to lerp(color, Color.Black, if (dark) 0.1f else 0.03f),
            )
        }
    Box(
        modifier
            .then(
                if (rim != null) {
                    Modifier.shadow(CardShadow, shape, clip = false).clip(shape).background(shade)
                } else {
                    Modifier.clip(shape).background(color)
                }
            )
            .then(
                if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick)
                else Modifier
            )
    ) {
        content()
        rim?.let { Spacer(Modifier.matchParentSize().flowingRim(it, CardCorner)) }
    }
}

@Composable
internal fun FactCard(
    fact: Fact,
    open: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AboutCard(modifier, onClick = onClick) {
        Column(Modifier.fillMaxWidth().padding(CardPadding)) {
            CardHeader(fact.icon, fact.title, open)
            Text(
                text = valueText(fact.value),
                modifier = Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = fact.summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            fact.fraction?.let { Bar(it, Modifier.padding(top = 10.dp)) }
        }
    }
}

@Composable
internal fun CardHeader(icon: ImageVector, title: String, open: Boolean) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "Arrow")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = title,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Icon(
            imageVector = Icons.Outlined.KeyboardArrowDown,
            contentDescription = null,
            modifier = Modifier.size(20.dp).rotate(turn),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The number stands out, its unit is smaller. */
@Composable
private fun valueText(value: String): AnnotatedString {
    val (number, unit) =
        NUMBER_WITH_UNIT.find(value)?.destructured ?: return AnnotatedString(value)
    val small =
        SpanStyle(
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
    return buildAnnotatedString {
        append(number)
        withStyle(small) { append("\u00A0$unit") }
    }
}

@Composable
private fun Bar(fraction: Float, modifier: Modifier = Modifier) {
    val color = MaterialTheme.colorScheme.primary
    Box(
        modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(color.copy(alpha = 0.18f))
    ) {
        Box(
            Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f))
                .fillMaxHeight()
                .clip(CircleShape)
                .background(color)
        )
    }
}

/** Unfolds under the card that it belongs to, and leaves no gap when it is folded. */
@Composable
internal fun ColumnScope.Details(visible: Boolean, details: List<Detail>) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        val scheme = MaterialTheme.colorScheme
        DetailList(
            details,
            Modifier.padding(bottom = CardGap)
                .clip(RoundedCornerShape(CardCorner))
                .background(scheme.primary.copy(alpha = 0.1f).compositeOver(cardColor())),
        )
    }
}

@Composable
internal fun DetailList(details: List<Detail>, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = CardPadding, vertical = 6.dp)) {
        details.forEachIndexed { index, detail ->
            if (index > 0) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.14f)
                )
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 11.dp)) {
                Text(
                    text = detail.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(16.dp))
                Text(
                    text = detail.value,
                    modifier = Modifier.weight(1f),
                    style =
                        MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}
