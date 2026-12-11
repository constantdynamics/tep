package nl.constantdynamics.tep.system

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import nl.constantdynamics.tep.MainActivity
import nl.constantdynamics.tep.data.TepSettings
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Turning the screen on at the start time: an alarm-clock alarm whose operation opens Tep's activity, which has
 * showWhenLocked + turnScreenOn. setAlarmClock is exact, survives Doze and is allowed to start an activity.
 */
object Wake {
    private const val REQ = 4711
    private const val REQ_RELAUNCH = 4712

    private fun intent(context: Context): PendingIntent = PendingIntent.getActivity(
        context, REQ,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            .putExtra(MainActivity.EXTRA_WAKE, true),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * Opens Tep again a moment after it updated itself. An app may not start an activity from the background, but an
     * alarm-clock alarm may (the same way as the wake-up).
     */
    fun relaunch(context: Context) {
        if (!canSchedule(context)) return
        val pi = PendingIntent.getActivity(
            context, REQ_RELAUNCH,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val am = context.getSystemService(AlarmManager::class.java)
        val ms = System.currentTimeMillis() + 2_000
        am.setAlarmClock(AlarmManager.AlarmClockInfo(ms, pi), pi)
    }

    fun canSchedule(context: Context): Boolean {
        val am = context.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am.canScheduleExactAlarms()
    }

    /** Schedule (or cancel) the next wake-up according to the settings. Returns the time, or null. */
    fun schedule(context: Context, s: TepSettings): LocalDateTime? {
        val am = context.getSystemService(AlarmManager::class.java)
        val pi = intent(context)
        am.cancel(pi)
        if (!s.autoWake) return null
        val at = s.nextWake(LocalDateTime.now(), System.currentTimeMillis()) ?: return null
        if (!canSchedule(context)) return null
        val ms = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        am.setAlarmClock(AlarmManager.AlarmClockInfo(ms, pi), pi)
        return at
    }
}

/** Alarms do not survive a reboot or an update: set the wake-up again. After an update Tep installed itself, open Tep. */
class BootReceiver : android.content.BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val app = context.applicationContext as? nl.constantdynamics.tep.TepApp ?: return
        Wake.schedule(context, app.store.state.value.settings)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED && SelfUpdate.justUpdated(context)) Wake.relaunch(context)
    }
}

/** Optional device-admin, only used to lock (switch off) the screen at the end time. */
class TepAdmin : DeviceAdminReceiver() {
    companion object {
        fun component(context: Context) = ComponentName(context, TepAdmin::class.java)
        fun active(context: Context) = context.getSystemService(DevicePolicyManager::class.java).isAdminActive(component(context))
        fun lock(context: Context): Boolean = try {
            if (active(context)) {
                context.getSystemService(DevicePolicyManager::class.java).lockNow()
                true
            } else false
        } catch (e: SecurityException) {
            false
        }
    }
}
