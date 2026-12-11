package nl.constantdynamics.ffeerder

import android.Manifest
import android.app.AlarmManager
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
import nl.constantdynamics.lessen.logic.Profile
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * The tip of the day as a notification, Monday to Friday at the time in your profile. One inexact alarm at a time
 * (no exact-alarm permission needed): when it goes off the next working day is set.
 */
object Reminders {
    private const val CHANNEL = "tip"
    private const val NOTIFICATION = 1
    private const val ACTION = "nl.constantdynamics.ffeerder.REMIND"

    /** The next working day at [minutes] after midnight, strictly after [now]. */
    fun next(now: LocalDateTime, minutes: Int): LocalDateTime {
        val time = LocalTime.of(minutes / 60 % 24, minutes % 60)
        var day = now.toLocalDate()
        if (!now.toLocalTime().isBefore(time)) day = day.plusDays(1)
        while (day.dayOfWeek == DayOfWeek.SATURDAY || day.dayOfWeek == DayOfWeek.SUNDAY) day = day.plusDays(1)
        return day.atTime(time)
    }

    fun workday(d: LocalDate) = d.dayOfWeek != DayOfWeek.SATURDAY && d.dayOfWeek != DayOfWeek.SUNDAY

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, 0, Intent(context, ReminderReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Set (or with the reminder off, clear) the next reminder for [profile]. */
    fun schedule(context: Context, profile: Profile?) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val pi = pending(context)
        alarms.cancel(pi)
        if (profile == null || !profile.notifyOn) return
        val at = next(LocalDateTime.now(), profile.notifyMin).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
    }

    fun allowed(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled() &&
            (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun channel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Tip van de dag", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "Op werkdagen je tip van de dag"
            },
        )
    }

    /** Today's tip as a notification (chosen now when the app has not done so yet). */
    fun show(context: Context) {
        if (!allowed(context)) return
        val app = context.applicationContext as FfeerderApp
        val tip = app.store.ensureToday(LocalDate.now()) ?: return
        val cat = app.catalog.categoryOf(tip)
        channel(context)
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_tip)
            .setColor(0xFFE8925A.toInt())
            .setSubText(cat.name)
            .setContentTitle(tip.title)
            .setContentText(tip.shortText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(tip.shortText))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION, n)
        } catch (e: SecurityException) {
            // Permission taken away in the meantime: nothing to show.
        }
    }
}

/** The reminder went off: show today's tip on a working day, then set the next one. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as FfeerderApp
        val profile = app.store.state.value.book.profile
        if (profile?.notifyOn == true && Reminders.workday(LocalDate.now())) Reminders.show(context)
        Reminders.schedule(context, profile)
    }
}

/** After a restart, an update or a changed clock: set the reminder again. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as FfeerderApp
        Reminders.schedule(context, app.store.state.value.book.profile)
    }
}
