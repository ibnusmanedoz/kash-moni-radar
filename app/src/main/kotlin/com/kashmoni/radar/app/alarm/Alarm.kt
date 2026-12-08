package com.kashmoni.radar.app.alarm

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import com.kashmoni.radar.app.MainActivity
import com.kashmoni.radar.app.Radar
import com.kashmoni.radar.app.ui.theme.KashMoniRadarTheme
import com.kashmoni.radar.app.ui.theme.TextMid
import com.kashmoni.radar.core.alert.AlertDirection

/**
 * Rings like an alarm clock: the phone's alarm sound on the ALARM stream (so it's loud even when the
 * ringer is low), looping, with a vibration that tells BUY (two short) from SELL (one long) without
 * looking. Stops on STOP, after [ringSeconds], or when another alarm replaces it.
 */
object AlarmPlayer {
    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private val autoStop = Runnable { stopSound() }

    /** The alarm that is ringing or was not stopped yet (for re-ringing): notification id. */
    @Volatile var activeNotificationId: Int? = null

    fun ring(context: Context, direction: AlertDirection, ringSeconds: Int) {
        handler.post {
            stopSound()
            val uri = RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            try {
                player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    setDataSource(context.applicationContext, uri)
                    isLooping = true
                    prepare()
                    start()
                }
            } catch (e: Exception) {
                player = null   // no sound available — the vibration and full-screen alarm still work
            }
            vibrate(context, direction)
            handler.removeCallbacks(autoStop)
            handler.postDelayed(autoStop, ringSeconds.coerceIn(5, 300) * 1000L)
        }
    }

    private fun vibrate(context: Context, direction: AlertDirection) {
        val v: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        val pattern = when (direction) {
            AlertDirection.BUY -> longArrayOf(0, 200, 150, 200, 1200)    // two short
            AlertDirection.SELL -> longArrayOf(0, 900, 1200)            // one long
            AlertDirection.NONE -> longArrayOf(0, 150, 120, 150, 120, 150, 1200)
        }
        try {
            v.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } catch (e: Exception) {
        }
    }

    fun stopSound() {
        handler.removeCallbacks(autoStop)
        try {
            player?.stop()
        } catch (e: Exception) {
        }
        player?.release()
        player = null
    }

    /** STOP pressed: silence, cancel vibration, no re-ring. */
    fun stop(context: Context) {
        handler.post {
            stopSound()
            val v: Vibrator = if (Build.VERSION.SDK_INT >= 31) {
                (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            v.cancel()
        }
        Radar.acknowledge()
    }
}

/** The STOP action on the alarm notification. */
class StopAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmPlayer.stop(context)
        intent.getIntExtra(EXTRA_NOTIFICATION_ID, 0).takeIf { it != 0 }?.let {
            NotificationManagerCompat.from(context).cancel(it)
        }
    }

    companion object {
        const val EXTRA_NOTIFICATION_ID = "nid"
    }
}

/** Full-screen alarm page, shown over the lock screen when an alert rings. */
class AlarmActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            (getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager).requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Alert"
        val body = intent.getStringExtra(EXTRA_BODY) ?: ""
        val nid = intent.getIntExtra(StopAlarmReceiver.EXTRA_NOTIFICATION_ID, 0)
        val stop = {
            AlarmPlayer.stop(this)
            if (nid != 0) NotificationManagerCompat.from(this).cancel(nid)
            finish()
        }
        setContent {
            KashMoniRadarTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Column(
                        Modifier.fillMaxSize().padding(28.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(title, fontSize = 26.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(12.dp))
                        Text(body, fontSize = 15.sp, color = TextMid, textAlign = TextAlign.Center, lineHeight = 21.sp)
                        Spacer(Modifier.height(36.dp))
                        Button(
                            onClick = stop,
                            modifier = Modifier.fillMaxWidth().height(64.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        ) { Text("STOP", fontSize = 20.sp, fontWeight = FontWeight.Bold) }
                        Spacer(Modifier.height(12.dp))
                        OutlinedButton(onClick = {
                            stop()
                            startActivity(Intent(this@AlarmActivity, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }, modifier = Modifier.fillMaxWidth()) { Text("Stop and open Radar") }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
    }
}
