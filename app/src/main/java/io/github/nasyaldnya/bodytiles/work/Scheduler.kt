package io.github.nasyaldnya.bodytiles.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.nasyaldnya.bodytiles.R
import io.github.nasyaldnya.bodytiles.app
import io.github.nasyaldnya.bodytiles.data.SyncError
import io.github.nasyaldnya.bodytiles.data.SyncResult
import io.github.nasyaldnya.bodytiles.localized
import io.github.nasyaldnya.bodytiles.ui.MainActivity
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

class Scheduler(private val context: Context) {
    private val work get() = WorkManager.getInstance(context)

    /** No widgets or no account means no background work at all. */
    fun schedule(sync: Boolean, midnight: Boolean, clockChanged: Boolean, keyExpiryDay: Long?) {
        if (sync) {
            // No network constraint: a round without a connection still redraws widgets with honest ages.
            work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<SyncWorker>(Duration.ofMinutes(30)).build())
        } else {
            work.cancelUniqueWork(PERIODIC)
        }
        // KEEP by default: this also runs while the midnight worker itself is starting the process.
        if (midnight) midnight(if (clockChanged) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP) else work.cancelUniqueWork(MIDNIGHT)
        if (keyExpiryDay == null) {
            work.cancelUniqueWork(REMINDER)
            return
        }
        // Local wall-clock time, so the reminder survives daylight saving changes.
        val at = LocalDate.ofEpochDay(keyExpiryDay).minusDays(REMIND_DAYS).atTime(10, 0)
        val request = OneTimeWorkRequestBuilder<KeyReminderWorker>().setInitialDelay(until(at)).setInputData(workDataOf("day" to keyExpiryDay)).build()
        work.enqueueUniqueWork(REMINDER, ExistingWorkPolicy.REPLACE, request)
    }

    fun midnight(policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
        val at = LocalDate.now().plusDays(1).atTime(LocalTime.of(0, 1))
        work.enqueueUniqueWork(MIDNIGHT, policy, OneTimeWorkRequestBuilder<MidnightWorker>().setInitialDelay(until(at)).build())
    }

    fun syncNow() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setInputData(workDataOf("manual" to true))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, Duration.ofMinutes(1))
            .build()
        // Repeated taps join the request that is already running.
        work.enqueueUniqueWork(NOW, ExistingWorkPolicy.KEEP, request)
    }

    fun cancelSync() = listOf(PERIODIC, NOW, MIDNIGHT, REMINDER).forEach { work.cancelUniqueWork(it) }

    private fun until(at: LocalDateTime): Duration = Duration.ofMillis(ChronoUnit.MILLIS.between(LocalDateTime.now(), at).coerceAtLeast(0))

    companion object {
        const val REMIND_DAYS = 7L
        private const val PERIODIC = "sync"
        private const val NOW = "sync-now"
        private const val MIDNIGHT = "midnight"
        private const val REMINDER = "key-reminder"
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val manual = inputData.getBoolean("manual", false)
        val result = applicationContext.app.repository.sync(manual && runAttemptCount == 0, includeApp = false)
        val error = (result as? SyncResult.Failed)?.error ?: return Result.success()
        // Periodic work already repeats. A manual refresh gets a few spaced retries.
        val worthRetrying = manual && runAttemptCount < 3 && (error == SyncError.OFFLINE || error == SyncError.SERVER)
        return if (worthRetrying) Result.retry() else Result.success()
    }
}

/** Clears yesterday's totals from widgets shortly after the day changes. */
class MidnightWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applicationContext.app.widgets.updateAll()
        applicationContext.app.scheduler.midnight()
        return Result.success()
    }
}

class KeyReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext.app
        val day = inputData.getLong("day", 0)
        if (app.settings.now.keyExpiryDay != day || app.settings.now.remindedDay == day) return Result.success()
        val context = applicationContext.localized()
        val allowed = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        // Without permission the app itself shows the same reminder.
        if (!allowed) return Result.success()
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.reminder_channel), NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java).setData(Uri.parse("bodytiles://connect")), PendingIntent.FLAG_IMMUTABLE,
        )
        manager.notify(
            1,
            NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.reminder_title))
                .setContentText(context.getString(R.string.reminder_text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
        app.settings.update { it.copy(remindedDay = day) }
        return Result.success()
    }

    private companion object { const val CHANNEL = "key" }
}

/** Clock, time zone, language and app updates change what a widget should say. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        context.app.scope.launch {
            try {
                context.app.repository.refreshSchedule(clockChanged = true)
                context.app.widgets.updateAll()
            } finally {
                pending.finish()
            }
        }
    }
}
