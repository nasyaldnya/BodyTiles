package io.github.nasyaldnya.bodytiles

import io.github.nasyaldnya.bodytiles.data.GarminParser
import io.github.nasyaldnya.bodytiles.metrics.Fact
import io.github.nasyaldnya.bodytiles.metrics.Reading
import io.github.nasyaldnya.bodytiles.metrics.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** The sources and fields beyond the daily numbers. All values are invented. */
class GarminDetailsTest {
    private val zone = ZoneId.of("Asia/Riyadh")
    private val parser = GarminParser { zone }
    private val day = LocalDate.of(2026, 7, 10)
    private fun parse(source: Source, text: String): Map<String, Reading> = parser.parse(source, json(text), day, 5L, 9L)

    @Test fun `summary carries the finer numbers`() {
        val r = parse(Source.SUMMARY, """{"activeSeconds":3000,"highlyActiveSeconds":600,"maxStressLevel":-1,"bodyBatteryAtWakeTime":80,"lowestSpo2":91}""")
        assertEquals(3600.0, r["active.time"]!!.value)
        assertEquals(80.0, r["bodyBattery.wake"]!!.value)
        assertEquals(91.0, r["oxygen.low"]!!.value)
        assertNull(r["stress.max"])
    }

    @Test fun `a nap counts even without a measured night`() {
        val r = parse(Source.SLEEP, """{"dailySleepDTO":{"napTimeSeconds":1500,"sleepTimeSeconds":null}}""")
        assertEquals(setOf("sleep.nap"), r.keys)
    }

    @Test fun `next night has a need and a bedtime range`() {
        val r = parse(Source.SLEEP, """{"dailySleepDTO":{"sleepTimeSeconds":100,"nextSleepNeed":{"actual":470,"recommendedBedtimeStartMins":-30,"recommendedBedtimeEndMins":15}}}""")
        assertEquals(28_200.0, r["sleep.need"]!!.value)
        assertEquals(-30.0, r["sleep.bedtime"]!!.value)
        assertEquals(15.0, r["sleep.bedtime"]!!.high)
    }

    @Test fun `food is absent until something is logged`() {
        assertTrue(parse(Source.NUTRITION, """{"mealDate":"2026-07-10","dailyNutritionContent":{"calories":0},"dailyNutritionGoals":{"calories":2000}}""").isEmpty())
        val r = parse(Source.NUTRITION, """{"dailyNutritionContent":{"calories":900,"protein":50},"dailyNutritionGoals":{"calories":2000,"adjustedCalories":2300,"protein":120},"mealDetails":[{"meal":{"mealName":"Lunch"},"mealNutritionContent":{"calories":900}},{"meal":{"mealName":"Dinner"},"mealNutritionContent":{"calories":0}}]}""")
        assertEquals(2300.0, r["food.calories"]!!.goal)
        assertEquals(120.0, r["food.protein"]!!.goal)
        assertEquals(listOf("Lunch"), r["food.calories"]!!.events.map { it.label })
    }

    @Test fun `body composition keeps the date of the weighing that measured it`() {
        val r = parse(Source.WEIGHT, """{"dailyWeightSummaries":[{"summaryDate":"2026-07-09","latestWeight":{"weight":72000}},{"summaryDate":"2026-07-01","latestWeight":{"weight":73000,"bodyFat":19.5,"muscleMass":34000,"boneMass":3200}}]}""")
        assertEquals("2026-07-09", r["weight.latest"]!!.day)
        assertEquals("2026-07-01", r["weight.fat"]!!.day)
        assertEquals(34.0, r["weight.muscle"]!!.value)
        assertEquals(3.2, r["weight.bone"]!!.value)
    }

    @Test fun `the newest weight goal wins`() {
        val r = parse(Source.WEIGHT_GOAL, """{"userGoals":[{"startDate":{"date":"2026-01-01"},"goalValue":80000},{"startDate":{"date":"2026-06-01"},"goalValue":75000}]}""")
        assertEquals(75.0, r["weight.goal"]!!.value)
    }

    @Test fun `hydration history skips days without a log`() {
        val r = parse(Source.HYDRATION_HISTORY, """[{"calendarDate":"2026-07-10","valueInML":2000,"goalInML":2500},{"calendarDate":"2026-07-09","valueInML":0,"goalInML":2500}]""")["hydration.days"]!!
        assertEquals(2000.0, r.value)
        assertEquals(2500.0, r.goal)
        assertNull(r.series[26])
    }

    @Test fun `oxygen follows the hours of the local day`() {
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val r = parse(Source.ACCLIMATION, """{"lastSevenDaysAvgSpO2":95,"spO2HourlyAverages":[[$start,96],[${start + 7_200_000},94]]}""")
        assertEquals(24, r["oxygen.day"]!!.series.size)
        assertEquals(94.0, r["oxygen.day"]!!.series[2])
        assertEquals(95.0, r["oxygen.week"]!!.value)
    }

    @Test fun `the latest health snapshot is used`() {
        fun row(date: String, heart: Int) = """{"wellnessActivityType":"HEALTH_MONITORING","calendarDate":"$date","startTimestampLocal":"${date}T08:00:00","summaryTypeDataList":[{"summaryType":"HEART_RATE","avgValue":$heart}]}"""
        val r = parse(Source.SNAPSHOT, "[${row("2026-07-08", 58)},${row("2026-07-02", 61)}]")
        assertEquals(58.0, r["snapshot.heart"]!!.value)
        assertEquals("2026-07-08", r["snapshot.heart"]!!.day)
        assertNull(r["snapshot.oxygen"])
    }

    @Test fun `zones and units are kept apart from the metrics`() {
        val zones = parse(Source.HEART_ZONES, """[{"sport":"DEFAULT","zone1Floor":95,"zone2Floor":114,"zone3Floor":133,"zone4Floor":152,"zone5Floor":171,"maxHeartRateUsed":190},{"sport":"RUNNING","zone1Floor":95}]""")
        assertEquals(setOf("aux.zones.DEFAULT"), zones.keys)
        assertEquals(1.0, parse(Source.PROFILE, """{"measurementSystem":"statute_us"}""")["aux.imperial"]!!.value)
        assertEquals(0.0, parse(Source.PROFILE, """{"measurementSystem":"metric"}""")["aux.imperial"]!!.value)
    }

    @Test fun `cycle phases follow the documented days`() {
        fun phase(today: Int) = parse(Source.CYCLE, """{"dayInCycle":$today,"periodLength":5,"fertileWindowStart":11,"lengthOfFertileWindow":6,"lutealPhaseStart":17,"predictedCycleLength":28}""")["cycle.day"]!!.status
        assertEquals(listOf("PERIOD", "FOLLICULAR", "FERTILE", "LUTEAL"), listOf(5, 6, 11, 17).map(::phase))
    }

    @Test fun `energy changes keep their size and time`() {
        val r = parse(Source.ENERGY_DAY, """[{"bodyBatteryValuesArray":[[${day.atStartOfDay(zone).toInstant().toEpochMilli()},50]],"bodyBatteryActivityEvent":[{"eventType":"NAP","eventStartTimeGmt":"2026-07-10T10:00:00.0","durationInMilliseconds":1500000,"bodyBatteryImpact":6},{"eventType":"SLEEP","bodyBatteryImpact":0}]}]""")
        val event = r["bodyBattery.day"]!!.events.single()
        assertEquals("2026-07-10T13:00", event.start)
        assertEquals(1500.0, event.seconds)
    }

    @Test fun `a listed workout has facts, sets and a record`() {
        val w = parse(Source.ACTIVITY, """[{"activityId":7,"startTimeLocal":"2026-07-09 06:00:00","pr":true,"averageSpeed":3.1,"avgPower":0,"differenceBodyBattery":-12,"fastestSplit_1000":270,"trainingEffectLabel":"TEMPO","locationName":"Town","summarizedExerciseSets":[{"category":"SQUAT","sets":4,"reps":30,"maxWeight":95000}]}]""")["workout.latest"]!!.workouts.single()
        assertTrue(w.record)
        assertEquals(3.1, w.facts[Fact.SPEED.name])
        assertEquals(-12.0, w.facts[Fact.BATTERY.name])
        assertEquals(270.0, w.facts[Fact.BEST_1K.name])
        assertFalse(Fact.POWER.name in w.facts)
        assertEquals(95.0, w.sets.single().maxWeight)
    }

    @Test fun `the workout page adds sections and the plan`() {
        val w = parser.workoutDetail(
            json("""{"summaryDTO":{"recoveryHeartRate":30,"duration":2700},"splitSummaries":[{"splitType":"INTERVAL_ACTIVE","noOfSplits":5,"duration":1400,"distance":5000},{"splitType":"X","duration":0}]}"""),
            json("""[{"workoutName":"5 x 1 km","steps":[{"intensity":"ACTIVE","durationType":"DISTANCE","durationValue":1000}]}]"""), 7,
        )!!
        assertEquals(30.0, w.facts[Fact.RECOVERY.name])
        assertEquals(1, w.splits.size)
        assertEquals("5 x 1 km", w.plan)
        assertEquals(1000.0, w.steps.single().amount)
        assertNull(parser.workoutDetail(json("[]"), null, 7))
        for (odd in listOf("{}", """{"summaryDTO":[],"splitSummaries":[3,{}]}""")) parser.workoutDetail(json(odd), json("""[{"steps":[1,{}]}]"""), 7)
    }
}
