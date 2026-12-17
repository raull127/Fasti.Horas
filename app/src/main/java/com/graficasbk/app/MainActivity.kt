package com.graficasbk.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.graficasbk.app.data.preferences.AppThemeMode
import com.graficasbk.app.ui.components.LocalAtmosphericGlowEnabled
import com.graficasbk.app.ui.components.SplashTransitionOverlay
import com.graficasbk.app.ui.navigation.GraficasBKNavHost
import com.graficasbk.app.ui.theme.GraficasBKTheme

data class ExternalImportRequest(
    val id: Long,
    val uri: Uri
)

class MainActivity : ComponentActivity() {

    private var pendingExternalImport by mutableStateOf<ExternalImportRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)

        if (savedInstanceState == null) {
            handleIncomingImportIntent(intent)
        }

        val themePreferences = (applicationContext as GraficasBKApp).themePreferences

        setContent {
            val themeMode by themePreferences.themeMode.collectAsStateWithLifecycle()
            val glowEnabled by themePreferences.glowEnabled.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val useDarkTheme = when (themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }

            DisposableEffect(useDarkTheme) {
                val barStyle = if (useDarkTheme) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(
                    statusBarStyle = barStyle,
                    navigationBarStyle = barStyle
                )
                onDispose {}
            }

            var showSplashTransition by rememberSaveable {
                mutableStateOf(pendingExternalImport == null)
            }

            GraficasBKTheme(darkTheme = useDarkTheme) {
                CompositionLocalProvider(LocalAtmosphericGlowEnabled provides glowEnabled) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        GraficasBKNavHost(
                            externalImportRequest = pendingExternalImport,
                            onExternalImportConsumed = { consumedId ->
                                if (pendingExternalImport?.id == consumedId) {
                                    pendingExternalImport = null
                                }
                            }
                        )
                        if (showSplashTransition) {
                            SplashTransitionOverlay(
                                onFinished = { showSplashTransition = false }
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingImportIntent(intent)
    }

    private fun handleIncomingImportIntent(intent: Intent?) {
        val uri = extractImportUri(intent) ?: return
        pendingExternalImport = ExternalImportRequest(
            id = System.nanoTime(),
            uri = uri
        )
    }

    private fun extractImportUri(intent: Intent?): Uri? {
        if (intent == null) return null
        if ((intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0) {
            return null
        }

        return when (intent.action) {
            Intent.ACTION_VIEW -> {
                intent.data
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }

            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val streamUri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                streamUri
                    ?: intent.clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
            }

            else -> null
        }
    }
}