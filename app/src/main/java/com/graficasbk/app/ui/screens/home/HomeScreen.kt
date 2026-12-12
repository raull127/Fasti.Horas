package com.graficasbk.app.ui.screens.home

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwitchAccount
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graficasbk.app.GraficasBKApp
import com.graficasbk.app.R
import com.graficasbk.app.data.preferences.NotificationSettings
import com.graficasbk.app.data.preferences.OnboardingPreferences
import com.graficasbk.app.data.preferences.TutorialTip
import com.graficasbk.app.domain.calculator.RestPeriodViolation
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.notifications.ShiftNotificationHelper
import com.graficasbk.app.notifications.ShiftReminderScheduler
import com.graficasbk.app.ui.components.ProfileAvatar
import com.graficasbk.app.ui.components.TutorialTipCard
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class ReminderTimeTarget {
    TODAY, TOMORROW
}

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onboardingPreferences: OnboardingPreferences,
    onNavigateToProfile: () -> Unit,
    onNavigateToAccounts: () -> Unit,
    onNavigateToOptions: () -> Unit,
    onNavigateToTutorials: () -> Unit,
    onNavigateToAbout: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val dismissedTips by onboardingPreferences.dismissedKeys.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    var isMenuDrawerOpen by remember { mutableStateOf(false) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var editingReminderTarget by remember { mutableStateOf<ReminderTimeTarget?>(null) }
    var pendingNotificationAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    BackHandler(enabled = isMenuDrawerOpen) {
        isMenuDrawerOpen = false
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val action = pendingNotificationAction
        pendingNotificationAction = null
        if (granted) {
            action?.invoke()
        } else {
            viewModel.notifyFeedback("Necesitás permitir las notificaciones para activar recordatorios.")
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

    LaunchedEffect(uiState.feedbackMessage) {
        uiState.feedbackMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeFeedbackMessage()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val profile = uiState.profile
        if (uiState.isLoading || profile == null) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        } else {
            val activeHomeTip = remember(dismissedTips, profile.legajo) {
                listOf(
                    TutorialTip.HOME_FAB_HINT,
                    TutorialTip.HOME_NOTIFICATIONS,
                    TutorialTip.HOME_MENU_FRIES
                ).firstOrNull { tip ->
                    onboardingPreferences.isTipVisible(dismissedTips, profile.legajo, tip)
                }
            }

            HomeDashboardContent(
                profile = profile,
                uiState = uiState,
                isMenuOpen = isMenuDrawerOpen,
                activeTutorialTip = activeHomeTip,
                onDismissTutorialTip = { tip ->
                    onboardingPreferences.dismissTip(profile.legajo, tip)
                },
                onMenuToggleClick = { isMenuDrawerOpen = !isMenuDrawerOpen },
                onNotificationsClick = { showNotificationsDialog = true },
                onPreviousWeek = { viewModel.previousWeek() },
                onNextWeek = { viewModel.nextWeek() },
                onResetWeek = { viewModel.resetToCurrentWeek() }
            )

            // Fondo oscurecido suave cuando el panel lateral está abierto
            AnimatedVisibility(
                visible = isMenuDrawerOpen,
                enter = fadeIn(animationSpec = tween(240)),
                exit = fadeOut(animationSpec = tween(200))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.42f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { isMenuDrawerOpen = false }
                        )
                )
            }

            // Tarjeta deslizante de derecha a izquierda cubriendo 65% de la pantalla
            AnimatedVisibility(
                visible = isMenuDrawerOpen,
                modifier = Modifier.align(Alignment.CenterEnd),
                enter = slideInHorizontally(
                    initialOffsetX = { fullWidth -> fullWidth },
                    animationSpec = tween(280)
                ),
                exit = slideOutHorizontally(
                    targetOffsetX = { fullWidth -> fullWidth },
                    animationSpec = tween(220)
                )
            ) {
                HomeSideMenuSheet(
                    profile = profile,
                    onClose = { isMenuDrawerOpen = false },
                    onProfileClick = {
                        isMenuDrawerOpen = false
                        onNavigateToProfile()
                    },
                    onAccountsClick = {
                        isMenuDrawerOpen = false
                        onNavigateToAccounts()
                    },
                    onOptionsClick = {
                        isMenuDrawerOpen = false
                        onNavigateToOptions()
                    },
                    onTutorialsClick = {
                        isMenuDrawerOpen = false
                        onNavigateToTutorials()
                    },
                    onAboutClick = {
                        isMenuDrawerOpen = false
                        onNavigateToAbout()
                    },
                    onLogoutClick = {
                        isMenuDrawerOpen = false
                        viewModel.logout()
                    }
                )
            }

            if (showNotificationsDialog) {
                NotificationsCenterDialog(
                    settings = uiState.notificationSettings,
                    violations = uiState.upcomingRestViolations,
                    onToggleTodayReminder = { enabled ->
                        if (enabled) {
                            runWithNotificationPermission {
                                viewModel.setTodayReminderEnabled(context, true)
                            }
                        } else {
                            viewModel.setTodayReminderEnabled(context, false)
                        }
                    },
                    onEditTodayReminderTime = { editingReminderTarget = ReminderTimeTarget.TODAY },
                    onToggleTomorrowReminder = { enabled ->
                        if (enabled) {
                            runWithNotificationPermission {
                                viewModel.setTomorrowReminderEnabled(context, true)
                            }
                        } else {
                            viewModel.setTomorrowReminderEnabled(context, false)
                        }
                    },
                    onEditTomorrowReminderTime = { editingReminderTarget = ReminderTimeTarget.TOMORROW },
                    onTestNotificationNow = {
                        runWithNotificationPermission {
                            ShiftReminderScheduler.triggerImmediateTestNotification(context)
                            viewModel.notifyFeedback("Notificación de prueba enviada.")
                        }
                    },
                    onDismiss = { showNotificationsDialog = false }
                )
            }

            editingReminderTarget?.let { target ->
                val (title, initialHour, initialMinute) = when (target) {
                    ReminderTimeTarget.TODAY -> Triple(
                        "Hora · Horario de hoy",
                        uiState.notificationSettings.todayReminderHour,
                        uiState.notificationSettings.todayReminderMinute
                    )
                    ReminderTimeTarget.TOMORROW -> Triple(
                        "Hora · Horario de mañana",
                        uiState.notificationSettings.tomorrowReminderHour,
                        uiState.notificationSettings.tomorrowReminderMinute
                    )
                }
                ReminderTimePickerDialog(
                    title = title,
                    initialHour = initialHour,
                    initialMinute = initialMinute,
                    onDismiss = { editingReminderTarget = null },
                    onConfirm = { hour, minute ->
                        when (target) {
                            ReminderTimeTarget.TODAY -> viewModel.setTodayReminderTime(context, hour, minute)
                            ReminderTimeTarget.TOMORROW -> viewModel.setTomorrowReminderTime(context, hour, minute)
                        }
                        editingReminderTarget = null
                    }
                )
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(16.dp)
        )
    }
}

@Composable
private fun HomeSideMenuSheet(
    profile: EmployeeProfile,
    onClose: () -> Unit,
    onProfileClick: () -> Unit,
    onAccountsClick: () -> Unit,
    onOptionsClick: () -> Unit,
    onTutorialsClick: () -> Unit,
    onAboutClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    val context = LocalContext.current
    val profilePhotoStorage = remember(context) {
        (context.applicationContext as GraficasBKApp).profilePhotoStorage
    }
    val photoPaths by profilePhotoStorage.photoPathsByLegajo.collectAsStateWithLifecycle()
    val avatarFile = profilePhotoStorage.getPhotoFile(photoPaths, profile.legajo)

    Surface(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.65f),
        shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Menú",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onClose) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Cerrar menú"
                    )
                }
            }

            Column(
                modifier = Modifier.padding(top = 4.dp, bottom = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ProfileAvatar(
                    photoFile = avatarFile,
                    size = 95.dp,
                    modifier = Modifier.padding(start = 10.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = profile.fullName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Legajo ${profile.legajo}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(4.dp))

            SideMenuItem(
                icon = Icons.Outlined.Person,
                label = "Perfil de usuario",
                onClick = onProfileClick
            )
            SideMenuItem(
                icon = Icons.Outlined.SwitchAccount,
                label = "Cambiar de usuario",
                onClick = onAccountsClick
            )
            SideMenuItem(
                icon = Icons.Outlined.Settings,
                label = "Opciones",
                onClick = onOptionsClick
            )
            SideMenuItem(
                icon = Icons.Outlined.MenuBook,
                label = "Tutoriales",
                onClick = onTutorialsClick
            )
            SideMenuItem(
                icon = Icons.Outlined.Info,
                label = "Acerca de",
                onClick = onAboutClick
            )

            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
            Spacer(modifier = Modifier.height(4.dp))

            SideMenuItem(
                icon = Icons.AutoMirrored.Outlined.Logout,
                label = "Salir",
                tint = MaterialTheme.colorScheme.error,
                labelColor = MaterialTheme.colorScheme.error,
                onClick = onLogoutClick
            )
        }
    }
}

@Composable
private fun SideMenuItem(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = labelColor
        )
    }
}

@Composable
private fun NotificationsCenterDialog(
    settings: NotificationSettings,
    violations: List<RestPeriodViolation>,
    onToggleTodayReminder: (Boolean) -> Unit,
    onEditTodayReminderTime: () -> Unit,
    onToggleTomorrowReminder: (Boolean) -> Unit,
    onEditTomorrowReminderTime: () -> Unit,
    onTestNotificationNow: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Notificaciones") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (violations.isNotEmpty()) {
                    violations.forEach { violation ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                text = ShiftNotificationHelper.formatRestViolationMessage(violation),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                }

                ReminderOptionGroup(
                    title = "Horario de hoy",
                    subtitle = "Notificar mi horario del día",
                    enabled = settings.todayReminderEnabled,
                    hour = settings.todayReminderHour,
                    minute = settings.todayReminderMinute,
                    onToggle = onToggleTodayReminder,
                    onEditTime = onEditTodayReminderTime
                )

                ReminderOptionGroup(
                    title = "Horario de mañana",
                    subtitle = "Notificar el horario del día siguiente",
                    enabled = settings.tomorrowReminderEnabled,
                    hour = settings.tomorrowReminderHour,
                    minute = settings.tomorrowReminderMinute,
                    onToggle = onToggleTomorrowReminder,
                    onEditTime = onEditTomorrowReminderTime
                )

                OutlinedButton(
                    onClick = onTestNotificationNow,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Probar notificación ahora")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

@Composable
private fun ReminderOptionGroup(
    title: String,
    subtitle: String,
    enabled: Boolean,
    hour: Int,
    minute: Int,
    onToggle: (Boolean) -> Unit,
    onEditTime: () -> Unit
) {
    val formattedTime = "%02d:%02d".format(hour, minute)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = onToggle
                )
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onEditTime)
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Hora del recordatorio",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = formattedTime,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderTimePickerDialog(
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
        title = { Text(title) },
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
                Text("Aceptar")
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
private fun HomeDashboardContent(
    profile: EmployeeProfile,
    uiState: HomeUiState,
    isMenuOpen: Boolean,
    activeTutorialTip: TutorialTip?,
    onDismissTutorialTip: (TutorialTip) -> Unit,
    onMenuToggleClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onResetWeek: () -> Unit
) {
    val spanishLocale = remember { Locale.forLanguageTag("es-AR") }
    val upcomingDateFormatter = remember { DateTimeFormatter.ofPattern("EEE d MMM", spanishLocale) }

    val friesRotation by animateFloatAsState(
        targetValue = if (isMenuOpen) 90f else 0f,
        animationSpec = tween(260),
        label = "friesRotation"
    )
    val friesScale by animateFloatAsState(
        targetValue = if (isMenuOpen) 0.88f else 1f,
        animationSpec = tween(220),
        label = "friesScale"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Encabezado con título "Horarios" + perfil + Campanita + Menú Fries animado
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Horarios",
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${profile.fullName} · Legajo ${profile.legajo}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (profile.storeName.isNotBlank()) {
                    Text(
                        text = profile.storeName,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onNotificationsClick) {
                    BadgedBox(
                        badge = {
                            if (uiState.upcomingRestViolations.isNotEmpty()) {
                                Badge {
                                    Text(uiState.upcomingRestViolations.size.toString())
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = "Notificaciones",
                            tint = if (uiState.upcomingRestViolations.isNotEmpty()) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                IconButton(onClick = onMenuToggleClick) {
                    Icon(
                        painter = painterResource(id = R.drawable.ic_menu_fries),
                        contentDescription = "Menú",
                        tint = if (isMenuOpen) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.graphicsLayer(
                            rotationZ = friesRotation,
                            scaleX = friesScale,
                            scaleY = friesScale
                        )
                    )
                }
            }
        }

        // Tutoriales secuenciales de Inicio (solo desaparecen al presionar "Entendido")
        when (activeTutorialTip) {
            TutorialTip.HOME_FAB_HINT -> {
                TutorialTipCard(
                    icon = Icons.Filled.Add,
                    title = "Empezá tocando el botón +",
                    message = "Antes de comenzar, tocá el botón '+' abajo a la derecha para ver las tres formas de cargar horarios (subiendo un archivo, escaneando gráficas o a mano).",
                    onDismissClick = { onDismissTutorialTip(TutorialTip.HOME_FAB_HINT) }
                )
            }

            TutorialTip.HOME_NOTIFICATIONS -> {
                TutorialTipCard(
                    icon = Icons.Outlined.Notifications,
                    title = "Notificaciones y alertas",
                    message = "Tocá la campanita arriba a la derecha para activar recordatorios diarios de tu horario de hoy o mañana y ver avisos si tenés menos de 12 hs de descanso.",
                    onDismissClick = { onDismissTutorialTip(TutorialTip.HOME_NOTIFICATIONS) }
                )
            }

            TutorialTip.HOME_MENU_FRIES -> {
                TutorialTipCard(
                    icon = Icons.Outlined.Settings,
                    title = "Menú principal",
                    message = "Tocá el ícono de las 3 barras arriba a la derecha para abrir el menú: editar tu perfil, cambiar entre hasta 3 usuarios, configurar Modo Claro/Oscuro o reactivar tutoriales.",
                    onDismissClick = { onDismissTutorialTip(TutorialTip.HOME_MENU_FRIES) }
                )
            }

            else -> Unit
        }

        // Tarjeta de Resumen Semanal (limitada a ±5 semanas)
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.weekTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = uiState.weekRangeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onPreviousWeek,
                            enabled = uiState.canGoPreviousWeek
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Semana anterior"
                            )
                        }
                        IconButton(
                            onClick = onNextWeek,
                            enabled = uiState.canGoNextWeek
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Próxima semana"
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = ShiftHoursCalculator.formatDuration(uiState.weeklySummary.totalMinutes),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    if (uiState.weekOffset != 0) {
                        TextButton(onClick = onResetWeek) {
                            Text("Volver a hoy")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Días trabajados: ${uiState.weeklySummary.workedDays}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "Francos (Off): ${uiState.weeklySummary.offDays}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Tarjeta de Horario de Hoy / Próximo horario
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Horario de hoy",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                val todayText = uiState.todayShift?.let {
                    ShiftHoursCalculator.formatShiftSummary(it)
                } ?: "Sin horario cargado para hoy"

                Text(
                    text = todayText,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium
                )

                uiState.nextUpcomingShift?.let { nextShift ->
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = MaterialTheme.colorScheme.outline
                    )
                    val nextDate = nextShift.date.format(upcomingDateFormatter)
                    Text(
                        text = "Próximo horario: $nextDate · ${ShiftHoursCalculator.formatShiftSummary(nextShift)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(64.dp))
    }
}