package com.askdube.core.update

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.askdube.MainActivity
import com.askdube.core.datastore.NetworkAccessPolicy
import com.askdube.core.datastore.UserPreferencesRepository
import java.util.concurrent.TimeUnit

class AppUpdateCheckWorker(
    appContext: Context,
    workerParameters: WorkerParameters
) : CoroutineWorker(appContext, workerParameters) {

    override suspend fun doWork(): Result {
        val manifestUrl = com.askdube.BuildConfig.UPDATE_MANIFEST_URL
        if (manifestUrl.isBlank()) return Result.success()
        // Read the persisted policy at execution time; WorkManager constraints alone are not consent.
        val networkAllowed = runCatching {
            NetworkAccessPolicy(UserPreferencesRepository(applicationContext)).isNetworkAllowed()
        }.getOrDefault(false)
        if (!networkAllowed) return Result.success()

        val updateCheck = runCatching {
            AppUpdateManager(
                applicationContext,
                manifestUrl,
                NetworkAccessPolicy(UserPreferencesRepository(applicationContext))
            ).checkForUpdate()
        }
        if (updateCheck.isFailure) return Result.retry()
        val update = updateCheck.getOrNull() ?: return Result.success()

        val preferences = applicationContext.getSharedPreferences(
            AppUpdateManager.UPDATE_PREFERENCES_NAME,
            Context.MODE_PRIVATE
        )
        val dismissedVersion = preferences.getInt(AppUpdateManager.DISMISSED_VERSION_CODE_KEY, 0)
        if (update.versionCode <= dismissedVersion) return Result.success()

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return Result.success()
        }
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) {
            return Result.success()
        }

        createNotificationChannel()
        val updateIntent = Intent(applicationContext, MainActivity::class.java).apply {
            action = AppUpdateManager.ACTION_UPDATE_NOW
            putExtra(AppUpdateManager.EXTRA_VERSION_CODE, update.versionCode)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val updatePendingIntent = PendingIntent.getActivity(
            applicationContext,
            AppUpdateManager.UPDATE_NOTIFICATION_ID,
            updateIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val laterIntent = Intent(applicationContext, UpdateLaterReceiver::class.java).apply {
            action = AppUpdateManager.ACTION_UPDATE_LATER
            putExtra(AppUpdateManager.EXTRA_VERSION_CODE, update.versionCode)
        }
        val laterPendingIntent = PendingIntent.getBroadcast(
            applicationContext,
            AppUpdateManager.UPDATE_NOTIFICATION_ID + 1,
            laterIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val detail = update.releaseNotes
            .replace(Regex("[#*_]"), "")
            .take(900)
            .ifBlank { "Security, stability and feature improvements are available." }

        val notification = NotificationCompat.Builder(
            applicationContext,
            AppUpdateManager.UPDATE_NOTIFICATION_CHANNEL_ID
        )
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle("AskDube ${update.versionName} is available")
            .setContentText("A new version is ready. Choose Update now or Update later.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setContentIntent(updatePendingIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .addAction(0, "Update now", updatePendingIntent)
            .addAction(0, "Update later", laterPendingIntent)
            .build()

        return runCatching {
            NotificationManagerCompat.from(applicationContext)
                .notify(AppUpdateManager.UPDATE_NOTIFICATION_ID, notification)
            Result.success()
        }.getOrElse {
            Result.retry()
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                AppUpdateManager.UPDATE_NOTIFICATION_CHANNEL_ID,
                "AskDube app updates",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Notifies you when a verified AskDube APK update is available."
            }
        )
    }
}

class UpdateLaterReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val versionCode = intent.getIntExtra(AppUpdateManager.EXTRA_VERSION_CODE, 0)
        if (versionCode > 0) {
            context.getSharedPreferences(
                AppUpdateManager.UPDATE_PREFERENCES_NAME,
                Context.MODE_PRIVATE
            ).edit()
                .putInt(AppUpdateManager.DISMISSED_VERSION_CODE_KEY, versionCode)
                .apply()
        }
        NotificationManagerCompat.from(context).cancel(AppUpdateManager.UPDATE_NOTIFICATION_ID)
    }
}

object AppUpdateScheduler {
    fun schedule(context: Context) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        val request = PeriodicWorkRequestBuilder<AppUpdateCheckWorker>(24, TimeUnit.HOURS)
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.HOURS)
            .build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            AppUpdateManager.UPDATE_CHECK_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
