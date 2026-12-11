package com.kashmoni.radar.server

import com.kashmoni.radar.data.feed.MarketData
import com.kashmoni.radar.data.feed.NewsFeed
import java.io.File
import kotlin.concurrent.thread

/**
 * Kash Moni Radar server (v2.0). Configured by environment variables (see deploy/radar.env.example):
 *   RADAR_BOT_TOKEN     Telegram bot token from @BotFather (required)
 *   RADAR_BOT_USERNAME  the bot's username, without @ (required)
 *   RADAR_DATA          data folder (default /var/lib/radar)
 *   RADAR_PORT          local port behind Caddy (default 8787)
 *   RADAR_BETA          1 = everyone gets Pro (before the app is on Google Play)
 *   RADAR_PLAY_SA       path to a Google Play service-account key → subscriptions are verified
 *   RADAR_PACKAGE       app package for Play checks (default com.kashmoni.radar)
 *   RADAR_PRO_USERS     comma-separated install ids that are always Pro (owner, testers)
 */
fun main() {
    val env = System.getenv()
    val token = env["RADAR_BOT_TOKEN"]?.trim().orEmpty()
    val botName = env["RADAR_BOT_USERNAME"]?.trim()?.removePrefix("@").orEmpty()
    require(token.isNotEmpty() && botName.isNotEmpty()) { "Set RADAR_BOT_TOKEN and RADAR_BOT_USERNAME" }
    val data = File(env["RADAR_DATA"] ?: "/var/lib/radar").apply { mkdirs() }
    val port = env["RADAR_PORT"]?.toIntOrNull() ?: 8787
    val beta = env["RADAR_BETA"] == "1"
    val verifier = env["RADAR_PLAY_SA"]?.let { File(it) }?.takeIf { it.exists() }
        ?.let { PlayVerifier(it, env["RADAR_PACKAGE"] ?: "com.kashmoni.radar") }

    val users = Users(File(data, "users"))
    val bot = Bot(token, botName, users)
    val market = MarketData(minCacheSec = 20)
    val news = NewsFeed(File(data, "news.json"))
    // owner / testers: always Pro, also after the beta ends (ids from Settings → Server alerts)
    val alwaysPro = env["RADAR_PRO_USERS"].orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    val runner = Runner(users, bot, market, news, beta, alwaysPro)
    Api(users, runner, bot, verifier, beta).start(port)

    thread(name = "telegram", isDaemon = true) { bot.pollForever() }
    if (verifier != null) {
        // re-check every subscription twice a day: renewals extend it, cancellations end it
        thread(name = "play", isDaemon = true) {
            while (true) {
                for (u in users.all().filter { it.purchaseToken.isNotBlank() }) {
                    runCatching { verifier.verify(u.purchaseToken) }.getOrNull()?.let { r ->
                        users.update(u.id) { it.copy(pro = r.entitled, proUntil = r.untilSec) }
                    }
                }
                Thread.sleep(12 * 3600 * 1000L)
            }
        }
    }
    println("Radar server on 127.0.0.1:$port · bot @$botName · ${users.all().size} users · beta=$beta · play=${verifier != null}")
    runner.loop()
}
