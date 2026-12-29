# Fasti Horas

App Android *offline-first* para gestionar horarios laborales, escanear planillas impresas o capturas con OCR local, sincronizar planillas en la nube con el equipo, calcular estadísticas/salario estimado y compartir respaldos completos.

---

## Funcionalidades principales

* **Inicio (`Home`):** resumen semanal deslizable con totales de horas, tarjeta del horario de hoy, próximo horario, indicador visual de conexión con la nube, sincronización automática/manual, centro de notificaciones y acceso rápido a **Datos** y **Ajustes**.
* **Mi Calendario:** vista mensual interactiva, feriados precargados (Argentina, editables manualmente), notas diarias por usuario y tarjeta unificada de detalle y edición incluso en días sin carga.
* **Planillas y Escáner OCR offline:** lectura por lote (1 a 7 hojas) con cámara o galería, verificación automática de asignaciones y horas contra la planilla en papel, pantalla de revisión manual con desplegable de empleados recientes (últimos 30 días), coberturas en otra negocio y visor con zoom de la foto original.
* **Sincronización en la nube (*offline-first*):** conexión opcional por código y contraseña de negocio con backend en Cloudflare Workers (D1 + R2), descarga selectiva de planillas/fotos faltantes, protección de horarios cargados manualmente (con comparador visual *"Diferencia en horario"*) y publicación desde la variante `admin`.
* **Actualizaciones OTA en la app (variante `user`):** comprobación automática y manual desde **Acerca de**, descarga con progreso en tiempo real, verificación de integridad `SHA-256` e instalación nativa conservando todos los datos locales.
* **Datos, Cálculo de Salario y Respaldos `.zip`:** resúmenes por quincena/mes, calculadora salarial configurable (horas nocturnas, feriados, presentismo, antigüedad y descuentos), historial de modificaciones (hasta 100 entradas por usuario), gestión de gráficas guardadas y exportación/importación `.zip` (con fotos) o `.json` directo desde WhatsApp o el explorador.
* **Alertas, recordatorios y personalización:** recordatorios locales configurables (hoy/mañana), alertas automáticas por descanso menor a 12 h o jornadas mayores a 12 h / menores a 4 h, hasta 3 cuentas aisladas en el mismo dispositivo, modo oscuro y modo claro cálido (*Soft Warm Stone*) con resplandor ambiental opcional y tutoriales configurables en **Ajustes**.

---

## Cómo funciona

1. **Ingresás tu perfil** (nombre, legajo y lugar de trabajo opcional) con almacenamiento local aislado por usuario.
2. **Cargás horarios** de cuatro formas: sincronizando desde la nube con el código de tu negocio, escaneando planillas en papel, abriendo un respaldo `.zip`/`.json` compartido o cargando un día manualmente.
3. **Revisás y confirmás:** al escanear, la app compara totales contra la planilla original y marca posibles diferencias; si ya cargaste un horario futuro manualmente y llega uno distinto desde la nube, podés compararlos lado a lado y elegir cuál conservar.
4. **Consultás, calculás y compartís:** todas las pantallas leen en tiempo real desde la base de datos local (Room), podés estimar tu salario quincenal/mensual y exportar un `.zip` con horarios y fotos.

---

## Stack técnico

* **Lenguaje y UI:** Kotlin `2.2`, Jetpack Compose (BOM `2026.02.01`), Material 3, Navigation Compose tipado (`kotlinx-serialization`)
* **Persistencia y tareas en fondo:** Room (SQLite, multi-usuario aislado por cuenta), SharedPreferences, WorkManager
* **Red y Nube:** OkHttp (HTTPS estricto) + backend desacoplado en Cloudflare Workers (TypeScript), D1 (SQLite) y R2 (almacenamiento privado de fotos y releases)
* **Escaneo y OCR offline:** ML Kit Document Scanner + ML Kit Text Recognition (Latin, 100% on-device) + ExifInterface
* **Empaquetado y Build:** `java.util.zip` nativo, variantes `user` / `admin` (`productFlavors`), R8 completo en Release
* **Testing:** JUnit 4 (suite unitaria de cálculos, parser OCR, `.zip`/`.json`, sincronización en la nube y actualizaciones OTA) + tests instrumentados de Room
* **Requisitos:** Android 8.0+ (`minSdk 26`, `targetSdk 37`), Java 11

---

## Estructura del proyecto

Arquitectura por capas (MVVM + flujo unidireccional con `StateFlow` y Jetpack Compose):

```text
app/src/main/java/com/graficasbk/app/
├── domain/          # Reglas de negocio puras (modelos, cálculo de horas/salario, alertas, feriados, parser OCR)
├── data/
│   ├── local/       # Room (entidades aisladas por ownerLegajo, DAOs, AppDatabase)
│   ├── remote/      # Cliente Cloudflare (OkHttp), Sync Manager, preferencias por cuenta y actualizador OTA
│   ├── ocr/         # Integración ML Kit offline
│   ├── export/      # Codec .json / .zip y apertura de archivos externos
│   ├── storage/     # Gestión local de fotos de planillas (retención 60 días) y avatares
│   ├── preferences/ # Tema, recordatorios, tutoriales, notas diarias, salario y marca de horarios manuales
│   └── repository/  # ScheduleRepository (fuente única de verdad offline-first)
├── notifications/   # Canales de notificación y recordatorios en segundo plano (WorkManager)
└── ui/              # Design System (Dark + Soft Warm Stone Light), componentes, navegación y pantallas
    ├── theme/       # Paleta, tipografías locales (.ttf) y tokens
    ├── components/  # Glow ambiental, splash animado, avatares, tutoriales y diálogos de nube/OTA
    ├── navigation/  # NavHost tipado, barra inferior, auto-sync, chequeo OTA e importación externa
    └── screens/     # Login, Inicio, Mi Calendario, Planillas/Revisar planilla, Datos/Salario, Historial, Ajustes y Acerca de
