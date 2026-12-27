package io.github.nasyaldnya.bodytiles.data

import io.github.nasyaldnya.bodytiles.metrics.Event
import io.github.nasyaldnya.bodytiles.metrics.ExerciseSet
import io.github.nasyaldnya.bodytiles.metrics.Fact
import io.github.nasyaldnya.bodytiles.metrics.Reading
import io.github.nasyaldnya.bodytiles.metrics.Split
import io.github.nasyaldnya.bodytiles.metrics.Step
import io.github.nasyaldnya.bodytiles.metrics.Workout
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** Invented readings for trying designs. They never mix with a real account. */
object DemoSource {
    fun readings(now: Long, zone: ZoneId = ZoneId.systemDefault()): Map<String, Reading> {
        val local = Instant.ofEpochMilli(now).atZone(zone)
        val today = local.toLocalDate()
        // Demo days always look at least half lived, whatever time the app is opened.
        val slots = ((local.hour * 4 + local.minute / 15).coerceAtLeast(56)).coerceAtMost(95)
        fun r(value: Double, goal: Double? = null, low: Double? = null, high: Double? = null, status: String? = null, day: LocalDate = today) =
            Reading(value, goal, low, high, status, day = day.toString(), syncedAt = now - 12 * 60_000, fetchedAt = now)
        fun series(values: List<Double?>, value: Double? = values.filterNotNull().average(), goal: Double? = null, low: Double? = null, high: Double? = null, status: String? = null) =
            Reading(value, goal, low, high, status, series = values, day = today.toString(), syncedAt = now - 12 * 60_000, fetchedAt = now)
        fun wave(i: Int, a: Double, b: Double) = sin(i * a) * 0.6 + sin(i * b + 1.3) * 0.4

        val energy = List(96) { i ->
            when {
                i > slots -> null
                i < 27 -> 31 + 55 * (1 - exp(-i / 11.0)) / (1 - exp(-27 / 11.0))
                else -> (86 - (i - 27) * 0.62 + wave(i, 0.35, 0.9) * 2 - if (i > 68) 8.0 else 0.0).coerceIn(5.0, 100.0)
            }
        }
        val heart = List(96) { i ->
            when {
                i > slots -> null
                i in 41..42 -> null
                i < 27 -> 50 + wave(i, 0.8, 0.31) * 3
                i in 68..72 -> 142 + wave(i, 1.7, 0.6) * 12
                else -> 74 + wave(i, 0.55, 1.4) * 11
            }
        }
        val steps = days(9100.0, 2900.0, 0.9, 2.3)
        val sleep = days(26_400.0, 3600.0, 1.2, 0.7)
        val hrv = days(54.0, 7.0, 0.6, 1.9)
        val night = today.toString()
        val workouts = listOf(
            Triple("running", 8240.0, 2715.0), Triple("strength_training", null, 3120.0), Triple("cycling", 31_400.0, 4380.0),
            Triple("lap_swimming", 1500.0, 2040.0), Triple("trail_running", 11_900.0, 4950.0), Triple("walking", 4300.0, 2880.0),
        ).mapIndexed { i, (type, distance, duration) ->
            Workout(
                id = i + 1L, type = type, name = null, start = today.minusDays(i * 2L + if (i == 0) 0 else 1).atTime(17 - i % 3, 20).toString(),
                distance = distance, duration = duration, heart = 148.0 - i * 5, maxHeart = 176.0 - i * 4,
                calories = duration / 5.2, climb = if (type.contains("trail")) 412.0 else 38.0, load = 164.0 - i * 17,
                zones = listOf(0.08, 0.22, 0.38, 0.24, 0.08).map { it * duration },
                effect = listOf("TEMPO", "ANAEROBIC_CAPACITY", "AEROBIC_BASE", "AEROBIC_BASE", "LACTATE_THRESHOLD", "RECOVERY")[i],
                record = i == 0,
                facts = facts(type, distance, duration),
                sets = if (type != "strength_training") emptyList() else listOf(
                    ExerciseSet("BARBELL_BENCH_PRESS", 4, 34, 70.0, 2210.0), ExerciseSet("BARBELL_BACK_SQUAT", 4, 30, 95.0, 2640.0), ExerciseSet("PULL_UP", 3, 27),
                ),
                splits = if (type != "running") emptyList() else listOf(
                    Split("INTERVAL_WARMUP", 1, 1500.0, 540.0, 2.78, 128.0), Split("INTERVAL_ACTIVE", 5, 5000.0, 1430.0, 3.5, 164.0),
                    Split("INTERVAL_RECOVERY", 4, 800.0, 360.0, 2.2, 141.0), Split("INTERVAL_COOLDOWN", 1, 940.0, 385.0, 2.44, 136.0),
                ),
                plan = if (type == "running") "5 × 1 km" else null,
                steps = if (type != "running") emptyList() else listOf(
                    Step(null, "WARMUP", "TIME", 540.0, "HEART_RATE", 2.0), Step(null, "ACTIVE", "DISTANCE", 1000.0, "SPEED", 0.0, 3.4, 3.6),
                    Step(null, "RECOVERY", "TIME", 90.0, "OPEN"), Step(null, null, "REPEAT_UNTIL_STEPS_CMPLT", 1.0, null, 5.0), Step(null, "COOLDOWN", "OPEN"),
                ),
            )
        }
        return mapOf(
            "bodyBattery.latest" to r(energy.last { it != null }!!.toInt().toDouble(), low = 31.0, high = 86.0),
            "steps.today" to r(7842.0, goal = 10_000.0),
            "heart.resting" to r(48.0, low = 50.0, high = 50.0),
            "stress.average" to r(27.0),
            "calories.active" to r(612.0),
            "distance.today" to r(6240.0),
            "floors.today" to r(9.0, goal = 10.0),
            "hydration.today" to r(1650.0, goal = 2600.0),
            "intensity.today" to r(46.0),
            "breathing.average" to r(14.0),
            "oxygen.average" to r(96.0),
            "sleep.score" to r(84.0, status = "GOOD"),
            "sleep.duration" to r(27_120.0, goal = 28_800.0),
            "sleep.stages" to r(27_120.0).copy(segments = listOf(5400.0, 14_820.0, 6900.0, 1260.0)),
            "hrv.night" to r(58.0, low = 46.0, high = 63.0, status = "BALANCED"),
            "hrv.week" to r(55.0, low = 46.0, high = 63.0, status = "BALANCED"),
            "workout.latest" to Reading(value = 2715.0, status = "running", workouts = workouts, day = night, syncedAt = now, fetchedAt = now),
            "workout.distance" to r(8240.0, status = "running"),
            "workout.duration" to r(2715.0, status = "running"),
            "workout.heart" to r(148.0, status = "running"),
            "bodyBattery.day" to series(energy, value = energy.last { it != null }!!.toInt().toDouble(), low = 31.0, high = 86.0).copy(
                events = listOf(
                    Event("SLEEP", null, 55.0, today.minusDays(1).atTime(23, 10).toString(), 27_120.0),
                    Event("NAP", null, 6.0, today.atTime(13, 30).toString(), 1500.0),
                    Event("ACTIVITY", null, -18.0, today.atTime(17, 20).toString(), 2715.0),
                ),
            ),
            "heart.day" to series(heart, value = heart.last { it != null }, low = 47.0, high = 154.0),
            "steps.days" to series(steps, goal = 10_000.0),
            "calories.days" to series(days(580.0, 190.0, 0.9, 2.1)),
            "resting.days" to series(days(50.0, 2.6, 0.5, 1.7)),
            "stress.days" to series(days(46.0, 32.0, 1.1, 2.7)),
            "bodyBattery.days" to series(days(82.0, 12.0, 0.7, 1.6).map { it?.coerceAtMost(100.0) }),
            "sleep.days" to series(sleep),
            "sleepScore.days" to series(days(79.0, 11.0, 1.2, 0.7)),
            "hrv.days" to series(hrv, value = 55.0, low = 46.0, high = 63.0, status = "BALANCED"),
            "vo2max.latest" to series(List(12) { 49.2 + it * 0.12 + sin(it * 0.8) * 0.3 }, value = 50.6),
            "fitnessAge.latest" to r(27.0, goal = 24.0, high = 33.0),
            "bodyBattery.charged" to r(61.0),
            "bodyBattery.drained" to r(47.0),
            "bodyBattery.wake" to r(86.0),
            "calories.total" to r(2380.0),
            "active.time" to r(6900.0),
            "sedentary.time" to r(27_600.0),
            "heart.max" to r(154.0),
            "heart.min" to r(46.0),
            "stress.max" to r(82.0),
            "stress.rest" to r(19_800.0),
            "oxygen.low" to r(91.0),
            "altitude.average" to r(612.0),
            "sleep.nap" to r(1500.0),
            "sleep.awakenings" to r(2.0),
            "sleep.heart" to r(52.0),
            "sleep.stress" to r(16.0),
            "sleep.breathing" to r(13.0, status = "LOW"),
            "sleep.oxygen" to r(95.0, low = 90.0),
            "sleep.need" to r(28_800.0),
            "sleep.bedtime" to r(-75.0, high = -30.0),
            "hrv.peak" to r(84.0),
            "oxygen.day" to series(List(24) { i -> if (i > slots / 4 || i == 15) null else 95.5 + wave(i, 0.9, 0.4) * 2 - if (i in 2..4) 1.5 else 0.0 }).let { it.copy(value = it.series.last { v -> v != null }) },
            "oxygen.week" to r(95.0),
            "oxygen.days" to series(days(95.4, 1.4, 0.8, 1.9)),
            "breathing.days" to series(days(14.0, 1.2, 0.7, 1.5)),
            "hydration.days" to series(days(2100.0, 600.0, 0.9, 2.2), goal = 2600.0),
            "food.calories" to r(1840.0, goal = 2450.0).copy(events = listOf(Event("MEAL", null, 420.0), Event("MEAL", null, 780.0), Event("MEAL", null, 640.0))),
            "food.protein" to r(112.0, goal = 150.0),
            "food.carbs" to r(196.0, goal = 270.0),
            "food.fat" to r(61.0, goal = 80.0),
            "food.days" to series(days(2250.0, 350.0, 1.1, 0.6)),
            "weight.fat" to series(List(14) { 19.6 - it * 0.06 }, value = 18.8),
            "weight.muscle" to series(List(14) { 34.9 + it * 0.03 }, value = 35.3),
            "weight.water" to r(57.4),
            "weight.bone" to r(3.4),
            "weight.bmi" to r(24.2),
            "weight.visceral" to r(7.0),
            "weight.metabolicAge" to r(29.0),
            "weight.goal" to r(75.0),
            "snapshot.heart" to r(56.0, day = today.minusDays(3)),
            "snapshot.hrv" to r(61.0, day = today.minusDays(3)),
            "snapshot.stress" to r(18.0, day = today.minusDays(3)),
            "snapshot.breathing" to r(13.0, day = today.minusDays(3)),
            "snapshot.oxygen" to r(97.0, day = today.minusDays(3)),
            "cycle.day" to r(12.0, goal = 28.0, status = "FERTILE"),
            "cycle.next" to r(4.0),
            GarminParser.ZONES + "DEFAULT" to Reading(value = 188.0, series = listOf(94.0, 113.0, 132.0, 150.0, 169.0)),
            "weight.latest" to series(List(14) { 78.9 - it * 0.09 + sin(it * PI / 3) * 0.3 }, value = 77.6),
        )
    }

    private fun facts(type: String, distance: Double?, duration: Double): Map<String, Double> {
        val run = "run" in type
        val speed = distance?.div(duration)
        return listOf(
            Fact.SPEED to speed, Fact.MAX_SPEED to speed?.times(1.42), Fact.FLAT_SPEED to speed?.times(1.03)?.takeIf { run },
            Fact.MOVING to duration * 0.98, Fact.ELAPSED to duration * 1.06, Fact.STEPS to (duration * 2.8).takeIf { run },
            Fact.AEROBIC to 3.6, Fact.ANAEROBIC to 1.8, Fact.BATTERY to -18.0, Fact.RPE to 60.0, Fact.RECOVERY to 34.0,
            Fact.STAMINA to 92.0, Fact.STAMINA_LOW to 38.0, Fact.BREATHING to 31.0, Fact.SWEAT to duration / 4,
            Fact.CADENCE to if (run) 168.0 else if (type == "cycling") 84.0 else null,
            Fact.STRIDE to 109.0.takeIf { run }, Fact.OSCILLATION to 8.7.takeIf { run }, Fact.RATIO to 8.0.takeIf { run }, Fact.CONTACT to 246.0.takeIf { run },
            Fact.POWER to if (run) 312.0 else if (type == "cycling") 187.0 else null, Fact.POWER_NORM to 201.0.takeIf { type == "cycling" },
            Fact.SETS to 11.0.takeIf { "strength" in type }, Fact.REPS to 91.0.takeIf { "strength" in type },
            Fact.LENGTHS to 60.0.takeIf { "swim" in type }, Fact.SWOLF to 41.0.takeIf { "swim" in type },
            Fact.DESCENT to 36.0.takeIf { distance != null && "swim" !in type }, Fact.TEMPERATURE to 24.0,
            Fact.BEST_1K to 268.0.takeIf { run }, Fact.BEST_MILE to 446.0.takeIf { run }, Fact.BEST_5K to 1462.0.takeIf { run },
        ).mapNotNull { (fact, value) -> value?.let { fact.name to it } }.toMap()
    }

    /** One day is missing on purpose, so every chart shows how it treats a gap. */
    private fun days(middle: Double, spread: Double, a: Double, b: Double): List<Double?> =
        List(28) { i -> if (i == 12) null else middle + spread * (sin(i * a) * 0.6 + sin(i * b + 1.3) * 0.5) }
}
