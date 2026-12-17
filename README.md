# Fasti Horas

App Android para gestionar horarios laborales, escanear planillas impresas o capturas, llevar estadísticas de horas trabajadas y compartir respaldos completos en `.zip`.

---

## Funcionalidades principales

* **Inicio (`Home`):** resumen de la semana actual, horario del día, próximo horario y acceso rápido a estadísticas.
* **Mi Calendario:** vista mensual interactiva y edición de horarios.
* **Equipo y Escáner OCR offline:** lectura de planillas mediante cámara o galería con verificación automática de asignaciones y horas contra el papel y pantalla de revisión manual antes de guardar.
* **Datos y Respaldo `.zip`:** resúmenes por quincena/mes, historial de modificaciones, gestión de planillas guardadas y exportación/importación `.zip` (con fotos) o `.json`. También permite abrir archivos directamente desde WhatsApp o el explorador móvil.
* **Alertas y recordatorios locales:** avisos configurables del horario de hoy/mañana y alertas automáticas por descanso menor a 12 h o jornadas mayores a 12 h / menores a 4 h.
* **Personalización y privacidad:** hasta 3 perfiles locales, modo oscuro y modo claro cálido con resplandor ambiental opcional, y almacenamiento exclusivamente en el dispositivo (sin servidores externos).

---

## Cómo funciona

1. **Ingresás tu perfil** (nombre, legajo y lugar de trabajo opcional) en almacenamiento local.
2. **Cargás horarios** de tres formas: escaneando una planilla, abriendo un archivo `.zip`/`.json` compartido o cargando un día manualmente.
3. **Revisás y confirmás:** al escanear, la app compara totales contra la planilla original y marca posibles errores o inexactitudes antes de guardar.
4. **Consultás y compartís:** todas las pestañas se actualizan en tiempo real desde la base de datos local y podés exportar un `.zip` para compartirlo con tu equipo.

---

## Stack técnico
1. **Lenguaje y UI**: Kotlin, Jetpack Compose, Material 3, Navigation Compose
2. **Persistencia y tareas en fondo**: Room (SQLite), SharedPreferences, WorkManager
3. **Escaneo y OCR offline**: ML Kit Document Scanner + ML Kit Text Recognition (Latin, on-device)
4. **Empaquetado**: java.util.zip nativo + kotlinx.serialization
5. **Requisitos**: Android 8.0+ (minSdk 26, targetSdk 37), Java 11

---

## Estructura del proyecto

Arquitectura por capas (MVVM + flujo unidireccional con `StateFlow` y Jetpack Compose):

```text
app/src/main/java/com/graficasbk/app/
├── domain/          # Reglas de negocio puras (modelos, cálculo de horas, alertas, parser OCR)
├── data/            # Room (SQLite), repositorio, almacenamiento de fotos, codec .zip/.json y preferencias
├── notifications/   # Canales de notificación y programación en segundo plano (WorkManager)
└── ui/              # Design System (Material 3 Dark/Light), componentes, navegación y pantallas
    ├── theme/       # Paleta, tipografías locales y formas
    ├── components/  # Glow ambiental, splash animado, avatares y tutoriales
    ├── navigation/  # NavHost tipado, barra inferior y recepción de archivos externos
    └── screens/     # Login, Inicio, Mi Calendario, Equipo/Revisar planilla, Datos, Historial y Menú


