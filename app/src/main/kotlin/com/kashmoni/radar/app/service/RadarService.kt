package com.kashmoni.radar.app.service

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.notif.Notifications
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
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
    private var loop: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val clock = SimpleDateFormat("HH:mm", Locale.getDefault())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Radar.init(this)
        if (intent?.action == ACTION_STOP) {
            stopEverything()
            return START_NOT_STICKY
        }
        goForeground(statusText())
        if (wakeLock == null) {
            wakeLock = (getSystemService(Context.POWER_SERVICE) as PowerManager)
                .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kashmoni:radar")
                .apply { setReferenceCounted(false); acquire() }
        }
        if (loop == null) {
            Radar.engine.reset()
            Radar.engine.setRunning(true)
            loop = scope.launch {
                while (isActive) {
                    if (Radar.alerts.enabledCount() == 0) {
                        stopEverything()
                        break
                    }
                    try {
                        Radar.engine.tick(System.currentTimeMillis() / 1000)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // A bad tick must never kill monitoring; the status card shows the error.
                    }
                    Radar.maybeReRing(this@RadarService, System.currentTimeMillis() / 1000)
                    Notifications.updateService(this@RadarService, statusText())
                    delay(TICK_MS)
                }
            }
        }
        return START_STICKY
    }

    private fun statusText(): String {
        val n = Radar.alerts.enabledCount()
        val last = Radar.engine.status.value.lastCheckAt
        val at = if (last > 0) " · checked ${clock.format(Date(last * 1000))}" else ""
        val ready = Radar.engine.upcoming.value
        val r = if (ready.isEmpty()) "" else " · ${ready.size} getting ready: " + ready.map { it.symbol }.distinct().take(3).joinToString(", ")
        return "Watching $n alert${if (n == 1) "" else "s"}$at$r"
    }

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
        Radar.engine.setRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        loop?.cancel()
        loop = null
        scope.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
        Radar.engine.setRunning(false)
        super.onDestroy()
    }

    companion object {
        private const val TICK_MS = 15_000L
        private const val ACTION_STOP = "com.kashmoni.radar.STOP"

        /** Starts monitoring if at least one alert is switched on. */
        fun start(context: Context) {
            Radar.init(context)
            if (Radar.alerts.enabledCount() == 0) return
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
