/*
 * Copyright (C) 2026 Project Matrixx
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.axion.compose.rim

import android.animation.ValueAnimator
import android.content.Context
import android.database.ContentObserver
import android.graphics.BlendMode
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.ComposeShader
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.provider.Settings
import android.view.View
import android.view.ViewTreeObserver.OnWindowVisibilityChangeListener
import android.view.animation.LinearInterpolator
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
 * The rim of the quick settings tiles around the cards of a page. It has the same light
 * on it, and the colors of the tiles flow slowly along it. Without the rim of the system it is the
 * same faint line as on the tiles.
 */
class FlowingRim internal constructor(private val host: View) : View.OnAttachStateChangeListener {

    private val context: Context = host.context
    private val resolver = context.contentResolver
    private val customization = AxBlurCustomization.getInstance(context)
    private val refresh = Runnable { load() }
    private val visibility = OnWindowVisibilityChangeListener { updateFlow() }
    private val cards = mutableListOf<Card>()
    private var look: Look? = null
    private var flowing = false
    private val observer =
        object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = load()
        }
    private val flow =
        ValueAnimator.ofFloat(0f, 360f).apply {
            duration = FLOW_DURATION
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            addUpdateListener { animator ->
                val angle = animator.animatedValue as Float
                cards.forEach { it.turn(angle) }
            }
        }

    private fun load() {
        val rim = customization.state.rim
        val colors = if (rim.enabled) flowingColors() else null
        val width = (if (rim.enabled) rim.edgeWidthDp * RIM_WIDTH_SCALE else FAINT_WIDTH_DP)
        val px = width * context.resources.displayMetrics.density
        val look = Look(colors, accent(), px, rim).also { look = it }
        cards.forEach { it.setLook(look) }
        flowing = colors != null
        updateFlow()
    }

    /** The colors only move while someone can see them. */
    private fun updateFlow() {
        if (!flowing || host.windowVisibility != View.VISIBLE) {
            flow.pause()
        } else if (flow.isStarted) {
            flow.resume()
        } else {
            flow.start()
        }
    }

    /** The same order as on the tiles: their own gradient, their own color, then the wallpaper. */
    private fun flowingColors(): IntArray {
        val gradient =
            int(TILE_GRADIENT) == 1 && int(Settings.System.CUSTOM_GRADIENT_COLOR_MODE) == 1
        val start = int(Settings.System.CUSTOM_GRADIENT_START_COLOR)
        val end = int(Settings.System.CUSTOM_GRADIENT_END_COLOR)
        val (first, second, third) =
            when {
                gradient && start != end && start != 0 && end != 0 ->
                    Triple(start, end, ColorUtils.blendARGB(start, end, 0.5f))
                int(Settings.System.QS_TILE_CUSTOM_COLOR_ENABLED) == 1 -> {
                    val color = accent()
                    Triple(color, shiftHue(color, 40f), shiftHue(color, -40f))
                }
                else -> Triple(accent(), system(TERTIARY), system(SECONDARY))
            }
        return listOf(first, second, first, third, first).map { calm(it) }.toIntArray()
    }

    /** The colors of the wallpaper are pale, on a thin line they would all look white. */
    private fun calm(color: Int): Int {
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(color, hsl)
        if (hsl[1] > GREY) hsl[1] = hsl[1].coerceAtLeast(MIN_SATURATION)
        hsl[2] =
            if (context.resources.configuration.isNightModeActive) hsl[2].coerceIn(0.5f, 0.68f)
            else hsl[2].coerceIn(0.35f, 0.5f)
        return ColorUtils.HSLToColor(hsl)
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
        view.viewTreeObserver.addOnWindowVisibilityChangeListener(visibility)
        for (key in OBSERVED) {
            resolver.registerContentObserver(
                Settings.System.getUriFor(key), false, observer, UserHandle.USER_ALL)
        }
        load()
    }

    override fun onViewDetachedFromWindow(view: View) {
        customization.removeListener(refresh)
        view.viewTreeObserver.removeOnWindowVisibilityChangeListener(visibility)
        resolver.unregisterContentObserver(observer)
        flow.cancel()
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
        val colors: IntArray?,
        val faint: Int,
        val width: Float,
        val rim: AxBlurCustomization.Rim,
    )

    /** One rim. It lies over everything that the card draws. */
    internal class Card(private val radius: Float) : Drawable() {
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val rect = RectF()
        private val matrix = Matrix()
        private var flow: SweepGradient? = null
        private var rim: AxBlurCustomization.Rim? = null
        private var angle = 0f

        fun setLook(look: Look) {
            flow = look.colors?.let { SweepGradient(0f, 0f, it, null) }
            rim = look.rim
            updateLight()
            paint.color =
                if (look.colors != null) Color.BLACK
                else ColorUtils.setAlphaComponent(look.faint, FAINT_ALPHA)
            paint.strokeWidth = look.width
            invalidateSelf()
        }

        /** The light of the tiles: brighter on one side, faint along the rest of the outline. */
        private fun updateLight() {
            val colors = flow
            val rim = rim
            if (colors == null || rim == null || bounds.isEmpty) {
                paint.shader = null
                return
            }
            val direction = Math.toRadians(rim.lightAngleDeg.toDouble())
            val x = cos(direction).toFloat()
            val y = -sin(direction).toFloat()
            val reach = (abs(bounds.width() * x) + abs(bounds.height() * y)) / 2f
            val alphas = LIGHT.map { Color.argb((255 * it * rim.strength).toInt(), 0, 0, 0) }
            val light =
                LinearGradient(
                    bounds.exactCenterX() + x * reach,
                    bounds.exactCenterY() + y * reach,
                    bounds.exactCenterX() - x * reach,
                    bounds.exactCenterY() - y * reach,
                    alphas.toIntArray(),
                    LIGHT_STOPS,
                    Shader.TileMode.CLAMP,
                )
            paint.shader = ComposeShader(colors, light, BlendMode.DST_IN)
        }

        override fun onBoundsChange(bounds: Rect) = updateLight()

        fun turn(degrees: Float) {
            angle = degrees
            invalidateSelf()
        }

        override fun draw(canvas: Canvas) {
            val inset = paint.strokeWidth / 2f
            rect.set(bounds)
            rect.inset(inset, inset)
            if (rect.isEmpty || rim == null) return
            flow?.let {
                // Stretched to the card, so that the colors move evenly on long sides too
                matrix.setRotate(angle)
                matrix.postScale(rect.width() / rect.height(), 1f)
                matrix.postTranslate(rect.centerX(), rect.centerY())
                it.setLocalMatrix(matrix)
            }
            canvas.drawRoundRect(rect, radius - inset, radius - inset, paint)
        }

        override fun setAlpha(alpha: Int) {}

        override fun setColorFilter(colorFilter: ColorFilter?) {}

        @Deprecated("Deprecated in Java") override fun getOpacity() = PixelFormat.TRANSLUCENT
    }

    companion object {
        private const val FLOW_DURATION = 14000L
        private const val RIM_WIDTH_SCALE = 1.3f
        private const val FAINT_WIDTH_DP = 0.75f
        private const val FAINT_ALPHA = 82
        private const val GREY = 0.08f
        private const val MIN_SATURATION = 0.5f
        private const val DEFAULT_TILE = 0xFF3A6EA5.toInt()
        private const val TILE_GRADIENT = "qs_tile_gradient"

        private val LIGHT = floatArrayOf(0.9f, 0.4f, 0.22f, 0.5f)
        private val LIGHT_STOPS = floatArrayOf(0f, 0.4f, 0.7f, 1f)

        private val PRIMARY =
            android.R.color.system_primary_dark to android.R.color.system_primary_light
        private val SECONDARY =
            android.R.color.system_secondary_dark to android.R.color.system_secondary_light
        private val TERTIARY =
            android.R.color.system_tertiary_dark to android.R.color.system_tertiary_light

        private val OBSERVED =
            listOf(
                TILE_GRADIENT,
                Settings.System.QS_TILE_CUSTOM_COLOR_ENABLED,
                Settings.System.QS_TILE_CUSTOM_COLOR,
                Settings.System.CUSTOM_GRADIENT_COLOR_MODE,
                Settings.System.CUSTOM_GRADIENT_START_COLOR,
                Settings.System.CUSTOM_GRADIENT_END_COLOR,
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

        private fun shiftHue(color: Int, degrees: Float): Int {
            val hsl = FloatArray(3)
            ColorUtils.colorToHSL(color, hsl)
            hsl[0] = (hsl[0] + degrees + 360f) % 360f
            return ColorUtils.HSLToColor(hsl)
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

/** Draws the rim. Meant for an empty layer over the card, as it is drawn again on every frame. */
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
