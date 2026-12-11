package com.kashmoni.radar.app.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.notif.Notifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Keeps alerts firing with the screen off. A foreground service (so Android doesn't kill it) runs
 * the [com.kashmoni.radar.data.engine.AlertEngine] every [TICK_MS]; the engine itself decides when
 * a symbol actually needs new candles, so most ticks cost nothing.
 *
 * It stops itself when no alert is switched on, and is restarted on boot by [BootReceiver].
 */
class RadarService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var watchers: Job? = null
    private val clock = SimpleDateFormat("HH:mm", Locale.getDefault())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Radar.init(this)
        if (intent?.action == ACTION_STOP) {
            stopEverything()
            return START_NOT_STICKY
        }
        goForeground(statusText())
        if (watchers == null) {
            Radar.engine.reset()
            Radar.engine.setRunning(true)
            isRunning = true
            // v1.21: re-plan the next wake whenever alerts or the timeframe choice change
            watchers = scope.launch {
                combine(Radar.alerts.rules, Radar.settings.settings) { r, st -> r.filter { it.enabled }.map { it.timeframeMin to it.trigger } to st.alertTfs }
                    .distinctUntilChanged()
                    .collect {
                        if (Radar.alerts.enabledCount() == 0) stopEverything() else Waker.schedule(this@RadarService)
                    }
            }
        }
        // a first check straight away; after that the alarm wakes us at each candle close
        Waker.runNow(this)
        return START_STICKY
    }

    private fun statusText(): String = statusText(this)



    private fun goForeground(text: String) {
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        ServiceCompat.startForeground(
            this,
            Notifications.SERVICE_NOTIFICATION_ID,
            Notifications.serviceNotification(this, text),
            type,
        )
    }

    private fun stopEverything() {
        Waker.cancel(this)
        isRunning = false
        Radar.engine.setRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        watchers?.cancel()
        watchers = null
        scope.cancel()
        isRunning = false
        Radar.engine.setRunning(false)
        super.onDestroy()
    }

    companion object {
        @Volatile var isRunning = false

        private val clockFmt = SimpleDateFormat("HH:mm", Locale.getDefault())

        fun statusText(context: Context): String {
            val n = Radar.alerts.enabledCount()
            val last = Radar.engine.status.value.lastCheckAt
            val at = if (last > 0) " · checked ${clockFmt.format(Date(last * 1000))}" else ""
            val next = Waker.nextAt.value
            val nx = if (next > 0) " · next ${clockFmt.format(Date(next * 1000))}" else ""
            val ready = Radar.engine.upcoming.value
            val r = if (ready.isEmpty()) "" else " · ${ready.size} getting ready: " + ready.map { it.symbol }.distinct().take(3).joinToString(", ")
            return "Watching $n alert${if (n == 1) "" else "s"}$at$nx$r"
        }
        private const val ACTION_STOP = "com.kashmoni.radar.STOP"

        /** Starts monitoring if at least one alert is switched on. */
        fun start(context: Context) {
            Radar.init(context)
            if (Radar.alerts.enabledCount() == 0) return
            // v2.0: the server runs the alerts → the phone rests (unless you asked for both)
            if (Radar.serverRunsAlerts() && !Radar.settings.value.phoneAlsoOn) {
                if (isRunning) runCatching { stop(context) }
                return
            }
            ContextCompat.startForegroundService(context, Intent(context, RadarService::class.java))
        }

        fun stop(context: Context) {
            context.startService(Intent(context, RadarService::class.java).setAction(ACTION_STOP))
        }
    }
}

/** Restarts monitoring after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> RadarService.start(context)
        }
    }
}
