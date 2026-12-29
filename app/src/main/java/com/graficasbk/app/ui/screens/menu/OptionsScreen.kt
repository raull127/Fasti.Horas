package com.graficasbk.app.ui.screens.menu

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DarkMode
import androidx.compose.material.icons.outlined.LightMode
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.SettingsBrightness
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graficasbk.app.BuildConfig
import com.graficasbk.app.R
import com.graficasbk.app.data.preferences.AppThemeMode
import com.graficasbk.app.data.preferences.NotificationPreferences
import com.graficasbk.app.data.preferences.NotificationSettings
import com.graficasbk.app.data.preferences.OnboardingPreferences
import com.graficasbk.app.data.preferences.ThemePreferences
import com.graficasbk.app.data.preferences.TutorialTab
import com.graficasbk.app.data.remote.CloudApiResult
import com.graficasbk.app.data.remote.CloudConnectionStatus
import com.graficasbk.app.data.remote.CloudSyncManager
import com.graficasbk.app.data.remote.CloudSyncPreferences
import com.graficasbk.app.data.remote.CloudSyncSettings
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.notifications.ShiftNotificationHelper
import com.graficasbk.app.notifications.ShiftReminderScheduler
import com.graficasbk.app.ui.components.AtmosphericGlowBox
import com.graficasbk.app.ui.components.GlowIntensity
import com.graficasbk.app.ui.components.GlowOrigin
import com.graficasbk.app.ui.theme.FastiMonoStyles
import com.graficasbk.app.ui.theme.FastiTheme
import kotlinx.coroutines.launch

private enum class OptionsSection {
    CLOUD_SYNC,
    REMINDERS,
    APPEARANCE,
    TUTORIALS
}

private enum class OptionsReminderTimeTarget {
    TODAY, TOMORROW
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptionsScreen(
    repository: ScheduleRepository,
    themePreferences: ThemePreferences,
    notificationPreferences: NotificationPreferences,
    onboardingPreferences: OnboardingPreferences,
    cloudSyncPreferences: CloudSyncPreferences,
    cloudSyncManager: CloudSyncManager,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val currentUser by repository.observeCurrentUser().collectAsStateWithLifecycle(initialValue = null)
    val selectedThemeMode by themePreferences.themeMode.collectAsStateWithLifecycle()
    val glowEnabled by themePreferences.glowEnabled.collectAsStateWithLifecycle()
    val notifSettings by notificationPreferences.settings.collectAsStateWithLifecycle()
    val dismissedTutorialKeys by onboardingPreferences.dismissedKeys.collectAsStateWithLifecycle()
    val cloudSettings by cloudSyncPreferences.settings.collectAsStateWithLifecycle()
    val cloudConnectionStatus by cloudSyncPreferences.connectionStatus.collectAsStateWithLifecycle()

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var activeSection by remember { mutableStateOf<OptionsSection?>(null) }
    var editingReminderTarget by remember { mutableStateOf<OptionsReminderTimeTarget?>(null) }
    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    BackHandler(enabled = activeSection != null) {
        activeSection = null
    }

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

    val tutorialsSubtitle = remember(currentUser?.legajo, dismissedTutorialKeys) {
        val legajo = currentUser?.legajo
        if (legajo.isNullOrBlank()) {
            "Guías rápidas por pestaña"
        } else {
            val total = TutorialTab.entries.size
            val active = TutorialTab.entries.count { tab ->
                onboardingPreferences.isTabEnabled(
                    dismissed = dismissedTutorialKeys,
                    legajo = legajo,
                    tab = tab
                )
            }
            when (active) {
                0 -> "Todos desactivados"
                total -> "Todos activos ($active de $total)"
                else -> "$active de $total activos"
            }
        }
    }

    val topBarTitle = when (activeSection) {
        null -> "Ajustes"
        OptionsSection.CLOUD_SYNC -> "Sincronización en la nube"
        OptionsSection.REMINDERS -> "Recordatorios de horarios"
        OptionsSection.APPEARANCE -> "Apariencia"
        OptionsSection.TUTORIALS -> "Tutoriales"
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
                        text = topBarTitle,
                        style = MaterialTheme.typography.headlineSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (activeSection != null) {
                                activeSection = null
                            } else {
                                onNavigateBack()
                            }
                        }
                    ) {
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

            AnimatedContent(
                targetState = activeSection,
                transitionSpec = {
                    fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
                },
                label = "optionsSectionTransition",
                modifier = Modifier.weight(1f)
            ) { section ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (section) {
                        null -> {
                            OptionsMenuListCard(
                                cloudSettings = cloudSettings,
                                notifSettings = notifSettings,
                                selectedThemeMode = selectedThemeMode,
                                glowEnabled = glowEnabled,
                                tutorialsSubtitle = tutorialsSubtitle,
                                onSelectSection = { activeSection = it }
                            )
                        }

                        OptionsSection.CLOUD_SYNC -> {
                            CloudSyncOptionsCard(
                                cloudSettings = cloudSettings,
                                connectionStatus = cloudConnectionStatus,
                                isClientConfigured = cloudSyncManager.isClientConfigured,
                                uploadEnabled = BuildConfig.CLOUD_UPLOAD_ENABLED,
                                onVerifyReader = { storeId, password ->
                                    cloudSyncManager.verifyAndSaveReaderCredentials(storeId, password)
                                },
                                onVerifyEditor = { storeId, editorPassword ->
                                    cloudSyncManager.verifyAndSaveEditorCredentials(storeId, editorPassword)
                                },
                                onClearCredentials = {
                                    cloudSyncPreferences.clearCredentials()
                                    showFeedback("Datos de conexión eliminados.")
                                },
                                onShowFeedback = ::showFeedback
                            )
                        }

                        OptionsSection.REMINDERS -> {
                            RemindersOptionsCard(
                                notifSettings = notifSettings,
                                onToggleToday = { enabled ->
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
                                onEditTodayTime = { editingReminderTarget = OptionsReminderTimeTarget.TODAY },
                                onToggleTomorrow = { enabled ->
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
                                onEditTomorrowTime = { editingReminderTarget = OptionsReminderTimeTarget.TOMORROW },
                                onSendTestNotification = {
                                    runWithNotificationPermission {
                                        ShiftReminderScheduler.triggerImmediateTestNotification(context)
                                        showFeedback("Notificación de prueba enviada.")
                                    }
                                }
                            )
                        }

                        OptionsSection.APPEARANCE -> {
                            AppearanceOptionsCard(
                                selectedThemeMode = selectedThemeMode,
                                glowEnabled = glowEnabled,
                                onSelectThemeMode = { themePreferences.setThemeMode(it) },
                                onToggleGlow = { themePreferences.setGlowEnabled(it) }
                            )
                        }

                        OptionsSection.TUTORIALS -> {
                            TutorialsSectionContent(
                                repository = repository,
                                onboardingPreferences = onboardingPreferences
                            )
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
private fun OptionsMenuListCard(
    cloudSettings: CloudSyncSettings,
    notifSettings: NotificationSettings,
    selectedThemeMode: AppThemeMode,
    glowEnabled: Boolean,
    tutorialsSubtitle: String,
    onSelectSection: (OptionsSection) -> Unit
) {
    val cloudSubtitle = if (cloudSettings.hasReaderConfig) {
        buildString {
            val label = cloudSettings.verifiedStoreName.ifBlank { cloudSettings.storeId }
            append("Conectado a $label")
            if (BuildConfig.CLOUD_UPLOAD_ENABLED && cloudSettings.hasEditorConfig) {
                append(" · Editor")
            }
        }
    } else {
        "Configurá el código de tu tienda y contraseña"
    }

    val remindersSubtitle = buildString {
        val activeParts = mutableListOf<String>()
        if (notifSettings.todayReminderEnabled) {
            activeParts.add(
                "Hoy %02d:%02d".format(
                    notifSettings.todayReminderHour,
                    notifSettings.todayReminderMinute
                )
            )
        }
        if (notifSettings.tomorrowReminderEnabled) {
            activeParts.add(
                "Mañana %02d:%02d".format(
                    notifSettings.tomorrowReminderHour,
                    notifSettings.tomorrowReminderMinute
                )
            )
        }
        if (activeParts.isEmpty()) {
            append("Desactivados")
        } else {
            append(activeParts.joinToString(" · "))
        }
    }

    val themeLabel = when (selectedThemeMode) {
        AppThemeMode.LIGHT -> "Modo claro"
        AppThemeMode.DARK -> "Modo oscuro"
        AppThemeMode.SYSTEM -> "Automático"
    }
    val glowLabel = if (glowEnabled) "Resplandor activo" else "Fondo liso"
    val appearanceSubtitle = "$themeLabel · $glowLabel"

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (BuildConfig.CLOUD_SYNC_ENABLED) {
                OptionsMenuListRow(
                    icon = Icons.Outlined.CloudSync,
                    title = "Sincronización en la nube",
                    subtitle = cloudSubtitle,
                    onClick = { onSelectSection(OptionsSection.CLOUD_SYNC) }
                )
                HorizontalDivider(
                    color = FastiTheme.colors.outlineVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            OptionsMenuListRow(
                icon = Icons.Outlined.NotificationsActive,
                title = "Recordatorios de horarios",
                subtitle = remindersSubtitle,
                onClick = { onSelectSection(OptionsSection.REMINDERS) }
            )

            HorizontalDivider(
                color = FastiTheme.colors.outlineVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            OptionsMenuListRow(
                icon = Icons.Outlined.SettingsBrightness,
                title = "Apariencia",
                subtitle = appearanceSubtitle,
                onClick = { onSelectSection(OptionsSection.APPEARANCE) }
            )

            HorizontalDivider(
                color = FastiTheme.colors.outlineVariant,
                modifier = Modifier.padding(horizontal = 16.dp)
            )

            OptionsMenuListRow(
                icon = Icons.Outlined.MenuBook,
                title = "Tutoriales",
                subtitle = tutorialsSubtitle,
                onClick = { onSelectSection(OptionsSection.TUTORIALS) }
            )
        }
    }
}

@Composable
private fun OptionsMenuListRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun RemindersOptionsCard(
    notifSettings: NotificationSettings,
    onToggleToday: (Boolean) -> Unit,
    onEditTodayTime: () -> Unit,
    onToggleTomorrow: (Boolean) -> Unit,
    onEditTomorrowTime: () -> Unit,
    onSendTestNotification: () -> Unit
) {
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
                        onToggle = onToggleToday,
                        onEditTime = onEditTodayTime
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
                        onToggle = onToggleTomorrow,
                        onEditTime = onEditTomorrowTime
                    )
                }
            }

            OutlinedButton(
                onClick = onSendTestNotification,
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
}

@Composable
private fun AppearanceOptionsCard(
    selectedThemeMode: AppThemeMode,
    glowEnabled: Boolean,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onToggleGlow: (Boolean) -> Unit
) {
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
            Text(
                text = "Tema",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ThemeOptionRow(
                icon = Icons.Outlined.LightMode,
                title = "Modo claro",
                selected = selectedThemeMode == AppThemeMode.LIGHT,
                onClick = { onSelectThemeMode(AppThemeMode.LIGHT) }
            )
            ThemeOptionRow(
                icon = Icons.Outlined.DarkMode,
                title = "Modo oscuro",
                selected = selectedThemeMode == AppThemeMode.DARK,
                onClick = { onSelectThemeMode(AppThemeMode.DARK) }
            )
            ThemeOptionRow(
                icon = Icons.Outlined.SettingsBrightness,
                title = "Automático (sistema)",
                selected = selectedThemeMode == AppThemeMode.SYSTEM,
                onClick = { onSelectThemeMode(AppThemeMode.SYSTEM) }
            )

            HorizontalDivider(
                color = FastiTheme.colors.outlineVariant,
                modifier = Modifier.padding(vertical = 4.dp)
            )

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onToggleGlow(!glowEnabled) },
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
                        onCheckedChange = onToggleGlow,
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

@Composable
private fun CloudSyncOptionsCard(
    cloudSettings: CloudSyncSettings,
    connectionStatus: CloudConnectionStatus,
    isClientConfigured: Boolean,
    uploadEnabled: Boolean,
    onVerifyReader: suspend (storeId: String, password: String) -> CloudApiResult<*>,
    onVerifyEditor: suspend (storeId: String, editorPassword: String) -> CloudApiResult<*>,
    onClearCredentials: () -> Unit,
    onShowFeedback: (String) -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val isDark = FastiTheme.colors.isDark
    val connectedGreen = if (isDark) Color(0xFF10B981) else Color(0xFF0D9468)

    var storeIdInput by remember { mutableStateOf(cloudSettings.storeId) }
    var readerPasswordInput by remember { mutableStateOf(cloudSettings.readerPassword) }
    var editorPasswordInput by remember { mutableStateOf(cloudSettings.editorPassword) }
    var showReaderPassword by remember { mutableStateOf(false) }
    var showEditorPassword by remember { mutableStateOf(false) }
    var isVerifyingReader by remember { mutableStateOf(false) }
    var isVerifyingEditor by remember { mutableStateOf(false) }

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
            if (!isClientConfigured) {
                Text(
                    text = "Esta compilación no tiene configurada la URL del servidor en la nube.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            if (cloudSettings.verifiedStoreName.isNotBlank() && cloudSettings.storeId.isNotBlank()) {
                val isDisconnected = connectionStatus == CloudConnectionStatus.DISCONNECTED
                val statusTint = if (isDisconnected) MaterialTheme.colorScheme.error else connectedGreen

                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = FastiTheme.colors.surfaceContainerLow,
                    border = BorderStroke(
                        1.dp,
                        if (isDisconnected) {
                            MaterialTheme.colorScheme.error.copy(alpha = 0.45f)
                        } else {
                            FastiTheme.colors.outlineVariant
                        }
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = if (isDisconnected) {
                                Icons.Outlined.WarningAmber
                            } else {
                                Icons.Outlined.CheckCircle
                            },
                            contentDescription = null,
                            tint = statusTint,
                            modifier = Modifier.size(20.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isDisconnected) {
                                    "Sin conexión con ${cloudSettings.verifiedStoreName}"
                                } else {
                                    "Conectado a ${cloudSettings.verifiedStoreName}"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isDisconnected) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                }
                            )
                            val detail = buildString {
                                append("Código: ${cloudSettings.storeId}")
                                if (cloudSettings.lastSyncSummary.isNotBlank()) {
                                    append(" · Última sync: ${cloudSettings.lastSyncSummary}")
                                }
                            }
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Icon(
                            painter = painterResource(
                                id = if (isDisconnected) {
                                    R.drawable.ic_plug_disconnected
                                } else {
                                    R.drawable.ic_plug_connected
                                }
                            ),
                            contentDescription = if (isDisconnected) "Sin conexión" else "Conectado",
                            tint = statusTint,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = storeIdInput,
                onValueChange = { storeIdInput = it.uppercase() },
                label = { Text("Código de tienda") },
                placeholder = { Text("Ej. TIENDA-01") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Characters,
                    autoCorrectEnabled = false
                ),
                modifier = Modifier.fillMaxWidth()
            )

            OutlinedTextField(
                value = readerPasswordInput,
                onValueChange = { readerPasswordInput = it },
                label = { Text("Contraseña de tienda") },
                placeholder = { Text("Clave para descargar planillas") },
                singleLine = true,
                visualTransformation = if (showReaderPassword) {
                    VisualTransformation.None
                } else {
                    PasswordVisualTransformation()
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    autoCorrectEnabled = false
                ),
                trailingIcon = {
                    IconButton(onClick = { showReaderPassword = !showReaderPassword }) {
                        Icon(
                            imageVector = if (showReaderPassword) {
                                Icons.Outlined.VisibilityOff
                            } else {
                                Icons.Outlined.Visibility
                            },
                            contentDescription = if (showReaderPassword) "Ocultar" else "Mostrar"
                        )
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )

            Button(
                onClick = {
                    if (isVerifyingReader || isVerifyingEditor) return@Button
                    coroutineScope.launch {
                        isVerifyingReader = true
                        try {
                            when (val result = onVerifyReader(storeIdInput, readerPasswordInput)) {
                                is CloudApiResult.Success -> {
                                    onShowFeedback("Conexión verificada y guardada.")
                                }
                                is CloudApiResult.Error -> {
                                    onShowFeedback(result.message)
                                }
                            }
                        } finally {
                            isVerifyingReader = false
                        }
                    }
                },
                enabled = !isVerifyingReader && !isVerifyingEditor,
                shape = RoundedCornerShape(999.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary
                ),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
            ) {
                if (isVerifyingReader) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                }
                Text(
                    text = if (isVerifyingReader) "Verificando..." else "Guardar y probar conexión",
                    fontWeight = FontWeight.SemiBold
                )
            }

            // Sección exclusiva del flavor admin (CLOUD_UPLOAD_ENABLED = true)
            if (uploadEnabled) {
                HorizontalDivider(
                    color = FastiTheme.colors.outlineVariant,
                    modifier = Modifier.padding(vertical = 2.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CloudUpload,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Modo Editor (subir planillas)",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    if (cloudSettings.hasEditorConfig) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Text(
                                text = "Activo",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = editorPasswordInput,
                    onValueChange = { editorPasswordInput = it },
                    label = { Text("Contraseña de editor") },
                    placeholder = { Text("Clave para publicar planillas en la nube") },
                    singleLine = true,
                    visualTransformation = if (showEditorPassword) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        autoCorrectEnabled = false
                    ),
                    trailingIcon = {
                        IconButton(onClick = { showEditorPassword = !showEditorPassword }) {
                            Icon(
                                imageVector = if (showEditorPassword) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = if (showEditorPassword) "Ocultar" else "Mostrar"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = {
                        if (isVerifyingReader || isVerifyingEditor) return@OutlinedButton
                        coroutineScope.launch {
                            isVerifyingEditor = true
                            try {
                                when (val result = onVerifyEditor(storeIdInput, editorPasswordInput)) {
                                    is CloudApiResult.Success -> {
                                        onShowFeedback("Modo Editor verificado y activado.")
                                    }
                                    is CloudApiResult.Error -> {
                                        onShowFeedback(result.message)
                                    }
                                }
                            } finally {
                                isVerifyingEditor = false
                            }
                        }
                    },
                    enabled = !isVerifyingReader && !isVerifyingEditor,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(46.dp)
                ) {
                    if (isVerifyingEditor) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(
                        text = if (isVerifyingEditor) "Verificando..." else "Guardar clave de editor",
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (cloudSettings.hasReaderConfig || cloudSettings.hasEditorConfig) {
                TextButton(
                    onClick = {
                        storeIdInput = ""
                        readerPasswordInput = ""
                        editorPasswordInput = ""
                        onClearCredentials()
                    },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        text = "Desconectar tienda",
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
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