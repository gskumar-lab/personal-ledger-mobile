package com.gskumar.personalledger.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gskumar.personalledger.data.LedgerEngine
import com.gskumar.personalledger.data.LedgerFormat
import com.gskumar.personalledger.data.SettingsStore
import java.io.File
import java.util.concurrent.TimeUnit

class ReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = SettingsStore(applicationContext)
        if (!settings.notificationsEnabled || !LedgerNotifier.hasPermission(applicationContext)) {
            return Result.success()
        }

        val todayStr = LedgerFormat.todayString()
        if (settings.lastDigestDate == todayStr) {
            return Result.success()
        }

        val dataDir = File(applicationContext.filesDir, "ledger-app")
        val engine = LedgerEngine(dataDir).apply {
            configure(settings.currency, settings.reminderDays, settings.sortMode)
        }
        if (engine.load().isFailure) {
            return Result.retry()
        }

        val digest = ReminderDigest.buildDigest(
            accounts = engine.accountsSnapshot(),
            currency = settings.currency,
            reminderDays = settings.reminderDays,
            overdueOnly = settings.notifyOverdueOnly
        )

        if (digest != null) {
            LedgerNotifier.showDigest(applicationContext, digest, engine)
            settings.lastDigestDate = todayStr
        }

        return Result.success()
    }
}

object ReminderScheduler {
    private const val WORK_NAME = "personal_ledger_daily_reminders"

    fun syncSchedule(context: Context, settings: SettingsStore) {
        val wm = WorkManager.getInstance(context)
        if (!settings.notificationsEnabled) {
            wm.cancelUniqueWork(WORK_NAME)
            return
        }

        LedgerNotifier.ensureChannels(context)
        val initialDelayMs = ReminderDigest.computeInitialDelayMillis(settings.notificationHour)
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
            .build()

        wm.enqueueUniquePeriodicWork(
            WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }
}
