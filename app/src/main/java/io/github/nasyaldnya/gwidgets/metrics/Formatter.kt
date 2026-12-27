package io.github.nasyaldnya.gwidgets.metrics

import android.content.Context
import androidx.annotation.StringRes
import io.github.nasyaldnya.gwidgets.R
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/** A number and its unit. Durations have two parts, such as 7 h 32 m. */
data class Part(val number: String, val unit: String = "")

/** Turns readings into words. Digits are always 0-9, in Arabic too. */
class Formatter(private val context: Context) {
    private val locale: Locale = context.resources.configuration.locales[0]

    fun name(metric: MetricDefinition) = text(metric.name)
    fun shortName(metric: MetricDefinition) = text(metric.shortName)
    fun text(@StringRes id: Int, vararg args: Any): String =
        if (args.isEmpty()) context.getString(id) else context.getString(id, *args)

    fun parts(value: Double, unit: MetricUnit): List<Part> = when (unit) {
        MetricUnit.SECONDS -> duration(value)
        MetricUnit.METERS -> listOf(
            if (value < 1000) Part(whole(value), text(R.string.u_m))
            else Part(decimal(value / 1000, if (value < 100_000) 1 else 0), text(R.string.u_km)),
        )
        MetricUnit.MILLILITERS -> listOf(Part(decimal(value / 1000, 1), text(R.string.u_l)))
        MetricUnit.KILOGRAMS -> listOf(Part(decimal(value, 1), text(R.string.u_kg)))
        MetricUnit.BPM -> listOf(Part(whole(value), text(R.string.u_bpm)))
        MetricUnit.KCAL -> listOf(Part(whole(value), text(R.string.u_kcal)))
        MetricUnit.MINUTES -> listOf(Part(whole(value), text(R.string.u_min)))
        MetricUnit.MILLISECONDS -> listOf(Part(whole(value), text(R.string.u_ms)))
        MetricUnit.BREATHS -> listOf(Part(whole(value), text(R.string.u_breaths)))
        MetricUnit.PERCENT -> listOf(Part(whole(value), text(R.string.u_percent)))
        MetricUnit.YEARS -> listOf(Part(whole(value), text(R.string.u_years)))
        MetricUnit.NONE, MetricUnit.STEPS, MetricUnit.FLOORS -> listOf(Part(if (value < 1000 && abs(value - value.roundToLong()) > 0.049 && unit == MetricUnit.NONE) decimal(value, 1) else whole(value)))
    }

    fun plain(value: Double, unit: MetricUnit): String =
        parts(value, unit).let { p -> if (p.size == 2 && p[1].number == "00") p.take(1) else p }.joinToString(" ") { if (it.unit.isEmpty()) it.number else "${it.number} ${it.unit}" }

    private fun duration(seconds: Double): List<Part> {
        val minutes = (seconds / 60).roundToInt()
        return if (minutes < 60) listOf(Part("$minutes", text(R.string.u_min)))
        else listOf(Part("${minutes / 60}", text(R.string.u_hour)), Part("%02d".format(Locale.US, minutes % 60), text(R.string.u_minute)))
    }

    fun whole(value: Double): String = "%,d".format(Locale.US, value.roundToLong())
    fun decimal(value: Double, digits: Int): String = "%,.${digits}f".format(Locale.US, value)

    /** The plain-language meaning of a reading, or null when a number needs no comment. */
    fun verdict(metric: MetricDefinition, r: Reading): String? {
        val v = r.value ?: return null
        return when (metric.id) {
            "bodyBattery.latest", "bodyBattery.day" -> text(
                when {
                    v > 75 -> R.string.level_very_high
                    v > 50 -> R.string.level_high
                    v > 25 -> R.string.level_medium
                    else -> R.string.level_low
                },
            )
            "stress.average" -> text(
                when {
                    v > 75 -> R.string.stress_high
                    v > 50 -> R.string.stress_medium
                    v > 25 -> R.string.stress_low
                    else -> R.string.stress_rest
                },
            )
            "sleep.score" -> when (r.status) {
                "EXCELLENT" -> text(R.string.q_excellent)
                "GOOD" -> text(R.string.q_good)
                "FAIR" -> text(R.string.q_fair)
                "POOR" -> text(R.string.q_poor)
                else -> null
            }
            "hrv.night", "hrv.week", "hrv.days" -> hrvStatus(r.status)
            // The resting heart rate stores the seven-day average in both band ends.
            "heart.resting" -> r.low?.let { usual ->
                val delta = (v - usual).roundToInt()
                when {
                    delta == 0 -> text(R.string.usual)
                    delta > 0 -> text(R.string.above_usual, "$delta")
                    else -> text(R.string.below_usual, "${-delta}")
                }
            }
            else -> r.goal?.takeIf { metric.hasGoal && it > 0 && metric.shape == Shape.SCALAR }?.let { goal ->
                if (v >= goal) text(R.string.goal_reached) else text(R.string.of_goal, plain(goal, metric.unit))
            }
        }
    }

    fun hrvStatus(status: String?): String? = when (status) {
        "BALANCED" -> text(R.string.hrv_balanced)
        "UNBALANCED" -> text(R.string.hrv_unbalanced)
        "LOW" -> text(R.string.hrv_low)
        "POOR" -> text(R.string.hrv_poor)
        "NONE" -> text(R.string.hrv_none)
        else -> null
    }

    fun workoutType(key: String?): String = text(
        when {
            key == null -> R.string.w_other
            "trail" in key -> R.string.w_trail
            "treadmill" in key -> R.string.w_treadmill
            "run" in key -> R.string.w_run
            "cycl" in key || "bik" in key || "ride" in key -> R.string.w_ride
            "swim" in key -> R.string.w_swim
            "hik" in key -> R.string.w_hike
            "walk" in key -> R.string.w_walk
            "strength" in key -> R.string.w_strength
            "yoga" in key || "pilates" in key -> R.string.w_yoga
            "cardio" in key || "hiit" in key || "elliptical" in key -> R.string.w_cardio
            else -> R.string.w_other
        },
    )

    fun day(day: String?, today: LocalDate): String? {
        val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return null
        return when (date) {
            today -> text(R.string.today)
            today.minusDays(1) -> text(R.string.yesterday)
            else -> date(date, "d MMM")
        }
    }

    fun date(date: LocalDate, pattern: String): String = digits(date.format(DateTimeFormatter.ofPattern(pattern, locale)))
    fun time(millis: Long, zone: ZoneId): String = clock(LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zone))
    fun clock(time: LocalDateTime): String = "%02d:%02d".format(Locale.US, time.hour, time.minute)
    fun weekday(date: LocalDate): String = date(date, "EEEEE")

    private fun digits(text: String) = buildString { for (c in text) append(if (c in '٠'..'٩') '0' + (c - '٠') else c) }
}

/** What a widget may honestly show for a metric right now. */
sealed interface Shown {
    data class Value(val reading: Reading, val old: Boolean, val dateLabel: String?) : Shown
    data object Missing : Shown
    data object Unsupported : Shown
}

fun show(metricId: String?, reading: Reading?, now: Long, today: LocalDate, formatter: Formatter): Shown {
    val metric = Metrics[metricId] ?: return Shown.Unsupported
    if (reading == null || reading.isEmpty) return Shown.Missing
    val day = runCatching { LocalDate.parse(reading.day) }.getOrNull()
    return when (metric.validity) {
        // Yesterday's steps must never appear as today's.
        Validity.DAY -> if (day != today) Shown.Missing
        else Shown.Value(reading, old = now - (reading.syncedAt ?: reading.fetchedAt) > OLD_AFTER, dateLabel = null)
        Validity.NIGHT -> Shown.Value(reading, old = day != null && day < today.minusDays(1), dateLabel = if (day == today) null else formatter.day(reading.day, today))
        Validity.LATEST -> Shown.Value(reading, old = false, dateLabel = formatter.day(reading.day, today))
    }
}

private const val OLD_AFTER = 6 * 60 * 60 * 1000L
