package io.github.nasyaldnya.gwidgets.data

import io.github.nasyaldnya.gwidgets.metrics.Reading
import io.github.nasyaldnya.gwidgets.metrics.Source
import io.github.nasyaldnya.gwidgets.metrics.Workout
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Builds request paths and turns replies into readings. Unknown or missing fields become null. */
class GarminParser(private val zone: () -> ZoneId = ZoneId::systemDefault) {

    fun path(source: Source, day: LocalDate): String = when (source) {
        Source.SUMMARY -> "/usersummary-service/usersummary/daily?calendarDate=$day"
        Source.SLEEP -> "/sleep-service/sleep/dailySleep?date=$day"
        Source.HRV -> "/hrv-service/hrv/$day"
        Source.ACTIVITY -> "/activitylist-service/activities/search/activities?start=0&limit=20"
        Source.ENERGY_DAY -> "/wellness-service/wellness/bodyBattery/reports/daily?startDate=$day&endDate=$day"
        Source.HEART_DAY -> "/wellness-service/wellness/dailyHeartRate?date=$day"
        Source.DAYS_HISTORY -> "/usersummary-service/v2/dailysummaries?startDate=${day.minusDays(HISTORY - 1L)}&endDate=$day"
        Source.SLEEP_HISTORY -> "/sleep-service/sleep/dailySleepSummariesByDate?startDate=${day.minusDays(HISTORY - 1L)}&endDate=$day"
        Source.HRV_HISTORY -> "/hrv-service/hrv/daily/${day.minusDays(HISTORY - 1L)}/$day"
        Source.VO2_MAX -> "/metrics-service/metrics/maxmet/daily/${day.minusDays(89)}/$day"
        Source.FITNESS_AGE -> "/fitnessage-service/fitnessage/v2/$day"
        Source.WEIGHT -> "/weight-service/weight/range/${day.minusDays(89)}/$day"
    }

    /** Last time the watch reported to Garmin, taken from the daily summary. */
    fun syncTime(summary: JsonElement?): Long? = (summary as? JsonObject)?.text("lastSyncTimestampGMT")?.let(::utcMillis)

    fun parse(source: Source, json: JsonElement?, day: LocalDate, syncedAt: Long?, fetchedAt: Long): Map<String, Reading> {
        if (json == null) return emptyMap()
        val readings = when (source) {
            Source.SUMMARY -> summary(json as? JsonObject, day)
            Source.SLEEP -> sleep(json as? JsonObject, day)
            Source.HRV -> hrv(json as? JsonObject, day)
            Source.ACTIVITY -> workouts((json as? JsonArray).orEmpty())
            Source.ENERGY_DAY -> energyDay((json as? JsonArray)?.lastOrNull() as? JsonObject, day)
            Source.HEART_DAY -> heartDay(json as? JsonObject, day)
            Source.DAYS_HISTORY -> daysHistory(json as? JsonObject, day)
            Source.SLEEP_HISTORY -> sleepHistory((json as? JsonArray).orEmpty(), day)
            Source.HRV_HISTORY -> hrvHistory(json as? JsonObject, day)
            Source.VO2_MAX -> vo2Max((json as? JsonArray).orEmpty())
            // The spec shows a list, live accounts have returned a single object.
            Source.FITNESS_AGE -> fitnessAge(json as? JsonObject ?: (json as? JsonArray)?.firstOrNull() as? JsonObject, day)
            Source.WEIGHT -> weight(json as? JsonObject)
        }
        return readings.filterValues { !it.isEmpty }.mapValues { it.value.copy(syncedAt = syncedAt, fetchedAt = fetchedAt) }
    }

    private fun summary(o: JsonObject?, day: LocalDate): Map<String, Reading> {
        o ?: return emptyMap()
        val date = o.text("calendarDate") ?: day.toString()
        fun plain(key: String, goal: String? = null) =
            Reading(value = o.number(key), goal = goal?.let { o.number(it) }?.takeIf { it > 0 }, day = date)
        return mapOf(
            "bodyBattery.latest" to plain("bodyBatteryMostRecentValue").copy(
                low = o.number("bodyBatteryLowestValue"),
                high = o.number("bodyBatteryHighestValue"),
            ),
            "steps.today" to plain("totalSteps", "dailyStepGoal"),
            "heart.resting" to o.number("lastSevenDaysAvgRestingHeartRate").let { usual -> plain("restingHeartRate").copy(low = usual, high = usual) },
            // Garmin reports -1 or -2 when stress could not be measured.
            "stress.average" to plain("averageStressLevel").let { r -> r.copy(value = r.value?.takeIf { it >= 0 }) },
            "calories.active" to plain("activeKilocalories"),
            "distance.today" to plain("totalDistanceMeters"),
            "floors.today" to plain("floorsAscended", "userFloorsAscendedGoal"),
            "hydration.today" to plain("hydrationValueInML", "hydrationGoalInML"),
            "intensity.today" to Reading(
                // Garmin counts each vigorous minute twice.
                value = o.number("moderateIntensityMinutes")?.plus(2 * (o.number("vigorousIntensityMinutes") ?: 0.0)),
                day = date,
            ),
            "breathing.average" to plain("avgWakingRespirationValue"),
            "oxygen.average" to plain("averageSpo2"),
        )
    }

    private fun sleep(root: JsonObject?, day: LocalDate): Map<String, Reading> {
        val o = root?.get("dailySleepDTO") as? JsonObject ?: root ?: return emptyMap()
        val total = o.number("sleepTimeSeconds")?.takeIf { it > 0 } ?: return emptyMap()
        val date = o.text("calendarDate") ?: day.toString()
        val stages = listOf("deepSleepSeconds", "lightSleepSeconds", "remSleepSeconds", "awakeSleepSeconds").map { o.number(it) }
        val score = (o["sleepScores"] as? JsonObject)?.get("overall") as? JsonObject
        val need = (o["sleepNeed"] as? JsonObject)?.let { it.number("actual") ?: it.number("baseline") }
        return mapOf(
            "sleep.score" to Reading(value = score?.number("value"), status = score?.text("qualifierKey"), day = date),
            // Sleep need arrives in minutes.
            "sleep.duration" to Reading(value = total, goal = need?.takeIf { it > 0 }?.times(60), day = date),
            "sleep.stages" to Reading(
                value = total,
                segments = if (stages.take(2).any { it == null }) emptyList() else stages.map { it ?: 0.0 },
                day = date,
            ),
        )
    }

    private fun hrv(root: JsonObject?, day: LocalDate): Map<String, Reading> {
        val o = root?.get("hrvSummary") as? JsonObject ?: return emptyMap()
        val base = o["baseline"] as? JsonObject
        val reading = Reading(
            low = base?.number("balancedLow"),
            high = base?.number("balancedUpper"),
            status = o.text("status"),
            day = o.text("calendarDate") ?: day.toString(),
        )
        return mapOf(
            "hrv.night" to reading.copy(value = o.number("lastNightAvg")),
            "hrv.week" to reading.copy(value = o.number("weeklyAvg")),
        )
    }

    private fun workouts(rows: List<JsonElement>): Map<String, Reading> {
        val list = rows.mapNotNull { it as? JsonObject }.map { o ->
            Workout(
                id = o.number("activityId")?.toLong() ?: 0,
                type = (o["activityType"] as? JsonObject)?.text("typeKey"),
                name = o.text("activityName"),
                start = o.text("startTimeLocal")?.replace(' ', 'T'),
                distance = o.number("distance")?.takeIf { it > 0 },
                duration = o.number("duration"),
                heart = o.number("averageHR"),
                maxHeart = o.number("maxHR"),
                calories = o.number("calories"),
                climb = o.number("elevationGain"),
                load = o.number("activityTrainingLoad"),
                zones = (1..5).map { o.number("hrTimeInZone_$it") ?: 0.0 }.takeIf { z -> z.any { it > 0 } }.orEmpty(),
            )
        }.sortedByDescending { it.start.orEmpty() }
        val latest = list.firstOrNull() ?: return emptyMap()
        val base = Reading(status = latest.type, label = latest.name, day = latest.start?.take(10))
        return mapOf(
            "workout.latest" to base.copy(value = latest.duration, workouts = list),
            "workout.distance" to base.copy(value = latest.distance),
            "workout.duration" to base.copy(value = latest.duration),
            "workout.heart" to base.copy(value = latest.heart),
        )
    }

    private fun energyDay(o: JsonObject?, day: LocalDate): Map<String, Reading> {
        o ?: return emptyMap()
        val columns = (o["bodyBatteryValueDescriptorDTOList"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .associate { it.text("bodyBatteryValueDescriptorKey") to it.number("bodyBatteryValueDescriptorIndex")?.toInt() }
        return daySeries("bodyBattery.day", o["bodyBatteryValuesArray"], columns["timestamp"] ?: 0, columns["bodyBatteryLevel"] ?: 1, day)
    }

    private fun heartDay(o: JsonObject?, day: LocalDate): Map<String, Reading> {
        o ?: return emptyMap()
        val columns = (o["heartRateValueDescriptors"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .associate { it.text("key") to it.number("index")?.toInt() }
        return daySeries("heart.day", o["heartRateValues"], columns["timestamp"] ?: 0, columns["heartrate"] ?: 1, day)
    }

    /** Averages samples into fixed slots of the local day. Slots without samples stay gaps. */
    private fun daySeries(id: String, rows: JsonElement?, timeAt: Int, valueAt: Int, day: LocalDate): Map<String, Reading> {
        val start = day.atStartOfDay(zone()).toInstant().toEpochMilli()
        val length = day.plusDays(1).atStartOfDay(zone()).toInstant().toEpochMilli() - start
        val sums = DoubleArray(DAY_SLOTS)
        val counts = IntArray(DAY_SLOTS)
        var latestTime = Long.MIN_VALUE
        var latest: Double? = null
        for (row in (rows as? JsonArray).orEmpty()) {
            val cells = row as? JsonArray ?: continue
            val time = (cells.getOrNull(timeAt) as? JsonPrimitive)?.let { p -> p.doubleOrNull?.toLong() ?: p.contentOrNull?.let(::utcMillis) } ?: continue
            val value = (cells.getOrNull(valueAt) as? JsonPrimitive)?.doubleOrNull?.takeIf { it > 0 } ?: continue
            val slot = ((time - start) * DAY_SLOTS / length).toInt()
            if (time < start || slot !in 0 until DAY_SLOTS) continue
            sums[slot] += value
            counts[slot]++
            if (time >= latestTime) {
                latestTime = time
                latest = value
            }
        }
        val series = List(DAY_SLOTS) { if (counts[it] == 0) null else sums[it] / counts[it] }
        val known = series.filterNotNull()
        return mapOf(id to Reading(value = latest, low = known.minOrNull(), high = known.maxOrNull(), series = series, day = day.toString()))
    }

    private fun daysHistory(o: JsonObject?, day: LocalDate): Map<String, Reading> {
        val byDate = (o?.get("data") as? JsonArray).orEmpty().byDate()
        fun trend(group: String, key: String, child: String? = null, goalKey: String? = null): Reading {
            fun at(date: String, name: String) = ((byDate[date]?.get(group) as? JsonObject)
                ?.let { if (child == null) it else it[child] as? JsonObject })?.number(name)
            val days = dates(day)
            return trend(days.map { at(it, key)?.takeIf { v -> v >= 0 } }, day)
                .copy(goal = goalKey?.let { g -> days.mapNotNull { at(it, g) }.lastOrNull { it > 0 } })
        }
        return mapOf(
            "steps.days" to trend("movement", "value", child = "steps", goalKey = "goal"),
            "calories.days" to trend("calories", "burnedActive"),
            "resting.days" to trend("heartRate", "restingValue"),
            "stress.days" to trend("stress", "avgLevel"),
            "bodyBattery.days" to trend("bodyBattery", "maxValue"),
        )
    }

    private fun sleepHistory(rows: List<JsonElement>, day: LocalDate): Map<String, Reading> {
        val byDate = rows.byDate()
        return mapOf(
            "sleep.days" to trend(dates(day).map { byDate[it]?.number("sleepTimeSeconds")?.takeIf { v -> v > 0 } }, day),
            "sleepScore.days" to trend(
                dates(day).map { ((byDate[it]?.get("sleepScores") as? JsonObject)?.get("overall") as? JsonObject)?.number("value") },
                day,
            ),
        )
    }

    private fun hrvHistory(o: JsonObject?, day: LocalDate): Map<String, Reading> {
        val byDate = (o?.get("hrvSummaries") as? JsonArray).orEmpty().byDate()
        val latest = dates(day).mapNotNull { byDate[it] }.lastOrNull()
        val base = latest?.get("baseline") as? JsonObject
        return mapOf(
            "hrv.days" to trend(dates(day).map { byDate[it]?.number("lastNightAvg") }, day).copy(
                low = base?.number("balancedLow"),
                high = base?.number("balancedUpper"),
                status = latest?.text("status"),
            ),
        )
    }

    private fun vo2Max(rows: List<JsonElement>): Map<String, Reading> {
        val points = rows.mapNotNull { row ->
            val o = row as? JsonObject ?: return@mapNotNull null
            val best = listOf("generic", "cycling", "rowing").firstNotNullOfOrNull { o[it] as? JsonObject } ?: return@mapNotNull null
            val value = best.number("vo2MaxPreciseValue") ?: best.number("vo2MaxValue") ?: return@mapNotNull null
            best.text("calendarDate").orEmpty() to value
        }.sortedBy { it.first }
        val last = points.lastOrNull() ?: return emptyMap()
        return mapOf("vo2max.latest" to Reading(value = last.second, series = points.takeLast(HISTORY).map { it.second }, day = last.first.ifEmpty { null }))
    }

    private fun fitnessAge(o: JsonObject?, day: LocalDate): Map<String, Reading> = mapOf(
        "fitnessAge.latest" to Reading(
            value = o?.number("fitnessAge"),
            goal = o?.number("achievableFitnessAge"),
            high = o?.number("chronologicalAge"),
            day = o?.text("lastUpdated")?.take(10) ?: day.toString(),
        ),
    )

    private fun weight(o: JsonObject?): Map<String, Reading> {
        val points = (o?.get("dailyWeightSummaries") as? JsonArray).orEmpty().mapNotNull { row ->
            val r = row as? JsonObject ?: return@mapNotNull null
            val raw = (r["latestWeight"] as? JsonObject)?.number("weight") ?: return@mapNotNull null
            // Documented as kilograms, delivered as grams on tested accounts. Nobody weighs over 1000 kg.
            r.text("summaryDate").orEmpty() to if (raw > 1000) raw / 1000 else raw
        }.sortedBy { it.first }
        val last = points.lastOrNull() ?: return emptyMap()
        return mapOf("weight.latest" to Reading(value = last.second, series = points.takeLast(HISTORY).map { it.second }, day = last.first.ifEmpty { null }))
    }

    /** The value is the average of known days, so a missing day never drags it down. */
    private fun trend(series: List<Double?>, day: LocalDate): Reading {
        val known = series.filterNotNull()
        return Reading(value = if (known.isEmpty()) null else known.average(), series = series, day = day.toString())
    }

    private fun List<JsonElement>.byDate() = mapNotNull { it as? JsonObject }.associateBy { it.text("calendarDate") }

    private fun dates(end: LocalDate) = (HISTORY - 1 downTo 0).map { end.minusDays(it.toLong()).toString() }

    private fun JsonObject.number(key: String): Double? = (get(key) as? JsonPrimitive)?.doubleOrNull
    private fun JsonObject.text(key: String): String? =
        (get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }

    /** Garmin omits the zone on GMT timestamps, so a bare local form is read as UTC. */
    private fun utcMillis(text: String): Long? =
        runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()
            ?: runCatching { LocalDateTime.parse(text.replace(' ', 'T')).toInstant(ZoneOffset.UTC).toEpochMilli() }.getOrNull()

    private companion object {
        const val DAY_SLOTS = 96
        const val HISTORY = 28
    }
}
