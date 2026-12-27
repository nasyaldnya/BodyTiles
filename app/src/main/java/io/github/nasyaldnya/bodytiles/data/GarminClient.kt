package io.github.nasyaldnya.bodytiles.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Base64

/** Failures the app reacts to differently. Messages never contain keys, tokens or bodies. */
sealed class GarminException(message: String) : Exception(message) {
    class NotConnected : GarminException("Not connected")
    class KeyRejected : GarminException("Garmin rejected the key")
    class RateLimited(val retryAt: Long?) : GarminException("Rate limited")
    class Offline : GarminException("Network unavailable")
    class Server(val code: Int) : GarminException("HTTP $code")
}

/** Reads Garmin's Personal API directly from the phone. Everything except the token call is a GET. */
class GarminClient(
    private val credentials: CredentialStore,
    private val http: OkHttpClient,
    private val baseUrl: String = "https://personal.connectapi.garmin.com",
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val tokenLock = Mutex()

    /** Returns parsed JSON, or null when Garmin has nothing for the request. */
    suspend fun get(path: String): JsonElement? = withContext(Dispatchers.IO) {
        val first = token(rejected = null)
        when (val reply = send(path, first)) {
            is Reply.Ok -> reply.body
            Reply.Unauthorized -> when (val retry = send(path, token(rejected = first))) {
                is Reply.Ok -> retry.body
                // The key has just produced a token, so this one service is refusing, not the key.
                Reply.Unauthorized -> throw GarminException.Server(401)
            }
        }
    }

    /** The original file of a workout, exactly as the watch recorded it. Null when Garmin has none. */
    suspend fun file(path: String): ByteArray? = withContext(Dispatchers.IO) {
        fun load(token: String): Pair<Int, ByteArray> = try {
            http.newCall(Request.Builder().url(baseUrl + path).header("Authorization", "Bearer $token").build()).execute().use { reply ->
                if (reply.code == 429) throw GarminException.RateLimited(reply.header("Retry-After")?.let(::retryAt))
                val source = reply.body.source()
                // A long ride with maps is a few megabytes. Anything far larger is not a workout.
                if (source.request(MAX_FILE + 1)) throw GarminException.Server(reply.code)
                reply.code to source.readByteArray()
            }
        } catch (_: IOException) {
            throw GarminException.Offline()
        }
        val first = token(rejected = null)
        val (code, bytes) = load(first).let { if (it.first == 401) load(token(rejected = first)) else it }
        when {
            code == 204 || code == 404 -> null
            code !in 200..299 -> throw GarminException.Server(code)
            else -> bytes.takeIf { it.isNotEmpty() }
        }
    }

    /** Exchanges a key without storing it, so a typo never replaces a working connection. */
    suspend fun exchange(apiKey: String): Pair<String, Long> = withContext(Dispatchers.IO) {
        // Pasted text can hide direction marks, which are illegal in a header.
        if (!isSafe(apiKey)) throw GarminException.KeyRejected()
        val request = Request.Builder().url(baseUrl + TOKEN_PATH)
            .header("Authorization", "ApiKey $apiKey")
            .post(ByteArray(0).toRequestBody())
            .build()
        execute(request) { code, body, retryAt ->
            when {
                code == 400 || code == 401 || code == 403 -> throw GarminException.KeyRejected()
                code == 429 -> throw GarminException.RateLimited(retryAt)
                code !in 200..299 -> throw GarminException.Server(code)
                else -> {
                    val token = body.trim().trim('"')
                    if (!isSafe(token)) throw GarminException.Server(code)
                    token to expiry(token)
                }
            }
        }
    }

    /** Concurrent callers share one exchange. [rejected] is the token that just got a 401. */
    private suspend fun token(rejected: String?): String = tokenLock.withLock {
        val saved = credentials.read() ?: throw GarminException.NotConnected()
        val current = saved.token
        if (current != null && current != rejected && saved.tokenExpiresAt - now() > REFRESH_WINDOW) return current
        val (token, expiresAt) = exchange(saved.apiKey)
        // The user may have disconnected or switched accounts during the exchange.
        if (!credentials.update(saved.copy(token = token, tokenExpiresAt = expiresAt))) throw GarminException.NotConnected()
        token
    }

    private sealed interface Reply {
        data class Ok(val body: JsonElement?) : Reply
        data object Unauthorized : Reply
    }

    private fun send(path: String, token: String): Reply {
        val request = Request.Builder().url(baseUrl + path)
            .header("Authorization", "Bearer $token")
            .header("Accept", "application/json")
            .build()
        return execute(request) { code, body, retryAt ->
            when {
                code == 401 -> Reply.Unauthorized
                code == 429 -> throw GarminException.RateLimited(retryAt)
                code == 204 || code == 404 || (code in 200..299 && body.isBlank()) -> Reply.Ok(null)
                code in 200..299 -> Reply.Ok(
                    try {
                        // The parser reads bare words as text, so an HTML error page would pass without this check.
                        when (val json = Json.parseToJsonElement(body)) {
                            is JsonNull -> null
                            is JsonPrimitive -> throw GarminException.Server(code)
                            else -> json
                        }
                    } catch (_: IllegalArgumentException) {
                        throw GarminException.Server(code)
                    },
                )
                else -> throw GarminException.Server(code)
            }
        }
    }

    private inline fun <T> execute(request: Request, handle: (Int, String, Long?) -> T): T {
        val (code, body, retry) = try {
            http.newCall(request).execute().use { Triple(it.code, it.body.string(), it.header("Retry-After")) }
        } catch (_: IOException) {
            throw GarminException.Offline()
        }
        return handle(code, body, retry?.let(::retryAt))
    }

    private fun retryAt(header: String): Long? = header.trim().toLongOrNull()?.let { now() + it.coerceIn(0, 86_400) * 1000 }
        ?: runCatching { ZonedDateTime.parse(header, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }.getOrNull()

    /** Reads the JWT expiry. An unreadable token is assumed to last one hour past the refresh window. */
    private fun expiry(token: String): Long = runCatching {
        val payload = String(Base64.getUrlDecoder().decode(token.split('.')[1]))
        Instant.ofEpochSecond(Json.parseToJsonElement(payload).jsonObject.getValue("exp").jsonPrimitive.long).toEpochMilli()
    }.getOrElse { now() + 2 * REFRESH_WINDOW }

    companion object {
        fun isSafe(secret: String) = secret.isNotEmpty() && secret.all { it in '!'..'~' }
        private const val TOKEN_PATH = "/personalapitoken-service/personal-api/personal-api-key/token"
        private const val MAX_FILE = 32L * 1024 * 1024
        private const val REFRESH_WINDOW = 60 * 60 * 1000L
    }
}
