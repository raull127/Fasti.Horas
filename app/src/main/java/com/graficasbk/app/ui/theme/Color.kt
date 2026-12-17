package com.graficasbk.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// --- Paleta Fasti Horas · Modo Claro (Soft Warm Stone) ---
val LightBackground = Color(0xFFEFECE6)
val LightSurfaceContainerLow = Color(0xFFE7E2DA)
val LightSurface = Color(0xFFF8F6F2)
val LightSurfaceVariant = Color(0xFFDDD7CE)
val LightOnSurface = Color(0xFF24211E)
val LightOnSurfaceVariant = Color(0xFF524C45)
val LightOutline = Color(0xFFB5AEA3)
val LightOutlineVariant = Color(0xFFDDD7CD)
val LightPrimary = Color(0xFFBD5319)
val LightOnPrimary = Color(0xFFFBF9F6)
val LightPrimaryContainer = Color(0xFFF5DFD1)
val LightOnPrimaryContainer = Color(0xFF692B09)
val LightError = Color(0xFFB3261E)
val LightOnError = Color(0xFFFBF9F6)
val LightErrorContainer = Color(0xFFF7E1DF)
val LightOnErrorContainer = Color(0xFF7A1212)

// --- Paleta Fasti Horas · Modo Oscuro (Material 3 Dark Design System) ---
val DarkBackground = Color(0xFF101114)
val DarkSurfaceContainerLow = Color(0xFF141519)
val DarkSurface = Color(0xFF1A1C20)
val DarkSurfaceVariant = Color(0xFF25282E)
val DarkOnSurface = Color(0xFFF4F5F7)
val DarkOnSurfaceVariant = Color(0xFF9EA3AE)
val DarkOutline = Color(0xFF424750)
val DarkOutlineVariant = Color(0xFF2B313A)
val DarkPrimary = Color(0xFFF28B49)
val DarkOnPrimary = Color(0xFF1A110B)
val DarkPrimaryContainer = Color(0xFF3D2415)
val DarkOnPrimaryContainer = Color(0xFFFFB68C)
val DarkError = Color(0xFFFF897D)
val DarkOnError = Color(0xFF410002)
val DarkErrorContainer = Color(0xFF3A1315)
val DarkOnErrorContainer = Color(0xFFFFB4AB)

// Compatibilidad con pantallas existentes durante la migración
val ShiftWorkingAccent = Color(0xFF78DC77)
val ShiftOffAccent = Color(0xFF9EA3AE)

// Colores semánticos extendidos (Claro / Oscuro)
@Immutable
data class FastiExtendedColors(
    val isDark: Boolean,
    val surfaceContainerLow: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val outlineVariant: Color,
    // Calendario: Trabajado = Naranja terracota · Asignado (futuro) = Verde · Off = Gris
    val workedContainer: Color,
    val onWorkedContainer: Color,
    val assignedContainer: Color,
    val onAssignedContainer: Color,
    val offContainer: Color,
    val onOffContainer: Color,
    // Estados semánticos generales (Check OK, Modificado, Alerta/Eliminado)
    val successContainer: Color,
    val onSuccessContainer: Color,
    val warningContainer: Color,
    val onWarningContainer: Color,
    val dangerContainer: Color,
    val onDangerContainer: Color
)

val DarkFastiExtendedColors = FastiExtendedColors(
    isDark = true,
    surfaceContainerLow = DarkSurfaceContainerLow,
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceVariant,
    outlineVariant = DarkOutlineVariant,
    workedContainer = Color(0xFF3A2112),
    onWorkedContainer = Color(0xFFF28B49),
    assignedContainer = Color(0xFF16291B),
    onAssignedContainer = Color(0xFF78DC77),
    offContainer = Color(0xFF25282E),
    onOffContainer = Color(0xFF9EA3AE),
    successContainer = Color(0xFF16291B),
    onSuccessContainer = Color(0xFF78DC77),
    warningContainer = Color(0xFF3A2112),
    onWarningContainer = Color(0xFFF28B49),
    dangerContainer = Color(0xFF3A1315),
    onDangerContainer = Color(0xFFFF897D)
)

val LightFastiExtendedColors = FastiExtendedColors(
    isDark = false,
    surfaceContainerLow = LightSurfaceContainerLow,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightSurfaceVariant,
    outlineVariant = LightOutlineVariant,
    workedContainer = Color(0xFFF5DFD1),
    onWorkedContainer = Color(0xFF8C3B0E),
    assignedContainer = Color(0xFFDFECE2),
    onAssignedContainer = Color(0xFF1F5E32),
    offContainer = Color(0xFFE4DFD7),
    onOffContainer = Color(0xFF524C45),
    successContainer = Color(0xFFDFECE2),
    onSuccessContainer = Color(0xFF1F5E32),
    warningContainer = Color(0xFFF5DFD1),
    onWarningContainer = Color(0xFF8C3B0E),
    dangerContainer = Color(0xFFF7E1DF),
    onDangerContainer = Color(0xFFB3261E)
)