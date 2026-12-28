@file:Suppress("LanguageDetectionInspection")

package com.graficasbk.app.ui.screens.home

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwitchAccount
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graficasbk.app.BuildConfig
import com.graficasbk.app.GraficasBKApp
import com.graficasbk.app.R
import com.graficasbk.app.data.preferences.OnboardingPreferences
import com.graficasbk.app.data.preferences.TutorialTip
import com.graficasbk.app.data.remote.CloudConnectionStatus
import com.graficasbk.app.domain.calculator.RestPeriodViolation
import com.graficasbk.app.domain.calculator.ShiftDurationAlert
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.domain.model.ShiftStatus
import com.graficasbk.app.notifications.ShiftNotificationHelper
import com.graficasbk.app.ui.components.AtmosphericGlowBox
import com.graficasbk.app.ui.components.GlowIntensity
import com.graficasbk.app.ui.components.GlowOrigin
import com.graficasbk.app.ui.components.ProfileAvatar
import com.graficasbk.app.ui.components.TutorialBulletItem
import com.graficasbk.app.ui.components.TutorialTipCard
import com.graficasbk.app.ui.theme.FastiMonoStyles
import com.graficasbk.app.ui.theme.FastiTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun extractGreeting(fullName: String, locale: Locale): String {
    val trimmed = fullName.trim()
    if (trimmed.isBlank()) return "Hola"
    val rawFirst = if (',' in trimmed) {
        trimmed.substringAfter(',').trim().split(Regex("\\s+")).firstOrNull().orEmpty()
    } else {
        trimmed.split(Regex("\\s+")).firstOrNull().orEmpty()
    }
    val display = rawFirst.lowercase(locale).replaceFirstChar { it.titlecase(locale) }
    return if (display.isNotBlank()) "Hola, $display" else "Hola"
}

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onboardingPreferences: OnboardingPreferences,
    showCloudSyncButton: Boolean = false,
    isCloudSyncBusy: Boolean = false,
    cloudStoreName: String = "",
    cloudConnectionStatus: CloudConnectionStatus = CloudConnectionStatus.UNKNOWN,
    onManualCloudSyncClick: () -> Unit = {},
    onNavigateToTeamToday: (LocalDate) -> Unit,
    onNavigateToEditShift: (String) -> Unit,
    onNavigateToStats: () -> Unit,
    onNavigateToProfile: () -> Unit,
    onNavigateToAccounts: () -> Unit,
    onNavigateToOptions: () -> Unit,
    onNavigateToTutorials: () -> Unit,
    onNavigateToAbout: () -> Unit,
    onMenuOpenChanged: (Boolean) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val dismissedTips by onboardingPreferences.dismissedKeys.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var isMenuDrawerOpen by remember { mutableStateOf(false) }
    var showNotificationsSheet by remember { mutableStateOf(false) }

    val density = LocalDensity.current
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val menuTopPadding = if (headerHeightPx > 0) {
        with(density) { headerHeightPx.toDp() } + 18.dp
    } else {
        66.dp
    }

    LaunchedEffect(isMenuDrawerOpen) {
        onMenuOpenChanged(isMenuDrawerOpen)
    }

    DisposableEffect(Unit) {
        onDispose { onMenuOpenChanged(false) }
    }

    BackHandler(enabled = isMenuDrawerOpen) {
        isMenuDrawerOpen = false
    }

    LaunchedEffect(uiState.feedbackMessage) {
        uiState.feedbackMessage?.let { message ->
            snackbarHostState.showSnackbar(message)
            viewModel.consumeFeedbackMessage()
        }
    }

    AtmosphericGlowBox(
        origin = GlowOrigin.TOP_LEFT,
        intensity = GlowIntensity.PRIMARY,
        modifier = Modifier.fillMaxSize()
    ) {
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
                    TutorialTip.HOME_NOTIFICATIONS
                ).firstOrNull { tip ->
                    onboardingPreferences.isTipVisible(dismissedTips, profile.legajo, tip)
                }
            }

            HomeDashboardContent(
                profile = profile,
                uiState = uiState,
                isMenuOpen = isMenuDrawerOpen,
                showCloudSyncButton = showCloudSyncButton,
                isCloudSyncBusy = isCloudSyncBusy,
                cloudStoreName = cloudStoreName,
                cloudConnectionStatus = cloudConnectionStatus,
                onManualCloudSyncClick = onManualCloudSyncClick,
                activeTutorialTip = activeHomeTip,
                onHeaderHeightChanged = { headerHeightPx = it },
                onDismissTutorialTip = { tip ->
                    onboardingPreferences.dismissTip(profile.legajo, tip)
                },
                onSkipHomeTutorial = {
                    onboardingPreferences.dismissTips(
                        legajo = profile.legajo,
                        tips = listOf(TutorialTip.HOME_FAB_HINT, TutorialTip.HOME_NOTIFICATIONS)
                    )
                },
                onMenuToggleClick = { isMenuDrawerOpen = !isMenuDrawerOpen },
                onNotificationsClick = { showNotificationsSheet = true },
                onViewTodayTeamClick = { onNavigateToTeamToday(LocalDate.now()) },
                onEditDateClick = { date -> onNavigateToEditShift(date.toString()) },
                onOpenStatsClick = onNavigateToStats,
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
                        .background(Color.Black.copy(alpha = 0.56f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { isMenuDrawerOpen = false }
                        )
                )
            }

            // Tarjeta deslizante de derecha a izquierda (justo debajo de los íconos superiores)
            AnimatedVisibility(
                visible = isMenuDrawerOpen,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(top = menuTopPadding),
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
                    isOpen = isMenuDrawerOpen,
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

            if (showNotificationsSheet) {
                NotificationsBottomSheet(
                    violations = uiState.upcomingRestViolations,
                    durationAlerts = uiState.upcomingDurationAlerts,
                    onOpenOptionsClick = {
                        showNotificationsSheet = false
                        onNavigateToOptions()
                    },
                    onDismiss = { showNotificationsSheet = false }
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
    isOpen: Boolean,
    onClose: () -> Unit,
    onProfileClick: () -> Unit,
    onAccountsClick: () -> Unit,
    onOptionsClick: () -> Unit,
    onTutorialsClick: () -> Unit,
    onAboutClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val profilePhotoStorage = remember(context) {
        (context.applicationContext as GraficasBKApp).profilePhotoStorage
    }
    val photoPaths by profilePhotoStorage.photoPathsByLegajo.collectAsStateWithLifecycle()
    val avatarFile = profilePhotoStorage.getPhotoFile(photoPaths, profile.legajo)

    val appVersion = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { BuildConfig.VERSION_NAME }
    }

    val footerVersionText = remember(appVersion) {
        val isUserRelease = BuildConfig.FLAVOR == "user" && !BuildConfig.DEBUG
        if (isUserRelease) {
            "Fasti Horas · v$appVersion"
        } else {
            val buildTypeTitle = BuildConfig.BUILD_TYPE.replaceFirstChar { it.uppercase() }
            val variantLabel = "${BuildConfig.FLAVOR}$buildTypeTitle"
            "Fasti Horas · $variantLabel · v$appVersion"
        }
    }

    // Estado del gesto swipe hacia la derecha para cerrar la tarjeta Menú
    val closeThresholdPx = with(density) { 64.dp.toPx() }
    var rawDragOffsetX by remember { mutableFloatStateOf(0f) }
    var isDragging by remember { mutableStateOf(false) }
    val currentOnClose by rememberUpdatedState(onClose)

    LaunchedEffect(isOpen) {
        if (isOpen) {
            isDragging = false
            rawDragOffsetX = 0f
        }
    }

    val animatedDragOffsetX by animateFloatAsState(
        targetValue = rawDragOffsetX,
        animationSpec = tween(durationMillis = 180),
        label = "sideMenuDragOffset"
    )
    val effectiveOffsetX = if (isDragging) rawDragOffsetX else animatedDragOffsetX

    Box(
        modifier = Modifier
            .fillMaxHeight()
            .fillMaxWidth(0.72f)
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = {
                        isDragging = true
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        val nextOffset = (rawDragOffsetX + dragAmount).coerceAtLeast(0f)
                        if (nextOffset != rawDragOffsetX) {
                            change.consume()
                            rawDragOffsetX = nextOffset
                        }
                    },
                    onDragEnd = {
                        isDragging = false
                        if (rawDragOffsetX >= closeThresholdPx) {
                            currentOnClose()
                        } else {
                            rawDragOffsetX = 0f
                        }
                    },
                    onDragCancel = {
                        isDragging = false
                        rawDragOffsetX = 0f
                    }
                )
            }
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { translationX = effectiveOffsetX },
            shape = RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
            tonalElevation = 0.dp,
            shadowElevation = 14.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 18.dp, vertical = 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Menú",
                        style = MaterialTheme.typography.headlineSmall
                    )
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Cerrar menú"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Tarjeta de perfil compacta horizontal (sin repetir establecimiento)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = FastiTheme.colors.surfaceContainerLow,
                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        ProfileAvatar(
                            photoFile = avatarFile,
                            size = 54.dp
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = profile.fullName,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Legajo ${profile.legajo}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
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
                }

                HorizontalDivider(color = FastiTheme.colors.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))

                SideMenuItem(
                    icon = Icons.AutoMirrored.Outlined.Logout,
                    label = "Salir",
                    tint = MaterialTheme.colorScheme.error,
                    labelColor = MaterialTheme.colorScheme.error,
                    horizontalAlignment = Alignment.End,
                    onClick = onLogoutClick
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = footerVersionText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                )
            }
        }
    }
}

@Composable
private fun SideMenuItem(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.primary,
    labelColor: Color = MaterialTheme.colorScheme.onSurface,
    horizontalAlignment: Alignment.Horizontal = Alignment.Start,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp, horizontalAlignment)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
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
private fun FriesToDownArrowIcon(
    isMenuOpen: Boolean,
    modifier: Modifier = Modifier
) {
    val progress by animateFloatAsState(
        targetValue = if (isMenuOpen) 1f else 0f,
        animationSpec = tween(durationMillis = 300, easing = FastOutSlowInEasing),
        label = "friesToArrowProgress"
    )
    val iconColor by animateColorAsState(
        targetValue = if (isMenuOpen) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 260),
        label = "friesToArrowColor"
    )

    Canvas(
        modifier = modifier
            .size(22.dp)
            .semantics {
                contentDescription = if (isMenuOpen) "Cerrar menú" else "Menú"
            }
    ) {
        val scale = size.width / 24f
        val strokePx = 2.15f * scale

        fun lerp(a: Float, b: Float): Float = a + (b - a) * progress
        fun pt(x0: Float, y0: Float, x1: Float, y1: Float): Offset =
            Offset(lerp(x0, x1) * scale, lerp(y0, y1) * scale)

        // Barra superior (larga) -> vástago vertical de la flecha (|)
        drawLine(
            color = iconColor,
            start = pt(3.5f, 6.5f, 12.0f, 4.5f),
            end = pt(20.5f, 6.5f, 12.0f, 19.0f),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
        // Barra media -> ala izquierda de la punta (\)
        drawLine(
            color = iconColor,
            start = pt(9.5f, 12.0f, 6.5f, 13.5f),
            end = pt(20.5f, 12.0f, 12.0f, 19.0f),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
        // Barra inferior (corta) -> ala derecha de la punta (/)
        drawLine(
            color = iconColor,
            start = pt(14.5f, 17.5f, 17.5f, 13.5f),
            end = pt(20.5f, 17.5f, 12.0f, 19.0f),
            strokeWidth = strokePx,
            cap = StrokeCap.Round
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotificationsBottomSheet(
    violations: List<RestPeriodViolation>,
    durationAlerts: List<ShiftDurationAlert>,
    onOpenOptionsClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val hasNotifications = violations.isNotEmpty() || durationAlerts.isNotEmpty()

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Cabecera: ícono + título + engranaje (Opciones) + cerrar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Text(
                        text = "Notificaciones",
                        style = MaterialTheme.typography.headlineSmall
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onOpenOptionsClick) {
                        Icon(
                            imageVector = Icons.Outlined.Settings,
                            contentDescription = "Configurar recordatorios en Opciones",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = "Cerrar"
                        )
                    }
                }
            }

            if (!hasNotifications) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    color = FastiTheme.colors.surfaceContainerLow,
                    border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(FastiTheme.colors.surfaceContainerHigh),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.NotificationsNone,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Text(
                            text = "No tenés notificaciones por el momento",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Acá vas a ver avisos internos de la App",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    violations.forEach { violation ->
                        NotificationAlertCard(
                            message = ShiftNotificationHelper.formatRestViolationMessage(violation)
                        )
                    }
                    durationAlerts.forEach { alert ->
                        NotificationAlertCard(
                            message = ShiftNotificationHelper.formatDurationAlertMessage(alert)
                        )
                    }
                }
            }

            Button(
                onClick = onDismiss,
                shape = RoundedCornerShape(999.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
            ) {
                Text("Listo", fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun NotificationAlertCard(
    message: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = FastiTheme.colors.dangerContainer,
        border = BorderStroke(
            1.dp,
            FastiTheme.colors.onDangerContainer.copy(alpha = 0.35f)
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.WarningAmber,
                contentDescription = null,
                tint = FastiTheme.colors.onDangerContainer,
                modifier = Modifier
                    .padding(top = 1.dp)
                    .size(18.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = FastiTheme.colors.onDangerContainer,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun HomeDashboardContent(
    profile: EmployeeProfile,
    uiState: HomeUiState,
    isMenuOpen: Boolean,
    showCloudSyncButton: Boolean,
    isCloudSyncBusy: Boolean,
    cloudStoreName: String,
    cloudConnectionStatus: CloudConnectionStatus,
    onManualCloudSyncClick: () -> Unit,
    activeTutorialTip: TutorialTip?,
    onHeaderHeightChanged: (Int) -> Unit,
    onDismissTutorialTip: (TutorialTip) -> Unit,
    onSkipHomeTutorial: () -> Unit,
    onMenuToggleClick: () -> Unit,
    onNotificationsClick: () -> Unit,
    onViewTodayTeamClick: () -> Unit,
    onEditDateClick: (LocalDate) -> Unit,
    onOpenStatsClick: () -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onResetWeek: () -> Unit
) {
    val spanishLocale = remember { Locale.forLanguageTag("es-AR") }
    val todayHeaderFormatter = remember { DateTimeFormatter.ofPattern("EEEE d MMM", spanishLocale) }
    val upcomingDateFormatter = remember { DateTimeFormatter.ofPattern("EEE d MMM", spanishLocale) }
    val today = remember { LocalDate.now() }

    val greeting = remember(profile.fullName) {
        extractGreeting(profile.fullName, spanishLocale)
    }

    val todayFormatted = remember(today) {
        today.format(todayHeaderFormatter).replaceFirstChar { it.titlecase(spanishLocale) }
    }

    // Estado de swipe horizontal para la tarjeta "Esta semana"
    val swipeThresholdPx = with(LocalDensity.current) { 56.dp.toPx() }
    var weekSlideDirection by remember { mutableIntStateOf(1) }
    val currentCanPrevWeek by rememberUpdatedState(uiState.canGoPreviousWeek)
    val currentCanNextWeek by rememberUpdatedState(uiState.canGoNextWeek)
    val currentOnPrevWeek by rememberUpdatedState(onPreviousWeek)
    val currentOnNextWeek by rememberUpdatedState(onNextWeek)

    val isDark = FastiTheme.colors.isDark
    val cardSurfaceColor = MaterialTheme.colorScheme.surface
    val connectedGreen = if (isDark) Color(0xFF10B981) else Color(0xFF0D9468)

    // Tokens tonales adaptados a Modo Oscuro y Modo Claro (Soft Warm Stone)
    val tonalButtonContainer = if (isDark) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
    } else {
        MaterialTheme.colorScheme.primaryContainer
    }
    val tonalButtonBorder = MaterialTheme.colorScheme.primary.copy(
        alpha = if (isDark) 0.48f else 0.40f
    )
    val tonalButtonContent = if (isDark) {
        MaterialTheme.colorScheme.primary
    } else {
        FastiTheme.colors.onWorkedContainer
    }
    val neutralButtonContainer = if (isDark) {
        FastiTheme.colors.surfaceContainerHigh.copy(alpha = 0.55f)
    } else {
        FastiTheme.colors.surfaceContainerLow
    }

    val displayStoreName = profile.storeName.trim().ifBlank { cloudStoreName.trim() }
    val showConnectionPlug = showCloudSyncButton && cloudConnectionStatus != CloudConnectionStatus.UNKNOWN

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Encabezado con saludo "Hola, Juan", Legajo, Lugar de trabajo + 2 enchufes, Actualizar, Campanita y Menú Fries
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = greeting,
                    style = MaterialTheme.typography.headlineLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Legajo ${profile.legajo}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (displayStoreName.isNotBlank() || showConnectionPlug) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        if (displayStoreName.isNotBlank()) {
                            Icon(
                                imageVector = Icons.Outlined.Apartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = displayStoreName,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                        }
                        if (showConnectionPlug) {
                            Spacer(modifier = Modifier.width(6.dp))
                            when (cloudConnectionStatus) {
                                CloudConnectionStatus.CONNECTED -> {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_plug_connected),
                                        contentDescription = "Conectado",
                                        tint = connectedGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                CloudConnectionStatus.DISCONNECTED -> {
                                    Icon(
                                        painter = painterResource(id = R.drawable.ic_plug_disconnected),
                                        contentDescription = "Sin conexión",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                CloudConnectionStatus.UNKNOWN -> Unit
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.onSizeChanged { onHeaderHeightChanged(it.height) },
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showCloudSyncButton) {
                    IconButton(
                        onClick = onManualCloudSyncClick,
                        enabled = !isCloudSyncBusy
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Sync,
                            contentDescription = "Actualizar gráficas",
                            tint = if (isCloudSyncBusy) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                IconButton(onClick = onNotificationsClick) {
                    BadgedBox(
                        badge = {
                            if (uiState.totalAlertCount > 0) {
                                Badge {
                                    Text(uiState.totalAlertCount.toString())
                                }
                            }
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Notifications,
                            contentDescription = "Notificaciones",
                            tint = if (uiState.totalAlertCount > 0) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                }

                IconButton(onClick = onMenuToggleClick) {
                    FriesToDownArrowIcon(isMenuOpen = isMenuOpen)
                }
            }
        }

        // Tutoriales secuenciales de Inicio (Paso 1 de 2 y Paso 2 de 2)
        when (activeTutorialTip) {
            TutorialTip.HOME_FAB_HINT -> {
                TutorialTipCard(
                    icon = Icons.Outlined.DocumentScanner,
                    stepLabel = "PASO 1 DE 2",
                    title = "Escaneá tus planillas",
                    annotatedMessage = buildAnnotatedString {
                        append("Tocá el botón ")
                        withStyle(
                            SpanStyle(
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        ) {
                            append("Cargar")
                        }
                        append(" abajo a la derecha para escanear planillas en papel con la cámara o desde tu galería.")
                    },
                    skipLabel = "Omitir guía",
                    onSkipClick = onSkipHomeTutorial,
                    onDismissClick = { onDismissTutorialTip(TutorialTip.HOME_FAB_HINT) }
                )
            }

            TutorialTip.HOME_NOTIFICATIONS -> {
                TutorialTipCard(
                    icon = Icons.Outlined.Notifications,
                    stepLabel = "PASO 2 DE 2",
                    title = "Sincronización, alertas y menú",
                    bullets = listOf(
                        TutorialBulletItem(
                            icon = Icons.Outlined.Sync,
                            label = "Actualizar",
                            description = "aparece junto a la campanita cuando cargás el código de tu tienda en Opciones."
                        ),
                        TutorialBulletItem(
                            icon = Icons.Outlined.NotificationsActive,
                            label = "Campanita",
                            description = "avisos puntuales y config. de recordatorios de horario."
                        ),
                        TutorialBulletItem(
                            icon = Icons.Outlined.Menu,
                            label = "Menú",
                            description = "hacé ajustes a la App, sincronización o tu usuario."
                        )
                    ),
                    onDismissClick = { onDismissTutorialTip(TutorialTip.HOME_NOTIFICATIONS) }
                )
            }

            else -> Unit
        }

        // 1) Tarjeta "Esta semana" + horas arriba a la derecha + botón tonal "Semana Actual" + tira de 7 días
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) {
                    var totalDragX = 0f
                    detectHorizontalDragGestures(
                        onDragStart = { totalDragX = 0f },
                        onHorizontalDrag = { _, dragAmount -> totalDragX += dragAmount },
                        onDragEnd = {
                            when {
                                totalDragX <= -swipeThresholdPx && currentCanNextWeek -> {
                                    weekSlideDirection = 1
                                    currentOnNextWeek()
                                }
                                totalDragX >= swipeThresholdPx && currentCanPrevWeek -> {
                                    weekSlideDirection = -1
                                    currentOnPrevWeek()
                                }
                            }
                            totalDragX = 0f
                        },
                        onDragCancel = { totalDragX = 0f }
                    )
                },
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardSurfaceColor),
            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = uiState.weekTitle,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = uiState.weekRangeLabel,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    AnimatedContent(
                        targetState = ShiftHoursCalculator.formatDuration(uiState.weeklySummary.totalMinutes),
                        transitionSpec = {
                            fadeIn(animationSpec = tween(180)) togetherWith fadeOut(animationSpec = tween(140))
                        },
                        label = "weekTotalHoursFade"
                    ) { formattedHours ->
                        Text(
                            text = formattedHours,
                            style = FastiMonoStyles.display,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                val assignmentWord = if (uiState.weeklySummary.workedDays == 1) {
                    "asignación"
                } else {
                    "asignaciones"
                }
                val francoWord = if (uiState.weeklySummary.offDays == 1) {
                    "franco"
                } else {
                    "francos"
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                        .padding(horizontal = 18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${uiState.weeklySummary.workedDays} $assignmentWord · ${uiState.weeklySummary.offDays} $francoWord",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )

                    AnimatedVisibility(
                        visible = uiState.weekOffset != 0,
                        enter = fadeIn(animationSpec = tween(180)),
                        exit = fadeOut(animationSpec = tween(160))
                    ) {
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = tonalButtonContainer,
                            border = BorderStroke(1.dp, tonalButtonBorder),
                            modifier = Modifier
                                .height(32.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .clickable {
                                    weekSlideDirection = if (uiState.weekOffset > 0) -1 else 1
                                    onResetWeek()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Replay,
                                    contentDescription = null,
                                    tint = tonalButtonContent,
                                    modifier = Modifier.size(15.dp)
                                )
                                Text(
                                    text = "Semana Actual",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tonalButtonContent,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                AnimatedContent(
                    targetState = uiState,
                    contentKey = { it.weekOffset },
                    transitionSpec = {
                        val dir = weekSlideDirection
                        (slideInHorizontally(animationSpec = tween(220)) { width ->
                            (width * 0.25f * dir).toInt()
                        } + fadeIn(animationSpec = tween(200)))
                            .togetherWith(
                                slideOutHorizontally(animationSpec = tween(180)) { width ->
                                    (-width * 0.25f * dir).toInt()
                                } + fadeOut(animationSpec = tween(160))
                            )
                    },
                    label = "weekDaysStripSlide"
                ) { weekState ->
                    if (weekState.weekDays.isNotEmpty()) {
                        val showPrevPeek = weekState.canGoPreviousWeek && weekState.previousWeekLastDay != null
                        val showNextPeek = weekState.canGoNextWeek && weekState.nextWeekFirstDay != null

                        Box(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clipToBounds()
                                    .drawWithContent {
                                        drawContent()
                                        val fadeWidth = 26.dp.toPx()
                                        if (showPrevPeek) {
                                            drawRect(
                                                brush = Brush.horizontalGradient(
                                                    colorStops = arrayOf(
                                                        0.0f to cardSurfaceColor,
                                                        0.38f to cardSurfaceColor.copy(alpha = 0.78f),
                                                        1.0f to Color.Transparent
                                                    ),
                                                    startX = 0f,
                                                    endX = fadeWidth
                                                ),
                                                topLeft = Offset.Zero,
                                                size = Size(fadeWidth, size.height)
                                            )
                                        }
                                        if (showNextPeek) {
                                            drawRect(
                                                brush = Brush.horizontalGradient(
                                                    colorStops = arrayOf(
                                                        0.0f to Color.Transparent,
                                                        0.62f to cardSurfaceColor.copy(alpha = 0.78f),
                                                        1.0f to cardSurfaceColor
                                                    ),
                                                    startX = size.width - fadeWidth,
                                                    endX = size.width
                                                ),
                                                topLeft = Offset(size.width - fadeWidth, 0f),
                                                size = Size(fadeWidth, size.height)
                                            )
                                        }
                                    }
                            ) {
                                if (showPrevPeek) {
                                    WeekDayCell(
                                        dayItem = weekState.previousWeekLastDay!!,
                                        onClick = {
                                            weekSlideDirection = -1
                                            onPreviousWeek()
                                        },
                                        modifier = Modifier
                                            .align(Alignment.CenterStart)
                                            .width(40.dp)
                                            .offset(x = (-16).dp)
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 28.dp),
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    weekState.weekDays.forEach { dayItem ->
                                        WeekDayCell(
                                            dayItem = dayItem,
                                            onClick = { onEditDateClick(dayItem.date) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }

                                if (showNextPeek) {
                                    WeekDayCell(
                                        dayItem = weekState.nextWeekFirstDay!!,
                                        onClick = {
                                            weekSlideDirection = 1
                                            onNextWeek()
                                        },
                                        modifier = Modifier
                                            .align(Alignment.CenterEnd)
                                            .width(40.dp)
                                            .offset(x = 16.dp)
                                    )
                                }
                            }

                            if (showPrevPeek) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterStart)
                                        .width(28.dp)
                                        .height(48.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {
                                                weekSlideDirection = -1
                                                onPreviousWeek()
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                        contentDescription = "Semana anterior",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }

                            if (showNextPeek) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.CenterEnd)
                                        .width(28.dp)
                                        .height(48.dp)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                            onClick = {
                                                weekSlideDirection = 1
                                                onNextWeek()
                                            }
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                        contentDescription = "Próxima semana",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2) Tarjeta Principal de Hoy (Hero Card)
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardSurfaceColor),
            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Schedule,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Hoy · $todayFormatted",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                val todayShift = uiState.todayShift
                when {
                    todayShift == null -> {
                        Text(
                            text = "Sin horario cargado",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    todayShift.status == ShiftStatus.OFF -> {
                        Text(
                            text = "Franco (Off)",
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    else -> {
                        val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
                        val startStr = todayShift.startTime?.format(timeFormatter) ?: "--:--"
                        val endStr = todayShift.endTime?.format(timeFormatter) ?: "--:--"
                        val durStr = ShiftHoursCalculator.formatDuration(
                            ShiftHoursCalculator.calculateShiftMinutes(todayShift)
                        )
                        Text(
                            text = buildAnnotatedString {
                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.onSurface)) {
                                    append("$startStr - $endStr ")
                                }
                                withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary)) {
                                    append("($durStr)")
                                }
                            },
                            style = FastiMonoStyles.large,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onViewTodayTeamClick,
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = tonalButtonContainer,
                            contentColor = tonalButtonContent
                        ),
                        border = BorderStroke(1.dp, tonalButtonBorder),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Groups,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Ver equipo de hoy",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = { onEditDateClick(today) },
                        shape = RoundedCornerShape(999.dp),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = neutralButtonContainer,
                            contentColor = MaterialTheme.colorScheme.onSurface
                        ),
                        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                        modifier = Modifier.height(44.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Editar",
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                uiState.nextUpcomingShift?.let { nextShift ->
                    HorizontalDivider(color = FastiTheme.colors.outlineVariant)
                    val prefix = if (nextShift.date == today.plusDays(1)) "Mañana" else "Próximo"
                    val nextDate = nextShift.date.format(upcomingDateFormatter)
                    Text(
                        text = "$prefix · $nextDate · ${ShiftHoursCalculator.formatShiftSummary(nextShift)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 3) Tarjeta de acceso directo a "Datos" (Esta quincena + Total del mes)
        Card(
            onClick = onOpenStatsClick,
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = cardSurfaceColor),
            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.BarChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Datos",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "Ir a Datos",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = FastiTheme.colors.outlineVariant)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Esta quincena",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = ShiftHoursCalculator.formatDuration(uiState.currentFortnightMinutes),
                            style = FastiMonoStyles.medium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Total del mes",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = ShiftHoursCalculator.formatDuration(uiState.currentMonthMinutes),
                            style = FastiMonoStyles.medium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(74.dp))
    }
}

@Composable
private fun WeekDayCell(
    dayItem: HomeWeekDayItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isOff = dayItem.shift?.status == ShiftStatus.OFF
    val isWorking = dayItem.shift?.status == ShiftStatus.WORKING
    val cellBg = when {
        dayItem.isToday -> FastiTheme.colors.workedContainer
        isOff -> FastiTheme.colors.offContainer
        else -> FastiTheme.colors.surfaceContainerLow
    }
    val cellBorder = if (dayItem.isToday) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        null
    }
    val valueText = when {
        isWorking -> ShiftHoursCalculator.formatDuration(
            ShiftHoursCalculator.calculateShiftMinutes(dayItem.shift!!)
        )
        isOff -> "Off"
        else -> "—"
    }

    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = cellBg,
        border = cellBorder,
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 2.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = dayItem.shortDayLabel,
                style = MaterialTheme.typography.labelSmall,
                color = if (dayItem.isToday) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false
            )
            Text(
                text = valueText,
                style = FastiMonoStyles.xSmall,
                fontWeight = if (dayItem.isToday || isWorking) FontWeight.SemiBold else FontWeight.Medium,
                color = when {
                    dayItem.isToday -> MaterialTheme.colorScheme.primary
                    isWorking -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                maxLines = 1,
                softWrap = false
            )
        }
    }
}