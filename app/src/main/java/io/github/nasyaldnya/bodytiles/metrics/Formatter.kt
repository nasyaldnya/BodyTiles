package io.github.nasyaldnya.bodytiles.metrics

import android.content.Context
import androidx.annotation.StringRes
import io.github.nasyaldnya.bodytiles.App
import io.github.nasyaldnya.bodytiles.R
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
    /** Follows the units chosen in the app or in Garmin Connect. Read each time, because either can change. */
    private val imperial get() = (context.applicationContext as? App)?.settings?.now?.imperial == true
    val locale: Locale = context.resources.configuration.locales[0]

    fun name(metric: MetricDefinition) = text(metric.name)
    fun shortName(metric: MetricDefinition) = text(metric.shortName)
    fun text(@StringRes id: Int, vararg args: Any): String =
        if (args.isEmpty()) context.getString(id) else context.getString(id, *args)

    fun templateTitle(name: String): String = io.github.nasyaldnya.bodytiles.design.Templates.title(context, name)

    fun parts(value: Double, unit: MetricUnit): List<Part> = when (unit) {
        MetricUnit.SECONDS -> duration(value)
        MetricUnit.METERS -> listOf(
            if (imperial) {
                if (value < MILE / 10) Part(whole(value * FEET), text(R.string.u_ft)) else Part(decimal(value / MILE, if (value < 100 * MILE) 1 else 0), text(R.string.u_mi))
            } else if (value < 1000) Part(whole(value), text(R.string.u_m))
            else Part(decimal(value / 1000, if (value < 100_000) 1 else 0), text(R.string.u_km)),
        )
        MetricUnit.MILLILITERS -> listOf(if (imperial) Part(whole(value / 29.5735), text(R.string.u_floz)) else Part(decimal(value / 1000, 1), text(R.string.u_l)))
        MetricUnit.KILOGRAMS -> listOf(if (imperial) Part(decimal(value * 2.20462, 1), text(R.string.u_lb)) else Part(decimal(value, if (value < 1000) 1 else 0), text(R.string.u_kg)))
        MetricUnit.GRAMS -> listOf(Part(whole(value), text(R.string.u_g)))
        MetricUnit.SHARE -> listOf(Part(decimal(value, 1), text(R.string.u_percent)))
        MetricUnit.ALTITUDE -> listOf(if (imperial) Part(whole(value * FEET), text(R.string.u_ft)) else Part(whole(value), text(R.string.u_m)))
        MetricUnit.CLOCK -> listOf(Part(clock(value)))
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

    /** Minutes since midnight. Garmin counts an evening before midnight as negative. */
    private fun clock(minutes: Double): String = minutes.roundToInt().mod(24 * 60).let { "%02d:%02d".format(Locale.US, it / 60, it % 60) }

    /** Runners and swimmers think in time per distance, everyone else in distance per hour. */
    fun speed(metersPerSecond: Double, type: String?): String {
        val key = type.orEmpty()
        val swim = "swim" in key
        if (!swim && listOf("run", "walk", "hik").none { it in key }) {
            return if (imperial) "${decimal(metersPerSecond * 3600 / MILE, 1)} ${text(R.string.u_mph)}" else "${decimal(metersPerSecond * 3.6, 1)} ${text(R.string.u_kmh)}"
        }
        val (distance, unit) = when {
            swim -> if (imperial) 91.44 to R.string.u_per_100yd else 100.0 to R.string.u_per_100m
            else -> if (imperial) MILE to R.string.u_per_mi else 1000.0 to R.string.u_per_km
        }
        return "${time(distance / metersPerSecond)} ${text(unit)}"
    }

    /** 4:32 or 1:04:32. */
    fun time(seconds: Double): String {
        val s = seconds.roundToInt()
        return if (s < 3600) "%d:%02d".format(Locale.US, s / 60, s % 60) else "%d:%02d:%02d".format(Locale.US, s / 3600, s / 60 % 60, s % 60)
    }

    fun fact(fact: Fact, value: Double, type: String?): String = when (fact.kind) {
        FactKind.SPEED -> speed(value, type)
        FactKind.TIME -> time(value)
        FactKind.BPM -> plain(value, MetricUnit.BPM)
        FactKind.WHOLE -> whole(value)
        FactKind.DECIMAL -> decimal(value, if (fact == Fact.INTENSITY) 2 else 1)
        FactKind.SIGNED -> signed(value)
        // Garmin stores the 1 to 10 rating as 10 to 100.
        FactKind.TEN -> "\u2066${whole(value / 10)}/10\u2069"
        FactKind.PERCENT -> plain(value, if (fact == Fact.RATIO) MetricUnit.SHARE else MetricUnit.PERCENT)
        FactKind.MILLILITERS -> plain(value, MetricUnit.MILLILITERS)
        FactKind.CENTIMETERS -> "${decimal(value, if (value < 50) 1 else 0)} ${text(R.string.u_cm)}"
        FactKind.MILLISECONDS -> plain(value, MetricUnit.MILLISECONDS)
        FactKind.WATTS -> "${whole(value)} ${text(R.string.u_watt)}"
        FactKind.CADENCE -> "${whole(value)} ${text(R.string.u_spm)}"
        FactKind.HEIGHT -> plain(value, MetricUnit.ALTITUDE)
        FactKind.CELSIUS -> "\u2066" + (if (imperial) "${whole(value * 9 / 5 + 32)}°F" else "${whole(value)}°C") + "\u2069"
        FactKind.BREATHS -> plain(value, MetricUnit.BREATHS)
    }

    fun signed(value: Double): String = "\u2066${if (value > 0) "+" else if (value < 0) "−" else ""}${whole(abs(value))}\u2069"

    /** "BARBELL_BENCH_PRESS" becomes "Barbell bench press". */
    fun humanize(code: String): String = code.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

    fun whole(value: Double): String = "%,d".format(Locale.US, value.roundToLong())
    fun decimal(value: Double, digits: Int): String = "%,.${digits}f".format(Locale.US, value)

    /** The plain-language meaning of a reading, or null when a number needs no comment. */
    fun verdict(metric: MetricDefinition, r: Reading): String? {
        val v = r.value ?: return null
        return when (metric.id) {
            "bodyBattery.latest", "bodyBattery.day", "bodyBattery.wake" -> text(
                when {
                    v > 75 -> R.string.level_very_high
                    v > 50 -> R.string.level_high
                    v > 25 -> R.string.level_medium
                    else -> R.string.level_low
                },
            )
            "stress.average", "stress.max", "sleep.stress", "snapshot.stress" -> text(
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
            "sleep.breathing" -> when (r.status) {
                "NONE" -> text(R.string.breath_none)
                "LOW" -> text(R.string.breath_low)
                "MEDIUM" -> text(R.string.breath_medium)
                "HIGH" -> text(R.string.breath_high)
                else -> null
            }
            "sleep.bedtime" -> r.high?.let { text(R.string.until_time, clock(it)) }
            "cycle.day" -> when (r.status) {
                "PERIOD" -> text(R.string.phase_period)
                "FERTILE" -> text(R.string.phase_fertile)
                "LUTEAL" -> text(R.string.phase_luteal)
                "FOLLICULAR" -> text(R.string.phase_follicular)
                "PREGNANCY" -> text(R.string.phase_pregnancy)
                else -> null
            }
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

    fun effect(code: String?): String? = when {
        code == null -> null
        "RECOVERY" in code -> text(R.string.te_recovery)
        "BASE" in code -> text(R.string.te_base)
        "TEMPO" in code -> text(R.string.te_tempo)
        "THRESHOLD" in code -> text(R.string.te_threshold)
        "VO2" in code -> text(R.string.te_vo2)
        "ANAEROBIC" in code -> text(R.string.te_anaerobic)
        "SPRINT" in code || "SPEED" in code -> text(R.string.te_sprint)
        else -> null
    }

    /** Names for the parts of a workout, shared by its sections and its planned steps. */
    fun part(code: String?): String = text(
        when {
            code == null -> R.string.split_other
            "WARMUP" in code -> R.string.split_warmup
            "COOLDOWN" in code -> R.string.split_cooldown
            "REST" in code || "STAND" in code || "RECOVERY" in code -> R.string.split_rest
            "WALK" in code -> R.string.split_walk
            "RUN" in code -> R.string.split_run
            "DESCENT" in code -> R.string.split_descent
            "ASCENT" in code || "CLIMB" in code -> R.string.split_climb
            "ACTIVE" in code || "INTERVAL" in code -> R.string.split_active
            else -> R.string.split_other
        },
    )

    /** One line for a planned step: how long it lasts and what to aim for. */
    fun step(s: Step, type: String?): String {
        val amount = s.amount
        val length = when (s.ends) {
            "TIME" -> amount?.let(::time)
            "DISTANCE" -> amount?.let { plain(it, MetricUnit.METERS) }
            "REPS" -> amount?.let { text(R.string.reps_count, whole(it)) }
            "OPEN" -> text(R.string.until_lap)
            else -> null
        }
        // Garmin packs beats as bpm + 100 and watts as W + 1000; smaller numbers are percentages.
        fun heart(v: Double) = if (v > 100) plain(v - 100, MetricUnit.BPM) else text(R.string.of_max, whole(v))
        fun range(low: String, high: String) = if (low == high) low else "$low – $high"
        val low = s.low
        val high = s.high
        val aim = when {
            s.target == null || s.target == "OPEN" -> null
            (s.zone ?: 0.0) > 0 && s.target in setOf("HEART_RATE", "POWER", "SPEED", "CADENCE") -> text(R.string.zone, s.zone!!.toInt())
            low == null || high == null || high <= 0 -> null
            s.target == "HEART_RATE" -> range(heart(low), heart(high))
            s.target == "SPEED" && low > 0 -> range(speed(low, type), speed(high, type))
            s.target == "POWER" && low > 1000 -> "${whole(low - 1000)} – ${whole(high - 1000)} ${text(R.string.u_watt)}"
            s.target == "CADENCE" -> "${whole(low)} – ${whole(high)} ${text(R.string.u_spm)}"
            else -> null
        }
        return listOfNotNull(length, aim).joinToString(" · ")
    }

    fun event(e: Event): String = e.label ?: text(
        when {
            "MEAL" in e.kind -> R.string.ev_meal
            "NAP" in e.kind -> R.string.ev_nap
            "SLEEP" in e.kind -> R.string.ev_sleep
            "STRESS" in e.kind -> R.string.ev_stress
            "RECOVERY" in e.kind -> R.string.ev_recovery
            else -> R.string.ev_workout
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

    fun date(date: LocalDate, pattern: String): String = digits(date.format(DateTimeFormatter.ofPattern(if (locale.language in EAST_ASIAN) EAST_ASIAN_DATES[pattern] ?: pattern else pattern, locale)))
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
/** Chinese and Japanese write dates from the largest part to the smallest. */
private val EAST_ASIAN = setOf("zh", "ja")
private val EAST_ASIAN_DATES = mapOf("d/M" to "M/d", "d MMM" to "M月d日", "d MMMM yyyy" to "yyyy年M月d日", "EEEE d MMMM" to "M月d日 EEEE")
private const val MILE = 1609.344
private const val FEET = 3.28084
