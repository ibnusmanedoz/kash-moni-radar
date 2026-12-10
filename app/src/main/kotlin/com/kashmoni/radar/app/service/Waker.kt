package com.kashmoni.radar.app.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import com.kashmoni.radar.app.MainActivity
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.notif.Notifications
import com.kashmoni.radar.core.alert.WakePlan
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

/**
 * v1.21 — battery-friendly monitoring. Radar no longer keeps the phone awake: it sets an alarm
 * for the next candle close its alerts need ([WakePlan]), wakes, checks (holding the CPU only for
 * that check), and sets the next alarm. The foreground service just keeps Radar alive and shows
 * the status notification.
 */
object Waker {

    private const val ACTION_WAKE = "com.kashmoni.radar.WAKE"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val busy = AtomicBoolean(false)

    private val _nextAt = MutableStateFlow(0L)
    /** When Radar will next wake (epoch seconds), 0 = not scheduled. */
    val nextAt: StateFlow<Long> = _nextAt.asStateFlow()

    /** Exact alarms allowed (Android 12+ asks the user under "Alarms & reminders"). */
    fun canExact(context: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || (context.getSystemService(Context.ALARM_SERVICE) as AlarmManager).canScheduleExactAlarms()

    /** Check now, then schedule the next wake. Safe to call often: overlapping calls are skipped. */
    fun runNow(context: Context) {
        val app = context.applicationContext
        if (!busy.compareAndSet(false, true)) return
        val wl = (app.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kashmoni:radar-check")
            .apply { setReferenceCounted(false); acquire(120_000L) }
        scope.launch {
            try {
                val now = System.currentTimeMillis() / 1000
                withTimeoutOrNull(100_000L) {
                    try { Radar.engine.tick(now) } catch (e: Exception) { /* shown on the status card */ }
                }
                Radar.maybeReRing(app, System.currentTimeMillis() / 1000)
                Notifications.updateService(app, RadarService.statusText(app))
            } finally {
                schedule(app)
                busy.set(false)
                if (wl.isHeld) wl.release()
            }
        }
    }

    /** Set the alarm for the next check (replacing any earlier one). */
    fun schedule(context: Context) {
        val app = context.applicationContext
        val now = System.currentTimeMillis() / 1000
        val st = Radar.settings.value
        var next = WakePlan.nextWake(now, Radar.alerts.rules.value, st.alertTfs)
        Radar.reRingDueAt()?.let { r -> next = if (next == null) r else minOf(next!!, maxOf(r, now + 30)) }
        val at = next
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pending(app)
        if (at == null) {
            am.cancel(pi); _nextAt.value = 0L
            return
        }
        val ms = at * 1000
        try { when {
            // 1m / 5m traders: an alarm-clock alarm is never postponed by Android's deep sleep
            // (it shows the alarm icon in the status bar). This is what costs extra battery.
            WakePlan.fast(st.alertTfs) && canExact(app) ->
                am.setAlarmClock(AlarmManager.AlarmClockInfo(ms, openApp(app)), pi)
            canExact(app) -> am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
            // no exact-alarm permission: Android may run this a few minutes late in deep sleep
            else -> am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        } } catch (e: SecurityException) {
            // exact alarms were switched off in system settings in the meantime
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pi)
        }
        _nextAt.value = at
    }

    fun cancel(context: Context) {
        val app = context.applicationContext
        (app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).cancel(pending(app))
        _nextAt.value = 0L
    }

    private fun pending(context: Context): PendingIntent =
        PendingIntent.getBroadcast(
            context, 41, Intent(context, WakeReceiver::class.java).setAction(ACTION_WAKE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

    private fun openApp(context: Context): PendingIntent =
        PendingIntent.getActivity(
            context, 42, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}

/** The alarm lands here: run one check. */
class WakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Radar.init(context)
        if (Radar.alerts.enabledCount() == 0) {
            Waker.cancel(context)
            return
        }
        // If Android killed the service, bring it back (allowed from an exact alarm).
        if (!RadarService.isRunning) runCatching { RadarService.start(context) }
        Waker.runNow(context)
    }
}
