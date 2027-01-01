package app.tab.aid.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first
import app.tab.aid.AceIdApplication
import app.tab.aid.MainActivity
import app.tab.aid.R
import tab.aid.core.AceFailure
import java.util.concurrent.TimeUnit

/**
 * The periodic sign-in check.
 *
 * Every six hours (the shortest interval WorkManager allows is 15 minutes; six hours is
 * "often enough to notice, rarely enough not to be a nuisance") the worker reads the
 * newest entries of the account's activity log and posts one notification if anything
 * landed since the last look. The person turns it on in Settings — the preference is off
 * by default and the worker does nothing at all while it is off, so switching it off
 * stops both the notification and the network call.
 *
 * It is best-effort by design: no network, an ended session or a service error all end
 * the run quietly, and the marker is only advanced when a read actually succeeded.
 */
class ActivityCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val application = applicationContext as? AceIdApplication ?: return Result.success()
        val container = application.container
        val preferences = runCatching { container.preferencesRepository.preferences.first() }
            .getOrNull() ?: return Result.success()
        if (!preferences.notificationsEnabled) return Result.success()

        val page = try {
            container.accountRepository.activity(limit = PAGE_SIZE)
        } catch (cancellation: kotlinx.coroutines.CancellationException) {
            throw cancellation
        } catch (failure: AceFailure) {
            // Offline, ended session, busy service: nothing to say, try again next run.
            return Result.success()
        } catch (error: Throwable) {
            return Result.success()
        }

        val newest = page.entries.mapNotNull { it.occurredAtEpochSeconds }.maxOrNull()
            ?: return Result.success()
        val seen = NotificationMarker(applicationContext).lastSeen()
        if (seen == 0L) {
            // First run after switching it on: remember where we are, do not announce
            // history that happened before the person asked to be told.
            NotificationMarker(applicationContext).markSeen(newest)
            return Result.success()
        }
        val fresh = page.entries.filter { (it.occurredAtEpochSeconds ?: 0L) > seen }
        if (fresh.isNotEmpty()) {
            val newestEntry = fresh.maxByOrNull { it.occurredAtEpochSeconds ?: 0L } ?: fresh.first()
            notify(applicationContext, newestEntry.title, newestEntry.detail, fresh.size)
        }
        NotificationMarker(applicationContext).markSeen(maxOf(seen, newest))
        return Result.success()
    }

    companion object {
        /** One page is plenty: a burst bigger than this is announced as one notification. */
        private const val PAGE_SIZE = 25

        private const val WORK_NAME = "ace-activity-check"
        private const val CHANNEL_ID = "ace-activity"

        /** Schedules the periodic check, replacing any earlier schedule with the same name. */
        fun schedule(context: Context) {
            // A connection is required: without one the worker would only wake the phone to
            // fail its request and burn a little battery (performance checklist 66/67). The
            // system holds the run until the network is back rather than dropping it.
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<ActivityCheckWorker>(6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }

        /** The notification channel. Created once, on the first notification. */
        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notification_channel_description)
            }
            manager.createNotificationChannel(channel)
        }

        private fun notify(context: Context, title: String, detail: String?, count: Int) {
            ensureChannel(context)
            val open = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).apply {
                    putExtra(PendingNavigation.EXTRA_OPEN_ACTIVITY, true)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                },
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            val text = if (count > 1) {
                context.getString(R.string.notification_more, count - 1)
            } else {
                detail ?: context.getString(R.string.notification_body_fallback)
            }
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_activity)
                .setContentTitle(context.getString(R.string.notification_title, title))
                .setContentText(text)
                .setContentIntent(open)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build()
            val manager = NotificationManagerCompat.from(context)
            // The permission is asked for when the switch is turned on; without it this is
            // a no-op rather than a crash (the platform throws only on the explicit check).
            if (manager.areNotificationsEnabled()) {
                runCatching { manager.notify(NOTIFICATION_ID, notification) }
            }
        }

        private const val NOTIFICATION_ID = 4201
    }
}
