package com.kashmoni.radar.app.notif

import android.Manifest
import android.annotation.SuppressLint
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
import com.kashmoni.radar.app.MainActivity
import com.kashmoni.radar.app.R
import com.kashmoni.radar.app.alarm.AlarmActivity
import com.kashmoni.radar.app.alarm.AlarmPlayer
import com.kashmoni.radar.app.alarm.StopAlarmReceiver
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.FireEvent
import com.kashmoni.radar.core.alert.Upcoming
import com.kashmoni.radar.core.market.Instruments
import com.kashmoni.radar.core.plan.Levels
import com.kashmoni.radar.core.market.Timeframe

object Notifications {

    /** Fired alerts: heads-up, sound, vibration. */
    const val CHANNEL_ALERTS = "radar.alerts"
    /** Alarm-style alerts: full screen; the sound comes from AlarmPlayer, so the channel itself is silent. */
    const val CHANNEL_ALARM = "radar.alarm"
    /** The quiet "watching N alerts" notification of the background service. */
    const val CHANNEL_SERVICE = "radar.service"
    const val SERVICE_NOTIFICATION_ID = 1
    /** v1.19 — quiet "one step away" notices. */
    const val CHANNEL_READY = "radar.ready"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Your price and indicator alerts"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 300, 150, 300)
                enableLights(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ALARM, "Alarms", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Alerts that ring like an alarm until you stop them"
                setSound(null, null)
                enableVibration(false)     // AlarmPlayer vibrates with a buy/sell pattern
                setBypassDnd(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_READY, "Getting ready", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Quiet notice when an alert is one step from firing"
                setShowBadge(true)
            },
        )
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_SERVICE, "Background monitoring", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Shown while Radar is watching your alerts"
                setShowBadge(false)
            },
        )
    }

    fun canNotify(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openApp(context: Context): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun title(rule: AlertRule, event: FireEvent): String {
        val tf = Timeframe.of(event.timeframeMin).label
        val grade = event.grade?.let { " · Grade ${it.name}" } ?: ""
        return "${rule.direction.prefix} ${event.symbol} $tf · ${rule.name}$grade"
    }

    /**
     * M7 — the levels line: the actual stop and target the strategy's own exit rules put on this
     * bar, in the market's units, with the cost assumption named. It is what turns "something
     * happened on XAUUSD" into a plan you can act on — or decide not to.
     */
    fun planLine(event: FireEvent): String? =
        event.levels?.let { Levels.planLine(it, Instruments.resolve(event.symbol)) }

    fun body(event: FireEvent): String {
        val main = "@ ${Condition.fmt(event.price)} — " + event.details.joinToString(" · ")
        val plan = planLine(event)
        val lines = ArrayList<String>()
        lines += main
        if (plan != null) lines += plan
        if (event.gradeNotes.isNotEmpty()) lines += event.gradeNotes.joinToString("  ")
        return lines.joinToString("\n")
    }

    /** True when the phone allows full-screen alarms (Android 14+ asks the user). */
    fun canFullScreen(context: Context): Boolean =
        Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()

    /**
     * Shows a fired alert. Alarm alerts (outside quiet hours) ring through [AlarmPlayer] and open the
     * full-screen [AlarmActivity]; others are a normal heads-up notification.
     */
    @SuppressLint("MissingPermission")
    fun alertFired(context: Context, rule: AlertRule, event: FireEvent, alarm: Boolean, ringSeconds: Int): Int {
        val nid = event.id.hashCode()
        if (!canNotify(context)) {
            if (alarm) AlarmPlayer.ring(context, rule.direction, ringSeconds)
            return nid
        }
        val title = title(rule, event)
        val body = body(event)
        val b = NotificationCompat.Builder(context, if (alarm) CHANNEL_ALARM else CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_radar)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(if (alarm) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
        if (alarm) {
            val full = PendingIntent.getActivity(
                context,
                nid,
                Intent(context, AlarmActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    .putExtra(AlarmActivity.EXTRA_TITLE, title)
                    .putExtra(AlarmActivity.EXTRA_BODY, body)
                    .putExtra(StopAlarmReceiver.EXTRA_NOTIFICATION_ID, nid),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val stop = PendingIntent.getBroadcast(
                context,
                nid,
                Intent(context, StopAlarmReceiver::class.java).putExtra(StopAlarmReceiver.EXTRA_NOTIFICATION_ID, nid),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            b.setFullScreenIntent(full, true)
                .setContentIntent(full)
                .addAction(0, "STOP", stop)
                .setDeleteIntent(stop)
                .setOngoing(true)
            AlarmPlayer.ring(context, rule.direction, ringSeconds)
        } else {
            b.setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
        }
        NotificationManagerCompat.from(context).notify(nid, b.build())
        return nid
    }

    fun readyTitle(u: Upcoming): String =
        "⏳ ${u.direction.prefix} ${u.symbol} ${Timeframe.of(u.timeframeMin).label} · ${u.ruleName}"

    fun readyBody(u: Upcoming): String =
        u.met.joinToString("\n") { "✓ $it" } + "\n⏳ waiting for: ${u.waiting}"

    private fun readyId(ruleId: String) = ("ready|" + ruleId).hashCode()

    /** A silent notice that [u] is one step from firing; replaced in place, never rings. */
    @SuppressLint("MissingPermission")
    fun ready(context: Context, u: Upcoming) {
        if (!canNotify(context)) return
        val body = readyBody(u)
        val n = NotificationCompat.Builder(context, CHANNEL_READY)
            .setSmallIcon(R.drawable.ic_stat_radar)
            .setContentTitle(readyTitle(u))
            .setContentText(body.lines().last())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setAutoCancel(true)
            .setGroup("radar.ready")
            .setContentIntent(openApp(context))
            .build()
        NotificationManagerCompat.from(context).notify(readyId(u.ruleId), n)
    }

    fun clearReady(context: Context, ruleId: String) {
        NotificationManagerCompat.from(context).cancel(readyId(ruleId))
    }

    fun serviceNotification(context: Context, text: String) =
        NotificationCompat.Builder(context, CHANNEL_SERVICE)
            .setSmallIcon(R.drawable.ic_stat_radar)
            .setContentTitle("Kash Moni Radar")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openApp(context))
            .build()

    @SuppressLint("MissingPermission")
    fun updateService(context: Context, text: String) {
        if (!canNotify(context)) return
        NotificationManagerCompat.from(context).notify(SERVICE_NOTIFICATION_ID, serviceNotification(context, text))
    }
}
