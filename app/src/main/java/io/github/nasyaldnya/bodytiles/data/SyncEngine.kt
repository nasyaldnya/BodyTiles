package io.github.nasyaldnya.bodytiles.data

import io.github.nasyaldnya.bodytiles.metrics.Metrics
import io.github.nasyaldnya.bodytiles.metrics.Reading
import io.github.nasyaldnya.bodytiles.metrics.Source
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.min

/** Decides which requests are worth making. Pure, so every rule can be tested. */
object SyncRules {
    const val RECHECK_UNCHANGED = 3 * 60 * 60 * 1000L
    const val RECHECK_UNKNOWN = 2 * 60 * 60 * 1000L
    /** Fitness age, weight and VO2 max move slowly. */
    const val RECHECK_SLOW = 12 * 60 * 60 * 1000L
    const val MANUAL_GAP = 60 * 1000L

    private val slow = setOf(Source.VO2_MAX, Source.FITNESS_AGE, Source.WEIGHT, Source.WEIGHT_GOAL, Source.SNAPSHOT, Source.HEART_ZONES, Source.PROFILE, Source.CYCLE)

    /** Many accounts and watches lack these, and Garmin may answer with a refusal instead of an empty reply. */
    val optional = setOf(
        Source.HYDRATION_HISTORY, Source.NUTRITION, Source.WEIGHT_GOAL, Source.ACCLIMATION, Source.SNAPSHOT, Source.HEART_ZONES, Source.PROFILE, Source.CYCLE,
    )

    /** The summary is always requested first because it reveals whether the watch has synced. */
    fun isDue(source: Source, row: SourceRow?, watchSync: Long?, today: LocalDate, now: Long, manual: Boolean): Boolean {
        if (manual || row == null || row.failed || row.lastSuccess == 0L || row.day != today.toString()) return true
        val age = now - row.lastSuccess
        // A clock moved backwards must not freeze updates.
        if (age < 0) return true
        if (source in slow) return age >= RECHECK_SLOW
        if (watchSync == null) return age >= RECHECK_UNKNOWN
        return watchSync != row.seenSync || age >= RECHECK_UNCHANGED
    }
}

sealed interface SyncResult {
    data object Done : SyncResult
    data object Skipped : SyncResult
    data class Failed(val error: SyncError) : SyncResult
}

/** Runs one shared round of requests for every widget and dashboard card that needs data. */
class SyncEngine(
    private val dao: AppDao,
    private val settings: Settings,
    private val credentials: CredentialStore,
    private val client: GarminClient,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private val parser = GarminParser(zone)
    private val round = Mutex()
    /** Held while writing, so a disconnect cannot interleave with a late response. */
    private val writes = Mutex()

    suspend fun sync(needed: Set<Source>, manual: Boolean): SyncResult {
        // A second caller waits for the running round and then finds nothing left to do.
        val asked = now()
        return round.withLock {
            val state = settings.now
            if (state.mode != Mode.GARMIN || needed.isEmpty() || state.error == SyncError.KEY_REJECTED) return@withLock SyncResult.Skipped
            if (now() < state.blockedUntil) return@withLock SyncResult.Failed(SyncError.LIMITED)
            // Tapping repeatedly must not repeat every request, but a reading never fetched is still allowed.
            val force = manual && now() - state.lastForced !in 0 until SyncRules.MANUAL_GAP
            val session = credentials.read()?.session
            if (session == null) {
                // The stored key can no longer be decrypted. Say so instead of looking connected forever.
                settings.update { if (it.mode == Mode.GARMIN) it.copy(error = SyncError.KEY_REJECTED) else it }
                return@withLock SyncResult.Failed(SyncError.KEY_REJECTED)
            }
            settings.update { it.copy(lastAttempt = now(), lastForced = if (force) now() else it.lastForced) }
            run(needed, force, session, asked)
        }
    }

    private suspend fun run(needed: Set<Source>, manual: Boolean, session: String, asked: Long): SyncResult {
        val today = Instant.ofEpochMilli(now()).atZone(zone()).toLocalDate()
        val rows = dao.sources().associateBy { it.source }
        var partial: SyncError? = null
        var watchSync: Long? = null
        try {
            val order = listOf(Source.SUMMARY) + (needed - Source.SUMMARY).sortedBy { it.ordinal }
            for (source in order) {
                val row = rows[source.name]
                if (row != null && !row.failed && row.lastSuccess > asked) {
                    // The round we waited for already fetched this.
                    if (source == Source.SUMMARY) watchSync = row.seenSync
                    continue
                }
                if (source != Source.SUMMARY && !SyncRules.isDue(source, row, watchSync, today, now(), manual)) continue
                try {
                    val json = client.get(parser.path(source, today))
                    if (source == Source.SUMMARY) watchSync = parser.syncTime(json)
                    var found = parser.parse(source, json, today, watchSync, now())
                    // Before the watch uploads last night, the most recent night is still yesterday's.
                    if (found.isEmpty() && (source == Source.SLEEP || source == Source.HRV) && (row == null || row.lastSuccess == 0L)) {
                        val previous = today.minusDays(1)
                        found = parser.parse(source, client.get(parser.path(source, previous)), previous, watchSync, now())
                    }
                    save(session, SourceRow(source.name, now(), watchSync, today.toString()), found) ?: return SyncResult.Skipped
                    if (source == Source.PROFILE) found[GarminParser.IMPERIAL]?.value?.let { v -> settings.update { it.copy(garminImperial = v == 1.0) } }
                } catch (e: GarminException.Server) {
                    if (source in SyncRules.optional && e.code in 400..499) {
                        save(session, SourceRow(source.name, now(), watchSync, today.toString()), emptyMap()) ?: return SyncResult.Skipped
                        continue
                    }
                    // One broken endpoint must not hide the others.
                    partial = SyncError.SERVER
                    save(session, (row ?: SourceRow(source.name, 0, null, today.toString())).copy(failed = true), emptyMap()) ?: return SyncResult.Skipped
                }
            }
        } catch (_: GarminException.KeyRejected) {
            return fail(session, SyncError.KEY_REJECTED)
        } catch (e: GarminException.RateLimited) {
            return limit(session, e)
        } catch (_: GarminException.Offline) {
            return fail(session, SyncError.OFFLINE)
        } catch (_: GarminException.NotConnected) {
            return SyncResult.Skipped
        }
        partial?.let { return fail(session, it) }
        if (credentials.read()?.session != session) return SyncResult.Skipped
        settings.update { it.copy(lastSuccess = now(), error = null) }
        return SyncResult.Done
    }

    private fun fail(session: String, error: SyncError): SyncResult {
        if (credentials.read()?.session != session) return SyncResult.Skipped
        settings.update { it.copy(error = error) }
        return SyncResult.Failed(error)
    }

    /** Returns null when the account changed while the request was in flight. */
    private suspend fun save(session: String, row: SourceRow, readings: Map<String, Reading>): Unit? = writes.withLock {
        if (credentials.read()?.session != session) return null
        if (readings.isNotEmpty()) {
            // A reading this reply no longer has (a gym session has no distance) must not outlive its neighbours.
            val gone = Metrics.all.filter { it.source.name == row.source && it.id !in readings }.map { it.id }
            dao.replaceReadings(gone, readings.map { (id, r) -> ReadingRow(id, Json.encodeToString(Reading.serializer(), r)) })
        }
        readings["workout.latest"]?.let { r -> dao.pruneDetails(r.workouts.map { GarminParser.DETAIL + it.id }) }
        dao.saveSource(row)
    }

    /** Fetches one workout's page when it is opened. Stored like a reading, so it opens at once next time. */
    suspend fun workout(id: Long): SyncError? {
        val state = settings.now
        val session = credentials.read()?.session
        if (state.mode != Mode.GARMIN || session == null || state.error == SyncError.KEY_REJECTED) return null
        if (now() < state.blockedUntil) return SyncError.LIMITED
        return try {
            val page = client.get(parser.workoutPath(id))
            val plan = try { client.get(parser.planPath(id)) } catch (_: GarminException.Server) { null }
            val detail = parser.workoutDetail(page, plan, id) ?: return null
            val reading = Reading(value = detail.duration, workouts = listOf(detail), fetchedAt = now())
            writes.withLock {
                if (credentials.read()?.session == session) dao.saveReadings(listOf(ReadingRow(GarminParser.DETAIL + id, Json.encodeToString(Reading.serializer(), reading))))
            }
            null
        } catch (e: GarminException) {
            report(session, e)
        }
    }

    suspend fun file(id: Long): ByteArray? = client.file(parser.filePath(id))

    /** Limits and rejected keys concern every later request, whoever ran into them. */
    private fun report(session: String, e: GarminException): SyncError? = when (e) {
        is GarminException.Offline -> SyncError.OFFLINE
        is GarminException.Server -> SyncError.SERVER
        is GarminException.RateLimited -> { limit(session, e); SyncError.LIMITED }
        is GarminException.KeyRejected -> { fail(session, SyncError.KEY_REJECTED); SyncError.KEY_REJECTED }
        is GarminException.NotConnected -> null
    }

    private fun limit(session: String, e: GarminException.RateLimited): SyncResult {
        // A limit on the previous account says nothing about the current one.
        if (credentials.read()?.session != session) return SyncResult.Skipped
        val fallback = now() + 30 * 60 * 1000L
        settings.update { it.copy(blockedUntil = min(e.retryAt ?: fallback, now() + 24 * 60 * 60 * 1000L)) }
        return fail(session, SyncError.LIMITED)
    }

    /** Turning a sensitive source off also removes what it had stored. */
    suspend fun forget(source: Source) = writes.withLock {
        dao.deleteReadings(Metrics.all.filter { it.source == source }.map { it.id })
        dao.deleteSource(source.name)
    }

    /** Verifies the key first, then swaps accounts so that no old measurement survives. */
    suspend fun connect(apiKey: String, session: String, keyExpiryDay: Long?) {
        val (token, expiresAt) = client.exchange(apiKey)
        writes.withLock {
            credentials.write(Credentials(apiKey, session, token, expiresAt))
            dao.clearMeasurements()
            settings.update { it.copy(mode = Mode.GARMIN, onboarded = true, keyExpiryDay = keyExpiryDay, remindedDay = null, error = null, blockedUntil = 0, lastSuccess = 0, lastAttempt = 0, lastForced = 0, garminImperial = false) }
        }
    }

    suspend fun disconnect(next: Mode) = writes.withLock {
        credentials.clear()
        dao.clearMeasurements()
        settings.update { it.copy(mode = next, keyExpiryDay = null, error = null, blockedUntil = 0, lastSuccess = 0, lastAttempt = 0) }
    }
}
