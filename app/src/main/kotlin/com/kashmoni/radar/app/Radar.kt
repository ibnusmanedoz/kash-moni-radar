package com.kashmoni.radar.app

import android.app.Application
import android.content.Context
import com.kashmoni.radar.app.notif.Notifications
import com.kashmoni.radar.data.engine.AlertEngine
import com.kashmoni.radar.data.feed.MarketData
import com.kashmoni.radar.data.store.AlertStore
import com.kashmoni.radar.data.store.FireLogStore
import java.io.File

class RadarApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Radar.init(this)
    }
}

/** App-wide singletons: one market client, one alert list, one journal, one engine. */
object Radar {
    lateinit var market: MarketData
        private set
    lateinit var alerts: AlertStore
        private set
    lateinit var log: FireLogStore
        private set
    lateinit var engine: AlertEngine
        private set

    @Synchronized
    fun init(context: Context) {
        if (::engine.isInitialized) return
        val app = context.applicationContext
        Notifications.createChannels(app)
        market = MarketData()
        alerts = AlertStore(File(app.filesDir, "alerts.json"))
        log = FireLogStore(File(app.filesDir, "fires.json"))
        engine = AlertEngine(market, alerts, log) { rule, event ->
            Notifications.alertFired(app, rule, event)
        }
    }
}
