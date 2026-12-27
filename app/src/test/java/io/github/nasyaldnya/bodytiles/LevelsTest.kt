package io.github.nasyaldnya.bodytiles

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import io.github.nasyaldnya.bodytiles.data.SyncError
import io.github.nasyaldnya.bodytiles.metrics.Formatter
import io.github.nasyaldnya.bodytiles.ui.SyncNote
import io.github.nasyaldnya.bodytiles.metrics.Level
import io.github.nasyaldnya.bodytiles.metrics.Levels
import io.github.nasyaldnya.bodytiles.metrics.MetricUnit
import io.github.nasyaldnya.bodytiles.metrics.Metrics
import io.github.nasyaldnya.bodytiles.metrics.Plan
import io.github.nasyaldnya.bodytiles.metrics.Reading
import io.github.nasyaldnya.bodytiles.metrics.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class LevelsTest {
    private val f = Formatter(ApplicationProvider.getApplicationContext())
    private fun level(id: String, value: Double, reading: Reading? = null) = Levels.of(Metrics[id]!!, value, reading)

    @Test fun `stress rises to the worst level and energy to the best`() {
        assertEquals(listOf(Level.BEST, Level.GOOD, Level.FAIR, Level.POOR), listOf(25.0, 50.0, 75.0, 76.0).map { level("stress.days", it) })
        assertEquals(listOf(Level.POOR, Level.FAIR, Level.GOOD, Level.BEST), listOf(25.0, 50.0, 75.0, 76.0).map { level("bodyBattery.day", it) })
    }

    /** The colour and the word beside it must never disagree. */
    @Test fun `colour changes exactly where the word changes`() {
        for (id in listOf("stress.average", "bodyBattery.latest")) {
            val pairs = (0..100).map { level(id, it.toDouble()) to f.verdict(Metrics[id]!!, Reading(value = it.toDouble())) }
            assertEquals(4, pairs.toSet().size)
        }
    }

    @Test fun `readings without a better or worse keep their own colour`() {
        for (id in listOf("steps.today", "distance.today", "weight.latest", "heart.resting")) assertNull(level(id, 50.0))
        assertNull(level("hrv.night", 50.0, Reading(value = 50.0)))
        assertEquals(Level.POOR, level("hrv.night", 50.0, Reading(value = 50.0, status = "LOW")))
    }

    @Test fun `times and speeds read naturally`() {
        assertTrue(f.plain(-30.0, MetricUnit.CLOCK).contains("23:30"))
        assertTrue(f.speed(1000 / 300.0, "trail_running").contains("5:00"))
        assertTrue(f.speed(10.0, "cycling").contains("36"))
        assertEquals("1:04:32", f.time(3872.0))
    }

    @Test fun `planned heart rates unpack Garmin's offset`() {
        val beats = f.step(Step(null, "ACTIVE", "TIME", 600.0, "HEART_RATE", 0.0, 240.0, 255.0), "running")
        assertTrue(beats, "140" in beats && "155" in beats && "10:00" in beats)
        assertTrue("80" in f.step(Step(null, "ACTIVE", "TIME", 600.0, "HEART_RATE", 0.0, 80.0, 90.0), "running"))
    }

    @Test fun `repeats are written out from the step they name`() {
        fun step(kind: String) = Step(null, kind, "TIME", 60.0)
        val plan = listOf(step("WARMUP"), step("ACTIVE"), step("REST"), Step(null, null, "REPEAT_UNTIL_STEPS_CMPLT", 1.0, null, 3.0), step("COOLDOWN"))
        assertEquals(listOf("WARMUP", "ACTIVE", "REST", "ACTIVE", "REST", "ACTIVE", "REST", "COOLDOWN"), Plan.blocks(plan, null).map { it.step.intensity })
        val odd = listOf(step("ACTIVE"), Step(null, null, "REPEAT_UNTIL_STEPS_CMPLT", 0.0, null, 9999.0), Step(null, null, "REPEAT_UNTIL_TIME", 9.0))
        assertTrue(Plan.blocks(odd, 0.0).size <= 120)
    }

    @Test fun `a pull always says what happened`() {
        fun kind(error: SyncError?, changed: Boolean, wait: Long) = SyncNote.of(error, changed, wait).kind
        assertEquals(SyncNote.Kind.FRESH, kind(null, true, 30_000))
        assertEquals(SyncNote.Kind.SOON, kind(null, false, 30_000))
        assertEquals(30, SyncNote.of(null, false, 29_001).seconds)
        assertEquals(SyncNote.Kind.SAME, kind(null, false, -5))
        // The very first pull has no earlier one, so the difference is enormous and negative.
        assertEquals(SyncNote.Kind.SAME, kind(null, false, 60_000 - System.currentTimeMillis()))
        assertEquals(SyncNote.Kind.ERROR, kind(SyncError.OFFLINE, true, 0))
    }
}
