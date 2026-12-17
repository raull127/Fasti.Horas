package com.graficasbk.app.ui.screens.menu

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graficasbk.app.data.preferences.AppThemeMode
import com.graficasbk.app.data.preferences.NotificationPreferences
import com.graficasbk.app.data.preferences.ThemePreferences
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.notifications.ShiftNotificationHelper
import com.graficasbk.app.notifications.ShiftReminderScheduler
import com.graficasbk.app.ui.components.AtmosphericGlowBox
import com.graficasbk.app.ui.components.GlowIntensity
import com.graficasbk.app.ui.components.GlowOrigin
import com.graficasbk.app.ui.theme.FastiMonoStyles
import com.graficasbk.app.ui.theme.FastiTheme
import kotlinx.coroutines.launch

private enum class OptionsReminderTimeTarget {
    TODAY, TOMORROW
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptionsScreen(
    @Suppress("UNUSED_PARAMETER") repository: ScheduleRepository,
    themePreferences: ThemePreferences,
    notificationPreferences: NotificationPreferences,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val selectedThemeMode by themePreferences.themeMode.collectAsStateWithLifecycle()
    val glowEnabled by themePreferences.glowEnabled.collectAsStateWithLifecycle()
    val notifSettings by notificationPreferences.settings.collectAsStateWithLifecycle()

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var editingReminderTarget by remember { mutableStateOf<OptionsReminderTimeTarget?>(null) }
    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    fun showFeedback(message: String) {
        coroutineScope.launch {
            snackbarHostState.showSnackbar(message)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingNotificationAction
        pendingNotificationAction = null
        if (granted) {
            action?.invoke()
        } else {
            showFeedback("Necesitás permitir las notificaciones para activar recordatorios.")
        }
    }

    fun runWithNotificationPermission(action: () -> Unit) {
        if (ShiftNotificationHelper.hasNotificationPermission(context)) {
            action()
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pendingNotificationAction = action
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }

    AtmosphericGlowBox(
        origin = GlowOrigin.TOP_LEFT,
        intensity = GlowIntensity.SUBTLE,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Text(
                        text = "Opciones",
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
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Tarjeta 1: Recordatorios de horarios
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Recordatorios de horarios",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = FastiTheme.colors.surfaceContainerLow,
                            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                OptionsReminderRow(
                                    title = "Horario de hoy",
                                    subtitle = "Recordatorio con tu horario del día",
                                    enabled = notifSettings.todayReminderEnabled,
                                    hour = notifSettings.todayReminderHour,
                                    minute = notifSettings.todayReminderMinute,
                                    onToggle = { enabled ->
                                        if (enabled) {
                                            runWithNotificationPermission {
                                                notificationPreferences.setTodayReminderEnabled(true)
                                                val s = notificationPreferences.getCurrentSettings()
                                                ShiftReminderScheduler.scheduleTodayReminder(
                                                    context,
                                                    s.todayReminderHour,
                                                    s.todayReminderMinute
                                                )
                                                val t = "%02d:%02d".format(s.todayReminderHour, s.todayReminderMinute)
                                                showFeedback("Recordatorio de hoy activado a las $t.")
                                            }
                                        } else {
                                            notificationPreferences.setTodayReminderEnabled(false)
                                            ShiftReminderScheduler.cancelTodayReminder(context)
                                            showFeedback("Recordatorio de hoy desactivado.")
                                        }
                                    },
                                    onEditTime = { editingReminderTarget = OptionsReminderTimeTarget.TODAY }
                                )

                                HorizontalDivider(
                                    color = FastiTheme.colors.outlineVariant,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                )

                                OptionsReminderRow(
                                    title = "Horario de mañana",
                                    subtitle = "Aviso anticipado del día siguiente",
                                    enabled = notifSettings.tomorrowReminderEnabled,
                                    hour = notifSettings.tomorrowReminderHour,
                                    minute = notifSettings.tomorrowReminderMinute,
                                    onToggle = { enabled ->
                                        if (enabled) {
                                            runWithNotificationPermission {
                                                notificationPreferences.setTomorrowReminderEnabled(true)
                                                val s = notificationPreferences.getCurrentSettings()
                                                ShiftReminderScheduler.scheduleTomorrowReminder(
                                                    context,
                                                    s.tomorrowReminderHour,
                                                    s.tomorrowReminderMinute
                                                )
                                                val t = "%02d:%02d".format(s.tomorrowReminderHour, s.tomorrowReminderMinute)
                                                showFeedback("Recordatorio de mañana activado a las $t.")
                                            }
                                        } else {
                                            notificationPreferences.setTomorrowReminderEnabled(false)
                                            ShiftReminderScheduler.cancelTomorrowReminder(context)
                                            showFeedback("Recordatorio de mañana desactivado.")
                                        }
                                    },
                                    onEditTime = { editingReminderTarget = OptionsReminderTimeTarget.TOMORROW }
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                runWithNotificationPermission {
                                    ShiftReminderScheduler.triggerImmediateTestNotification(context)
                                    showFeedback("Notificación de prueba enviada.")
                                }
                            },
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Send,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Probar notificación ahora",
                                color = MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Tarjeta 2: Apariencia (tema + resplandor ambiental)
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 2.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SettingsBrightness,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Apariencia",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        ThemeOptionRow(
                            icon = Icons.Outlined.LightMode,
                            title = "Modo claro",
                            selected = selectedThemeMode == AppThemeMode.LIGHT,
                            onClick = { themePreferences.setThemeMode(AppThemeMode.LIGHT) }
                        )
                        ThemeOptionRow(
                            icon = Icons.Outlined.DarkMode,
                            title = "Modo oscuro",
                            selected = selectedThemeMode == AppThemeMode.DARK,
                            onClick = { themePreferences.setThemeMode(AppThemeMode.DARK) }
                        )
                        ThemeOptionRow(
                            icon = Icons.Outlined.SettingsBrightness,
                            title = "Automático (sistema)",
                            selected = selectedThemeMode == AppThemeMode.SYSTEM,
                            onClick = { themePreferences.setThemeMode(AppThemeMode.SYSTEM) }
                        )

                        HorizontalDivider(
                            color = FastiTheme.colors.outlineVariant,
                            modifier = Modifier.padding(vertical = 4.dp)
                        )

                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { themePreferences.setGlowEnabled(!glowEnabled) },
                            shape = RoundedCornerShape(12.dp),
                            color = FastiTheme.colors.surfaceContainerLow,
                            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .padding(end = 10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AutoAwesome,
                                        contentDescription = null,
                                        tint = if (glowEnabled) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(
                                            text = "Resplandor ambiental",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Efecto animado en el fondo. Desactivalo para usar un fondo liso.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                                Switch(
                                    checked = glowEnabled,
                                    onCheckedChange = { themePreferences.setGlowEnabled(it) },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                                        uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                        uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        uncheckedBorderColor = FastiTheme.colors.outlineVariant
                                    )
                                )
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }

    editingReminderTarget?.let { target ->
        val (title, initialHour, initialMinute) = when (target) {
            OptionsReminderTimeTarget.TODAY -> Triple(
                "Hora · Horario de hoy",
                notifSettings.todayReminderHour,
                notifSettings.todayReminderMinute
            )
            OptionsReminderTimeTarget.TOMORROW -> Triple(
                "Hora · Horario de mañana",
                notifSettings.tomorrowReminderHour,
                notifSettings.tomorrowReminderMinute
            )
        }
        OptionsReminderTimePickerDialog(
            title = title,
            initialHour = initialHour,
            initialMinute = initialMinute,
            onDismiss = { editingReminderTarget = null },
            onConfirm = { hour, minute ->
                val timeText = "%02d:%02d".format(hour, minute)
                when (target) {
                    OptionsReminderTimeTarget.TODAY -> {
                        notificationPreferences.setTodayReminderTime(hour, minute)
                        if (notificationPreferences.getCurrentSettings().todayReminderEnabled) {
                            ShiftReminderScheduler.scheduleTodayReminder(context, hour, minute)
                        }
                        showFeedback("Hora del recordatorio de hoy: $timeText.")
                    }
                    OptionsReminderTimeTarget.TOMORROW -> {
                        notificationPreferences.setTomorrowReminderTime(hour, minute)
                        if (notificationPreferences.getCurrentSettings().tomorrowReminderEnabled) {
                            ShiftReminderScheduler.scheduleTomorrowReminder(context, hour, minute)
                        }
                        showFeedback("Hora del recordatorio de mañana: $timeText.")
                    }
                }
                editingReminderTarget = null
            }
        )
    }
}

@Composable
private fun OptionsReminderRow(
    title: String,
    subtitle: String,
    enabled: Boolean,
    hour: Int,
    minute: Int,
    onToggle: (Boolean) -> Unit,
    onEditTime: () -> Unit
) {
    val formattedTime = "%02d:%02d".format(hour, minute)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = onToggle,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                    uncheckedBorderColor = FastiTheme.colors.outlineVariant
                )
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Hora del recordatorio",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                onClick = onEditTime,
                shape = RoundedCornerShape(999.dp),
                color = if (enabled) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    FastiTheme.colors.surfaceContainerHigh
                }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = if (enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = formattedTime,
                        style = FastiMonoStyles.small,
                        fontWeight = FontWeight.SemiBold,
                        color = if (enabled) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionsReminderTimePickerDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (hour: Int, minute: Int) -> Unit
) {
    val state = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shape = RoundedCornerShape(24.dp),
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = {
            Box(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                TimePicker(state = state)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(state.hour, state.minute) }) {
                Text("Aceptar", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancelar")
            }
        }
    )
}

@Composable
private fun ThemeOptionRow(
    icon: ImageVector,
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        },
        border = BorderStroke(
            width = if (selected) 1.2.dp else 1.dp,
            color = if (selected) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.75f)
            } else {
                FastiTheme.colors.outlineVariant
            }
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (selected) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            RadioButton(
                selected = selected,
                onClick = onClick
            )
        }
    }
}