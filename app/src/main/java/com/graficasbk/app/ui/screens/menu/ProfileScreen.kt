package com.graficasbk.app.ui.screens.menu

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graficasbk.app.GraficasBKApp
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.ui.components.AtmosphericGlowBox
import com.graficasbk.app.ui.components.GlowIntensity
import com.graficasbk.app.ui.components.GlowOrigin
import com.graficasbk.app.ui.components.ProfileAvatar
import com.graficasbk.app.ui.theme.FastiTheme
import kotlinx.coroutines.launch

private fun splitStoredFullName(fullName: String): Pair<String, String> {
    val trimmed = fullName.trim()
    if (trimmed.isBlank()) return "" to ""
    return if (',' in trimmed) {
        val last = trimmed.substringBefore(',').trim()
        val first = trimmed.substringAfter(',').trim()
        first to last
    } else {
        val parts = trimmed.split(Regex("\\s+"))
        if (parts.size >= 2) {
            parts.first() to parts.drop(1).joinToString(" ")
        } else {
            trimmed to ""
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    repository: ScheduleRepository,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val profilePhotoStorage = remember(context) {
        (context.applicationContext as GraficasBKApp).profilePhotoStorage
    }
    val photoPaths by profilePhotoStorage.photoPathsByLegajo.collectAsStateWithLifecycle()
    val currentUser by repository.observeCurrentUser().collectAsStateWithLifecycle(initialValue = null)

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var legajo by remember { mutableStateOf("") }
    var firstName by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var storeName by remember { mutableStateOf("") }
    var initializedForLegajo by remember { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var isUpdatingPhoto by remember { mutableStateOf(false) }

    val pickPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val activeLegajo = currentUser?.legajo ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            coroutineScope.launch {
                isUpdatingPhoto = true
                runCatching {
                    profilePhotoStorage.saveProfilePhoto(uri, activeLegajo)
                }.onSuccess {
                    snackbarHostState.showSnackbar("Foto de perfil actualizada.")
                }.onFailure {
                    snackbarHostState.showSnackbar("No se pudo cargar la foto de perfil.")
                }
                isUpdatingPhoto = false
            }
        }
    }

    LaunchedEffect(currentUser?.legajo) {
        val user = currentUser
        if (user != null && initializedForLegajo != user.legajo) {
            legajo = user.legajo
            val (parsedFirst, parsedLast) = splitStoredFullName(user.fullName)
            firstName = parsedFirst
            lastName = parsedLast
            storeName = user.storeName
            initializedForLegajo = user.legajo
        }
    }

    val canSave = currentUser != null &&
            legajo.isNotBlank() &&
            firstName.isNotBlank() &&
            lastName.isNotBlank() &&
            !isSaving

    AtmosphericGlowBox(
        origin = GlowOrigin.TOP_LEFT,
        intensity = GlowIntensity.SUBTLE,
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = {
                    Text(
                        text = "Perfil de usuario",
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
                actions = {
                    Button(
                        onClick = {
                            val user = currentUser ?: return@Button
                            focusManager.clearFocus()
                            isSaving = true
                            coroutineScope.launch {
                                val oldLegajo = user.legajo
                                val trimmedLegajo = legajo.trim()
                                val combinedFullName = "${lastName.trim()}, ${firstName.trim()}"
                                repository.saveCurrentUser(
                                    user.copy(
                                        legajo = trimmedLegajo,
                                        fullName = combinedFullName,
                                        storeName = storeName.trim()
                                    )
                                )
                                profilePhotoStorage.migratePhotoLegajo(oldLegajo, trimmedLegajo)
                                isSaving = false
                                snackbarHostState.showSnackbar("Perfil actualizado.")
                            }
                        },
                        enabled = canSave,
                        shape = RoundedCornerShape(999.dp),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                        modifier = Modifier
                            .padding(end = 12.dp)
                            .height(36.dp)
                    ) {
                        Text(
                            text = if (isSaving) "Guardando..." else "Guardar",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent
                ),
                windowInsets = WindowInsets(0, 0, 0, 0)
            )

            val user = currentUser
            if (user == null) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            } else {
                val avatarFile = profilePhotoStorage.getPhotoFile(photoPaths, user.legajo)

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Tarjeta 1: Foto de perfil
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            ProfileAvatar(
                                photoFile = avatarFile,
                                size = 64.dp,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = !isUpdatingPhoto) {
                                        pickPhotoLauncher.launch(arrayOf("image/*"))
                                    }
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Foto de perfil",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { pickPhotoLauncher.launch(arrayOf("image/*")) },
                                        enabled = !isUpdatingPhoto
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.PhotoCamera,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            if (isUpdatingPhoto) "Cargando..."
                                            else if (avatarFile != null) "Cambiar"
                                            else "Elegir foto"
                                        )
                                    }

                                    if (avatarFile != null) {
                                        TextButton(
                                            onClick = {
                                                profilePhotoStorage.removeProfilePhoto(user.legajo)
                                                coroutineScope.launch {
                                                    snackbarHostState.showSnackbar("Foto de perfil quitada.")
                                                }
                                            },
                                            enabled = !isUpdatingPhoto
                                        ) {
                                            Text("Quitar", color = MaterialTheme.colorScheme.error)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Text(
                        text = "Tu nombre en la app siempre tiene prioridad sobre el nombre que aparezca en las planillas escaneadas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    // Tarjeta 2: Datos personales
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, FastiTheme.colors.outlineVariant)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            OutlinedTextField(
                                value = legajo,
                                onValueChange = { legajo = it.uppercase() },
                                label = { Text("Legajo *") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Characters
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = firstName,
                                onValueChange = { firstName = it },
                                label = { Text("Nombre *") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = lastName,
                                onValueChange = { lastName = it },
                                label = { Text("Apellido *") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }

                    // Tarjeta 3: Lugar de trabajo (opcional)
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
                                    imageVector = Icons.Outlined.Storefront,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = "Lugar de trabajo (opcional)",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Text(
                                text = "Opcional. Si lo completás, se muestra debajo de tu nombre en la pantalla de Inicio.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            OutlinedTextField(
                                value = storeName,
                                onValueChange = { storeName = it },
                                label = { Text("Lugar de trabajo") },
                                placeholder = { Text("Ej: Sucursal Centro") },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Sentences
                                ),
                                trailingIcon = if (storeName.isNotEmpty()) {
                                    {
                                        IconButton(onClick = { storeName = "" }) {
                                            Icon(
                                                imageVector = Icons.Outlined.Close,
                                                contentDescription = "Limpiar lugar de trabajo",
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                } else {
                                    null
                                },
                                modifier = Modifier.fillMaxWidth()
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
}