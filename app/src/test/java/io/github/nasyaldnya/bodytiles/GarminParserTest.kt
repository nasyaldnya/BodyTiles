package io.github.nasyaldnya.bodytiles

import io.github.nasyaldnya.bodytiles.data.GarminParser
import io.github.nasyaldnya.bodytiles.metrics.Reading
import io.github.nasyaldnya.bodytiles.metrics.Source
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class GarminParserTest {
    private val zone = ZoneId.of("Asia/Riyadh")
    private val parser = GarminParser { zone }
    private val day = LocalDate.of(2026, 7, 10)
    private fun parse(source: Source, text: String): Map<String, Reading> = parser.parse(source, json(text), day, 5L, 9L)

    @Test fun `summary keeps real zeros and drops absent fields`() {
        val r = parse(Source.SUMMARY, """{"calendarDate":"2026-07-10","totalSteps":0,"dailyStepGoal":8000,"averageStressLevel":-1,"restingHeartRate":null,"moderateIntensityMinutes":10,"vigorousIntensityMinutes":5}""")
        assertEquals(0.0, r["steps.today"]!!.value)
        assertEquals(8000.0, r["steps.today"]!!.goal)
        assertEquals(20.0, r["intensity.today"]!!.value)
        assertNull(r["stress.average"])
        assertNull(r["heart.resting"])
        assertEquals(5L, r["steps.today"]!!.syncedAt)
    }

    @Test fun `sync time is read as UTC`() {
        assertEquals(1_783_681_200_000L, parser.syncTime(json("""{"lastSyncTimestampGMT":"2026-07-10T11:00:00.0"}""")))
        assertNull(parser.syncTime(json("""{"lastSyncTimestampGMT":null}""")))
    }

    @Test fun `sleep reads nested scores and need in minutes`() {
        val r = parse(Source.SLEEP, """{"dailySleepDTO":{"calendarDate":"2026-07-10","sleepTimeSeconds":27000,"deepSleepSeconds":5400,"lightSleepSeconds":15000,"remSleepSeconds":6600,"awakeSleepSeconds":600,"sleepNeed":{"actual":480},"sleepScores":{"overall":{"value":84,"qualifierKey":"GOOD"}}}}""")
        assertEquals(84.0, r["sleep.score"]!!.value)
        assertEquals("GOOD", r["sleep.score"]!!.status)
        assertEquals(28800.0, r["sleep.duration"]!!.goal)
        assertEquals(listOf(5400.0, 15000.0, 6600.0, 600.0), r["sleep.stages"]!!.segments)
        assertTrue(parse(Source.SLEEP, """{"dailySleepDTO":{"sleepTimeSeconds":null}}""").isEmpty())
    }

    @Test fun `hrv is nested and keeps its baseline`() {
        val r = parse(Source.HRV, """{"hrvSummary":{"calendarDate":"2026-07-10","weeklyAvg":56,"lastNightAvg":58,"status":"BALANCED","baseline":{"balancedLow":48,"balancedUpper":64}}}""")
        assertEquals(58.0, r["hrv.night"]!!.value)
        assertEquals(48.0, r["hrv.night"]!!.low)
        assertTrue(parse(Source.HRV, "{}").isEmpty())
    }

    @Test fun `day series follow the local day and keep gaps`() {
        val start = day.atStartOfDay(zone).toInstant().toEpochMilli()
        val r = parse(Source.HEART_DAY, """{"heartRateValueDescriptors":[{"key":"timestamp","index":0},{"key":"heartrate","index":1}],"heartRateValues":[[$start,50],[${start + 60_000},54],[${start + 3_600_000},null],[${start + 7_200_000},70],[${start - 1},99]]}""")["heart.day"]!!
        assertEquals(96, r.series.size)
        assertEquals(52.0, r.series[0])
        assertNull(r.series[4])
        assertEquals(70.0, r.series[8])
        assertEquals(70.0, r.value)
    }

    @Test fun `history leaves missing days out of the average`() {
        val r = parse(Source.SLEEP_HISTORY, """[{"calendarDate":"2026-07-10","sleepTimeSeconds":20000},{"calendarDate":"2026-07-08","sleepTimeSeconds":30000}]""")["sleep.days"]!!
        assertEquals(28, r.series.size)
        assertEquals(20000.0, r.series.last())
        assertNull(r.series[26])
        assertEquals(25000.0, r.value)
    }

    @Test fun `weight accepts grams and kilograms`() {
        fun w(v: String) = parse(Source.WEIGHT, """{"dailyWeightSummaries":[{"summaryDate":"2026-07-09","latestWeight":{"weight":$v}}]}""")["weight.latest"]!!.value
        assertEquals(72.4, w("72400"))
        assertEquals(72.4, w("72.4"))
    }

    @Test fun `fitness age accepts an object or a list`() {
        assertEquals(31.0, parse(Source.FITNESS_AGE, """{"fitnessAge":31}""")["fitnessAge.latest"]!!.value)
        assertEquals(31.0, parse(Source.FITNESS_AGE, """[{"fitnessAge":31}]""")["fitnessAge.latest"]!!.value)
    }

    @Test fun `workouts are newest first`() {
        val r = parse(Source.ACTIVITY, """[{"activityId":1,"startTimeLocal":"2026-07-08 06:00:00","distance":0},{"activityId":2,"startTimeLocal":"2026-07-09 06:00:00","activityType":{"typeKey":"running"},"distance":8200,"duration":2700,"averageHR":148}]""")
        assertEquals(listOf(2L, 1L), r["workout.latest"]!!.workouts.map { it.id })
        assertEquals("2026-07-09", r["workout.distance"]!!.day)
    }

    /** Garmin changes field shapes without notice. Whatever arrives, the parser must not crash. */
    @Test fun `unexpected shapes never crash`() {
        val odd = listOf("[]", "{}", "3", "\"x\"", "[1,null,[]]", """{"hrvSummary":[],"dailySleepDTO":3,"data":{},"heartRateValues":{},"dailyWeightSummaries":[1]}""", """[{"calendarDate":{},"sleepScores":[],"generic":[]}]""")
        for (source in Source.entries) for (text in odd) parse(source, text)
    }
}
