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
import com.kashmoni.radar.core.alert.AlertRule
import com.kashmoni.radar.core.alert.Condition
import com.kashmoni.radar.core.alert.FireEvent
import com.kashmoni.radar.core.market.Timeframe

object Notifications {

    /** Fired alerts: heads-up, sound, vibration. */
    const val CHANNEL_ALERTS = "radar.alerts"
    /** The quiet "watching N alerts" notification of the background service. */
    const val CHANNEL_SERVICE = "radar.service"
    const val SERVICE_NOTIFICATION_ID = 1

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

    @SuppressLint("MissingPermission")
    fun alertFired(context: Context, rule: AlertRule, event: FireEvent) {
        if (!canNotify(context)) return
        val tf = Timeframe.of(event.timeframeMin).label
        val title = "${event.symbol} $tf · ${rule.name}"
        val body = "@ ${Condition.fmt(event.price)} — " + event.details.joinToString(" · ")
        val n = NotificationCompat.Builder(context, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_stat_radar)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setDefaults(NotificationCompat.DEFAULT_SOUND or NotificationCompat.DEFAULT_VIBRATE)
            .setAutoCancel(true)
            .setContentIntent(openApp(context))
            .build()
        NotificationManagerCompat.from(context).notify(event.id.hashCode(), n)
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
