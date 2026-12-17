package com.graficasbk.app.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.graficasbk.app.GraficasBKApp
import com.graficasbk.app.domain.calculator.RestPeriodChecker
import com.graficasbk.app.domain.calculator.ShiftHoursCalculator
import com.graficasbk.app.domain.model.ShiftStatus
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.concurrent.TimeUnit

class DailyShiftReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? GraficasBKApp ?: return Result.failure()
        val settings = app.notificationPreferences.getCurrentSettings()
        val reminderType = inputData.getString(KEY_REMINDER_TYPE) ?: TYPE_MANUAL_TEST

        val profile = app.repository.getCurrentUser()
        if (profile == null) {
            if (reminderType == TYPE_MANUAL_TEST) {
                ShiftNotificationHelper.showShiftNotification(
                    context = applicationContext,
                    notificationId = ShiftNotificationHelper.NOTIFICATION_ID_TODAY,
                    title = "Fasti Horas",
                    message = "Configurá tu perfil para recibir notificaciones de tus horarios."
                )
            }
            return Result.success()
        }

        val shifts = app.repository.getAllShiftsForEmployee(profile.legajo)
        val today = LocalDate.now()
        val tomorrow = today.plusDays(1)

        val shouldSendToday = when (reminderType) {
            TYPE_TODAY -> settings.todayReminderEnabled
            TYPE_MANUAL_TEST -> settings.todayReminderEnabled || !settings.tomorrowReminderEnabled
            else -> false
        }

        val shouldSendTomorrow = when (reminderType) {
            TYPE_TOMORROW -> settings.tomorrowReminderEnabled
            TYPE_MANUAL_TEST -> settings.tomorrowReminderEnabled
            else -> false
        }

        if (shouldSendToday) {
            val todayShift = shifts.firstOrNull { it.date == today }
            val (title, body) = when {
                todayShift == null -> "Horario de hoy" to "No tenés un horario cargado para hoy."
                todayShift.status == ShiftStatus.OFF -> "Hoy tenés Franco (Off)" to "¡Disfrutá tu día libre!"
                else -> "Horario de hoy" to "Horario: ${ShiftHoursCalculator.formatShiftSummary(todayShift)}"
            }
            ShiftNotificationHelper.showShiftNotification(
                context = applicationContext,
                notificationId = ShiftNotificationHelper.NOTIFICATION_ID_TODAY,
                title = title,
                message = body
            )
        }

        if (shouldSendTomorrow) {
            val tomorrowShift = shifts.firstOrNull { it.date == tomorrow }
            val (title, body) = when {
                tomorrowShift == null -> "Horario de mañana" to "No tenés un horario cargado para mañana."
                tomorrowShift.status == ShiftStatus.OFF -> "Mañana tenés Franco (Off)" to "Día libre programado."
                else -> "Horario de mañana" to "Horario: ${ShiftHoursCalculator.formatShiftSummary(tomorrowShift)}"
            }
            ShiftNotificationHelper.showShiftNotification(
                context = applicationContext,
                notificationId = ShiftNotificationHelper.NOTIFICATION_ID_TOMORROW,
                title = title,
                message = body
            )
        }

        // Alerta automática SOLO si existe un descanso menor a 12hs
        val upcomingViolations = RestPeriodChecker.findUpcomingViolations(shifts, today)
        if (upcomingViolations.isNotEmpty()) {
            ShiftNotificationHelper.showRestWarningNotification(
                context = applicationContext,
                violations = upcomingViolations
            )
        }

        // Alerta automática SOLO si existe una jornada > 12hs o < 4hs
        val upcomingDurationAlerts = RestPeriodChecker.findUpcomingDurationAlerts(shifts, today)
        if (upcomingDurationAlerts.isNotEmpty()) {
            ShiftNotificationHelper.showDurationWarningNotification(
                context = applicationContext,
                alerts = upcomingDurationAlerts
            )
        }

        return Result.success()
    }

    companion object {
        const val KEY_REMINDER_TYPE = "reminder_type"
        const val TYPE_TODAY = "TODAY"
        const val TYPE_TOMORROW = "TOMORROW"
        const val TYPE_MANUAL_TEST = "MANUAL_TEST"
    }
}

object ShiftReminderScheduler {

    private const val TODAY_WORK_NAME = "graficasbk_today_shift_reminder"
    private const val TOMORROW_WORK_NAME = "graficasbk_tomorrow_shift_reminder"

    fun scheduleTodayReminder(context: Context, hour: Int, minute: Int) {
        schedulePeriodic(
            context = context,
            workName = TODAY_WORK_NAME,
            reminderType = DailyShiftReminderWorker.TYPE_TODAY,
            hour = hour,
            minute = minute
        )
    }

    fun cancelTodayReminder(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(TODAY_WORK_NAME)
    }

    fun scheduleTomorrowReminder(context: Context, hour: Int, minute: Int) {
        schedulePeriodic(
            context = context,
            workName = TOMORROW_WORK_NAME,
            reminderType = DailyShiftReminderWorker.TYPE_TOMORROW,
            hour = hour,
            minute = minute
        )
    }

    fun cancelTomorrowReminder(context: Context) {
        WorkManager.getInstance(context.applicationContext).cancelUniqueWork(TOMORROW_WORK_NAME)
    }

    fun triggerImmediateTestNotification(context: Context) {
        val request = OneTimeWorkRequestBuilder<DailyShiftReminderWorker>()
            .setInputData(
                workDataOf(DailyShiftReminderWorker.KEY_REMINDER_TYPE to DailyShiftReminderWorker.TYPE_MANUAL_TEST)
            )
            .build()

        WorkManager.getInstance(context.applicationContext).enqueue(request)
    }

    private fun schedulePeriodic(
        context: Context,
        workName: String,
        reminderType: String,
        hour: Int,
        minute: Int
    ) {
        val now = LocalDateTime.now()
        var target = now.with(LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)))
        if (!target.isAfter(now)) {
            target = target.plusDays(1)
        }
        val initialDelayMinutes = Duration.between(now, target).toMinutes().coerceAtLeast(1L)

        val request = PeriodicWorkRequestBuilder<DailyShiftReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMinutes, TimeUnit.MINUTES)
            .setInputData(workDataOf(DailyShiftReminderWorker.KEY_REMINDER_TYPE to reminderType))
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            workName,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}