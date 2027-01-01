/*
 * Copyright (C) 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.compose.rim

import android.content.Context
import android.database.ContentObserver
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import com.android.internal.graphics.ColorUtils
import com.android.internal.graphics.drawable.AxBlurCustomization
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The soft edge of the quick settings tiles for the cards of a page. It is no line: a lighter tone
 * of the card comes from its edge, mostly from above, and fades into it. Without the rim of the
 * system it is fainter still.
 */
class FlowingRim internal constructor(private val host: View) : View.OnAttachStateChangeListener {

    private val context: Context = host.context
    private val resolver = context.contentResolver
    private val customization = AxBlurCustomization.getInstance(context)
    private val refresh = Runnable { load() }
    private val cards = mutableListOf<Card>()
    private var look: Look? = null
    private val observer =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = load()
        }

    private fun load() {
        val rim = customization.state.rim
        val width = if (rim.enabled) rim.edgeWidthDp else FAINT_WIDTH_DP
        val px = width * GLOW_SCALE * context.resources.displayMetrics.density
        val tone = ColorUtils.blendARGB(accent(), Color.WHITE, WHITENING)
        val look = Look(tone, px, rim).also { look = it }
        cards.forEach { it.setLook(look) }
    }

    private fun accent(): Int =
        if (int(Settings.System.QS_TILE_CUSTOM_COLOR_ENABLED) == 1) {
            val color = int(Settings.System.QS_TILE_CUSTOM_COLOR, DEFAULT_TILE)
            ColorUtils.setAlphaComponent(color, 255)
        } else {
            system(PRIMARY)
        }

    private fun system(color: Pair<Int, Int>) =
        context.getColor(
            if (context.resources.configuration.isNightModeActive) color.first else color.second
        )

    private fun int(key: String, default: Int = 0) =
        Settings.System.getIntForUser(resolver, key, default, UserHandle.USER_CURRENT)

    override fun onViewAttachedToWindow(view: View) {
        customization.addListener(refresh)
        for (key in OBSERVED) {
            resolver.registerContentObserver(
                Settings.System.getUriFor(key), false, observer, UserHandle.USER_ALL)
        }
        load()
    }

    override fun onViewDetachedFromWindow(view: View) {
        customization.removeListener(refresh)
        resolver.unregisterContentObserver(observer)
    }

    internal fun addCard(radius: Float) =
        Card(radius).also { card ->
            look?.let(card::setLook)
            cards += card
        }

    internal fun removeCard(card: Card) {
        cards -= card
    }

    internal class Look(
        val color: Int,
        val width: Float,
        val rim: AxBlurCustomization.Rim,
    )

    /** One rim. It lies over everything that the card draws. */
    internal class Card(private val radius: Float) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val rect = RectF()
        private val outline = Path()
        private var look: Look? = null

        fun setLook(look: Look) {
            this.look = look
            updateLight()
            // Half of it lies outside and is cut off, the other half fades into the card
            paint.strokeWidth = look.width
            paint.maskFilter = BlurMaskFilter(look.width, BlurMaskFilter.Blur.NORMAL)
            invalidateSelf()
        }

        /** The light of the tiles: brighter on one side, faint along the rest of the outline. */
        private fun updateLight() {
            val look = look ?: return
            val rim = look.rim
            if (!rim.enabled || bounds.isEmpty) {
                paint.shader = null
                paint.color = ColorUtils.setAlphaComponent(look.color, FAINT_ALPHA)
                return
            }
            paint.color = Color.BLACK
            val direction = Math.toRadians(rim.lightAngleDeg.toDouble())
            val x = cos(direction).toFloat()
            val y = -sin(direction).toFloat()
            val reach = (abs(bounds.width() * x) + abs(bounds.height() * y)) / 2f
            val colors =
                LIGHT.map {
                    ColorUtils.setAlphaComponent(look.color, (255 * it * rim.strength).toInt())
                }
            paint.shader =
                LinearGradient(
                    bounds.exactCenterX() + x * reach,
                    bounds.exactCenterY() + y * reach,
                    bounds.exactCenterX() - x * reach,
                    bounds.exactCenterY() - y * reach,
                    colors.toIntArray(),
                    LIGHT_STOPS,
                    Shader.TileMode.CLAMP,
                )
        }

        override fun onBoundsChange(bounds: Rect) = updateLight()

        override fun draw(canvas: Canvas) {
            rect.set(bounds)
            if (rect.isEmpty || look == null) return
            outline.rewind()
            outline.addRoundRect(rect, radius, radius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(outline)
            canvas.drawRoundRect(rect, radius, radius, paint)
            canvas.restore()
        }

        override fun setAlpha(alpha: Int) {}

        override fun setColorFilter(colorFilter: ColorFilter?) {}

        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    companion object {
        private const val GLOW_SCALE = 7f
        private const val FAINT_WIDTH_DP = 0.75f
        private const val FAINT_ALPHA = 18
        private const val WHITENING = 0.85f
        private const val DEFAULT_TILE = 0xFF3A6EA5.toInt()

        private val LIGHT = floatArrayOf(0.17f, 0.07f, 0.025f, 0f)
        private val LIGHT_STOPS = floatArrayOf(0f, 0.4f, 0.7f, 1f)

        private val PRIMARY =
            android.R.color.system_primary_dark to android.R.color.system_primary_light

        private val OBSERVED =
            listOf(
                Settings.System.QS_TILE_CUSTOM_COLOR_ENABLED,
                Settings.System.QS_TILE_CUSTOM_COLOR,
            )

        /** Puts the rim around [views], for as long as [host] is on the screen. */
        fun attach(host: View, views: List<View>, radius: Float) {
            val rim = FlowingRim(host)
            for (view in views) {
                val card = rim.addCard(radius)
                val fit = { card.setBounds(0, 0, view.width, view.height) }
                fit()
                view.overlay.add(card)
                view.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> fit() }
            }
            host.addOnAttachStateChangeListener(rim)
            if (host.isAttachedToWindow) rim.onViewAttachedToWindow(host)
        }
    }
}

/** The rim for the cards of a page in Compose, they show it with [flowingRim]. */
@Composable
fun rememberFlowingRim(): FlowingRim {
    val host = LocalView.current
    val rim = remember(host) { FlowingRim(host) }
    DisposableEffect(rim) {
        rim.onViewAttachedToWindow(host)
        onDispose { rim.onViewDetachedFromWindow(host) }
    }
    return rim
}

/** Draws the rim. Meant for an empty layer over the card. */
@Composable
fun Modifier.flowingRim(rim: FlowingRim, corner: Dp): Modifier {
    val radius = with(LocalDensity.current) { corner.toPx() }
    val card = remember(rim, radius) { rim.addCard(radius) }
    var frame by remember { mutableIntStateOf(0) }
    // The card itself does not hold on to it
    val redraw = remember {
        object : Drawable.Callback {
            override fun invalidateDrawable(who: Drawable) {
                frame++
            }

            override fun scheduleDrawable(who: Drawable, what: Runnable, time: Long) {}

            override fun unscheduleDrawable(who: Drawable, what: Runnable) {}
        }
    }
    DisposableEffect(card) {
        card.callback = redraw
        onDispose {
            card.callback = null
            rim.removeCard(card)
        }
    }
    return graphicsLayer().drawBehind {
        frame
        card.setBounds(0, 0, size.width.toInt(), size.height.toInt())
        drawIntoCanvas { card.draw(it.nativeCanvas) }
    }
}
