package app.tab.aid.notify

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.tab.aid.MainActivity
import app.tab.aid.R
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Whether any of the app's activities is in front of the person.
 *
 * Kept here rather than through ProcessLifecycleOwner because the only question asked
 * is "is the app visible right now", and [AceIdApplication] already sees every
 * activity's lifecycle. Used to decide whether a sign-in that landed in the background
 * is worth a notification: in front of the person, the screen already shows it.
 */
object AceForeground {
    private val active = AtomicBoolean(false)

    val isActive: Boolean get() = active.get()

    fun onActivityStarted() {
        active.set(true)
    }

    fun onActivityStopped() {
        active.set(false)
    }
}

/**
 * "Sign-in approved, tap to continue."
 *
 * A device sign-in is approved in a browser, possibly with the app in the background or
 * gone from memory. The poll that collects the tokens keeps running (and is resumed on
 * the next launch), so the session arrives on its own; this notification is the knock on
 * the shoulder that says it is ready. Tapping it opens [MainActivity] on Home with the
 * session live — the notification carries no code and no token.
 */
class SignInApprovedNotifier(private val context: Context) {

    fun notifyApproved() {
        // In front of the person the sign-in is already visible; a notification would be
        // noise on top of the screen that just changed.
        if (AceForeground.isActive) return
        ensureChannel()
        val open = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_activity)
            .setContentTitle(context.getString(R.string.device_code_approved_title))
            .setContentText(context.getString(R.string.device_code_approved_body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        val manager = NotificationManagerCompat.from(context)
        // The notification permission is asked for on the notifications switch; without it
        // this is a no-op rather than a crash.
        if (manager.areNotificationsEnabled()) {
            runCatching { manager.notify(NOTIFICATION_ID, notification) }
        }
    }

    private fun ensureChannel() {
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

    private companion object {
        const val CHANNEL_ID = "ace-signin"
        const val NOTIFICATION_ID = 4202
    }
}
