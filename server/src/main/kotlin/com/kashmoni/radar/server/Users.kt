package com.kashmoni.radar.server

import com.kashmoni.radar.core.alert.RadarJson
import kotlinx.serialization.Serializable
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

/** One app install that registered with the server. Its alerts live in its own folder. */
@Serializable
data class User(
    val id: String,
    /** SHA-256 of the bearer token; the token itself is only ever on the phone. */
    val tokenHash: String,
    /** Code in the Telegram deep link (t.me/<bot>?start=<code>) that connects a chat to this user. */
    val linkCode: String,
    val telegramChatId: Long? = null,
    val pro: Boolean = false,
    /** Google Play purchase token of the Pro subscription (verified when the server has Play access). */
    val purchaseToken: String = "",
    /** When the subscription runs out (epoch seconds), when known from Play. 0 = unknown. */
    val proUntil: Long = 0,
    val createdAt: Long = 0,
    val lastSeen: Long = 0,
    /** Server alerts on/off (the user can pause them from the app or with /pause in Telegram). */
    val active: Boolean = true,
)

class Users(private val root: File) {
    private val byId = ConcurrentHashMap<String, User>()
    private val rng = SecureRandom()

    init {
        root.mkdirs()
        root.listFiles()?.forEach { dir ->
            val f = File(dir, "user.json")
            if (f.exists()) runCatching { RadarJson.decodeFromString(User.serializer(), f.readText()) }
                .getOrNull()?.let { byId[it.id] = it }
        }
    }

    fun all(): List<User> = byId.values.toList()
    fun get(id: String): User? = byId[id]
    fun dir(id: String): File = File(root, id).apply { mkdirs() }

    fun byToken(token: String): User? {
        val h = sha(token)
        return byId.values.firstOrNull { it.tokenHash == h }
    }

    fun byLinkCode(code: String): User? = byId.values.firstOrNull { it.linkCode == code }

    /** A new user; returns it with the plain token (shown to the app once). */
    fun create(now: Long): Pair<User, String> {
        val token = random(32)
        val u = User(id = random(9), tokenHash = sha(token), linkCode = random(12), createdAt = now, lastSeen = now)
        save(u)
        return u to token
    }

    @Synchronized
    fun save(u: User) {
        byId[u.id] = u
        val f = File(dir(u.id), "user.json")
        val tmp = File(f.path + ".tmp")
        tmp.writeText(RadarJson.encodeToString(User.serializer(), u))
        if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
    }

    fun update(id: String, change: (User) -> User): User? {
        val u = byId[id] ?: return null
        val n = change(u)
        save(n)
        return n
    }

    private fun random(bytes: Int): String {
        val b = ByteArray(bytes)
        rng.nextBytes(b)
        return b.joinToString("") { "%02x".format(it) }
    }

    companion object {
        fun sha(s: String): String =
            MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
    }
}
