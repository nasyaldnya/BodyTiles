package io.github.nasyaldnya.bodytiles

import android.app.Application
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import io.github.nasyaldnya.bodytiles.data.AppDatabase
import io.github.nasyaldnya.bodytiles.data.Credentials
import io.github.nasyaldnya.bodytiles.data.GarminClient
import io.github.nasyaldnya.bodytiles.data.GarminException
import io.github.nasyaldnya.bodytiles.data.Mode
import io.github.nasyaldnya.bodytiles.data.Settings
import io.github.nasyaldnya.bodytiles.data.SourceRow
import io.github.nasyaldnya.bodytiles.data.SyncEngine
import io.github.nasyaldnya.bodytiles.data.SyncError
import io.github.nasyaldnya.bodytiles.data.SyncResult
import io.github.nasyaldnya.bodytiles.data.SyncRules
import io.github.nasyaldnya.bodytiles.metrics.Source
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.concurrent.CopyOnWriteArrayList

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class SyncEngineTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    private val settings = Settings(context)
    private var now = LocalDate.of(2026, 7, 10).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
    private val store = MemoryStore(Credentials("k", "s1", "t", now + 30L * 24 * 3_600_000))
    private val server = MockWebServer()
    private val paths = CopyOnWriteArrayList<String>()
    private var watchSync = "2026-07-10T11:00:00.0"
    private var answer: (String) -> MockResponse? = { null }
    private lateinit var engine: SyncEngine
    private val minute = 60_000L

    @Before fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val path = request.url.encodedPath
                paths += path
                return answer(path) ?: ok(when {
                    "usersummary/daily" in path -> """{"totalSteps":100,"calendarDate":"2026-07-10","lastSyncTimestampGMT":"$watchSync"}"""
                    "dailySleep" in path -> """{"dailySleepDTO":{"sleepTimeSeconds":100,"calendarDate":"2026-07-10"}}"""
                    "hrv" in path -> """{"hrvSummary":{"lastNightAvg":58}}"""
                    "token" in path -> jwt(now + 24 * 3_600_000)
                    else -> "{}"
                })
            }
        }
        server.start()
        settings.update { it.copy(mode = Mode.GARMIN, onboarded = true) }
        engine = SyncEngine(db.dao(), settings, store, GarminClient(store, OkHttpClient(), server.url("/").toString().trimEnd('/'), { now }), { ZoneOffset.UTC }, { now })
    }

    @After fun stop() { server.close(); db.close() }

    private fun ok(body: String) = MockResponse.Builder().code(200).body(body).build()
    private fun code(code: Int, retry: String? = null) = MockResponse.Builder().code(code).apply { retry?.let { addHeader("Retry-After", it) } }.build()
    private fun sync(vararg sources: Source, manual: Boolean = false) = runBlocking { engine.sync(sources.toSet(), manual) }
    private fun sleepCalls() = paths.count { "dailySleep" in it }

    @Test fun `only needed sources are requested`() {
        assertEquals(SyncResult.Done, sync(Source.SLEEP))
        assertEquals(2, paths.size)
        assertEquals(setOf("steps.today", "sleep.duration", "sleep.stages"), runBlocking { db.dao().readingList() }.map { it.metricId }.toSet())
    }

    @Test fun `nothing installed means no traffic`() {
        assertEquals(SyncResult.Skipped, sync())
        assertTrue(paths.isEmpty())
    }

    @Test fun `an unchanged watch costs one request`() {
        sync(Source.SLEEP)
        now += 30 * minute
        sync(Source.SLEEP)
        assertEquals(1, sleepCalls())
        watchSync = "2026-07-10T12:20:00.0"
        now += 30 * minute
        sync(Source.SLEEP)
        assertEquals(2, sleepCalls())
    }

    @Test fun `ten widgets refreshing together share one round`() = runBlocking {
        List(10) { async(kotlinx.coroutines.Dispatchers.IO) { engine.sync(setOf(Source.SLEEP), manual = true) } }.awaitAll()
        assertEquals(1, sleepCalls())
    }

    @Test fun `a new source is fetched even right after a refresh`() {
        sync(Source.SLEEP, manual = true)
        now += 5_000
        sync(Source.SLEEP, Source.HRV, manual = true)
        assertEquals(1, sleepCalls())
        assertEquals(1, paths.count { "hrv" in it })
    }

    @Test fun `a rate limit silences everything until it ends`() {
        answer = { code(429, "600") }
        assertEquals(SyncResult.Failed(SyncError.LIMITED), sync(Source.SLEEP))
        val calls = paths.size
        now += 5 * minute
        sync(Source.SLEEP, manual = true)
        assertEquals(calls, paths.size)
        answer = { null }
        now += 6 * minute
        assertEquals(SyncResult.Done, sync(Source.SLEEP))
        assertNull(settings.now.error)
    }

    @Test fun `a rejected key stops until the user acts`() {
        answer = { code(401) }
        assertEquals(SyncResult.Failed(SyncError.KEY_REJECTED), sync(Source.SLEEP))
        val calls = paths.size
        now += 60 * minute
        assertEquals(SyncResult.Skipped, sync(Source.SLEEP, manual = true))
        assertEquals(calls, paths.size)
    }

    @Test fun `one broken endpoint does not hide the others`() {
        answer = { if ("hrv" in it) code(500) else null }
        assertEquals(SyncResult.Failed(SyncError.SERVER), sync(Source.HRV, Source.SLEEP))
        assertTrue(runBlocking { db.dao().readingList() }.any { it.metricId == "sleep.duration" })
        answer = { null }
        now += 30 * minute
        sync(Source.HRV, Source.SLEEP)
        assertEquals(2, paths.count { "hrv" in it })
        assertEquals(1, sleepCalls())
    }

    @Test fun `offline keeps the last readings`() {
        sync(Source.SLEEP)
        server.close()
        now += 30 * minute
        assertEquals(SyncResult.Failed(SyncError.OFFLINE), sync(Source.SLEEP))
        assertTrue(runBlocking { db.dao().readingList() }.isNotEmpty())
    }

    @Test fun `a response arriving after an account switch is dropped`() {
        answer = { if ("dailySleep" in it) { store.write(Credentials("k2", "s2", "t2", now + 9_000_000_000)); null } else null }
        assertEquals(SyncResult.Skipped, sync(Source.SLEEP))
        assertFalse(runBlocking { db.dao().readingList() }.any { it.metricId.startsWith("sleep") })
        assertEquals(0L, settings.now.lastSuccess)
    }

    @Test fun `connecting replaces old readings and a bad key changes nothing`() = runBlocking {
        sync(Source.SLEEP)
        answer = { if ("token" in it) code(401) else null }
        assertThrows(GarminException.KeyRejected::class.java) { runBlocking { engine.connect("bad", "s2", null) } }
        assertEquals("s1", store.read()!!.session)
        assertTrue(db.dao().readingList().isNotEmpty())
        answer = { null }
        engine.connect("good", "s2", 20_000)
        assertEquals("s2", store.read()!!.session)
        assertTrue(db.dao().readingList().isEmpty())
        engine.disconnect(Mode.OFF)
        assertNull(store.read())
    }

    @Test fun `rules cover clocks and days`() {
        val today = LocalDate.of(2026, 7, 10)
        fun due(age: Long, seen: Long? = 1, sync: Long? = 1, day: String = "2026-07-10", source: Source = Source.SLEEP) =
            SyncRules.isDue(source, SourceRow("x", now - age, seen, day), sync, today, now, false)
        assertFalse(due(10 * minute))
        assertTrue(due(10 * minute, sync = 2))
        assertTrue(due(10 * minute, day = "2026-07-09"))
        assertTrue(due(181 * minute))
        assertFalse(due(110 * minute, sync = null))
        assertTrue(due(121 * minute, sync = null))
        assertTrue(due(-10 * minute))
        assertFalse(due(300 * minute, sync = 2, source = Source.WEIGHT))
    }

    @Test fun `unreadable credentials ask for a new key`() {
        store.clear()
        assertEquals(SyncResult.Failed(SyncError.KEY_REJECTED), sync(Source.SLEEP))
        assertEquals(SyncError.KEY_REJECTED, settings.now.error)
    }

    @Test fun `a limit on the old account does not block the new one`() {
        answer = { if ("dailySleep" in it) { store.write(Credentials("k2", "s2", "t2", now + 9_000_000_000)); code(429) } else null }
        assertEquals(SyncResult.Skipped, sync(Source.SLEEP))
        assertEquals(0L, settings.now.blockedUntil)
    }

    @Test fun `a gym session does not inherit the distance of the last run`() {
        fun workout(extra: String) = ok("""[{"activityId":1,"activityType":{"typeKey":"x"},"startTimeLocal":"2026-07-10 08:00:00","duration":60.0$extra}]""")
        answer = { if ("activities" in it) workout(""","distance":5000.0""") else null }
        sync(Source.ACTIVITY)
        fun distance() = runBlocking { db.dao().readingList() }.firstOrNull { it.metricId == "workout.distance" }?.json.orEmpty()
        assertTrue(distance(), "5000" in distance())
        now += 5 * minute
        answer = { if ("activities" in it) workout("") else null }
        sync(Source.ACTIVITY, manual = true)
        assertFalse(distance(), "5000" in distance())
    }

    @Test fun `repeated pulls do not postpone the next full refresh`() {
        sync(Source.SLEEP, manual = true)
        repeat(5) { now += 15_000; sync(Source.SLEEP, manual = true) }
        assertEquals(2, sleepCalls())
    }

    @Test fun `a service the account lacks is not an error and is not asked again at once`() {
        answer = { if ("nutrition" in it) code(403) else null }
        assertEquals(SyncResult.Done, sync(Source.NUTRITION, Source.SLEEP))
        assertNull(settings.now.error)
        sync(Source.NUTRITION, Source.SLEEP)
        assertEquals(1, paths.count { "nutrition" in it })
    }

    @Test fun `a workout page is stored and forgotten with its workout`() {
        answer = { path ->
            when {
                path.endsWith("/workouts") -> code(404)
                "activity-service" in path -> ok("""{"summaryDTO":{"duration":60}}""")
                "activities/search" in path -> ok("""[{"activityId":8,"startTimeLocal":"2026-07-10 06:00:00"}]""")
                else -> null
            }
        }
        assertNull(runBlocking { engine.workout(7) })
        assertTrue(stored("detail.7"))
        sync(Source.ACTIVITY)
        assertFalse(stored("detail.7"))
    }

    @Test fun `a limit met on a workout page stops everything else`() {
        answer = { if ("activity-service" in it) code(429, "600") else null }
        assertEquals(SyncError.LIMITED, runBlocking { engine.workout(7) })
        paths.clear()
        sync(Source.SLEEP, manual = true)
        assertTrue(paths.isEmpty())
    }

    @Test fun `forgetting a source removes its readings`() {
        answer = { if ("menstrual" in it) ok("""{"dayInCycle":3,"periodLength":5}""") else null }
        sync(Source.CYCLE)
        assertTrue(stored("cycle.day"))
        runBlocking { engine.forget(Source.CYCLE) }
        assertFalse(stored("cycle.day"))
    }

    private fun stored(id: String) = runBlocking { db.dao().readingList() }.any { it.metricId == id }
}
