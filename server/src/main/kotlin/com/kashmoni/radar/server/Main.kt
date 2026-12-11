package com.kashmoni.radar.server

import com.kashmoni.radar.data.feed.MarketData
import com.kashmoni.radar.data.feed.NewsFeed
import java.io.File
import kotlin.concurrent.thread

/**
 * Kash Moni Radar server (v2.1). Configured by environment variables (see deploy/radar.env.example):
 *   RADAR_BOT_TOKEN     Telegram bot token from @BotFather (required)
 *   RADAR_BOT_USERNAME  the bot's username, without @ (required)
 *   RADAR_DATA          data folder (default /var/lib/radar)
 *   RADAR_PORT          local port behind Caddy (default 8787)
 *
 * v2.1 — server alerts are free. The Google Play subscription (RADAR_PLAY_SA, RADAR_BETA,
 * RADAR_PRO_USERS) is gone; anyone who links the bot gets server alerts.
 */
fun main() {
    val env = System.getenv()
    val token = env["RADAR_BOT_TOKEN"]?.trim().orEmpty()
    val botName = env["RADAR_BOT_USERNAME"]?.trim()?.removePrefix("@").orEmpty()
    require(token.isNotEmpty() && botName.isNotEmpty()) { "Set RADAR_BOT_TOKEN and RADAR_BOT_USERNAME" }
    val data = File(env["RADAR_DATA"] ?: "/var/lib/radar").apply { mkdirs() }
    val port = env["RADAR_PORT"]?.toIntOrNull() ?: 8787

    val users = Users(File(data, "users"))
    val bot = Bot(token, botName, users)
    val market = MarketData(minCacheSec = 20)
    val news = NewsFeed(File(data, "news.json"))
    val runner = Runner(users, bot, market, news)
    val candles = CandleService.forMarket(market)
    Api(users, runner, bot, candles).start(port)

    thread(name = "telegram", isDaemon = true) { bot.pollForever() }
    println("Radar server on 127.0.0.1:$port · bot @$botName · ${users.all().size} users · server alerts free")
    runner.loop()
}
