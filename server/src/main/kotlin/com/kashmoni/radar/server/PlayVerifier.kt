package com.kashmoni.radar.server

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.PKCS8EncodedKeySpec
import java.time.Instant
import java.util.Base64

/**
 * Checks a Pro subscription with Google Play (Android Publisher API, subscriptionsv2) using a
 * service-account key. Only used when RADAR_PLAY_SA points at that key file; without it the server
 * trusts the app (fine for the beta, before the app is on Play).
 */
class PlayVerifier(saFile: File, private val packageName: String) {
    data class Result(val entitled: Boolean, val untilSec: Long, val state: String)

    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient()
    private val email: String
    private val keyPem: String
    private val tokenUri: String
    private var access: String? = null
    private var accessUntil = 0L

    init {
        val o = json.parseToJsonElement(saFile.readText()).jsonObject
        email = o["client_email"]!!.jsonPrimitive.content
        keyPem = o["private_key"]!!.jsonPrimitive.content
        tokenUri = o["token_uri"]?.jsonPrimitive?.content ?: "https://oauth2.googleapis.com/token"
    }

    @Synchronized
    private fun accessToken(): String {
        val now = Instant.now().epochSecond
        access?.let { if (now < accessUntil - 60) return it }
        val enc = Base64.getUrlEncoder().withoutPadding()
        val header = enc.encodeToString("""{"alg":"RS256","typ":"JWT"}""".toByteArray())
        val claims = enc.encodeToString(
            """{"iss":"$email","scope":"https://www.googleapis.com/auth/androidpublisher","aud":"$tokenUri","iat":$now,"exp":${now + 3600}}""".toByteArray(),
        )
        val der = Base64.getDecoder().decode(
            keyPem.replace("-----BEGIN PRIVATE KEY-----", "").replace("-----END PRIVATE KEY-----", "").replace("\\s".toRegex(), ""),
        )
        val sig = Signature.getInstance("SHA256withRSA").apply {
            initSign(KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(der)))
            update("$header.$claims".toByteArray())
        }.sign()
        val jwt = "$header.$claims.${enc.encodeToString(sig)}"
        val body = FormBody.Builder()
            .add("grant_type", "urn:ietf:params:oauth:grant-type:jwt-bearer")
            .add("assertion", jwt)
            .build()
        val text = http.newCall(Request.Builder().url(tokenUri).post(body).build()).execute().use { it.body?.string().orEmpty() }
        val o = json.parseToJsonElement(text).jsonObject
        access = o["access_token"]?.jsonPrimitive?.content ?: error("no access token: ${text.take(200)}")
        accessUntil = now + (o["expires_in"]?.jsonPrimitive?.content?.toLongOrNull() ?: 3600)
        return access!!
    }

    fun verify(purchaseToken: String): Result {
        val url = "https://androidpublisher.googleapis.com/androidpublisher/v3/applications/$packageName" +
            "/purchases/subscriptionsv2/tokens/$purchaseToken"
        val text = http.newCall(Request.Builder().url(url).header("Authorization", "Bearer ${accessToken()}").build())
            .execute().use { r ->
                if (!r.isSuccessful) return Result(false, 0, "HTTP ${r.code}")
                r.body?.string().orEmpty()
            }
        val o = json.parseToJsonElement(text).jsonObject
        val state = o["subscriptionState"]?.jsonPrimitive?.content ?: "UNKNOWN"
        val until = o["lineItems"]?.jsonArray?.mapNotNull { li ->
            li.jsonObject["expiryTime"]?.jsonPrimitive?.content?.let { runCatching { Instant.parse(it).epochSecond }.getOrNull() }
        }?.maxOrNull() ?: 0L
        val now = Instant.now().epochSecond
        val entitled = until > now && state in setOf(
            "SUBSCRIPTION_STATE_ACTIVE", "SUBSCRIPTION_STATE_IN_GRACE_PERIOD", "SUBSCRIPTION_STATE_CANCELED",
        )
        return Result(entitled, until, state)
    }
}
