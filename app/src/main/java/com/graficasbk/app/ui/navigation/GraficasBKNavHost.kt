package com.graficasbk.app.ui.navigation

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.DocumentScanner
import androidx.compose.material.icons.outlined.EditCalendar
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import com.graficasbk.app.ExternalImportRequest
import com.graficasbk.app.GraficasBKApp
import com.graficasbk.app.data.export.ScheduleFileHelper
import com.graficasbk.app.data.export.StagedScheduleImport
import com.graficasbk.app.data.preferences.TutorialTip
import com.graficasbk.app.data.storage.SchedulePhotoStorage
import com.graficasbk.app.domain.model.EmployeeProfile
import com.graficasbk.app.ui.components.GlowIntensity
import com.graficasbk.app.ui.components.GlowOrigin
import com.graficasbk.app.ui.components.LocalSharedAtmosphericGlowActive
import com.graficasbk.app.ui.components.TutorialBulletItem
import com.graficasbk.app.ui.components.TutorialTipCard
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
import com.graficasbk.app.ui.screens.stats.SalaryCalculatorScreen
import com.graficasbk.app.ui.screens.stats.SalaryCalculatorViewModel




private sealed interface AuthSessionState {
    data object Loading : AuthSessionState
    data object LoggedOut : AuthSessionState
    data class LoggedIn(val profile: EmployeeProfile) : AuthSessionState
}

private data class BottomNavTab(
    val label: String,
    val route: AppRoute,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val bottomNavTabs = listOf(
    BottomNavTab("Inicio", AppRoute.Home, Icons.Filled.Home, Icons.Outlined.Home),
    BottomNavTab("Mi Calendario", AppRoute.Calendar, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    BottomNavTab("Equipo", AppRoute.Team, Icons.Filled.Groups, Icons.Outlined.Groups)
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
    val scheduleRecognizer = app.scheduleRecognizer

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val showBottomBar = bottomNavTabs.any { tab ->
        currentDestination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
    }

    var fabMenuExpanded by remember { mutableStateOf(false) }
    var isHomeMenuOpen by remember { mutableStateOf(false) }
    var pendingTeamDate by remember { mutableStateOf<LocalDate?>(null) }
    var pendingOpenTeamScan by remember { mutableStateOf(false) }
    var pendingQuickImport by remember { mutableStateOf<StagedScheduleImport?>(null) }
    var isQuickImportBusy by remember { mutableStateOf(false) }

    // Botón "+ Cargar" únicamente en Inicio y cuando el menú lateral está cerrado
    val isOnHome = currentDestination?.hierarchy?.any {
        it.hasRoute(AppRoute.Home::class)
    } == true
    val showAddFab = isOnHome && !isHomeMenuOpen

    val dismissedTips by onboardingPreferences.dismissedKeys.collectAsStateWithLifecycle()
    val showFabMenuTutorial = fabMenuExpanded && onboardingPreferences.isTipVisible(
        dismissed = dismissedTips,
        legajo = currentUser.legajo,
        tip = TutorialTip.HOME_FAB_MENU
    )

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

    val quickImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            readAndStageImport(uri)
        }
    }

    LaunchedEffect(externalImportRequest?.id) {
        val request = externalImportRequest ?: return@LaunchedEffect
        onExternalImportConsumed(request.id)
        fabMenuExpanded = false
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
        fabMenuExpanded = false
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
                                            Icon(
                                                imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.label
                                            )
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
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AnimatedVisibility(
                                visible = fabMenuExpanded,
                                enter = fadeIn() + expandVertically(expandFrom = Alignment.Bottom),
                                exit = fadeOut() + shrinkVertically(shrinkTowards = Alignment.Bottom)
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (showFabMenuTutorial) {
                                        FabFirstTimeTutorialCard(
                                            onDismiss = {
                                                onboardingPreferences.dismissTip(
                                                    legajo = currentUser.legajo,
                                                    tip = TutorialTip.HOME_FAB_MENU
                                                )
                                            }
                                        )
                                    }

                                    FabMenuOption(
                                        label = "Cargar archivo de horarios",
                                        icon = Icons.Outlined.UploadFile,
                                        contentDescription = "Subir archivo .zip o .json de horarios",
                                        onClick = {
                                            fabMenuExpanded = false
                                            quickImportLauncher.launch(arrayOf("*/*"))
                                        }
                                    )
                                    FabMenuOption(
                                        label = "Escanear planilla de horas",
                                        icon = Icons.Outlined.DocumentScanner,
                                        contentDescription = "Escanear planillas del grupo",
                                        onClick = {
                                            fabMenuExpanded = false
                                            pendingOpenTeamScan = true
                                            navigateToTopLevel(AppRoute.Team)
                                        }
                                    )
                                    FabMenuOption(
                                        label = "Introducir horas manualmente",
                                        icon = Icons.Outlined.EditCalendar,
                                        contentDescription = "Introducir horas individuales a mano",
                                        onClick = {
                                            fabMenuExpanded = false
                                            navController.navigate(AppRoute.ShiftEntry())
                                        }
                                    )
                                }
                            }

                            if (fabMenuExpanded) {
                                FloatingActionButton(
                                    onClick = { fabMenuExpanded = false },
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = "Cerrar menú"
                                    )
                                }
                            } else {
                                ExtendedFloatingActionButton(
                                    onClick = { fabMenuExpanded = true },
                                    icon = {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = null
                                        )
                                    },
                                    text = {
                                        Text(
                                            text = "Cargar",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    containerColor = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                )
                            }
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
                                onNavigateToTutorials = { navController.navigate(AppRoute.Tutorials) },
                                onNavigateToAbout = { navController.navigate(AppRoute.About) },
                                onMenuOpenChanged = { isOpen ->
                                    isHomeMenuOpen = isOpen
                                    if (isOpen) fabMenuExpanded = false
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
                                factory = TeamViewModel.factory(repository, scheduleRecognizer)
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
                                onCaptureDialogLaunchConsumed = { pendingOpenTeamScan = false }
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
                                    initialDateIso = route.initialDateIso
                                )
                            )
                            ShiftEntryScreen(
                                viewModel = shiftEntryViewModel,
                                onNavigateBack = { navController.popBackStack() }
                            )
                        }
                    }

                    if (showAddFab && fabMenuExpanded) {
                        val scrimAlpha = if (FastiTheme.colors.isDark) 0.72f else 0.45f
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color.Black.copy(alpha = scrimAlpha))
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = { fabMenuExpanded = false }
                                )
                        )
                    }
                }
            }
        }
    }

    // Progreso al leer o guardar un archivo (desde "+ Cargar" o desde WhatsApp/Archivos)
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

    // Diálogo de confirmación de carga rápida (desde Inicio o desde un archivo externo)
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

@Composable
private fun FabFirstTimeTutorialCard(
    onDismiss: () -> Unit
) {
    TutorialTipCard(
        modifier = Modifier.widthIn(max = 310.dp),
        icon = Icons.AutoMirrored.Outlined.HelpOutline,
        title = "Elegí cómo cargar",
        showCloseIcon = false,
        bulletsAsCards = true,
        bullets = listOf(
            TutorialBulletItem(
                icon = Icons.Outlined.UploadFile,
                label = "Subir archivo",
                description = "si un compañero te compartió el archivo de horas."
            ),
            TutorialBulletItem(
                icon = Icons.Outlined.DocumentScanner,
                label = "Escanear planilla",
                description = "sacale foto o buscá en galería la hoja impresa de horas."
            ),
            TutorialBulletItem(
                icon = Icons.Outlined.EditCalendar,
                label = "A mano",
                description = "cargá o editá tus días uno por uno."
            )
        ),
        onDismissClick = onDismiss
    )
}

@Composable
private fun FabMenuOption(
    label: String,
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant),
            shadowElevation = 4.dp
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }

        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.primaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)),
            shadowElevation = 4.dp,
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = icon,
                    contentDescription = contentDescription,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}