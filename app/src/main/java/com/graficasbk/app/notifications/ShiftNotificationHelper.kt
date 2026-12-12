package com.graficasbk.app.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.graficasbk.app.MainActivity
import com.graficasbk.app.R
import com.graficasbk.app.domain.calculator.RestPeriodViolation
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import java.time.format.DateTimeFormatter

object ShiftNotificationHelper {

    const val CHANNEL_DAILY_SHIFT = "graficasbk_daily_shift"
    const val CHANNEL_REST_WARNING = "graficasbk_rest_warning"

    const val NOTIFICATION_ID_TODAY = 1001
    const val NOTIFICATION_ID_REST_WARNING = 1002
    const val NOTIFICATION_ID_TOMORROW = 1003

    private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")

    fun createChannels(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val dailyChannel = NotificationChannel(
            CHANNEL_DAILY_SHIFT,
            "Recordatorio de Horarios",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Te recuerda tu horario de hoy o mañana."
        }

        val restChannel = NotificationChannel(
            CHANNEL_REST_WARNING,
            "Alertas de descanso",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Avisa cuando entre dos turnos hay menos de 12 horas de descanso."
        }

        manager.createNotificationChannel(dailyChannel)
        manager.createNotificationChannel(restChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @SuppressLint("MissingPermission")
    fun showShiftNotification(
        context: Context,
        notificationId: Int,
        title: String,
        message: String
    ) {
        if (!hasNotificationPermission(context)) return

        val notification = NotificationCompat.Builder(context, CHANNEL_DAILY_SHIFT)
            .setSmallIcon(R.drawable.ic_notification_shift)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(createOpenAppIntent(context))
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }

    fun formatRestViolationMessage(violation: RestPeriodViolation): String {
        val date1 = violation.previousShift.date.format(dateFormatter)
        val date2 = violation.nextShift.date.format(dateFormatter)
        val restText = if (violation.isOverlapping) {
            "0h - superpuestos"
        } else {
            ShiftHoursCalculator.formatDuration(violation.restMinutes)
        }
        return "$date1 → $date2\nMenos de 12 hrs de Descanso ($restText)"
    }

    @SuppressLint("MissingPermission")
    fun showRestWarningNotification(
        context: Context,
        violations: List<RestPeriodViolation>
    ) {
        if (violations.isEmpty() || !hasNotificationPermission(context)) return

        val fullMessage = violations.joinToString("\n\n") { formatRestViolationMessage(it) }
        val firstMessage = formatRestViolationMessage(violations.first())

        val notification = NotificationCompat.Builder(context, CHANNEL_REST_WARNING)
            .setSmallIcon(R.drawable.ic_notification_shift)
            .setContentTitle("Notificaciones · Descanso")
            .setContentText(firstMessage)
            .setStyle(NotificationCompat.BigTextStyle().bigText(fullMessage))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(createOpenAppIntent(context))
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID_REST_WARNING, notification)
    }

    private fun createOpenAppIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}