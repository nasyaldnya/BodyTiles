package io.github.nasyaldnya.bodytiles.metrics

import androidx.annotation.StringRes
import io.github.nasyaldnya.bodytiles.R
import kotlinx.serialization.Serializable

/** One Garmin request. Metrics that share a source never cause a second request. */
enum class Source {
    SUMMARY, SLEEP, HRV, ACTIVITY, ENERGY_DAY, HEART_DAY, DAYS_HISTORY, SLEEP_HISTORY, HRV_HISTORY, VO2_MAX, FITNESS_AGE, WEIGHT,
    HYDRATION_HISTORY, NUTRITION, WEIGHT_GOAL, ACCLIMATION, SNAPSHOT, HEART_ZONES, PROFILE, CYCLE,
}

/** Groups metrics by meaning. Each family owns one hue across every widget and screen. */
enum class Family(val role: String, @StringRes val title: Int) {
    ENERGY("energy", R.string.fam_energy), MOVE("move", R.string.fam_move), HEART("heart", R.string.fam_heart), NIGHT("night", R.string.fam_night),
    RECOVERY("recovery", R.string.fam_recovery), CALM("calm", R.string.fam_calm), BODY("body", R.string.fam_body),
}

/** What a reading looks like, which decides the elements able to draw it. */
enum class Shape { SCALAR, STAGES, SERIES, WORKOUT }

enum class MetricUnit { NONE, STEPS, BPM, KCAL, METERS, FLOORS, MILLILITERS, MINUTES, SECONDS, MILLISECONDS, BREATHS, PERCENT, YEARS, KILOGRAMS, GRAMS, SHARE, ALTITUDE, CLOCK }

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
    /** Everything else Garmin measured, keyed by [Fact] name. */
    val facts: Map<String, Double> = emptyMap(),
    /** What the workout trained, such as "TEMPO". */
    val effect: String? = null,
    val record: Boolean = false,
    val place: String? = null,
    val sets: List<ExerciseSet> = emptyList(),
    val splits: List<Split> = emptyList(),
    /** The structured plan that was followed, if any. */
    val plan: String? = null,
    val steps: List<Step> = emptyList(),
)

/** Strength work. Weights are kilograms. */
@Serializable
data class ExerciseSet(val name: String, val sets: Int? = null, val reps: Int? = null, val maxWeight: Double? = null, val volume: Double? = null)

@Serializable
data class Split(val type: String, val count: Int? = null, val distance: Double? = null, val duration: Double? = null, val speed: Double? = null, val heart: Double? = null)

/** One instruction of a planned workout, in Garmin's own encoding. */
@Serializable
data class Step(
    val name: String? = null, val intensity: String? = null,
    val ends: String? = null, val amount: Double? = null,
    val target: String? = null, val zone: Double? = null, val low: Double? = null, val high: Double? = null,
)

/** Something inside a day: a charge or drain of energy, or a meal. */
@Serializable
data class Event(val kind: String, val label: String? = null, val value: Double? = null, val start: String? = null, val seconds: Double? = null)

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
    val events: List<Event> = emptyList(),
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
        MetricDefinition("bodyBattery.charged", R.string.m_energy_charged, R.string.s_energy_charged, Family.ENERGY, Source.SUMMARY, Shape.SCALAR, MetricUnit.NONE, Validity.DAY),
        MetricDefinition("bodyBattery.drained", R.string.m_energy_drained, R.string.s_energy_drained, Family.ENERGY, Source.SUMMARY, Shape.SCALAR, MetricUnit.NONE, Validity.DAY),
        MetricDefinition("bodyBattery.wake", R.string.m_energy_wake, R.string.s_energy_wake, Family.ENERGY, Source.SUMMARY, Shape.SCALAR, MetricUnit.NONE, Validity.DAY, scaleMax = 100.0),
        MetricDefinition("calories.total", R.string.m_calories_total, R.string.s_calories_total, Family.MOVE, Source.SUMMARY, Shape.SCALAR, MetricUnit.KCAL, Validity.DAY),
        MetricDefinition("active.time", R.string.m_active, R.string.s_active, Family.MOVE, Source.SUMMARY, Shape.SCALAR, MetricUnit.SECONDS, Validity.DAY),
        MetricDefinition("sedentary.time", R.string.m_sedentary, R.string.s_sedentary, Family.MOVE, Source.SUMMARY, Shape.SCALAR, MetricUnit.SECONDS, Validity.DAY),
        MetricDefinition("heart.max", R.string.m_heart_max, R.string.s_heart_max, Family.HEART, Source.SUMMARY, Shape.SCALAR, MetricUnit.BPM, Validity.DAY),
        MetricDefinition("heart.min", R.string.m_heart_min, R.string.s_heart_min, Family.HEART, Source.SUMMARY, Shape.SCALAR, MetricUnit.BPM, Validity.DAY),
        MetricDefinition("stress.max", R.string.m_stress_max, R.string.s_stress_max, Family.CALM, Source.SUMMARY, Shape.SCALAR, MetricUnit.NONE, Validity.DAY, scaleMax = 100.0),
        MetricDefinition("stress.rest", R.string.m_stress_rest_time, R.string.s_stress_rest_time, Family.CALM, Source.SUMMARY, Shape.SCALAR, MetricUnit.SECONDS, Validity.DAY),
        MetricDefinition("oxygen.low", R.string.m_oxygen_low, R.string.s_oxygen_low, Family.BODY, Source.SUMMARY, Shape.SCALAR, MetricUnit.PERCENT, Validity.DAY, scaleMax = 100.0),
        MetricDefinition("altitude.average", R.string.m_altitude, R.string.s_altitude, Family.BODY, Source.SUMMARY, Shape.SCALAR, MetricUnit.ALTITUDE, Validity.DAY),
        MetricDefinition("sleep.nap", R.string.m_nap, R.string.s_nap, Family.NIGHT, Source.SLEEP, Shape.SCALAR, MetricUnit.SECONDS, Validity.DAY),
        MetricDefinition("sleep.awakenings", R.string.m_awakenings, R.string.s_awakenings, Family.NIGHT, Source.SLEEP, Shape.SCALAR, MetricUnit.NONE, Validity.NIGHT),
        MetricDefinition("sleep.heart", R.string.m_sleep_heart, R.string.s_sleep_heart, Family.HEART, Source.SLEEP, Shape.SCALAR, MetricUnit.BPM, Validity.NIGHT),
        MetricDefinition("sleep.stress", R.string.m_sleep_stress, R.string.s_sleep_stress, Family.CALM, Source.SLEEP, Shape.SCALAR, MetricUnit.NONE, Validity.NIGHT, scaleMax = 100.0),
        MetricDefinition("sleep.breathing", R.string.m_sleep_breathing, R.string.s_sleep_breathing, Family.BODY, Source.SLEEP, Shape.SCALAR, MetricUnit.BREATHS, Validity.NIGHT),
        MetricDefinition("sleep.oxygen", R.string.m_sleep_oxygen, R.string.s_sleep_oxygen, Family.BODY, Source.SLEEP, Shape.SCALAR, MetricUnit.PERCENT, Validity.NIGHT, scaleMax = 100.0),
        MetricDefinition("sleep.need", R.string.m_sleep_need, R.string.s_sleep_need, Family.NIGHT, Source.SLEEP, Shape.SCALAR, MetricUnit.SECONDS, Validity.NIGHT),
        MetricDefinition("sleep.bedtime", R.string.m_bedtime, R.string.s_bedtime, Family.NIGHT, Source.SLEEP, Shape.SCALAR, MetricUnit.CLOCK, Validity.NIGHT),
        MetricDefinition("hrv.peak", R.string.m_hrv_peak, R.string.s_hrv_peak, Family.RECOVERY, Source.HRV, Shape.SCALAR, MetricUnit.MILLISECONDS, Validity.NIGHT),
        MetricDefinition("oxygen.day", R.string.m_oxygen_day, R.string.s_oxygen_day, Family.BODY, Source.ACCLIMATION, Shape.SERIES, MetricUnit.PERCENT, Validity.DAY),
        MetricDefinition("oxygen.week", R.string.m_oxygen_week, R.string.s_oxygen_week, Family.BODY, Source.ACCLIMATION, Shape.SCALAR, MetricUnit.PERCENT, Validity.LATEST, scaleMax = 100.0),
        MetricDefinition("oxygen.days", R.string.m_oxygen_days, R.string.s_oxygen_days, Family.BODY, Source.DAYS_HISTORY, Shape.SERIES, MetricUnit.PERCENT, Validity.LATEST),
        MetricDefinition("breathing.days", R.string.m_breathing_days, R.string.s_breathing_days, Family.BODY, Source.DAYS_HISTORY, Shape.SERIES, MetricUnit.BREATHS, Validity.LATEST),
        MetricDefinition("hydration.days", R.string.m_hydration_days, R.string.s_hydration_days, Family.BODY, Source.HYDRATION_HISTORY, Shape.SERIES, MetricUnit.MILLILITERS, Validity.LATEST, hasGoal = true),
        MetricDefinition("food.calories", R.string.m_food, R.string.s_food, Family.BODY, Source.NUTRITION, Shape.SCALAR, MetricUnit.KCAL, Validity.DAY, hasGoal = true),
        MetricDefinition("food.protein", R.string.m_protein, R.string.s_protein, Family.BODY, Source.NUTRITION, Shape.SCALAR, MetricUnit.GRAMS, Validity.DAY, hasGoal = true),
        MetricDefinition("food.carbs", R.string.m_carbs, R.string.s_carbs, Family.BODY, Source.NUTRITION, Shape.SCALAR, MetricUnit.GRAMS, Validity.DAY, hasGoal = true),
        MetricDefinition("food.fat", R.string.m_food_fat, R.string.s_food_fat, Family.BODY, Source.NUTRITION, Shape.SCALAR, MetricUnit.GRAMS, Validity.DAY, hasGoal = true),
        MetricDefinition("food.days", R.string.m_food_days, R.string.s_food_days, Family.BODY, Source.DAYS_HISTORY, Shape.SERIES, MetricUnit.KCAL, Validity.LATEST),
        MetricDefinition("weight.fat", R.string.m_body_fat, R.string.s_body_fat, Family.BODY, Source.WEIGHT, Shape.SCALAR, MetricUnit.SHARE, Validity.LATEST),
        MetricDefinition("weight.muscle", R.string.m_muscle, R.string.s_muscle, Family.BODY, Source.WEIGHT, Shape.SCALAR, MetricUnit.KILOGRAMS, Validity.LATEST),
        MetricDefinition("weight.water", R.string.m_body_water, R.string.s_body_water, Family.BODY, Source.WEIGHT, Shape.SCALAR, MetricUnit.SHARE, Validity.LATEST),
        MetricDefinition("weight.bone", R.string.m_bone, R.string.s_bone, Family.BODY, Source.WEIGHT, Shape.SCALAR, MetricUnit.KILOGRAMS, Validity.LATEST),
        MetricDefinition("weight.bmi", R.string.m_bmi, R.string.s_bmi, Family.BODY, Source.WEIGHT, Shape.SCALAR, MetricUnit.NONE, Validity.LATEST),
        MetricDefinition("weight.visceral", R.string.m_visceral, R.string.s_visceral, Family.BODY, Source.WEIGHT, Shape.SCALAR, MetricUnit.NONE, Validity.LATEST),
        MetricDefinition("weight.metabolicAge", R.string.m_metabolic_age, R.string.s_metabolic_age, Family.BODY, Source.WEIGHT, Shape.SCALAR, MetricUnit.YEARS, Validity.LATEST),
        MetricDefinition("weight.goal", R.string.m_weight_goal, R.string.s_weight_goal, Family.BODY, Source.WEIGHT_GOAL, Shape.SCALAR, MetricUnit.KILOGRAMS, Validity.LATEST),
        MetricDefinition("snapshot.heart", R.string.m_snapshot, R.string.s_snapshot, Family.HEART, Source.SNAPSHOT, Shape.SCALAR, MetricUnit.BPM, Validity.LATEST),
        MetricDefinition("snapshot.hrv", R.string.m_snapshot_hrv, R.string.s_snapshot_hrv, Family.RECOVERY, Source.SNAPSHOT, Shape.SCALAR, MetricUnit.MILLISECONDS, Validity.LATEST),
        MetricDefinition("snapshot.stress", R.string.m_snapshot_stress, R.string.s_snapshot_stress, Family.CALM, Source.SNAPSHOT, Shape.SCALAR, MetricUnit.NONE, Validity.LATEST, scaleMax = 100.0),
        MetricDefinition("snapshot.breathing", R.string.m_snapshot_breathing, R.string.s_snapshot_breathing, Family.BODY, Source.SNAPSHOT, Shape.SCALAR, MetricUnit.BREATHS, Validity.LATEST),
        MetricDefinition("snapshot.oxygen", R.string.m_snapshot_oxygen, R.string.s_snapshot_oxygen, Family.BODY, Source.SNAPSHOT, Shape.SCALAR, MetricUnit.PERCENT, Validity.LATEST, scaleMax = 100.0),
        MetricDefinition("cycle.day", R.string.m_cycle, R.string.s_cycle, Family.BODY, Source.CYCLE, Shape.SCALAR, MetricUnit.NONE, Validity.DAY, hasGoal = true),
        MetricDefinition("cycle.next", R.string.m_cycle_next, R.string.s_cycle_next, Family.BODY, Source.CYCLE, Shape.SCALAR, MetricUnit.NONE, Validity.DAY),
    )
    private val byId = all.associateBy { it.id }

    /** Menstrual data is fetched, offered and drawn only after the user asks for it in settings. */
    fun offered(cycle: Boolean): List<MetricDefinition> = if (cycle) all else all.filter { it.source != Source.CYCLE }

    operator fun get(id: String?): MetricDefinition? = byId[id]
}
