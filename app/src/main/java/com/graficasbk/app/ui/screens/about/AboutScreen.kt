package com.graficasbk.app.ui.screens.about

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.util.DisplayMetrics
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Smartphone
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graficasbk.app.R
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.ui.components.AtmosphericGlowBox
import com.graficasbk.app.ui.components.GlowIntensity
import com.graficasbk.app.ui.components.GlowOrigin
import com.graficasbk.app.ui.theme.FastiMonoStyles
import com.graficasbk.app.ui.theme.FastiTheme
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt



// Texto plano estático (1 sola constante, 0 I/O, 0 parseo) — editable cuando definamos el detalle de cada versión

private const val APP_CHANGELOG_TEXT = """

v3.0
• Sincronización en la nube: descarga datos automática al abrir la app y actualización manual desde Inicio.
• Nuevo cartel "Actualizando horarios" e indicador visual de conexión (enchufes verde/rojo) junto al lugar de trabajo.
• Prioridad de horarios cargados manualmente y comparador "Diferencia en horario" para hoy y fechas futuras.
• Aislamiento completo por usuario dentro de la misma app (planillas, fotos, historial y tienda independientes) e historial limitado a 100 entradas.
• Menú de Opciones reorganizado en lista por secciones individuales (Sincronización, Recordatorios y Apariencia).
• Mejoras de seguridad/privacidad interna de la app y al conectarse al servidor externo.
• Pestaña "Planillas" con nuevo ícono, botón "Cargar" directo a escaneo, nuevo diálogo de escaneo, tarjeta completa en días vacíos de Mi Calendario y versión en el Splash.
    
v2.9
• Mi Calendario: Tarjeta de detalle actualizada con botones tonales "Ver equipo" y "Editar".
• Datos y Cálculo de Salario: nuevo diseño de tarjetas quincenales, tarjeta "Valor por hora" desplegable (con valores editables por defecto: +150% feriados, +3% antigüedad, -21% descuentos y hora nocturna), botón Guardar en la barra superior y "Detalle del cálculo" desplegable separado por quincena.


v2.8
• Equipo: nueva pastilla "Recargar" y botón Recargar en el visor de foto original para volver a escanear una planilla guardada.
• Equipo: nuevo botón Re-escanear en el visor de graficas en foto para volver a analizar la planilla guardada y abrir Revisar planilla.
• Mi Calendario: indicador amarillo de feriados (sincronizado con los ajustes de Cálculo de Salario) y nuevas notas diarias guardadas por usuario.
• Editar horario: se reemplazó "Versión de planilla" por el campo "Tienda" (Cubre otra tienda opcional) para registrar o editar coberturas manualmente.
• Respaldos .zip y escáner OCR corregidos: se conservan las tiendas a cubrir al exportar/importar .zip, se prioriza el horario asignado cuando el papel marca "Off" por error y se rescatan fechas cortadas verificando con el día de la semana impreso.
• Gestión automática de espacio en fotos: al escanear nuevas planillas se limpian fotos internas con más de 60 días (sin borrar horarios) y al exportar .zip solo se incluyen fotos de hasta 30 días.

v2.7
• Nuevo Cálculo de Salario (BETA) en Datos: estimado mensual y por quincena con valor por hora, horas nocturnas (21:00–06:00) editables, recargo por feriados (+150% editable con calendario de Argentina precargado y ajuste manual de días), presentismo (+14% sobre subtotal bruto), antigüedad, descuentos y detalle completo.
• Rediseño de Datos: tarjeta compacta con Total mensual + quincenas integradas, resumen de salario y bloque unificado de Compartir/Guardar + Gráficas Guardadas.
• Revisar planilla renovada: botón Guardar arriba a la derecha, botón flotante para ver la foto escaneada, tarjeta de control con píldoras semánticas y nuevo ícono de pala (aviso rojo "!!" + pala al llegar a 10h o más).
• Escáner OCR más preciso: corrige automáticamente lecturas de "11:00" cortadas como "1:00"/"01:00" en capturas con cuadrícula, sin afectar horarios nocturnos válidos.
• Equipo: nuevo ícono de pala junto al encabezado HS en la tabla de horarios.

v2.6
• Carga directa de archivos .zip y .json desde WhatsApp o el explorador ("Abrir con Fasti Horas" y "Compartir"), con diálogo de confirmación antes de aplicar cambios.
• Resplandor ambiental con animación orgánica suave y nueva opción en Opciones: Apariencia para activarlo o usar fondo liso.
• Modo claro mejorado: resplandor ambiental con colores cálidos y lila más nítidos, sincronizado con la animación de apertura.
• Menú lateral ajustado en Inicio para alinearse al renglón inferior del encabezado.

v2.5
• Correcciones visuales del ícono de menú y recorrido del resplandor de la Splash Screen.

v2.4
• Inicio renovado: horas semanales arriba a la derecha, botones tonales más limpios y resplandor ambiental refinado en modo oscuro y claro.
• Menú lateral mejorado: alineado debajo del encabezado, cierre deslizando hacia la derecha y botón Menú animado con flecha hacia abajo.
• "Lugar de trabajo (opcional)" trasladado a Perfil de usuario, con botón Guardar en la barra superior.
• Acerca de: añade resolución y memoria RAM del dispositivo, más historial de cambios desplegable.
• Animación de apertura más pausada para mejorar la transición hacia Inicio.

v2.3
• Rediseño visual en modo oscuro y modo claro cálido.
• Mejoras en el escáner offline, coberturas en otra tienda y alertas de jornada.
• Respaldo en .zip con fotos y gestión de Gráficas Guardadas.

v2.0
• Renovación a Fasti Horas con pestañas Inicio, Mi Calendario y Equipo.
• Escaneo offline de planillas, recordatorios configurables y múltiples usuarios.

v1.0
• Versión inicial para cargar horarios, calcular horas trabajadas y consultar resúmenes."""





private fun getScreenResolution(context: Context): String {
    val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as? WindowManager
        ?: return "No disponible"
    val (width, height) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val bounds = windowManager.maximumWindowMetrics.bounds
        bounds.width() to bounds.height()
    } else {
        val metrics = DisplayMetrics()
        @Suppress("DEPRECATION")
        windowManager.defaultDisplay?.getRealMetrics(metrics)
        metrics.widthPixels to metrics.heightPixels
    }
    return if (width > 0 && height > 0) "$width × $height px" else "No disponible"
}

private fun getTotalRamLabel(context: Context): String {
    val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        ?: return "No disponible"
    val memInfo = ActivityManager.MemoryInfo()
    activityManager.getMemoryInfo(memInfo)
    val totalBytes = memInfo.totalMem
    if (totalBytes <= 0L) return "No disponible"
    val gb = totalBytes.toDouble() / (1024.0 * 1024.0 * 1024.0)
    return if (gb >= 1.0) {
        val tenths = (gb * 10.0).roundToInt()
        if (tenths % 10 == 0) {
            "${tenths / 10} GB"
        } else {
            String.format(Locale.forLanguageTag("es-AR"), "%.1f GB", tenths / 10.0)
        }
    } else {
        val mb = (totalBytes.toDouble() / (1024.0 * 1024.0)).roundToInt()
        "$mb MB"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    repository: ScheduleRepository,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val windowInfo = LocalWindowInfo.current
    val currentUser by repository.observeCurrentUser()
        .collectAsStateWithLifecycle(initialValue = null)

    val outerScrollState = rememberScrollState()
    val changelogScrollState = rememberScrollState()
    var isChangelogExpanded by remember { mutableStateOf(false) }

    val changelogChevronRotation by animateFloatAsState(
        targetValue = if (isChangelogExpanded) 180f else 0f,
        animationSpec = tween(220),
        label = "changelogChevron"
    )

    // Altura fija del visor adaptada al tamaño de cada pantalla (~30% del alto, entre 180dp y 280dp)
    val changelogViewerHeight = remember(windowInfo.containerSize.height, density) {
        val screenHeightDp = with(density) { windowInfo.containerSize.height.toDp() }
        (screenHeightDp * 0.30f).coerceIn(180.dp, 280.dp)
    }

    LaunchedEffect(isChangelogExpanded) {
        if (isChangelogExpanded) {
            delay(220)
            outerScrollState.animateScrollTo(outerScrollState.maxValue)
        }
    }

    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull() ?: "1.0"
    }

    val deviceModel = remember {
        val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        if (Build.MODEL.startsWith(manufacturer, ignoreCase = true)) {
            Build.MODEL
        } else {
            "$manufacturer ${Build.MODEL}"
        }
    }
    val androidVersion = remember {
        "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})"
    }
    val screenResolution = remember(context) { getScreenResolution(context) }
    val totalRam = remember(context) { getTotalRamLabel(context) }
    val scrollbarColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)

    AtmosphericGlowBox(
        origin = GlowOrigin.TOP_LEFT,
        intensity = GlowIntensity.SUBTLE,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Text(
                        text = "Acerca de",
                        style = MaterialTheme.typography.headlineSmall
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                ),
                windowInsets = WindowInsets(0, 0, 0, 0)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(outerScrollState)
                    .padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Encabezado con ícono y versión de la aplicación
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 18.dp)
                ) {
                    Surface(
                        modifier = Modifier.size(112.dp),
                        shape = RoundedCornerShape(28.dp),
                        color = Color.Black,
                        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                        shadowElevation = 6.dp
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
                                contentDescription = "Ícono de Fasti Horas",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(scaleX = 1.5f, scaleY = 1.5f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    Text(
                        text = "Fasti Horas",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                    ) {
                        Text(
                            text = "Versión $appVersion",
                            style = FastiMonoStyles.small,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                // Tarjeta 1: Datos del usuario y del dispositivo
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Person,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Usuario",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        InfoRow(
                            label = "Nombre",
                            value = currentUser?.fullName ?: "Sin configurar"
                        )
                        InfoRow(
                            label = "Legajo",
                            value = currentUser?.legajo ?: "-",
                            useMonoValue = true
                        )
                        if (!currentUser?.storeName.isNullOrBlank()) {
                            InfoRow(
                                label = "Lugar de trabajo",
                                value = currentUser?.storeName.orEmpty()
                            )
                        }

                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = FastiTheme.colors.outlineVariant
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Smartphone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = "Dispositivo",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }

                        InfoRow(label = "Modelo", value = deviceModel)
                        InfoRow(label = "Sistema", value = androidVersion)
                        InfoRow(
                            label = "Resolución",
                            value = screenResolution,
                            useMonoValue = true
                        )
                        InfoRow(
                            label = "Memoria RAM",
                            value = totalRam,
                            useMonoValue = true
                        )
                    }
                }

                // Tarjeta 2: Changelog desplegable con visor de texto scrolleable de altura fija
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { isChangelogExpanded = !isChangelogExpanded }
                                .padding(horizontal = 18.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.History,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Historial de cambios",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }

                            Icon(
                                imageVector = Icons.Filled.KeyboardArrowDown,
                                contentDescription = if (isChangelogExpanded) {
                                    "Ocultar historial de cambios"
                                } else {
                                    "Ver historial de cambios"
                                },
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .size(22.dp)
                                    .graphicsLayer { rotationZ = changelogChevronRotation }
                            )
                        }

                        AnimatedVisibility(
                            visible = isChangelogExpanded,
                            enter = expandVertically(animationSpec = tween(220)) + fadeIn(tween(180)),
                            exit = shrinkVertically(animationSpec = tween(200)) + fadeOut(tween(140))
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                HorizontalDivider(color = FastiTheme.colors.outlineVariant)

                                Surface(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(changelogViewerHeight),
                                    shape = RoundedCornerShape(12.dp),
                                    color = FastiTheme.colors.surfaceContainerLow,
                                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .drawWithContent {
                                                drawContent()
                                                val maxScroll = changelogScrollState.maxValue
                                                if (maxScroll > 0) {
                                                    val verticalInset = 8.dp.toPx()
                                                    val trackHeight =
                                                        (size.height - verticalInset * 2f).coerceAtLeast(1f)
                                                    val totalHeight = size.height + maxScroll
                                                    val thumbHeight =
                                                        (trackHeight * (size.height / totalHeight))
                                                            .coerceIn(24.dp.toPx(), trackHeight)
                                                    val scrollFraction =
                                                        changelogScrollState.value.toFloat() / maxScroll.toFloat()
                                                    val thumbOffsetY =
                                                        verticalInset + (trackHeight - thumbHeight) * scrollFraction
                                                    val barWidth = 3.dp.toPx()
                                                    val barPaddingEnd = 5.dp.toPx()
                                                    drawRoundRect(
                                                        color = scrollbarColor,
                                                        topLeft = Offset(
                                                            size.width - barWidth - barPaddingEnd,
                                                            thumbOffsetY
                                                        ),
                                                        size = Size(barWidth, thumbHeight),
                                                        cornerRadius = CornerRadius(
                                                            barWidth / 2f,
                                                            barWidth / 2f
                                                        )
                                                    )
                                                }
                                            }
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .verticalScroll(changelogScrollState)
                                                .padding(
                                                    start = 14.dp,
                                                    top = 12.dp,
                                                    end = 16.dp,
                                                    bottom = 12.dp
                                                )
                                        ) {
                                            Text(
                                                text = APP_CHANGELOG_TEXT,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Leyenda final
                Text(
                    text = "Hecho con ❤\uFE0F por raull127",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp, bottom = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    useMonoValue: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = if (useMonoValue) FastiMonoStyles.small else MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}