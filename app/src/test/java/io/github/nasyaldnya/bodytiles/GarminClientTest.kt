package io.github.nasyaldnya.bodytiles

import io.github.nasyaldnya.bodytiles.data.Credentials
import io.github.nasyaldnya.bodytiles.data.GarminClient
import io.github.nasyaldnya.bodytiles.data.GarminException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GarminClientTest {
    private val server = MockWebServer()
    private val now = 1_800_000_000_000L
    private val hour = 3_600_000L
    private val fresh = jwt(now + 24 * hour)

    @Before fun start() = server.start()
    @After fun stop() = server.close()

    private fun client(store: MemoryStore) = GarminClient(store, OkHttpClient(), server.url("/").toString().trimEnd('/'), now = { now })
    private fun store(token: String? = fresh, expires: Long = now + 24 * hour) = MemoryStore(Credentials("secret-key", "s1", token, expires))
    private fun reply(code: Int, body: String = "", vararg headers: Pair<String, String>) =
        server.enqueue(MockResponse.Builder().code(code).body(body).apply { headers.forEach { addHeader(it.first, it.second) } }.build())
    private inline fun <reified T : Throwable> fails(noinline block: suspend () -> Unit): T = assertThrows(T::class.java) { runBlocking { block() } }

    @Test fun `a valid token is reused without an exchange`() = runBlocking {
        reply(200, """{"a":1}""")
        client(store()).get("/x")
        val request = server.takeRequest()
        assertEquals("Bearer $fresh", request.headers["Authorization"])
        assertEquals(1, server.requestCount)
    }

    @Test fun `an expiring token is exchanged first and stored`() = runBlocking {
        val store = store(expires = now + hour / 2)
        reply(200, fresh)
        reply(200, "{}")
        client(store).get("/x")
        val exchange = server.takeRequest()
        assertEquals("POST", exchange.method)
        assertEquals("ApiKey secret-key", exchange.headers["Authorization"])
        assertEquals(fresh, store.read()!!.token)
        assertEquals(now + 24 * hour, store.read()!!.tokenExpiresAt)
    }

    @Test fun `parallel requests share one exchange`() = runBlocking {
        val client = client(store(token = null))
        reply(200, fresh)
        repeat(5) { reply(200, "{}") }
        List(5) { async { client.get("/$it") } }.awaitAll()
        assertEquals(6, server.requestCount)
    }

    @Test fun `one 401 renews the token and retries once`() = runBlocking {
        reply(401)
        reply(200, jwt(now + 24 * hour, "b"))
        reply(200, """{"ok":true}""")
        assertEquals(json("""{"ok":true}"""), client(store()).get("/x"))
    }

    @Test fun `a second 401 stops instead of looping`() {
        reply(401); reply(200, jwt(now + 24 * hour, "b")); reply(401)
        // The key itself still works, so the user is not asked to replace it.
        fails<GarminException.Server> { client(store()).get("/x") }
        assertEquals(3, server.requestCount)
    }

    @Test fun `a rejected key is reported and never stored`() {
        val store = MemoryStore()
        reply(401)
        fails<GarminException.KeyRejected> { client(store).exchange("typo") }
        assertNull(store.read())
    }

    @Test fun `rate limits carry the time to wait until`() {
        reply(429, "", "Retry-After" to "120")
        assertEquals(now + 120_000, fails<GarminException.RateLimited> { client(store()).get("/x") }.retryAt)
        reply(429, "", "Retry-After" to "Fri, 15 Jan 2027 08:00:00 GMT")
        assertEquals(1_800_000_000_000L, fails<GarminException.RateLimited> { client(store()).get("/x") }.retryAt)
        reply(429)
        assertNull(fails<GarminException.RateLimited> { client(store()).get("/x") }.retryAt)
    }

    @Test fun `no content and missing resources mean no reading`() = runBlocking {
        reply(204); reply(404); reply(200, ""); reply(200, "null")
        repeat(4) { assertNull(client(store()).get("/x")) }
    }

    @Test fun `server errors and broken bodies are not readings`() {
        reply(500); reply(200, "<html>")
        repeat(2) { fails<GarminException.Server> { client(store()).get("/x") } }
    }

    @Test fun `no server means offline`() {
        val client = client(store())
        server.close()
        fails<GarminException.Offline> { client.get("/x") }
    }

    @Test fun `credentials never print`() {
        val text = store().read().toString()
        assertFalse("secret-key" in text)
        assertFalse(fresh in text)
        reply(500, "secret-key")
        val error = fails<GarminException.Server> { client(store()).get("/x") }
        assertTrue("secret-key" !in error.stackTraceToString() && fresh !in error.stackTraceToString())
    }

    @Test fun `a key with hidden characters is refused before any request`() {
        for (key in listOf("abc\u200Fdef", "", "ab\ncd", "مفتاح")) fails<GarminException.KeyRejected> { client(store()).exchange(key) }
        assertEquals(0, server.requestCount)
    }

    @Test fun `an empty or broken token is not a connection`() {
        reply(200, ""); reply(200, "<html>\n</html>")
        repeat(2) { fails<GarminException.Server> { client(store()).exchange("secret-key") } }
    }

    @Test fun `an exchange that finishes after a switch never restores the old key`() {
        val store = MemoryStore(Credentials("new", "s2"))
        assertFalse(store.update(Credentials("old", "s1", "t")))
        assertEquals("new", store.read()!!.apiKey)
    }
}
