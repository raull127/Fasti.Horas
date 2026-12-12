package com.graficasbk.app.ui.navigation

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import com.graficasbk.app.GraficasBKApp
import com.graficasbk.app.data.export.ScheduleFileHelper
import com.graficasbk.app.data.export.StagedScheduleImport
import com.graficasbk.app.data.preferences.TutorialTip
import com.graficasbk.app.data.storage.SchedulePhotoStorage
import com.graficasbk.app.domain.model.EmployeeProfile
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
import com.graficasbk.app.ui.screens.stats.StatsScreen
import com.graficasbk.app.ui.screens.stats.StatsViewModel
import com.graficasbk.app.ui.screens.team.TeamScreen
import com.graficasbk.app.ui.screens.team.TeamViewModel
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
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val bottomNavTabs = listOf(
    BottomNavTab("Inicio", AppRoute.Home, Icons.Filled.Home, Icons.Outlined.Home),
    BottomNavTab("Calendario", AppRoute.Calendar, Icons.Filled.CalendarMonth, Icons.Outlined.CalendarMonth),
    BottomNavTab("Equipo", AppRoute.Team, Icons.Filled.Groups, Icons.Outlined.Groups),
    BottomNavTab("Datos", AppRoute.Stats, Icons.Filled.BarChart, Icons.Outlined.BarChart)
)

@Composable
fun GraficasBKNavHost() {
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
        }

        is AuthSessionState.LoggedIn -> {
            key(state.profile.legajo) {
                AuthenticatedAppScaffold(
                    app = app,
                    currentUser = state.profile
                )
            }
        }
    }
}

@Composable
private fun AuthenticatedAppScaffold(
    app: GraficasBKApp,
    currentUser: EmployeeProfile
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val scaffoldSnackbarHostState = remember { SnackbarHostState() }

    val repository = app.repository
    val notificationPreferences = app.notificationPreferences
    val themePreferences = app.themePreferences
    val onboardingPreferences = app.onboardingPreferences
    val scheduleRecognizer = app.scheduleRecognizer

    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    val showBottomBar = bottomNavTabs.any { tab ->
        currentDestination?.hierarchy?.any { it.hasRoute(tab.route::class) } == true
    }

    // Botón "+" únicamente en Inicio
    val showAddFab = currentDestination?.hierarchy?.any {
        it.hasRoute(AppRoute.Home::class)
    } == true

    var fabMenuExpanded by remember { mutableStateOf(false) }
    var pendingTeamDate by remember { mutableStateOf<LocalDate?>(null) }
    var pendingOpenTeamScan by remember { mutableStateOf(false) }
    var pendingQuickImport by remember { mutableStateOf<StagedScheduleImport?>(null) }
    var isQuickImportBusy by remember { mutableStateOf(false) }

    val dismissedTips by onboardingPreferences.dismissedKeys.collectAsStateWithLifecycle()
    val showFabMenuTutorial = fabMenuExpanded && onboardingPreferences.isTipVisible(
        dismissed = dismissedTips,
        legajo = currentUser.legajo,
        tip = TutorialTip.HOME_FAB_MENU
    )

    val quickImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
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

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = scaffoldSnackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                Column {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outline
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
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
                                label = { Text(tab.label) }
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
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Solo desaparece y se desactiva cuando el usuario presiona "Entendido"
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
                                label = "Cargar Archivo de Horas",
                                icon = Icons.Outlined.FileUpload,
                                contentDescription = "Subir archivo .zip o .json de horarios",
                                onClick = {
                                    fabMenuExpanded = false
                                    quickImportLauncher.launch(arrayOf("*/*"))
                                }
                            )
                            FabMenuOption(
                                label = "Escanear Planilla de Horas",
                                icon = Icons.Outlined.Groups,
                                contentDescription = "Escanear gráficas del grupo",
                                onClick = {
                                    fabMenuExpanded = false
                                    pendingOpenTeamScan = true
                                    navigateToTopLevel(AppRoute.Team)
                                }
                            )
                            FabMenuOption(
                                label = "Introducir Horas Manualmente",
                                icon = Icons.Outlined.Person,
                                contentDescription = "Introducir horas individuales a mano",
                                onClick = {
                                    fabMenuExpanded = false
                                    navController.navigate(AppRoute.ShiftEntry())
                                }
                            )
                        }
                    }

                    FloatingActionButton(
                        onClick = { fabMenuExpanded = !fabMenuExpanded },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ) {
                        Icon(
                            imageVector = if (fabMenuExpanded) Icons.Filled.Close else Icons.Filled.Add,
                            contentDescription = if (fabMenuExpanded) "Cerrar menú" else "Agregar horario"
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            NavHost(
                navController = navController,
                startDestination = AppRoute.Home,
                modifier = Modifier.fillMaxSize()
            ) {
                composable<AppRoute.Home> {
                    val homeViewModel: HomeViewModel = viewModel(
                        factory = HomeViewModel.factory(repository, notificationPreferences)
                    )
                    HomeScreen(
                        viewModel = homeViewModel,
                        onboardingPreferences = onboardingPreferences,
                        onNavigateToProfile = { navController.navigate(AppRoute.Profile) },
                        onNavigateToAccounts = { navController.navigate(AppRoute.Accounts) },
                        onNavigateToOptions = { navController.navigate(AppRoute.Options) },
                        onNavigateToTutorials = { navController.navigate(AppRoute.Tutorials) },
                        onNavigateToAbout = { navController.navigate(AppRoute.About) }
                    )
                }
                composable<AppRoute.Calendar> {
                    val calendarViewModel: CalendarViewModel = viewModel(
                        factory = CalendarViewModel.factory(repository)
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
                        factory = StatsViewModel.factory(repository)
                    )
                    StatsScreen(
                        viewModel = statsViewModel,
                        currentUserLegajo = currentUser.legajo,
                        onboardingPreferences = onboardingPreferences,
                        onNavigateToHistory = {
                            navController.navigate(AppRoute.History)
                        }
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
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.34f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = { fabMenuExpanded = false }
                        )
                )
            }
        }
    }

    // Progreso al leer o guardar un archivo desde el botón "+" de Inicio
    if (isQuickImportBusy) {
        AlertDialog(
            onDismissRequest = {},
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

    // Diálogo de confirmación de carga rápida desde Inicio ("+")
    pendingQuickImport?.let { data ->
        AlertDialog(
            onDismissRequest = { dismissQuickImport() },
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
    Surface(
        modifier = Modifier.widthIn(max = 285.dp),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 6.dp,
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Guía rápida",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "• Cargar Archivo de Horas: importá directamente un archivo .zip (o .json) con tus horarios, los del equipo y las fotos de las gráficas.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "• Escanear Planilla de Horas: escaneá fotos de la planilla de horarios para cargar las horas del Equipo completo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "• Introducir Horas Manualmente: cargá o editá a mano tu propio horario individual día por día.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) {
                    Text("Entendido", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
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
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            shadowElevation = 3.dp,
            modifier = Modifier.clickable(onClick = onClick)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )
        }

        SmallFloatingActionButton(
            onClick = onClick,
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription
            )
        }
    }
}