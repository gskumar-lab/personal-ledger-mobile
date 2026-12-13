package com.gskumar.personalledger.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.gskumar.personalledger.MainActivity
import com.gskumar.personalledger.R
import com.gskumar.personalledger.data.LedgerEngine
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

object LedgerNotifier {
    const val CHANNEL_REMINDERS = "ledger_reminders"
    const val CHANNEL_SYNC = "ledger_sync"

    const val EXTRA_OPEN_REMINDERS = "open_reminders"
    const val EXTRA_OPEN_SYNC = "open_sync"
    const val EXTRA_ACCOUNT_ID = "open_account_id"

    private const val NOTIF_ID_DIGEST = 1001
    private const val NOTIF_ID_SYNC = 1002
    private const val NOTIF_ID_TEST = 1003

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return

        val remindersChannel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Due & Overdue Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Daily digest for overdue and upcoming ledger accounts"
        }

        val syncChannel = NotificationChannel(
            CHANNEL_SYNC,
            "Sync Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Alerts for Git merge conflicts and sync errors"
        }

        manager.createNotificationChannel(remindersChannel)
        manager.createNotificationChannel(syncChannel)
    }

    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun showDigest(context: Context, digest: DigestSummary, engine: LedgerEngine? = null) {
        if (!hasPermission(context)) return
        ensureChannels(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (digest.singleAccount != null) {
                putExtra(EXTRA_ACCOUNT_ID, digest.singleAccount.id)
            } else {
                putExtra(EXTRA_OPEN_REMINDERS, true)
            }
        }
        val tapPending = PendingIntent.getActivity(
            context,
            101,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val inboxStyle = NotificationCompat.InboxStyle()
            .setBigContentTitle(digest.title)
        digest.lines.forEach { inboxStyle.addLine(it) }

        val builder = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(digest.title)
            .setContentText(digest.summaryLine)
            .setStyle(inboxStyle)
            .setContentIntent(tapPending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)

        val single = digest.singleAccount
        if (single != null && engine != null) {
            val phone = single.effectivePhone()
            if (phone.length in 7..15) {
                val msg = engine.whatsappMessage(single.id)
                val encoded = URLEncoder.encode(msg, StandardCharsets.UTF_8.name()).replace("+", "%20")
                val waIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$phone?text=$encoded"))
                val waPending = PendingIntent.getActivity(
                    context,
                    102,
                    waIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                builder.addAction(0, "WhatsApp", waPending)
            }
        } else {
            val remIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_REMINDERS, true)
            }
            val remPending = PendingIntent.getActivity(
                context,
                103,
                remIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(0, "Open Reminders", remPending)
        }

        NotificationManagerCompat.from(context).notify(NOTIF_ID_DIGEST, builder.build())
    }

    fun showSyncAlert(context: Context, title: String, message: String) {
        if (!hasPermission(context)) return
        ensureChannels(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_SYNC, true)
        }
        val tapPending = PendingIntent.getActivity(
            context,
            201,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_SYNC)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setContentIntent(tapPending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIF_ID_SYNC, notification)
    }

    fun showTestNotification(context: Context, summaryText: String) {
        if (!hasPermission(context)) return
        ensureChannels(context)

        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_OPEN_REMINDERS, true)
        }
        val tapPending = PendingIntent.getActivity(
            context,
            301,
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Personal Ledger reminders active")
            .setContentText(summaryText)
            .setContentIntent(tapPending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIF_ID_TEST, notification)
    }
}
