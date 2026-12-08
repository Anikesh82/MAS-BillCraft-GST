package com.example.worker

import android.Manifest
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
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.BillingRepository
import com.example.domain.MoneyFormatter
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import java.util.concurrent.TimeUnit

class RecurringReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        // Notify for recurring bills due now or within the next 24 hours
        val horizonMillis = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(24)
        val currentUser = Firebase.auth.currentUser
        val dueSchedules = if (currentUser != null) {
            val repository = BillingRepository(applicationContext)
            repository.getActiveDueSchedules(currentUser.uid, horizonMillis)
        } else {
            val localSession = com.example.auth.LocalCredentialManager(applicationContext).loadActiveSession()
            if (localSession is com.example.auth.ActiveLocalSession.LocalUser) {
                val localStore = com.example.data.LocalBillingStore(
                    applicationContext,
                    "local_${localSession.userId}"
                )
                localStore.getActiveDueSchedules(localSession.userId, horizonMillis)
            } else {
                // Guest mode has recurring reminders locked; unauthenticated has no active workspace
                return Result.success()
            }
        }

        if (dueSchedules.isNotEmpty()) {
            ensureNotificationChannel(applicationContext)
            val count = dueSchedules.size
            val first = dueSchedules.first()
            val title = if (count == 1) {
                "Recurring Bill Due: ${first.title}"
            } else {
                "$count Recurring GST Bills Due"
            }
            val body = if (count == 1) {
                "${first.customerName} • ${MoneyFormatter.formatCurrency(first.estimatedTotal, first.currencyCode)}"
            } else {
                "Tap to generate invoices for ${first.customerName} and ${count - 1} more."
            }
            postNotification(applicationContext, title, body)
        }
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "mas_billcraft_recurring_reminders"
        const val CHANNEL_ID = "recurring_billing_reminders"
        private const val NOTIFICATION_ID = 4102

        fun schedulePeriodicReminders(context: Context, enabled: Boolean) {
            val workManager = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                workManager.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<RecurringReminderWorker>(12, TimeUnit.HOURS)
                .build()
            workManager.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun ensureNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Recurring Billing Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Automated alerts when recurring GST invoices are due."
                }
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.createNotificationChannel(channel)
            }
        }

        fun postNotification(context: Context, title: String, content: String): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
                if (!granted) return false
            }
            ensureNotificationChannel(context)
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_foreground)
                .setContentTitle(title)
                .setContentText(content)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            return true
        }
    }
}
