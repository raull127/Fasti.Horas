package com.graficasbk.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.graficasbk.app.ui.theme.FastiTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class GlowOrigin {
    TOP_LEFT,
    TOP_CENTER,
    TOP_RIGHT
}

enum class GlowIntensity {
    PRIMARY,
    SUBTLE
}

val LocalSharedAtmosphericGlowActive = compositionLocalOf { false }
val LocalAtmosphericGlowEnabled = compositionLocalOf { true }

// Modo Oscuro (sin cambios)
internal val DarkGlowOrange = Color(0xFFF28B49)
internal val DarkGlowLilac = Color(0xFF8E5CE6)
internal val DarkGlowIndigo = Color(0xFF6366F1)

// Modo Claro calibrado para mayor presencia cálida y lila sobre fondo Soft Warm Stone
internal val LightGlowOrange = Color(0xFFD6642A)
internal val LightGlowLilac = Color(0xFF824DC7)
internal val LightGlowIndigo = Color(0xFF6A5EC4)

internal fun glowModeFactor(isDark: Boolean): Float = if (isDark) 1f else 1.08f
internal fun glowBaseRadiusFactor(isDark: Boolean): Float = if (isDark) 0.45f else 0.50f

private data class GlowSpec(
    val orangeX: Float,
    val orangeY: Float,
    val lilacX: Float,
    val lilacY: Float,
    val indigoX: Float,
    val indigoY: Float
)

private fun GlowOrigin.toSpec(): GlowSpec = when (this) {
    GlowOrigin.TOP_LEFT -> GlowSpec(
        orangeX = 0.10f, orangeY = 0.02f,
        lilacX = 0.08f, lilacY = 0.12f,
        indigoX = 0.25f, indigoY = 0.03f
    )
    GlowOrigin.TOP_CENTER -> GlowSpec(
        orangeX = 0.50f, orangeY = 0.02f,
        lilacX = 0.39f, lilacY = 0.08f,
        indigoX = 0.61f, indigoY = 0.06f
    )
    GlowOrigin.TOP_RIGHT -> GlowSpec(
        orangeX = 0.90f, orangeY = 0.02f,
        lilacX = 0.92f, lilacY = 0.12f,
        indigoX = 0.75f, indigoY = 0.03f
    )
}

@Composable
fun Modifier.atmosphericGlow(
    origin: GlowOrigin,
    intensity: GlowIntensity = GlowIntensity.PRIMARY
): Modifier {
    if (!LocalAtmosphericGlowEnabled.current) return this

    val isDark = FastiTheme.colors.isDark
    val modeFactor = glowModeFactor(isDark)
    val baseRadiusFactor = glowBaseRadiusFactor(isDark)
    val intensityFactor = when (intensity) {
        GlowIntensity.PRIMARY -> 1f
        GlowIntensity.SUBTLE -> 0.56f
    }
    val radiusScale = when (intensity) {
        GlowIntensity.PRIMARY -> 1f
        GlowIntensity.SUBTLE -> 0.68f
    }
    val spec = origin.toSpec()

    val glowOrange = if (isDark) DarkGlowOrange else LightGlowOrange
    val glowLilac = if (isDark) DarkGlowLilac else LightGlowLilac
    val glowIndigo = if (isDark) DarkGlowIndigo else LightGlowIndigo

    val orangeAlpha = (0.22f * intensityFactor * modeFactor).coerceIn(0f, 1f)
    val lilacAlpha = (0.27f * intensityFactor * modeFactor).coerceIn(0f, 1f)
    val indigoAlpha = (0.11f * intensityFactor * modeFactor).coerceIn(0f, 1f)

    return this.drawBehind {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawBehind

        val baseRadius = w * baseRadiusFactor * radiusScale
        val orangeCenter = Offset(w * spec.orangeX, h * spec.orangeY)
        val lilacCenter = Offset(w * spec.lilacX, h * spec.lilacY)
        val indigoCenter = Offset(w * spec.indigoX, h * spec.indigoY)

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glowLilac.copy(alpha = lilacAlpha), Color.Transparent),
                center = lilacCenter,
                radius = baseRadius * 0.96f
            ),
            radius = baseRadius * 0.96f,
            center = lilacCenter
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glowIndigo.copy(alpha = indigoAlpha), Color.Transparent),
                center = indigoCenter,
                radius = baseRadius * 0.74f
            ),
            radius = baseRadius * 0.74f,
            center = indigoCenter
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glowOrange.copy(alpha = orangeAlpha), Color.Transparent),
                center = orangeCenter,
                radius = baseRadius * 0.74f
            ),
            radius = baseRadius * 0.74f,
            center = orangeCenter
        )
    }
}

@Composable
fun Modifier.animatedAtmosphericGlow(
    origin: GlowOrigin,
    intensity: GlowIntensity = GlowIntensity.PRIMARY
): Modifier {
    val glowEnabled = LocalAtmosphericGlowEnabled.current
    val isDark = FastiTheme.colors.isDark
    val spec = origin.toSpec()

    val orangeAnim = tween<Float>(durationMillis = 480, easing = FastOutSlowInEasing)
    val lilacAnim = tween<Float>(durationMillis = 560, easing = FastOutSlowInEasing)
    val indigoAnim = tween<Float>(durationMillis = 520, easing = FastOutSlowInEasing)
    val styleAnim = tween<Float>(durationMillis = 420, easing = FastOutSlowInEasing)
    val colorAnim = tween<Color>(durationMillis = 360, easing = FastOutSlowInEasing)

    // Guardamos los State sin "by" para leer .value solo en drawBehind (0 recomposiciones por frame)
    val enabledAlphaState = animateFloatAsState(
        targetValue = if (glowEnabled) 1f else 0f,
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "glowEnabledAlpha"
    )

    val orangeXState = animateFloatAsState(spec.orangeX, orangeAnim, label = "glowOrangeX")
    val orangeYState = animateFloatAsState(spec.orangeY, orangeAnim, label = "glowOrangeY")
    val lilacXState = animateFloatAsState(spec.lilacX, lilacAnim, label = "glowLilacX")
    val lilacYState = animateFloatAsState(spec.lilacY, lilacAnim, label = "glowLilacY")
    val indigoXState = animateFloatAsState(spec.indigoX, indigoAnim, label = "glowIndigoX")
    val indigoYState = animateFloatAsState(spec.indigoY, indigoAnim, label = "glowIndigoY")

    val orangeColorState = animateColorAsState(
        targetValue = if (isDark) DarkGlowOrange else LightGlowOrange,
        animationSpec = colorAnim,
        label = "glowOrangeColor"
    )
    val lilacColorState = animateColorAsState(
        targetValue = if (isDark) DarkGlowLilac else LightGlowLilac,
        animationSpec = colorAnim,
        label = "glowLilacColor"
    )
    val indigoColorState = animateColorAsState(
        targetValue = if (isDark) DarkGlowIndigo else LightGlowIndigo,
        animationSpec = colorAnim,
        label = "glowIndigoColor"
    )

    val modeFactorState = animateFloatAsState(
        targetValue = glowModeFactor(isDark),
        animationSpec = styleAnim,
        label = "glowModeFactor"
    )
    val baseRadiusFactorState = animateFloatAsState(
        targetValue = glowBaseRadiusFactor(isDark),
        animationSpec = styleAnim,
        label = "glowBaseRadiusFactor"
    )
    val intensityFactorState = animateFloatAsState(
        targetValue = when (intensity) {
            GlowIntensity.PRIMARY -> 1f
            GlowIntensity.SUBTLE -> 0.56f
        },
        animationSpec = styleAnim,
        label = "glowIntensityFactor"
    )
    val radiusScaleState = animateFloatAsState(
        targetValue = when (intensity) {
            GlowIntensity.PRIMARY -> 1f
            GlowIntensity.SUBTLE -> 0.68f
        },
        animationSpec = styleAnim,
        label = "glowRadiusScale"
    )

    // Animación orgánica solo activa cuando el resplandor está encendido (0 consumo si está apagado)
    val twoPi = (2.0 * PI).toFloat()
    val driftAState: State<Float>
    val driftBState: State<Float>
    val breathState: State<Float>

    if (glowEnabled) {
        val infiniteTransition = rememberInfiniteTransition(label = "organicAtmosphericGlow")
        driftAState = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = twoPi,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 11_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "glowDriftA"
        )
        driftBState = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = twoPi,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 15_500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "glowDriftB"
        )
        breathState = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = twoPi,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8_500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "glowBreath"
        )
    } else {
        driftAState = remember { mutableFloatStateOf(0f) }
        driftBState = remember { mutableFloatStateOf(0f) }
        breathState = remember { mutableFloatStateOf(0f) }
    }

    return this.drawBehind {
        val enabledAlpha = enabledAlphaState.value
        if (enabledAlpha <= 0.001f) return@drawBehind

        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@drawBehind

        val a = driftAState.value
        val b = driftBState.value
        val br = breathState.value

        val modeFactor = modeFactorState.value
        val intensityFactor = intensityFactorState.value
        val baseRadius = w * baseRadiusFactorState.value * radiusScaleState.value

        val orangeDx = (cos(a) * 0.028f + sin(b) * 0.012f) * enabledAlpha
        val orangeDy = (sin(a) * 0.018f + cos(b) * 0.008f) * enabledAlpha
        val lilacDx = (sin(b) * 0.032f - cos(a) * 0.010f) * enabledAlpha
        val lilacDy = (cos(b) * 0.022f + sin(br) * 0.008f) * enabledAlpha
        val indigoDx = (cos(b + 1.4f) * 0.026f) * enabledAlpha
        val indigoDy = (sin(a + 2.1f) * 0.016f) * enabledAlpha

        val orangeRadius = (baseRadius * 0.74f * (1f + 0.07f * sin(br))).coerceAtLeast(1f)
        val lilacRadius = (baseRadius * 0.96f * (1f + 0.08f * cos(br + 1.2f))).coerceAtLeast(1f)
        val indigoRadius = (baseRadius * 0.74f * (1f + 0.06f * sin(a + 0.7f))).coerceAtLeast(1f)

        val orangeAlpha = (0.22f * intensityFactor * modeFactor * enabledAlpha * (1f + 0.09f * sin(br))).coerceIn(0f, 1f)
        val lilacAlpha = (0.27f * intensityFactor * modeFactor * enabledAlpha * (1f + 0.10f * cos(br + 1.2f))).coerceIn(0f, 1f)
        val indigoAlpha = (0.11f * intensityFactor * modeFactor * enabledAlpha).coerceIn(0f, 1f)

        val orangeCenter = Offset(w * (orangeXState.value + orangeDx), h * (orangeYState.value + orangeDy))
        val lilacCenter = Offset(w * (lilacXState.value + lilacDx), h * (lilacYState.value + lilacDy))
        val indigoCenter = Offset(w * (indigoXState.value + indigoDx), h * (indigoYState.value + indigoDy))

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(lilacColorState.value.copy(alpha = lilacAlpha), Color.Transparent),
                center = lilacCenter,
                radius = lilacRadius
            ),
            radius = lilacRadius,
            center = lilacCenter
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(indigoColorState.value.copy(alpha = indigoAlpha), Color.Transparent),
                center = indigoCenter,
                radius = indigoRadius
            ),
            radius = indigoRadius,
            center = indigoCenter
        )

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(orangeColorState.value.copy(alpha = orangeAlpha), Color.Transparent),
                center = orangeCenter,
                radius = orangeRadius
            ),
            radius = orangeRadius,
            center = orangeCenter
        )
    }
}

@Composable
fun AtmosphericGlowBox(
    origin: GlowOrigin,
    intensity: GlowIntensity = GlowIntensity.PRIMARY,
    modifier: Modifier = Modifier,
    applyStatusBarsPadding: Boolean = true,
    forceLocalGlow: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val useLocalGlow = forceLocalGlow || !LocalSharedAtmosphericGlowActive.current
    Box(
        modifier = modifier
            .then(
                if (useLocalGlow) {
                    Modifier
                        .background(MaterialTheme.colorScheme.background)
                        .atmosphericGlow(origin = origin, intensity = intensity)
                } else {
                    Modifier
                }
            )
            .then(
                if (applyStatusBarsPadding) Modifier.statusBarsPadding() else Modifier
            ),
        content = content
    )
}