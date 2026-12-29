package com.graficasbk.app.ui.navigation

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.graficasbk.app.BuildConfig
import com.graficasbk.app.ExternalImportRequest
import com.graficasbk.app.GraficasBKApp
import com.graficasbk.app.R
import com.graficasbk.app.data.export.ScheduleFileHelper
import com.graficasbk.app.data.export.StagedScheduleImport
import com.graficasbk.app.data.remote.CloudShiftConflict
import com.graficasbk.app.data.remote.CloudSyncCheckResult
import com.graficasbk.app.data.remote.CloudSyncDownloadResult
import com.graficasbk.app.data.remote.PendingCloudUpdate
import com.graficasbk.app.data.storage.SchedulePhotoStorage
import com.graficasbk.app.domain.calculator.RestPeriodChecker
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.notifications.ShiftNotificationHelper
import com.graficasbk.app.ui.components.AppUpdateAvailableDialog
import com.graficasbk.app.ui.components.CloudShiftConflictDialog
import com.graficasbk.app.ui.components.CloudSyncProgressDialog
import com.graficasbk.app.ui.components.CloudUpdateAvailableDialog
import com.graficasbk.app.ui.components.GlowIntensity
import com.graficasbk.app.ui.components.GlowOrigin
import com.graficasbk.app.ui.components.LocalSharedAtmosphericGlowActive
import com.graficasbk.app.ui.components.animatedAtmosphericGlow
import com.graficasbk.app.ui.screens.about.AboutScreen
import com.graficasbk.app.ui.screens.calendar.CalendarScreen
import com.graficasbk.app.ui.screens.calendar.CalendarViewModel
import com.graficasbk.app.ui.screens.history.HistoryScreen
import com.graficasbk.app.ui.screens.history.HistoryViewModel
import com.graficasbk.app.ui.screens.home.HomeScreen
import com.graficasbk.app.ui.screens.home.HomeViewModel
import com.graficasbk.app.ui.screens.login.LoginScreen
import com.graficasbk.app.ui.screens.login.LoginViewModel
import com.graficasbk.app.ui.screens.menu.AccountsScreen
import com.graficasbk.app.ui.screens.menu.OptionsScreen
import com.graficasbk.app.ui.screens.menu.ProfileScreen
import com.graficasbk.app.ui.screens.menu.TutorialsScreen
import com.graficasbk.app.ui.screens.shift_entry.ShiftEntryScreen
import com.graficasbk.app.ui.screens.shift_entry.ShiftEntryViewModel
import com.graficasbk.app.ui.screens.stats.SalaryCalculatorScreen
import com.graficasbk.app.ui.screens.stats.SalaryCalculatorViewModel
import com.graficasbk.app.ui.screens.stats.SavedSchedulesScreen
import com.graficasbk.app.ui.screens.stats.StatsScreen
import com.graficasbk.app.ui.screens.stats.StatsViewModel
import com.graficasbk.app.ui.screens.team.TeamScreen
import com.graficasbk.app.ui.screens.team.TeamViewModel
import com.graficasbk.app.ui.theme.FastiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

private sealed interface AuthSessionState {
    data object Loading : AuthSessionState
    data object LoggedOut : AuthSessionState
    data class LoggedIn(val profile: EmployeeProfile) : AuthSessionState
}

private data class BottomNavTab(
    val label: String,
    val route: AppRoute,
    val selectedIcon: ImageVector? = null,
    val unselectedIcon: ImageVector? = null,
    val drawableIconRes: Int? = null
)

private data class CloudSyncOverlayState(
    val storeName: String,
    val subtitle: String,
    val progress: Float?
)

private val bottomNavTabs = listOf(
    BottomNavTab("Inicio", AppRoute.Home, Icons.Filled.Home, Icons.Outlined.Home),
    BottomNavTab("Mi Calendario", AppRoute.Calendar, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    BottomNavTab("Planillas", AppRoute.Team, drawableIconRes = R.drawable.ic_tab_planillas)
)

@Composable
fun GraficasBKNavHost(
    externalImportRequest: ExternalImportRequest? = null,
    onExternalImportConsumed: (Long) -> Unit = {}
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as GraficasBKApp }
    val repository = app.repository

    val sessionState by produceState<AuthSessionState>(
        initialValue = AuthSessionState.Loading,
        key1 = repository
    ) {
        repository.observeCurrentUser().collect { user ->
            value = if (user != null) {
                AuthSessionState.LoggedIn(user)
            } else {
                AuthSessionState.LoggedOut
            }
        }
    }

    when (val state = sessionState) {
        AuthSessionState.Loading -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
            )
        }

        AuthSessionState.LoggedOut -> {
            val loginViewModel: LoginViewModel = viewModel(
                factory = LoginViewModel.factory(repository)
            )
            LoginScreen(viewModel = loginViewModel)

            if (externalImportRequest != null) {
                AlertDialog(
                    onDismissRequest = { onExternalImportConsumed(externalImportRequest.id) },
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                    title = { Text("Iniciá sesión para cargar horarios") },
                    text = {
                        Text(
                            "Primero ingresá tu nombre y legajo en Fasti Horas. Luego volvé a abrir el archivo desde WhatsApp para cargar los horarios."
                        )
                    },
                    confirmButton = {
                        TextButton(onClick = { onExternalImportConsumed(externalImportRequest.id) }) {
                            Text("Entendido")
                        }
                    }
                )
            }
        }

        is AuthSessionState.LoggedIn -> {
            key(state.profile.legajo) {
                AuthenticatedAppScaffold(
                    app = app,
                    currentUser = state.profile,
                    externalImportRequest = externalImportRequest,
                    onExternalImportConsumed = onExternalImportConsumed
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedAppScaffold(
    app: GraficasBKApp,
    currentUser: EmployeeProfile,
    externalImportRequest: ExternalImportRequest?,
    onExternalImportConsumed: (Long) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val scaffoldSnackbarHostState = remember { SnackbarHostState() }

    val repository = app.repository
    val notificationPreferences = app.notificationPreferences
    val themePreferences = app.themePreferences
    val onboardingPreferences = app.onboardingPreferences
    val salaryPreferences = app.salaryPreferences
    val dayNotesPreferences = app.dayNotesPreferences
    val manualShiftPreferences = app.manualShiftPreferences
    val scheduleRecognizer = app.scheduleRecognizer
    val cloudSyncPreferences = app.cloudSyncPreferences
    val cloudSyncManager = app.cloudSyncManager
    val appUpdateManager = app.appUpdateManager

    // Selecciona inmediatamente la configuración de nube de la cuenta activa
    remember(currentUser.legajo) {
        cloudSyncPreferences.setActiveAccount(currentUser.legajo)
        true
    }

    val cloudSettings by cloudSyncPreferences.settings.collectAsStateWithLifecycle()
    val cloudConnectionStatus by cloudSyncPreferences.connectionStatus.collectAsStateWithLifecycle()
    val startupUpdateRelease by appUpdateManager.startupPromptRelease.collectAsStateWithLifecycle()
    val showCloudSyncButton = BuildConfig.CLOUD_SYNC_ENABLED &&
            cloudSyncManager.isClientConfigured &&
            cloudSettings.hasReaderConfig

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val showBottomBar = bottomNavTabs.any { tab ->
        currentDestination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
    }

    var isHomeMenuOpen by remember { mutableStateOf(false) }
    var pendingTeamDate by remember { mutableStateOf<LocalDate?>(null) }
    var pendingOpenTeamScan by remember { mutableStateOf(false) }
    var pendingQuickImport by remember { mutableStateOf<StagedScheduleImport?>(null) }
    var isQuickImportBusy by remember { mutableStateOf(false) }

    var isCloudSyncBusy by remember { mutableStateOf(false) }
    var cloudSyncOverlay by remember { mutableStateOf<CloudSyncOverlayState?>(null) }
    var pendingCloudUpdate by remember { mutableStateOf<PendingCloudUpdate?>(null) }
    var pendingShiftConflicts by remember { mutableStateOf<List<CloudShiftConflict>>(emptyList()) }
    var cloudSyncNeedsConfigMessage by remember { mutableStateOf<String?>(null) }

    // Botón "Cargar" únicamente en Inicio y cuando el menú lateral está cerrado
    val isOnHome = currentDestination?.hierarchy?.any {
        it.hasRoute(AppRoute.Home::class)
    } == true
    val showAddFab = isOnHome && !isHomeMenuOpen

    suspend fun checkShiftAlertsForCurrentUser() {
        val myShifts = repository.getAllShiftsForEmployee(currentUser.legajo)
        val today = LocalDate.now()
        val appContext = context.applicationContext
        val upcomingViolations = RestPeriodChecker.findViolations(myShifts)
            .filter { !it.nextShift.date.isBefore(today) }
        if (upcomingViolations.isNotEmpty()) {
            ShiftNotificationHelper.showRestWarningNotification(appContext, upcomingViolations)
        }
        val upcomingDurationAlerts = RestPeriodChecker.findUpcomingDurationAlerts(myShifts, today)
        if (upcomingDurationAlerts.isNotEmpty()) {
            ShiftNotificationHelper.showDurationWarningNotification(appContext, upcomingDurationAlerts)
        }
    }

    suspend fun executePendingDownload(pending: PendingCloudUpdate) {
        val showProgressCard = !pending.hasOnlyManualConflicts
        if (showProgressCard) {
            cloudSyncOverlay = CloudSyncOverlayState(
                storeName = pending.storeName,
                subtitle = "Espera un momento.",
                progress = 0.08f
            )
        }
        try {
            when (
                val result = cloudSyncManager.applyPendingCloudUpdate(
                    pending = pending,
                    currentUserLegajo = currentUser.legajo,
                    onProgress = { fraction, status ->
                        if (showProgressCard) {
                            cloudSyncOverlay = CloudSyncOverlayState(
                                storeName = pending.storeName,
                                subtitle = status,
                                progress = fraction
                            )
                        }
                    }
                )
            ) {
                is CloudSyncDownloadResult.Error -> {
                    scaffoldSnackbarHostState.showSnackbar(result.message)
                }

                is CloudSyncDownloadResult.Success -> {
                    checkShiftAlertsForCurrentUser()
                    if (result.conflicts.isNotEmpty()) {
                        pendingShiftConflicts = result.conflicts
                    }
                    if (result.updatedDays > 0 || result.downloadedPhotos > 0 || result.failedPhotos > 0) {
                        val message = buildString {
                            append("Actualizado (${result.storeName}): ")
                            val parts = mutableListOf<String>()
                            if (result.updatedDays > 0) {
                                parts.add(
                                    "${result.updatedDays} " +
                                            if (result.updatedDays == 1) "planilla" else "planillas"
                                )
                            }
                            if (result.downloadedPhotos > 0) {
                                parts.add(
                                    "${result.downloadedPhotos} " +
                                            if (result.downloadedPhotos == 1) "foto" else "fotos"
                                )
                            }
                            append(parts.joinToString(" y ").ifBlank { "sin cambios" })
                            if (result.failedPhotos > 0) {
                                append(" (${result.failedPhotos} foto(s) pendientes)")
                            }
                            append(".")
                        }
                        scaffoldSnackbarHostState.showSnackbar(message)
                    }
                }
            }
        } finally {
            cloudSyncOverlay = null
        }
    }

    fun triggerAutoCloudSync() {
        val currentSettings = cloudSyncPreferences.settings.value
        val canSync = BuildConfig.CLOUD_SYNC_ENABLED &&
                cloudSyncManager.isClientConfigured &&
                currentSettings.hasReaderConfig
        if (!canSync || isCloudSyncBusy || isQuickImportBusy) return

        coroutineScope.launch {
            isCloudSyncBusy = true
            try {
                when (
                    val check = cloudSyncManager.checkForCloudUpdates(
                        isAuto = true,
                        currentUserLegajo = currentUser.legajo
                    )
                ) {
                    CloudSyncCheckResult.SkippedSilently,
                    is CloudSyncCheckResult.UpToDate -> Unit

                    is CloudSyncCheckResult.Error -> {
                        if (check.isRateLimitError) {
                            scaffoldSnackbarHostState.showSnackbar(check.message)
                        }
                    }

                    is CloudSyncCheckResult.UpdatesAvailable -> {
                        executePendingDownload(check.pending)
                    }
                }
            } finally {
                isCloudSyncBusy = false
            }
        }
    }

    fun triggerAutoAppUpdateCheck() {
        val currentSettings = cloudSyncPreferences.settings.value
        if (!appUpdateManager.isFeatureEnabled || !currentSettings.hasReaderConfig) return
        coroutineScope.launch {
            appUpdateManager.checkForUpdates(isAuto = true)
        }
    }

    fun triggerManualCloudSync() {
        if (isCloudSyncBusy || isQuickImportBusy) return
        coroutineScope.launch {
            isCloudSyncBusy = true
            val currentSettings = cloudSyncPreferences.settings.value
            val storeLabel = currentSettings.verifiedStoreName.ifBlank { currentSettings.storeId }
            cloudSyncOverlay = CloudSyncOverlayState(
                storeName = storeLabel,
                subtitle = "Comprobando novedades...",
                progress = null
            )
            try {
                when (
                    val check = cloudSyncManager.checkForCloudUpdates(
                        isAuto = false,
                        currentUserLegajo = currentUser.legajo
                    )
                ) {
                    CloudSyncCheckResult.SkippedSilently -> Unit

                    is CloudSyncCheckResult.UpToDate -> {
                        cloudSyncOverlay = null
                        scaffoldSnackbarHostState.showSnackbar(
                            "Ya tenés todas las gráficas al día (${check.storeName})."
                        )
                    }

                    is CloudSyncCheckResult.Error -> {
                        cloudSyncOverlay = null
                        if (check.needsConfiguration) {
                            cloudSyncNeedsConfigMessage = check.message
                        } else {
                            scaffoldSnackbarHostState.showSnackbar(check.message)
                        }
                    }

                    is CloudSyncCheckResult.UpdatesAvailable -> {
                        cloudSyncOverlay = null
                        if (check.pending.hasOnlyManualConflicts) {
                            executePendingDownload(check.pending)
                        } else {
                            pendingCloudUpdate = check.pending
                        }
                    }
                }
            } finally {
                cloudSyncOverlay = null
                isCloudSyncBusy = false
            }
        }
    }

    // Actualización automática al iniciar/retomar la app (horarios + chequeo OTA en flavor user)
    LifecycleEventEffect(Lifecycle.Event.ON_START) {
        triggerAutoCloudSync()
        triggerAutoAppUpdateCheck()
    }

    fun readAndStageImport(uri: Uri) {
        if (isQuickImportBusy) return
        coroutineScope.launch {
            isQuickImportBusy = true
            try {
                ScheduleFileHelper.readImportFromUri(context, uri)
                    .onSuccess { staged ->
                        val previousDir = pendingQuickImport?.stagingDir
                        pendingQuickImport = staged
                        if (previousDir != null && previousDir != staged.stagingDir) {
                            withContext(Dispatchers.IO) {
                                SchedulePhotoStorage.deleteDirectorySafely(previousDir)
                            }
                        }
                    }
                    .onFailure { error ->
                        scaffoldSnackbarHostState.showSnackbar(
                            error.message ?: "No se pudo leer el archivo seleccionado."
                        )
                    }
            } finally {
                isQuickImportBusy = false
            }
        }
    }

    LaunchedEffect(externalImportRequest?.id) {
        val request = externalImportRequest ?: return@LaunchedEffect
        onExternalImportConsumed(request.id)
        isHomeMenuOpen = false
        readAndStageImport(request.uri)
    }

    fun dismissQuickImport() {
        val dir = pendingQuickImport?.stagingDir
        pendingQuickImport = null
        if (dir != null) {
            coroutineScope.launch(Dispatchers.IO) {
                SchedulePhotoStorage.deleteDirectorySafely(dir)
            }
        }
    }

    LaunchedEffect(currentDestination) {
        isHomeMenuOpen = false
    }

    fun navigateToTopLevel(route: AppRoute) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    val (glowOrigin, glowIntensity) = when {
        currentDestination == null -> GlowOrigin.TOP_LEFT to GlowIntensity.PRIMARY
        currentDestination.hierarchy.any { it.hasRoute(AppRoute.Home::class) } ->
            GlowOrigin.TOP_LEFT to GlowIntensity.PRIMARY
        currentDestination.hierarchy.any { it.hasRoute(AppRoute.Calendar::class) } ->
            GlowOrigin.TOP_CENTER to GlowIntensity.PRIMARY
        currentDestination.hierarchy.any { it.hasRoute(AppRoute.Team::class) } ->
            GlowOrigin.TOP_RIGHT to GlowIntensity.PRIMARY
        currentDestination.hierarchy.any { it.hasRoute(AppRoute.ShiftEntry::class) } ->
            GlowOrigin.TOP_CENTER to GlowIntensity.SUBTLE
        else ->
            GlowOrigin.TOP_LEFT to GlowIntensity.SUBTLE
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .animatedAtmosphericGlow(
                origin = glowOrigin,
                intensity = glowIntensity
            )
    ) {
        CompositionLocalProvider(LocalSharedAtmosphericGlowActive provides true) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = Color.Transparent,
                contentColor = MaterialTheme.colorScheme.onBackground,
                snackbarHost = { SnackbarHost(hostState = scaffoldSnackbarHostState) },
                bottomBar = {
                    if (showBottomBar) {
                        Column {
                            HorizontalDivider(
                                thickness = 1.dp,
                                color = FastiTheme.colors.outlineVariant
                            )
                            NavigationBar(
                                containerColor = FastiTheme.colors.surfaceContainerLow,
                                tonalElevation = 0.dp
                            ) {
                                bottomNavTabs.forEach { tab ->
                                    val isSelected = currentDestination?.hierarchy?.any {
                                        it.hasRoute(tab.route::class)
                                    } == true

                                    NavigationBarItem(
                                        selected = isSelected,
                                        onClick = { navigateToTopLevel(tab.route) },
                                        icon = {
                                            if (tab.drawableIconRes != null) {
                                                Icon(
                                                    painter = painterResource(id = tab.drawableIconRes),
                                                    contentDescription = tab.label,
                                                    modifier = Modifier.size(24.dp)
                                                )
                                            } else {
                                                val vector = if (isSelected) tab.selectedIcon else tab.unselectedIcon
                                                if (vector != null) {
                                                    Icon(
                                                        imageVector = vector,
                                                        contentDescription = tab.label
                                                    )
                                                }
                                            }
                                        },
                                        label = {
                                            Text(
                                                text = tab.label,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = MaterialTheme.colorScheme.primary,
                                            selectedTextColor = MaterialTheme.colorScheme.primary,
                                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
                            }
                        }
                    }
                },
                floatingActionButton = {
                    if (showAddFab) {
                        ExtendedFloatingActionButton(
                            onClick = {
                                pendingOpenTeamScan = true
                                navigateToTopLevel(AppRoute.Team)
                            },
                            shape = RoundedCornerShape(16.dp),
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ) {
                            Text(
                                text = "Cargar",
                                fontWeight = FontWeight.SemiBold
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Outlined.DocumentScanner,
                                contentDescription = "Escanear planillas"
                            )
                        }
                    }
                }
            ) { innerPadding ->
                val layoutDirection = LocalLayoutDirection.current
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            start = innerPadding.calculateStartPadding(layoutDirection),
                            end = innerPadding.calculateEndPadding(layoutDirection),
                            bottom = innerPadding.calculateBottomPadding()
                        )
                ) {
                    NavHost(
                        navController = navController,
                        startDestination = AppRoute.Home,
                        modifier = Modifier.fillMaxSize(),
                        enterTransition = { fadeIn(animationSpec = tween(200)) },
                        exitTransition = { fadeOut(animationSpec = tween(200)) },
                        popEnterTransition = { fadeIn(animationSpec = tween(200)) },
                        popExitTransition = { fadeOut(animationSpec = tween(200)) }
                    ) {
                        composable<AppRoute.Home> {
                            val homeViewModel: HomeViewModel = viewModel(
                                factory = HomeViewModel.factory(repository, notificationPreferences)
                            )
                            HomeScreen(
                                viewModel = homeViewModel,
                                onboardingPreferences = onboardingPreferences,
                                showCloudSyncButton = showCloudSyncButton,
                                isCloudSyncBusy = isCloudSyncBusy,
                                cloudStoreName = cloudSettings.verifiedStoreName,
                                cloudConnectionStatus = cloudConnectionStatus,
                                onManualCloudSyncClick = { triggerManualCloudSync() },
                                onNavigateToTeamToday = { date ->
                                    pendingTeamDate = date
                                    navigateToTopLevel(AppRoute.Team)
                                },
                                onNavigateToEditShift = { dateIso ->
                                    navController.navigate(AppRoute.ShiftEntry(initialDateIso = dateIso))
                                },
                                onNavigateToStats = {
                                    navController.navigate(AppRoute.Stats)
                                },
                                onNavigateToProfile = { navController.navigate(AppRoute.Profile) },
                                onNavigateToAccounts = { navController.navigate(AppRoute.Accounts) },
                                onNavigateToOptions = { navController.navigate(AppRoute.Options) },
                                onNavigateToAbout = { navController.navigate(AppRoute.About) },
                                onMenuOpenChanged = { isOpen ->
                                    isHomeMenuOpen = isOpen
                                }
                            )
                        }
                        composable<AppRoute.Calendar> {
                            val calendarViewModel: CalendarViewModel = viewModel(
                                factory = CalendarViewModel.factory(
                                    repository = repository,
                                    dayNotesPreferences = dayNotesPreferences,
                                    salaryPreferences = salaryPreferences
                                )
                            )
                            CalendarScreen(
                                viewModel = calendarViewModel,
                                currentUserLegajo = currentUser.legajo,
                                onboardingPreferences = onboardingPreferences,
                                onNavigateToShiftEntry = { dateIso ->
                                    navController.navigate(AppRoute.ShiftEntry(initialDateIso = dateIso))
                                },
                                onNavigateToTeam = { date ->
                                    pendingTeamDate = date
                                    navigateToTopLevel(AppRoute.Team)
                                }
                            )
                        }
                        composable<AppRoute.Team> {
                            val teamViewModel: TeamViewModel = viewModel(
                                factory = TeamViewModel.factory(
                                    repository = repository,
                                    recognizer = scheduleRecognizer,
                                    cloudSyncManager = cloudSyncManager
                                )
                            )
                            LaunchedEffect(pendingTeamDate) {
                                pendingTeamDate?.let { targetDate ->
                                    teamViewModel.selectDate(targetDate)
                                    pendingTeamDate = null
                                }
                            }
                            TeamScreen(
                                viewModel = teamViewModel,
                                currentUserLegajo = currentUser.legajo,
                                onboardingPreferences = onboardingPreferences,
                                openCaptureDialogOnLaunch = pendingOpenTeamScan,
                                onCaptureDialogLaunchConsumed = { pendingOpenTeamScan = false },
                                onNavigateToOptions = { navController.navigate(AppRoute.Options) }
                            )
                        }
                        composable<AppRoute.Profile> {
                            ProfileScreen(
                                repository = repository,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                        composable<AppRoute.Accounts> {
                            AccountsScreen(
                                repository = repository,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                        composable<AppRoute.Options> {
                            OptionsScreen(
                                repository = repository,
                                themePreferences = themePreferences,
                                notificationPreferences = notificationPreferences,
                                onboardingPreferences = onboardingPreferences,
                                cloudSyncPreferences = cloudSyncPreferences,
                                cloudSyncManager = cloudSyncManager,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                        composable<AppRoute.Tutorials> {
                            TutorialsScreen(
                                repository = repository,
                                onboardingPreferences = onboardingPreferences,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                        composable<AppRoute.About> {
                            AboutScreen(
                                repository = repository,
                                appUpdateManager = appUpdateManager,
                                onNavigateToOptions = { navController.navigate(AppRoute.Options) },
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable<AppRoute.Stats> {
                            val statsViewModel: StatsViewModel = viewModel(
                                factory = StatsViewModel.factory(repository, salaryPreferences)
                            )
                            StatsScreen(
                                viewModel = statsViewModel,
                                currentUserLegajo = currentUser.legajo,
                                onboardingPreferences = onboardingPreferences,
                                onNavigateToHistory = {
                                    navController.navigate(AppRoute.History)
                                },
                                onNavigateToSavedSchedules = {
                                    navController.navigate(AppRoute.SavedSchedules)
                                },
                                onNavigateToSalaryCalculator = { yearMonthIso ->
                                    navController.navigate(
                                        AppRoute.SalaryCalculator(initialYearMonthIso = yearMonthIso)
                                    )
                                },
                                onNavigateBack = {
                                    navController.popBackStack()
                                }
                            )
                        }
                        composable<AppRoute.SalaryCalculator> { entry ->
                            val route = entry.toRoute<AppRoute.SalaryCalculator>()
                            val salaryViewModel: SalaryCalculatorViewModel = viewModel(
                                factory = SalaryCalculatorViewModel.factory(
                                    repository = repository,
                                    salaryPreferences = salaryPreferences,
                                    initialYearMonthIso = route.initialYearMonthIso
                                )
                            )
                            SalaryCalculatorScreen(
                                viewModel = salaryViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }

                        composable<AppRoute.SavedSchedules> {
                            SavedSchedulesScreen(
                                repository = repository,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                        composable<AppRoute.History> {
                            val historyViewModel: HistoryViewModel = viewModel(
                                factory = HistoryViewModel.factory(repository)
                            )
                            HistoryScreen(
                                viewModel = historyViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                        composable<AppRoute.ShiftEntry> { entry ->
                            val route = entry.toRoute<AppRoute.ShiftEntry>()
                            val shiftEntryViewModel: ShiftEntryViewModel = viewModel(
                                factory = ShiftEntryViewModel.factory(
                                    repository = repository,
                                    initialDateIso = route.initialDateIso,
                                    manualShiftStore = manualShiftPreferences
                                )
                            )
                            ShiftEntryScreen(
                                viewModel = shiftEntryViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                    }
                }
            }
        }
    }

    // Cartel elegante "Actualizando horarios" durante comprobación / descarga
    cloudSyncOverlay?.let { overlay ->
        CloudSyncProgressDialog(
            storeName = overlay.storeName,
            subtitle = overlay.subtitle,
            progress = overlay.progress
        )
    }

    // Confirmación manual antes de bajar horarios y fotos desde Cloudflare
    pendingCloudUpdate?.let { pending ->
        CloudUpdateAvailableDialog(
            pending = pending,
            onConfirmDownload = {
                val target = pending
                pendingCloudUpdate = null
                coroutineScope.launch {
                    isCloudSyncBusy = true
                    try {
                        executePendingDownload(target)
                    } finally {
                        isCloudSyncBusy = false
                    }
                }
            },
            onDismiss = { pendingCloudUpdate = null }
        )
    }

    // Popup de discrepancia (solo para el legajo del usuario actual, hoy o días futuros)
    pendingShiftConflicts.firstOrNull()?.let { currentConflict ->
        CloudShiftConflictDialog(
            conflict = currentConflict,
            totalPendingConflicts = pendingShiftConflicts.size,
            onKeepManual = {
                val target = currentConflict
                pendingShiftConflicts = pendingShiftConflicts.drop(1)
                coroutineScope.launch {
                    cloudSyncManager.resolveShiftConflict(target, useCloudShift = false)
                }
            },
            onUseCloud = {
                val target = currentConflict
                pendingShiftConflicts = pendingShiftConflicts.drop(1)
                coroutineScope.launch {
                    cloudSyncManager.resolveShiftConflict(target, useCloudShift = true)
                    checkShiftAlertsForCurrentUser()
                }
            },
            onDecideLater = {
                pendingShiftConflicts = pendingShiftConflicts.drop(1)
            }
        )
    }

    // Popup automático de nueva versión de la app (solo flavor user, sin pisar otros diálogos)
    val canShowAppUpdatePrompt = cloudSyncOverlay == null &&
            pendingCloudUpdate == null &&
            pendingShiftConflicts.isEmpty() &&
            pendingQuickImport == null &&
            !isQuickImportBusy

    if (canShowAppUpdatePrompt) {
        startupUpdateRelease?.let { release ->
            AppUpdateAvailableDialog(
                release = release,
                onGoToUpdate = {
                    appUpdateManager.consumeStartupPrompt()
                    navController.navigate(AppRoute.About) {
                        launchSingleTop = true
                    }
                },
                onDismiss = {
                    appUpdateManager.dismissStartupPrompt(release.versionCode)
                }
            )
        }
    }

    // Aviso si falta configurar código de tienda o contraseña en Ajustes
    cloudSyncNeedsConfigMessage?.let { configMessage ->
        AlertDialog(
            onDismissRequest = { cloudSyncNeedsConfigMessage = null },
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            shape = RoundedCornerShape(20.dp),
            title = { Text("Configurar tienda", style = MaterialTheme.typography.titleLarge) },
            text = { Text(configMessage) },
            confirmButton = {
                TextButton(
                    onClick = {
                        cloudSyncNeedsConfigMessage = null
                        navController.navigate(AppRoute.Options)
                    }
                ) {
                    Text("Ir a Ajustes", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { cloudSyncNeedsConfigMessage = null }) {
                    Text("Cancelar")
                }
            }
        )
    }

    // Progreso al leer o guardar un archivo externo (WhatsApp/Archivos)
    if (isQuickImportBusy) {
        AlertDialog(
            onDismissRequest = {},
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            title = { Text("Procesando archivo") },
            text = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                    Text("Cargando horarios y fotos...", style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = {}
        )
    }

    // Diálogo de confirmación de carga rápida desde un archivo externo
    pendingQuickImport?.let { data ->
        AlertDialog(
            onDismissRequest = { dismissQuickImport() },
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
            title = { Text("Confirmar carga de horas") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Empleados en el archivo: ${data.teamResult.employees.size}")
                    Text("Horarios totales a cargar: ${data.teamResult.shifts.size}")
                    if (data.photoCount > 0) {
                        Text("Fotos de gráficas incluidas: ${data.photoCount}")
                    } else if (!data.isZipArchive) {
                        Text(
                            text = "Archivo .json clásico (sin fotos). Tus fotos guardadas se conservarán.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val toApply = data
                        pendingQuickImport = null
                        coroutineScope.launch {
                            isQuickImportBusy = true
                            try {
                                ScheduleFileHelper.applyStagedImport(
                                    appContext = context.applicationContext,
                                    repository = repository,
                                    staged = toApply
                                ).onSuccess { message ->
                                    scaffoldSnackbarHostState.showSnackbar(message)
                                }.onFailure { error ->
                                    scaffoldSnackbarHostState.showSnackbar(
                                        error.message ?: "No se pudieron guardar los horarios."
                                    )
                                }
                            } finally {
                                isQuickImportBusy = false
                            }
                        }
                    }
                ) {
                    Text("Cargar")
                }
            },
            dismissButton = {
                TextButton(onClick = { dismissQuickImport() }) {
                    Text("Cancelar")
                }
            }
        )
    }
}