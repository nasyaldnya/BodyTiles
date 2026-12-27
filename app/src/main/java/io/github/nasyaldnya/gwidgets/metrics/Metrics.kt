package io.github.nasyaldnya.gwidgets.metrics

import androidx.annotation.StringRes
import io.github.nasyaldnya.gwidgets.R
import kotlinx.serialization.Serializable

/** One Garmin request. Metrics that share a source never cause a second request. */
enum class Source { SUMMARY, SLEEP, HRV, ACTIVITY, ENERGY_DAY, HEART_DAY, DAYS_HISTORY, SLEEP_HISTORY, HRV_HISTORY, VO2_MAX, FITNESS_AGE, WEIGHT }

/** Groups metrics by meaning. Each family owns one hue across every widget and screen. */
enum class Family(val role: String) {
    ENERGY("energy"), MOVE("move"), HEART("heart"), NIGHT("night"), RECOVERY("recovery"), CALM("calm"), BODY("body")
}

/** What a reading looks like, which decides the elements able to draw it. */
enum class Shape { SCALAR, STAGES, SERIES, WORKOUT }

enum class MetricUnit { NONE, STEPS, BPM, KCAL, METERS, FLOORS, MILLILITERS, MINUTES, SECONDS, MILLISECONDS, BREATHS, PERCENT, YEARS, KILOGRAMS }

/**
 * How long a reading stays true. DAY readings disappear at midnight, NIGHT readings stay
 * visible with their date until a newer night arrives, LATEST readings always carry a date.
 */
enum class Validity { DAY, NIGHT, LATEST }

data class MetricDefinition(
    val id: String,
    @StringRes val name: Int,
    @StringRes val shortName: Int,
    val family: Family,
    val source: Source,
    val shape: Shape,
    val unit: MetricUnit,
    val validity: Validity,
    /** Fixed scale such as 0..100. Null means the goal, if any, is the scale. */
    val scaleMax: Double? = null,
    val hasGoal: Boolean = false,
    val hasBand: Boolean = false,
) {
    val canShowProgress get() = scaleMax != null || hasGoal
}

@Serializable
data class Workout(
    val id: Long = 0,
    val type: String? = null,
    val name: String? = null,
    /** Local start time, ISO without zone. */
    val start: String? = null,
    val distance: Double? = null,
    val duration: Double? = null,
    val heart: Double? = null,
    val maxHeart: Double? = null,
    val calories: Double? = null,
    val climb: Double? = null,
    val load: Double? = null,
    /** Seconds spent in heart-rate zones 1 to 5. */
    val zones: List<Double> = emptyList(),
)

/** A stored measurement. Every field is optional because Garmin omits what a watch lacks. */
@Serializable
data class Reading(
    val value: Double? = null,
    val goal: Double? = null,
    val low: Double? = null,
    val high: Double? = null,
    val status: String? = null,
    val label: String? = null,
    /** Evenly spaced samples. Null entries are gaps and are never drawn as zero. */
    val series: List<Double?> = emptyList(),
    /** Sleep stages in seconds: deep, light, REM, awake. */
    val segments: List<Double> = emptyList(),
    /** Newest first. */
    val workouts: List<Workout> = emptyList(),
    /** ISO local date the measurement belongs to. */
    val day: String? = null,
    /** When the watch last synced with Garmin, epoch millis. */
    val syncedAt: Long? = null,
    /** When this app fetched it, epoch millis. */
    val fetchedAt: Long = 0,
) {
    val isEmpty get() = value == null && series.all { it == null } && segments.isEmpty() && workouts.isEmpty()
}

object Metrics {
    val all: List<MetricDefinition> = listOf(
        MetricDefinition("bodyBattery.latest", R.string.m_energy, R.string.s_energy, Family.ENERGY, Source.SUMMARY, Shape.SCALAR, MetricUnit.NONE, Validity.DAY, scaleMax = 100.0),
        MetricDefinition("steps.today", R.string.m_steps, R.string.s_steps, Family.MOVE, Source.SUMMARY, Shape.SCALAR, MetricUnit.STEPS, Validity.DAY, hasGoal = true),
        MetricDefinition("heart.resting", R.string.m_resting, R.string.s_resting, Family.HEART, Source.SUMMARY, Shape.SCALAR, MetricUnit.BPM, Validity.DAY),
        MetricDefinition("stress.average", R.string.m_stress, R.string.s_stress, Family.CALM, Source.SUMMARY, Shape.SCALAR, MetricUnit.NONE, Validity.DAY, scaleMax = 100.0),
        MetricDefinition("calories.active", R.string.m_calories, R.string.s_calories, Family.MOVE, Source.SUMMARY, Shape.SCALAR, MetricUnit.KCAL, Validity.DAY),
        MetricDefinition("distance.today", R.string.m_distance, R.string.s_distance, Family.MOVE, Source.SUMMARY, Shape.SCALAR, MetricUnit.METERS, Validity.DAY),
        MetricDefinition("floors.today", R.string.m_floors, R.string.s_floors, Family.MOVE, Source.SUMMARY, Shape.SCALAR, MetricUnit.FLOORS, Validity.DAY, hasGoal = true),
        MetricDefinition("hydration.today", R.string.m_hydration, R.string.s_hydration, Family.BODY, Source.SUMMARY, Shape.SCALAR, MetricUnit.MILLILITERS, Validity.DAY, hasGoal = true),
        MetricDefinition("intensity.today", R.string.m_intensity, R.string.s_intensity, Family.MOVE, Source.SUMMARY, Shape.SCALAR, MetricUnit.MINUTES, Validity.DAY),
        MetricDefinition("breathing.average", R.string.m_breathing, R.string.s_breathing, Family.BODY, Source.SUMMARY, Shape.SCALAR, MetricUnit.BREATHS, Validity.DAY),
        MetricDefinition("oxygen.average", R.string.m_oxygen, R.string.s_oxygen, Family.BODY, Source.SUMMARY, Shape.SCALAR, MetricUnit.PERCENT, Validity.DAY, scaleMax = 100.0),
        MetricDefinition("sleep.score", R.string.m_sleep_score, R.string.s_sleep_score, Family.NIGHT, Source.SLEEP, Shape.SCALAR, MetricUnit.NONE, Validity.NIGHT, scaleMax = 100.0),
        MetricDefinition("sleep.duration", R.string.m_sleep_duration, R.string.s_sleep_duration, Family.NIGHT, Source.SLEEP, Shape.SCALAR, MetricUnit.SECONDS, Validity.NIGHT, hasGoal = true),
        MetricDefinition("sleep.stages", R.string.m_sleep_stages, R.string.s_sleep_stages, Family.NIGHT, Source.SLEEP, Shape.STAGES, MetricUnit.SECONDS, Validity.NIGHT),
        MetricDefinition("hrv.night", R.string.m_hrv, R.string.s_hrv, Family.RECOVERY, Source.HRV, Shape.SCALAR, MetricUnit.MILLISECONDS, Validity.NIGHT, hasBand = true),
        MetricDefinition("hrv.week", R.string.m_hrv_week, R.string.s_hrv_week, Family.RECOVERY, Source.HRV, Shape.SCALAR, MetricUnit.MILLISECONDS, Validity.NIGHT, hasBand = true),
        MetricDefinition("workout.latest", R.string.m_workout, R.string.s_workout, Family.MOVE, Source.ACTIVITY, Shape.WORKOUT, MetricUnit.NONE, Validity.LATEST),
        MetricDefinition("workout.distance", R.string.m_workout_distance, R.string.s_distance, Family.MOVE, Source.ACTIVITY, Shape.SCALAR, MetricUnit.METERS, Validity.LATEST),
        MetricDefinition("workout.duration", R.string.m_workout_duration, R.string.s_duration, Family.MOVE, Source.ACTIVITY, Shape.SCALAR, MetricUnit.SECONDS, Validity.LATEST),
        MetricDefinition("workout.heart", R.string.m_workout_heart, R.string.s_heart, Family.HEART, Source.ACTIVITY, Shape.SCALAR, MetricUnit.BPM, Validity.LATEST),
        MetricDefinition("bodyBattery.day", R.string.m_energy_day, R.string.s_energy, Family.ENERGY, Source.ENERGY_DAY, Shape.SERIES, MetricUnit.NONE, Validity.DAY, scaleMax = 100.0),
        MetricDefinition("heart.day", R.string.m_heart_day, R.string.s_heart, Family.HEART, Source.HEART_DAY, Shape.SERIES, MetricUnit.BPM, Validity.DAY),
        MetricDefinition("steps.days", R.string.m_steps_days, R.string.s_steps, Family.MOVE, Source.DAYS_HISTORY, Shape.SERIES, MetricUnit.STEPS, Validity.LATEST, hasGoal = true),
        MetricDefinition("calories.days", R.string.m_calories_days, R.string.s_calories, Family.MOVE, Source.DAYS_HISTORY, Shape.SERIES, MetricUnit.KCAL, Validity.LATEST),
        MetricDefinition("resting.days", R.string.m_resting_days, R.string.s_resting, Family.HEART, Source.DAYS_HISTORY, Shape.SERIES, MetricUnit.BPM, Validity.LATEST),
        MetricDefinition("stress.days", R.string.m_stress_days, R.string.s_stress, Family.CALM, Source.DAYS_HISTORY, Shape.SERIES, MetricUnit.NONE, Validity.LATEST, scaleMax = 100.0),
        MetricDefinition("bodyBattery.days", R.string.m_energy_days, R.string.s_energy, Family.ENERGY, Source.DAYS_HISTORY, Shape.SERIES, MetricUnit.NONE, Validity.LATEST, scaleMax = 100.0),
        MetricDefinition("sleep.days", R.string.m_sleep_days, R.string.s_sleep_duration, Family.NIGHT, Source.SLEEP_HISTORY, Shape.SERIES, MetricUnit.SECONDS, Validity.LATEST),
        MetricDefinition("sleepScore.days", R.string.m_sleep_score_days, R.string.s_sleep_score, Family.NIGHT, Source.SLEEP_HISTORY, Shape.SERIES, MetricUnit.NONE, Validity.LATEST, scaleMax = 100.0),
        MetricDefinition("hrv.days", R.string.m_hrv_days, R.string.s_hrv, Family.RECOVERY, Source.HRV_HISTORY, Shape.SERIES, MetricUnit.MILLISECONDS, Validity.LATEST, hasBand = true),
        MetricDefinition("vo2max.latest", R.string.m_vo2max, R.string.s_vo2max, Family.RECOVERY, Source.VO2_MAX, Shape.SCALAR, MetricUnit.NONE, Validity.LATEST),
        MetricDefinition("fitnessAge.latest", R.string.m_fitness_age, R.string.s_fitness_age, Family.RECOVERY, Source.FITNESS_AGE, Shape.SCALAR, MetricUnit.YEARS, Validity.LATEST),
        MetricDefinition("weight.latest", R.string.m_weight, R.string.s_weight, Family.BODY, Source.WEIGHT, Shape.SCALAR, MetricUnit.KILOGRAMS, Validity.LATEST),
    )
    private val byId = all.associateBy { it.id }
    operator fun get(id: String?): MetricDefinition? = byId[id]
}
