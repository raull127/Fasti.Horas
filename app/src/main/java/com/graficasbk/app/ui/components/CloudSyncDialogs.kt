package com.graficasbk.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.CloudDownload
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.graficasbk.app.R
import com.graficasbk.app.data.remote.CloudShiftConflict
import com.graficasbk.app.data.remote.PendingCloudUpdate
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.domain.model.WorkShift
import com.graficasbk.app.ui.theme.FastiMonoStyles
import com.graficasbk.app.ui.theme.FastiTheme
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun CloudSyncProgressDialog(
    storeName: String,
    subtitle: String = "Espera un momento.",
    progress: Float? = null
) {
    val infiniteTransition = rememberInfiniteTransition(label = "cloudSyncSpin")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1400, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "cloudSyncIconRotation"
    )

    val isDark = FastiTheme.colors.isDark
    val primaryColor = MaterialTheme.colorScheme.primary
    val connectedGreen = if (isDark) Color(0xFF10B981) else Color(0xFF0D9468)
    val displayStore = storeName.trim().ifBlank { "Tienda conectada" }

    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.72f else 0.50f))
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 330.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                tonalElevation = 0.dp,
                shadowElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .drawBehind {
                            val glowRadius = size.width * 0.55f
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(
                                        primaryColor.copy(alpha = if (isDark) 0.16f else 0.10f),
                                        Color.Transparent
                                    ),
                                    center = Offset(size.width * 0.5f, size.height * 0.40f),
                                    radius = glowRadius
                                ),
                                radius = glowRadius,
                                center = Offset(size.width * 0.5f, size.height * 0.40f)
                            )
                        }
                        .padding(horizontal = 24.dp, vertical = 26.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Cápsula superior: ícono tienda + nombre | 2 enchufes verdes conectados
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = FastiTheme.colors.surfaceContainerLow,
                        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Apartment,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = displayStore,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 160.dp)
                            )
                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(14.dp)
                                    .background(FastiTheme.colors.outlineVariant)
                            )
                            Icon(
                                painter = painterResource(id = R.drawable.ic_plug_connected),
                                contentDescription = "Conectado",
                                tint = connectedGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    // Círculo tonal terracota con ícono Sync girando
                    Box(
                        modifier = Modifier
                            .size(68.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f))
                            .border(
                                width = 1.2.dp,
                                color = primaryColor.copy(alpha = 0.55f),
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Sync,
                            contentDescription = null,
                            tint = primaryColor,
                            modifier = Modifier
                                .size(32.dp)
                                .graphicsLayer { rotationZ = rotation }
                        )
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "Actualizando horarios",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }

                    Spacer(modifier = Modifier.height(2.dp))

                    if (progress != null) {
                        val animatedProgress by animateFloatAsState(
                            targetValue = progress.coerceIn(0.05f, 1f),
                            animationSpec = tween(durationMillis = 280),
                            label = "cloudProgressBar"
                        )
                        LinearProgressIndicator(
                            progress = { animatedProgress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = primaryColor,
                            trackColor = FastiTheme.colors.surfaceContainerHigh,
                            strokeCap = StrokeCap.Round
                        )
                    } else {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = primaryColor,
                            trackColor = FastiTheme.colors.surfaceContainerHigh,
                            strokeCap = StrokeCap.Round
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun CloudUpdateAvailableDialog(
    pending: PendingCloudUpdate,
    onConfirmDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    val isDark = FastiTheme.colors.isDark
    val primaryColor = MaterialTheme.colorScheme.primary
    val spanishLocale = remember { Locale.forLanguageTag("es-AR") }

    val latestDateLabel = remember(pending.days) {
        val maxDate = pending.days.maxOfOrNull { it.date } ?: return@remember null
        val monthName = maxDate.month
            .getDisplayName(TextStyle.FULL, spanishLocale)
            .replaceFirstChar { it.titlecase(spanishLocale) }
        "${maxDate.dayOfMonth} de $monthName"
    }

    val displaySchedulesCount = if (pending.schedulesCount > 0) {
        pending.schedulesCount
    } else {
        pending.days.size
    }
    val schedulesLabel = if (displaySchedulesCount == 1) "planilla" else "planillas"

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.72f else 0.48f))
                .clickable(onClick = onDismiss)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .clickable(enabled = false, onClick = {}),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                tonalElevation = 0.dp,
                shadowElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Cabecera: ícono nube terracota + título/tienda + cerrar X
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        MaterialTheme.colorScheme.primaryContainer.copy(
                                            alpha = if (isDark) 0.75f else 0.90f
                                        )
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = primaryColor.copy(alpha = 0.50f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.CloudDownload,
                                    contentDescription = null,
                                    tint = primaryColor,
                                    modifier = Modifier.size(22.dp)
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(1.dp)
                            ) {
                                Text(
                                    text = "Actualización Horarios",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = pending.storeName.ifBlank { pending.storeId },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = "Cerrar",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(19.dp)
                            )
                        }
                    }

                    // Cápsula resumen: únicamente cantidad de planillas
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        color = FastiTheme.colors.surfaceContainerLow,
                        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 13.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = displaySchedulesCount.toString(),
                                style = FastiMonoStyles.medium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                            Text(
                                text = schedulesLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // Fecha más reciente incluida
                    if (latestDateLabel != null) {
                        Text(
                            text = "Últimos datos: $latestDateLabel",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Botones: Ahora no + Actualizar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = "Ahora no",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Button(
                            onClick = onConfirmDownload,
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primaryColor,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Download,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Actualizar",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class ConflictChoice {
    MANUAL,
    CLOUD
}

@Composable
fun CloudShiftConflictDialog(
    conflict: CloudShiftConflict,
    totalPendingConflicts: Int,
    onKeepManual: () -> Unit,
    onUseCloud: () -> Unit,
    onDecideLater: () -> Unit = {}
) {
    val spanishLocale = remember { Locale.forLanguageTag("es-AR") }
    val shortDateFormatter = remember { DateTimeFormatter.ofPattern("EEE d MMM", spanishLocale) }
    val dateLabel = remember(conflict.date) {
        conflict.date
            .format(shortDateFormatter)
            .replace(".", "")
            .replaceFirstChar { it.titlecase(spanishLocale) }
    }

    var selectedChoice by remember(conflict.date, conflict.employeeLegajo) {
        mutableStateOf(ConflictChoice.CLOUD)
    }

    val isDark = FastiTheme.colors.isDark
    val primaryColor = MaterialTheme.colorScheme.primary

    Dialog(
        onDismissRequest = onDecideLater,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.72f else 0.48f))
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 376.dp),
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                tonalElevation = 0.dp,
                shadowElevation = 16.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Cabecera: círculo terracota + título + texto descriptivo + "- Elegí cuál guardar:"
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Box(
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(
                                    MaterialTheme.colorScheme.primaryContainer.copy(
                                        alpha = if (isDark) 0.75f else 0.90f
                                    )
                                )
                                .border(
                                    width = 1.dp,
                                    color = primaryColor.copy(alpha = 0.50f),
                                    shape = CircleShape
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CompareArrows,
                                contentDescription = null,
                                tint = primaryColor,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Diferencia en horario",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                if (totalPendingConflicts > 1) {
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Text(
                                            text = "$totalPendingConflicts",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = primaryColor,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            Text(
                                text = buildAnnotatedString {
                                    withStyle(
                                        SpanStyle(
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    ) {
                                        append("$dateLabel:")
                                    }
                                    append(" hay ")
                                    withStyle(
                                        SpanStyle(
                                            fontWeight = FontWeight.Bold,
                                            color = primaryColor
                                        )
                                    ) {
                                        append("discrepancias")
                                    }
                                    append(" entre un horario previamente cargado y la planilla descargada.")
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(2.dp))

                            Text(
                                text = "- Elegí cuál guardar:",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    Text(
                        text = "*Después lo podés modificar de nuevo",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // 2 tarjetas comparativas lado a lado
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        ConflictCompareCard(
                            title = "Horario Original",
                            badgeIcon = Icons.Outlined.Edit,
                            badgeText = "Manual",
                            shift = conflict.manualShift,
                            referenceShift = conflict.cloudShift,
                            highlightDifferences = true,
                            selected = selectedChoice == ConflictChoice.MANUAL,
                            onClick = { selectedChoice = ConflictChoice.MANUAL },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )

                        ConflictCompareCard(
                            title = "Planilla Bajada",
                            badgeIcon = Icons.Outlined.Cloud,
                            badgeText = "Online",
                            shift = conflict.cloudShift,
                            referenceShift = conflict.manualShift,
                            highlightDifferences = false,
                            selected = selectedChoice == ConflictChoice.CLOUD,
                            onClick = { selectedChoice = ConflictChoice.CLOUD },
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        )
                    }

                    // Botón principal sólido + "Decidir después"
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Button(
                            onClick = {
                                if (selectedChoice == ConflictChoice.CLOUD) {
                                    onUseCloud()
                                } else {
                                    onKeepManual()
                                }
                            },
                            shape = RoundedCornerShape(999.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = primaryColor,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                        ) {
                            Text(
                                text = if (selectedChoice == ConflictChoice.CLOUD) {
                                    "Usar horario de planilla"
                                } else {
                                    "Mantener horario manual"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        TextButton(onClick = onDecideLater) {
                            Text(
                                text = "Decidir después",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConflictCompareCard(
    title: String,
    badgeIcon: ImageVector,
    badgeText: String,
    shift: WorkShift,
    referenceShift: WorkShift,
    highlightDifferences: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = FastiTheme.colors.isDark
    val primaryColor = MaterialTheme.colorScheme.primary

    val cardBg = if (selected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = if (isDark) 0.34f else 0.50f)
    } else {
        FastiTheme.colors.surfaceContainerLow
    }
    val cardBorder = if (selected) {
        BorderStroke(1.8.dp, primaryColor)
    } else {
        BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
    }
    val dividerColor = if (selected) {
        primaryColor.copy(alpha = 0.28f)
    } else {
        FastiTheme.colors.outlineVariant
    }

    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = cardBg,
        border = cardBorder
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 13.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Título + subtítulo + círculo selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) primaryColor else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = badgeIcon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                ConflictRadioDot(selected = selected)
            }

            // Horario grande en dos líneas (o Franco Off)
            Column(
                modifier = Modifier.padding(vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                if (shift.status == ShiftStatus.OFF) {
                    val statusDiffers = highlightDifferences && referenceShift.status != ShiftStatus.OFF
                    Text(
                        text = "Franco",
                        style = FastiMonoStyles.large.copy(fontSize = 22.sp, lineHeight = 26.sp),
                        fontWeight = FontWeight.Bold,
                        color = if (statusDiffers) primaryColor else MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Off",
                        style = FastiMonoStyles.large.copy(fontSize = 22.sp, lineHeight = 26.sp),
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    val startTime = shift.startTime
                    val endTime = shift.endTime
                    val refStart = if (referenceShift.status == ShiftStatus.WORKING) referenceShift.startTime else null
                    val refEnd = if (referenceShift.status == ShiftStatus.WORKING) referenceShift.endTime else null

                    ConflictTimeLine(
                        time = startTime,
                        otherTime = refStart,
                        highlightDiff = highlightDifferences,
                        primaryColor = primaryColor
                    )
                    ConflictTimeLine(
                        time = endTime,
                        otherTime = refEnd,
                        highlightDiff = highlightDifferences,
                        primaryColor = primaryColor
                    )
                }

                shift.storeName?.takeIf { it.isNotBlank() }?.let { store ->
                    Text(
                        text = store,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
            }

            // Divisor + fila Total
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                HorizontalDivider(color = dividerColor)
                val totalText = if (shift.status == ShiftStatus.OFF) {
                    "—"
                } else {
                    ShiftHoursCalculator.formatDuration(
                        ShiftHoursCalculator.calculateShiftMinutes(shift)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Total",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = totalText,
                        style = FastiMonoStyles.small,
                        fontWeight = FontWeight.Bold,
                        color = if (selected) primaryColor else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}

@Composable
private fun ConflictTimeLine(
    time: LocalTime?,
    otherTime: LocalTime?,
    highlightDiff: Boolean,
    primaryColor: Color
) {
    val defaultColor = MaterialTheme.colorScheme.onSurface
    if (time == null) {
        Text(
            text = "--:--",
            style = FastiMonoStyles.large.copy(fontSize = 23.sp, lineHeight = 28.sp),
            fontWeight = FontWeight.Bold,
            color = defaultColor
        )
        return
    }

    val hourText = "%02d".format(time.hour)
    val minuteText = "%02d".format(time.minute)
    val hourDiffers = highlightDiff && (otherTime == null || otherTime.hour != time.hour)
    val minuteDiffers = highlightDiff && (otherTime == null || otherTime.minute != time.minute)

    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = if (hourDiffers) primaryColor else defaultColor)) {
                append(hourText)
            }
            withStyle(SpanStyle(color = defaultColor)) {
                append(":")
            }
            withStyle(SpanStyle(color = if (minuteDiffers) primaryColor else defaultColor)) {
                append(minuteText)
            }
        },
        style = FastiMonoStyles.large.copy(fontSize = 23.sp, lineHeight = 28.sp),
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false
    )
}

@Composable
private fun ConflictRadioDot(selected: Boolean) {
    val primaryColor = MaterialTheme.colorScheme.primary
    Box(
        modifier = Modifier
            .size(22.dp)
            .clip(CircleShape)
            .border(
                width = 1.8.dp,
                color = if (selected) primaryColor else FastiTheme.colors.outlineVariant,
                shape = CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        if (selected) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(primaryColor)
            )
        }
    }
}