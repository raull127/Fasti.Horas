package com.graficasbk.app.ui.screens.menu

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.PhotoCamera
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graficasbk.app.GraficasBKApp
import com.graficasbk.app.data.repository.ScheduleRepository
import com.graficasbk.app.ui.components.ProfileAvatar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileScreen(
    repository: ScheduleRepository,
    onNavigateBack: () -> Unit
) {
    val context = LocalContext.current
    val profilePhotoStorage = remember(context) {
        (context.applicationContext as GraficasBKApp).profilePhotoStorage
    }
    val photoPaths by profilePhotoStorage.photoPathsByLegajo.collectAsStateWithLifecycle()
    val currentUser by repository.observeCurrentUser().collectAsStateWithLifecycle(initialValue = null)

    val coroutineScope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var legajo by remember { mutableStateOf("") }
    var fullName by remember { mutableStateOf("") }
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
            fullName = user.fullName
            initializedForLegajo = user.legajo
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                title = { Text("Perfil de usuario") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Volver"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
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
                    // Foto de perfil pequeña + cambiar / quitar desde galería
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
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
                        text = "Tu nombre en la app siempre tiene prioridad sobre el nombre que aparezca en las gráficas escaneadas.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            OutlinedTextField(
                                value = legajo,
                                onValueChange = { legajo = it.uppercase() },
                                label = { Text("Legajo *") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Characters
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text("Nombre *") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Words
                                ),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Button(
                                onClick = {
                                    isSaving = true
                                    coroutineScope.launch {
                                        val oldLegajo = user.legajo
                                        repository.saveCurrentUser(
                                            user.copy(
                                                legajo = legajo,
                                                fullName = fullName
                                            )
                                        )
                                        profilePhotoStorage.migratePhotoLegajo(oldLegajo, legajo)
                                        isSaving = false
                                        snackbarHostState.showSnackbar("Perfil actualizado.")
                                    }
                                },
                                enabled = legajo.isNotBlank() && fullName.isNotBlank() && !isSaving,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (isSaving) "Guardando..." else "Guardar cambios")
                            }
                        }
                    }

                    Text(
                        text = "Tip: si querés agregar un Local opcional para verlo en Inicio, podés hacerlo desde Opciones.",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Normal,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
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