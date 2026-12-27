package io.github.nasyaldnya.bodytiles.data

import io.github.nasyaldnya.bodytiles.metrics.Event
import io.github.nasyaldnya.bodytiles.metrics.ExerciseSet
import io.github.nasyaldnya.bodytiles.metrics.Fact
import io.github.nasyaldnya.bodytiles.metrics.Reading
import io.github.nasyaldnya.bodytiles.metrics.Source
import io.github.nasyaldnya.bodytiles.metrics.Split
import io.github.nasyaldnya.bodytiles.metrics.Step
import io.github.nasyaldnya.bodytiles.metrics.Workout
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
        Source.HYDRATION_HISTORY -> "/usersummary-service/stats/hydration/daily/${day.minusDays(HISTORY - 1L)}/$day"
        Source.NUTRITION -> "/nutrition-service/food/logs/$day?includeMedia=false"
        Source.WEIGHT_GOAL -> "/goal-service/goal/user/effective/weightgoal/$day/$day"
        Source.ACCLIMATION -> "/wellness-service/wellness/daily/spo2acclimation/$day"
        Source.SNAPSHOT -> "/wellnessactivity-service/activity/summary/range/${day.minusDays(HISTORY - 1L)}/$day"
        Source.HEART_ZONES -> "/biometric-service/heartRateZones/v2"
        Source.PROFILE -> "/userprofile-service/userprofile/settings"
        Source.CYCLE -> "/periodichealth-service/menstrualcycle/summary/$day"
    }

    fun workoutPath(id: Long) = "/activity-service/activity/$id"
    fun planPath(id: Long) = "/activity-service/activity/$id/workouts"
    fun filePath(id: Long) = "/download-service/files/activity/$id"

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
            Source.HYDRATION_HISTORY -> hydrationHistory((json as? JsonArray).orEmpty(), day)
            Source.NUTRITION -> nutrition(json as? JsonObject, day)
            Source.WEIGHT_GOAL -> weightGoal(json as? JsonObject, day)
            Source.ACCLIMATION -> acclimation(json as? JsonObject, day)
            Source.SNAPSHOT -> snapshot((json as? JsonArray).orEmpty())
            Source.HEART_ZONES -> heartZones((json as? JsonArray).orEmpty())
            Source.PROFILE -> profile(json as? JsonObject)
            Source.CYCLE -> cycle(json as? JsonObject, day)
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
            "oxygen.low" to plain("lowestSpo2"),
            "altitude.average" to plain("averageMonitoringEnvironmentAltitude"),
            "bodyBattery.charged" to plain("bodyBatteryChargedValue"),
            "bodyBattery.drained" to plain("bodyBatteryDrainedValue"),
            "bodyBattery.wake" to plain("bodyBatteryAtWakeTime"),
            "calories.total" to plain("totalKilocalories"),
            "active.time" to Reading(
                value = listOf("activeSeconds", "highlyActiveSeconds").mapNotNull { o.number(it) }.takeIf { it.isNotEmpty() }?.sum(),
                day = date,
            ),
            "sedentary.time" to plain("sedentarySeconds"),
            "heart.max" to plain("maxHeartRate"),
            "heart.min" to plain("minHeartRate"),
            "stress.max" to plain("maxStressLevel").let { r -> r.copy(value = r.value?.takeIf { it >= 0 }) },
            "stress.rest" to plain("restStressDuration"),
        )
    }

    private fun sleep(root: JsonObject?, day: LocalDate): Map<String, Reading> {
        val o = root?.get("dailySleepDTO") as? JsonObject ?: root ?: return emptyMap()
        val date = o.text("calendarDate") ?: day.toString()
        fun plain(key: String) = Reading(value = o.number(key), day = date)
        val nap = mapOf("sleep.nap" to plain("napTimeSeconds").let { r -> r.copy(value = r.value?.takeIf { it > 0 }) })
        // Garmin may record a nap on a day whose night was not measured.
        val total = o.number("sleepTimeSeconds")?.takeIf { it > 0 } ?: return nap
        val stages = listOf("deepSleepSeconds", "lightSleepSeconds", "remSleepSeconds", "awakeSleepSeconds").map { o.number(it) }
        val score = (o["sleepScores"] as? JsonObject)?.get("overall") as? JsonObject
        val need = (o["sleepNeed"] as? JsonObject)?.let { it.number("actual") ?: it.number("baseline") }
        val next = o["nextSleepNeed"] as? JsonObject
        return nap + mapOf(
            "sleep.awakenings" to plain("awakeCount"),
            "sleep.heart" to plain("avgHeartRate"),
            "sleep.stress" to plain("avgSleepStress"),
            "sleep.breathing" to plain("averageRespirationValue").copy(status = o.text("breathingDisruptionSeverity")),
            "sleep.oxygen" to plain("averageSpO2Value").copy(low = o.number("lowestSpO2Value")),
            "sleep.need" to Reading(value = next?.number("actual")?.takeIf { it > 0 }?.times(60), day = date),
            // Minutes since midnight. The range runs from the value to its upper end.
            "sleep.bedtime" to Reading(value = next?.number("recommendedBedtimeStartMins"), high = next?.number("recommendedBedtimeEndMins"), day = date),
            "sleep.score" to Reading(value = score?.number("value"), status = score?.text("qualifierKey"), day = date),
            // Sleep need arrives in minutes.
            "sleep.duration" to Reading(value = total, goal = need?.takeIf { it > 0 }?.times(60), day = date),
            "sleep.stages" to Reading(
                value = total,
                segments = if (stages.any { it == null }) emptyList() else stages.filterNotNull(),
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
            "hrv.peak" to Reading(value = o.number("lastNight5MinHigh"), day = reading.day),
        )
    }

    private fun workouts(rows: List<JsonElement>): Map<String, Reading> {
        val list = rows.mapNotNull { it as? JsonObject }.map { o ->
            workout(o, o).copy(
                id = o.number("activityId")?.toLong() ?: 0,
                type = (o["activityType"] as? JsonObject)?.text("typeKey"),
                record = o.text("isPR") == "true" || o.text("pr") == "true",
                zones = (1..5).map { o.number("hrTimeInZone_$it") ?: 0.0 }.takeIf { z -> z.any { it > 0 } }.orEmpty(),
                sets = (o["summarizedExerciseSets"] as? JsonArray).orEmpty().mapNotNull { exercise(it as? JsonObject) },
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

    /** The list and the activity page share most names; [measures] is where the numbers live. */
    private fun workout(o: JsonObject, measures: JsonObject) = Workout(
        name = o.text("activityName"),
        start = measures.text("startTimeLocal")?.replace(' ', 'T'),
        distance = measures.number("distance")?.takeIf { it > 0 },
        duration = measures.number("duration"),
        heart = measures.number("averageHR"),
        maxHeart = measures.number("maxHR"),
        calories = measures.number("calories"),
        climb = measures.number("elevationGain"),
        load = measures.number("activityTrainingLoad"),
        place = o.text("locationName"),
        effect = measures.text("trainingEffectLabel"),
        facts = Fact.entries.mapNotNull { fact ->
            val value = fact.keys.firstNotNullOfOrNull { measures.number(it) } ?: return@mapNotNull null
            // Zero means "not measured" for all of these except changes, heights and temperatures.
            val real = value != 0.0 || fact == Fact.BATTERY || fact.name.startsWith("TEMPERATURE") || fact == Fact.LOW
            if (real) fact.name to value else null
        }.toMap(),
    )

    private fun exercise(o: JsonObject?): ExerciseSet? {
        val name = o?.text("subCategory") ?: o?.text("category") ?: return null
        return ExerciseSet(
            name, o?.number("sets")?.toInt(), o?.number("reps")?.toInt(),
            maxWeight = o?.number("maxWeight")?.takeIf { it > 0 }?.div(1000), volume = o?.number("volume")?.takeIf { it > 0 }?.div(1000),
        )
    }

    /** The activity page adds details the list leaves out. [plans] is the workout that was followed. */
    fun workoutDetail(json: JsonElement?, plans: JsonElement?, id: Long): Workout? {
        val o = json as? JsonObject ?: return null
        val plan = (plans as? JsonArray)?.firstOrNull() as? JsonObject
        return workout(o, o["summaryDTO"] as? JsonObject ?: JsonObject(emptyMap())).copy(
            id = id,
            type = (o["activityTypeDTO"] as? JsonObject)?.text("typeKey"),
            splits = (o["splitSummaries"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { row ->
                Split(
                    row.text("splitType") ?: return@mapNotNull null, row.number("noOfSplits")?.toInt(), row.number("distance")?.takeIf { it > 0 },
                    row.number("duration")?.takeIf { it > 0 } ?: return@mapNotNull null, row.number("averageSpeed")?.takeIf { it > 0 }, row.number("averageHR"),
                )
            }.take(MAX_ROWS),
            plan = plan?.text("workoutName"),
            steps = (plan?.get("steps") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.map { row ->
                Step(
                    row.text("name") ?: row.text("exerciseName"), row.text("intensity"), row.text("durationType"), row.number("durationValue"),
                    row.text("targetType"), row.number("targetValue"), row.number("targetValueLow"), row.number("targetValueHigh"),
                )
            }.take(MAX_ROWS),
        )
    }

    private fun energyDay(o: JsonObject?, day: LocalDate): Map<String, Reading> {
        o ?: return emptyMap()
        val columns = (o["bodyBatteryValueDescriptorDTOList"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .associate { it.text("bodyBatteryValueDescriptorKey") to it.number("bodyBatteryValueDescriptorIndex")?.toInt() }
        val events = (o["bodyBatteryActivityEvent"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.mapNotNull { row ->
            val impact = row.number("bodyBatteryImpact")?.takeIf { it != 0.0 } ?: return@mapNotNull null
            val start = row.text("eventStartTimeLocal") ?: row.text("eventStartTimeGmt")?.let(::utcMillis)?.let { LocalDateTime.ofInstant(Instant.ofEpochMilli(it), zone()).toString() }
            Event(row.text("eventType") ?: "", row.text("activityName"), impact, start?.replace(' ', 'T'), (row.number("durationInMilliseconds") ?: row.number("durationInMillis"))?.div(1000))
        }
        return daySeries("bodyBattery.day", o["bodyBatteryValuesArray"], columns["timestamp"] ?: 0, columns["bodyBatteryLevel"] ?: 1, day)
            .mapValues { it.value.copy(events = events) }
    }

    private fun heartDay(o: JsonObject?, day: LocalDate): Map<String, Reading> {
        o ?: return emptyMap()
        val columns = (o["heartRateValueDescriptors"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .associate { it.text("key") to it.number("index")?.toInt() }
        return daySeries("heart.day", o["heartRateValues"], columns["timestamp"] ?: 0, columns["heartrate"] ?: 1, day)
    }

    /** Averages samples into fixed slots of the local day. Slots without samples stay gaps. */
    private fun daySeries(id: String, rows: JsonElement?, timeAt: Int, valueAt: Int, day: LocalDate, slots: Int = DAY_SLOTS): Map<String, Reading> {
        val start = day.atStartOfDay(zone()).toInstant().toEpochMilli()
        val length = day.plusDays(1).atStartOfDay(zone()).toInstant().toEpochMilli() - start
        val sums = DoubleArray(slots)
        val counts = IntArray(slots)
        var latestTime = Long.MIN_VALUE
        var latest: Double? = null
        for (row in (rows as? JsonArray).orEmpty()) {
            val cells = row as? JsonArray ?: continue
            val time = (cells.getOrNull(timeAt) as? JsonPrimitive)?.let { p -> p.doubleOrNull?.toLong() ?: p.contentOrNull?.let(::utcMillis) } ?: continue
            val value = (cells.getOrNull(valueAt) as? JsonPrimitive)?.doubleOrNull?.takeIf { it > 0 } ?: continue
            val slot = ((time - start) * slots / length).toInt()
            if (time < start || slot !in 0 until slots) continue
            sums[slot] += value
            counts[slot]++
            if (time >= latestTime) {
                latestTime = time
                latest = value
            }
        }
        val series = List(slots) { if (counts[it] == 0) null else sums[it] / counts[it] }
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
            "oxygen.days" to trend("pulseOx", "avgValue"),
            "breathing.days" to trend("respiration", "avgValue"),
            // A day without a food log is a gap, not a day without eating.
            "food.days" to trend("calories", "consumedValue").let { r -> trend(r.series.map { v -> v?.takeIf { it > 0 } }, day) },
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
        val rows = (o?.get("dailyWeightSummaries") as? JsonArray).orEmpty().mapNotNull { row ->
            val r = row as? JsonObject ?: return@mapNotNull null
            r.text("summaryDate").orEmpty() to (r["latestWeight"] as? JsonObject ?: return@mapNotNull null)
        }.sortedBy { it.first }
        // Documented as kilograms, delivered as grams on tested accounts. Nobody weighs over 1000 kg.
        fun kilograms(raw: Double) = if (raw > 1000) raw / 1000 else raw
        // Not every weighing measures the body's composition, so each reading keeps its own date.
        fun latest(key: String, convert: (Double) -> Double = { it }): Reading {
            val points = rows.mapNotNull { (date, r) -> r.number(key)?.takeIf { it > 0 }?.let { date to convert(it) } }
            val last = points.lastOrNull() ?: return Reading()
            return Reading(value = last.second, series = points.takeLast(HISTORY).map { it.second }, day = last.first.ifEmpty { null })
        }
        return mapOf(
            "weight.latest" to latest("weight", ::kilograms),
            "weight.fat" to latest("bodyFat"), "weight.water" to latest("bodyWater"), "weight.bmi" to latest("bmi"),
            // Any adult has more than 1000 g of bone, so grams stay recognisable here too.
            "weight.muscle" to latest("muscleMass", ::kilograms), "weight.bone" to latest("boneMass", ::kilograms),
            "weight.visceral" to latest("visceralFat"), "weight.metabolicAge" to latest("metabolicAge"),
        )
    }

    private fun weightGoal(o: JsonObject?, day: LocalDate): Map<String, Reading> {
        val goals = (o?.get("userGoals") as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val grams = goals.maxByOrNull { date(it["startDate"]).orEmpty() }?.number("goalValue")?.takeIf { it > 0 } ?: return emptyMap()
        return mapOf("weight.goal" to Reading(value = grams / 1000, day = day.toString()))
    }

    private fun hydrationHistory(rows: List<JsonElement>, day: LocalDate): Map<String, Reading> {
        val byDate = rows.byDate()
        return mapOf(
            "hydration.days" to trend(dates(day).map { byDate[it]?.number("valueInML")?.takeIf { v -> v > 0 } }, day)
                .copy(goal = dates(day).mapNotNull { byDate[it]?.number("goalInML") }.lastOrNull { it > 0 }),
        )
    }

    private fun nutrition(o: JsonObject?, day: LocalDate): Map<String, Reading> {
        val eaten = o?.get("dailyNutritionContent") as? JsonObject
        // Nothing logged is not the same as nothing eaten.
        if ((eaten?.number("calories") ?: 0.0) <= 0) return emptyMap()
        val goals = o?.get("dailyNutritionGoals") as? JsonObject
        val date = o?.text("mealDate") ?: day.toString()
        fun of(key: String, adjusted: String) =
            Reading(value = eaten?.number(key), goal = (goals?.number(adjusted) ?: goals?.number(key))?.takeIf { it > 0 }, day = date)
        val meals = (o?.get("mealDetails") as? JsonArray).orEmpty().mapNotNull { row ->
            val meal = row as? JsonObject ?: return@mapNotNull null
            val calories = (meal["mealNutritionContent"] as? JsonObject)?.number("calories")?.takeIf { it > 0 } ?: return@mapNotNull null
            Event("MEAL", (meal["meal"] as? JsonObject)?.text("mealName"), calories)
        }
        return mapOf(
            "food.calories" to of("calories", "adjustedCalories").copy(events = meals),
            "food.protein" to of("protein", "adjustedProtein"), "food.carbs" to of("carbs", "adjustedCarbs"), "food.fat" to of("fat", "adjustedFat"),
        )
    }

    private fun acclimation(o: JsonObject?, day: LocalDate): Map<String, Reading> {
        o ?: return emptyMap()
        val columns = (o["spO2HourlyAveragesDescriptorList"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
            .associate { it.text("spo2ValueDescKey") to it.number("spo2ValueDescIndex")?.toInt() }
        // One slot per hour, because the averages are hourly.
        return daySeries("oxygen.day", o["spO2HourlyAverages"], columns["timestamp"] ?: 0, columns["spo2Level"] ?: 1, day, slots = 24) +
            ("oxygen.week" to Reading(value = o.number("lastSevenDaysAvgSpO2")?.takeIf { it > 0 }, day = day.toString()))
    }

    private fun snapshot(rows: List<JsonElement>): Map<String, Reading> {
        val latest = rows.mapNotNull { it as? JsonObject }.filter { it.text("wellnessActivityType") == "HEALTH_MONITORING" }
            .maxByOrNull { timestamp(it["startTimestampLocal"]) ?: date(it["calendarDate"]).orEmpty() } ?: return emptyMap()
        val averages = (latest["summaryTypeDataList"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }.associate { it.text("summaryType") to it.number("avgValue") }
        val base = Reading(day = date(latest["calendarDate"]) ?: timestamp(latest["startTimestampLocal"])?.take(10))
        return mapOf(
            "snapshot.heart" to base.copy(value = averages["HEART_RATE"] ?: averages["WRIST_HEART_RATE"]),
            "snapshot.hrv" to base.copy(value = averages["RMSSD_HRV"]),
            "snapshot.stress" to base.copy(value = averages["STRESS"]),
            "snapshot.breathing" to base.copy(value = averages["RESPIRATION"]),
            "snapshot.oxygen" to base.copy(value = averages["SPO2"]),
        )
    }

    /** Not metrics: the workout page reads them to explain its zones. */
    private fun heartZones(rows: List<JsonElement>): Map<String, Reading> = rows.mapNotNull { it as? JsonObject }.mapNotNull { o ->
        val floors = (1..5).map { o.number("zone${it}Floor") ?: return@mapNotNull null }
        ZONES + (o.text("sport") ?: "DEFAULT") to Reading(value = o.number("maxHeartRateUsed"), series = floors)
    }.toMap()

    private fun profile(o: JsonObject?): Map<String, Reading> {
        val system = o?.text("measurementSystem")?.lowercase() ?: return emptyMap()
        return mapOf(IMPERIAL to Reading(value = if ("metric" in system) 0.0 else 1.0))
    }

    private fun cycle(o: JsonObject?, day: LocalDate): Map<String, Reading> {
        o ?: return emptyMap()
        if (o.text("pregnancyCycle") == "true") {
            return mapOf("cycle.day" to Reading(value = o.number("numberOfWeek"), goal = 40.0, status = "PREGNANCY", day = day.toString()))
        }
        val today = o.number("dayInCycle") ?: return emptyMap()
        val fertile = o.number("fertileWindowStart")
        // The phase number is not documented, so the phase follows from the documented days.
        val phase = when {
            today <= (o.number("periodLength") ?: 0.0) -> "PERIOD"
            fertile != null && today >= fertile && today < fertile + (o.number("lengthOfFertileWindow") ?: 0.0) -> "FERTILE"
            today >= (o.number("lutealPhaseStart") ?: Double.MAX_VALUE) -> "LUTEAL"
            else -> "FOLLICULAR"
        }
        return mapOf(
            "cycle.day" to Reading(value = today, goal = o.number("predictedCycleLength")?.takeIf { it > 0 }, status = phase, day = day.toString()),
            "cycle.next" to Reading(value = o.number("daysUntilNextPhase"), day = day.toString()),
        )
    }

    /** Garmin writes some dates as text and others as an object holding the local form. */
    private fun timestamp(value: JsonElement?): String? = when (value) {
        is JsonObject -> value.text("localDate") ?: value.text("date")
        is JsonPrimitive -> value.takeUnless { it is JsonNull }?.contentOrNull
        else -> null
    }
    private fun date(value: JsonElement?): String? = timestamp(value)?.take(10)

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

    companion object {
        /** Prefixes of stored readings that support a screen without being metrics. */
        const val ZONES = "aux.zones."
        const val IMPERIAL = "aux.imperial"
        const val DETAIL = "detail."
        private const val DAY_SLOTS = 96
        private const val HISTORY = 28
        private const val MAX_ROWS = 40
    }
}
