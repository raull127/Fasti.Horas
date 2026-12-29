package com.graficasbk.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.graficasbk.app.BuildConfig
import com.graficasbk.app.R
import com.graficasbk.app.ui.theme.FastiTheme
import kotlinx.coroutines.launch

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction

private fun quadBezier(p0: Float, p1: Float, p2: Float, t: Float): Float {
    val u = 1f - t
    return u * u * p0 + 2f * u * t * p1 + t * t * p2
}

@Composable
fun SplashTransitionOverlay(
    onFinished: () -> Unit
) {
    val isDark = FastiTheme.colors.isDark
    val glowEnabled = LocalAtmosphericGlowEnabled.current
    val backgroundColor = MaterialTheme.colorScheme.background
    val titleColor = MaterialTheme.colorScheme.onBackground
    val versionColor = MaterialTheme.colorScheme.onSurfaceVariant
    val borderColor = FastiTheme.colors.outlineVariant

    val glowOrange = if (isDark) DarkGlowOrange else LightGlowOrange
    val glowLilac = if (isDark) DarkGlowLilac else LightGlowLilac
    val glowIndigo = if (isDark) DarkGlowIndigo else LightGlowIndigo
    val modeFactor = glowModeFactor(isDark)
    val endRadiusFactor = glowBaseRadiusFactor(isDark)

    // 0f -> 1f: el glow nace junto al logo, describe un arco hacia la derecha-arriba y llega a TOP_LEFT
    val glowProgress = remember { Animatable(0f) }
    // Escala sutil del logo
    val logoScale = remember { Animatable(0.96f) }
    // Aparición suave del nombre "Fasti Horas" y la versión
    val titleAlpha = remember { Animatable(0f) }
    // Desvanecimiento final del overlay completo hacia la app
    val overlayAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        // Fase 1: recorrido curvo del glow (si está activo) + micro-respiro del logo + título
        val glowJob = if (glowEnabled) {
            launch {
                glowProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 1500, easing = FastOutSlowInEasing)
                )
            }
        } else {
            null
        }
        val scaleJob = launch {
            logoScale.animateTo(
                targetValue = 1.05f,
                animationSpec = tween(durationMillis = 1200, easing = FastOutSlowInEasing)
            )
        }
        val titleJob = launch {
            titleAlpha.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing)
            )
        }

        glowJob?.join()
        scaleJob.join()
        titleJob.join()

        // Fase 2: fundido suave hacia Inicio con leve expansión final
        val exitScaleJob = launch {
            logoScale.animateTo(
                targetValue = 1.12f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            )
        }
        overlayAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
        )
        exitScaleJob.join()
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlayAlpha.value }
            .background(backgroundColor)
            .drawBehind {
                if (!glowEnabled) return@drawBehind
                val w = size.width
                val h = size.height
                if (w <= 0f || h <= 0f) return@drawBehind

                val p = glowProgress.value
                // Converge al nivel exacto de TOP_LEFT en Inicio (sincronizado con AtmosphericGlow)
                val intensity = lerpFloat(0.75f, 1f, p) * modeFactor
                val baseRadius = (w * lerpFloat(0.32f, endRadiusFactor, p)).coerceAtLeast(1f)

                // Curva Bézier: borde derecho del logo -> arco amplio arriba-derecha -> esquina TOP_LEFT
                val orangeCenter = Offset(
                    x = w * quadBezier(0.56f, 0.84f, 0.10f, p),
                    y = h * quadBezier(0.46f, 0.16f, 0.02f, p)
                )
                val lilacCenter = Offset(
                    x = w * quadBezier(0.52f, 0.82f, 0.08f, p),
                    y = h * quadBezier(0.50f, 0.24f, 0.12f, p)
                )
                val indigoCenter = Offset(
                    x = w * quadBezier(0.60f, 0.88f, 0.25f, p),
                    y = h * quadBezier(0.43f, 0.14f, 0.03f, p)
                )

                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowLilac.copy(alpha = (0.27f * intensity).coerceIn(0f, 1f)), Color.Transparent),
                        center = lilacCenter,
                        radius = baseRadius * 0.96f
                    ),
                    radius = baseRadius * 0.96f,
                    center = lilacCenter
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowIndigo.copy(alpha = (0.11f * intensity).coerceIn(0f, 1f)), Color.Transparent),
                        center = indigoCenter,
                        radius = baseRadius * 0.74f
                    ),
                    radius = baseRadius * 0.74f,
                    center = indigoCenter
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(glowOrange.copy(alpha = (0.22f * intensity).coerceIn(0f, 1f)), Color.Transparent),
                        center = orangeCenter,
                        radius = baseRadius * 0.74f
                    ),
                    radius = baseRadius * 0.74f,
                    center = orangeCenter
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.graphicsLayer {
                val s = logoScale.value
                scaleX = s
                scaleY = s
            }
        ) {
            Surface(
                modifier = Modifier.size(104.dp),
                shape = RoundedCornerShape(26.dp),
                color = Color.Black,
                border = BorderStroke(1.dp, borderColor),
                shadowElevation = 8.dp
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_background),
                        contentDescription = null,
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(scaleX = 1.5f, scaleY = 1.5f)
                    )
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_foreground),
                        contentDescription = "Fasti Horas",
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer(scaleX = 1.5f, scaleY = 1.5f)
                    )
                }
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                }
            ) {
                Text(
                    text = "Fasti Horas",
                    style = MaterialTheme.typography.headlineMedium,
                    color = titleColor
                )
                Text(
                    text = "v${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.labelMedium,
                    color = versionColor
                )
            }
        }
    }
}