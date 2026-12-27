package io.github.nasyaldnya.bodytiles.metrics

import androidx.annotation.StringRes
import io.github.nasyaldnya.bodytiles.R

enum class FactGroup(@StringRes val title: Int) {
    PACE(R.string.g_pace), EFFORT(R.string.g_effort), FORM(R.string.g_form), STRENGTH(R.string.g_strength), PLACE(R.string.g_place), BEST(R.string.g_best),
}

enum class FactKind { SPEED, TIME, BPM, WHOLE, DECIMAL, SIGNED, TEN, PERCENT, MILLILITERS, CENTIMETERS, MILLISECONDS, WATTS, CADENCE, HEIGHT, CELSIUS, BREATHS }

/**
 * One detail of a workout. [keys] are the names Garmin uses for it: the activity list and the
 * activity page spell many of them differently. The first one present wins.
 */
enum class Fact(@StringRes val title: Int, val group: FactGroup, val kind: FactKind, vararg val keys: String) {
    SPEED(R.string.f_speed, FactGroup.PACE, FactKind.SPEED, "averageSpeed"),
    MAX_SPEED(R.string.f_max_speed, FactGroup.PACE, FactKind.SPEED, "maxSpeed"),
    FLAT_SPEED(R.string.f_flat_speed, FactGroup.PACE, FactKind.SPEED, "avgGradeAdjustedSpeed"),
    MOVING(R.string.f_moving, FactGroup.PACE, FactKind.TIME, "movingDuration"),
    ELAPSED(R.string.f_elapsed, FactGroup.PACE, FactKind.TIME, "elapsedDuration"),
    STEPS(R.string.f_steps, FactGroup.PACE, FactKind.WHOLE, "steps"),

    AEROBIC(R.string.f_aerobic, FactGroup.EFFORT, FactKind.DECIMAL, "aerobicTrainingEffect", "trainingEffect"),
    ANAEROBIC(R.string.f_anaerobic, FactGroup.EFFORT, FactKind.DECIMAL, "anaerobicTrainingEffect"),
    BATTERY(R.string.f_battery, FactGroup.EFFORT, FactKind.SIGNED, "differenceBodyBattery"),
    RPE(R.string.f_rpe, FactGroup.EFFORT, FactKind.TEN, "directWorkoutRpe"),
    RECOVERY(R.string.f_recovery_hr, FactGroup.EFFORT, FactKind.BPM, "recoveryHeartRate"),
    THRESHOLD(R.string.f_threshold, FactGroup.EFFORT, FactKind.BPM, "lactateThresholdBpm", "lactateThresholdHeartRate"),
    VO2(R.string.f_vo2, FactGroup.EFFORT, FactKind.WHOLE, "vO2MaxValue"),
    STAMINA(R.string.f_stamina, FactGroup.EFFORT, FactKind.PERCENT, "beginPotentialStamina"),
    STAMINA_LOW(R.string.f_stamina_low, FactGroup.EFFORT, FactKind.PERCENT, "minAvailableStamina"),
    BREATHING(R.string.f_breathing, FactGroup.EFFORT, FactKind.BREATHS, "avgRespirationRate"),
    STRESS(R.string.f_stress, FactGroup.EFFORT, FactKind.WHOLE, "avgStress"),
    OXYGEN(R.string.f_oxygen, FactGroup.EFFORT, FactKind.PERCENT, "avgSpo2"),
    SWEAT(R.string.f_sweat, FactGroup.EFFORT, FactKind.MILLILITERS, "waterEstimated"),

    CADENCE(R.string.f_cadence, FactGroup.FORM, FactKind.CADENCE, "averageRunningCadenceInStepsPerMinute", "averageBikingCadenceInRevPerMinute", "averageRunCadence", "averageBikeCadence"),
    STRIDE(R.string.f_stride, FactGroup.FORM, FactKind.CENTIMETERS, "avgStrideLength", "strideLength"),
    OSCILLATION(R.string.f_oscillation, FactGroup.FORM, FactKind.CENTIMETERS, "avgVerticalOscillation", "verticalOscillation"),
    RATIO(R.string.f_ratio, FactGroup.FORM, FactKind.PERCENT, "avgVerticalRatio", "verticalRatio"),
    CONTACT(R.string.f_contact, FactGroup.FORM, FactKind.MILLISECONDS, "avgGroundContactTime", "groundContactTime"),
    POWER(R.string.f_power, FactGroup.FORM, FactKind.WATTS, "avgPower", "averagePower"),
    POWER_MAX(R.string.f_power_max, FactGroup.FORM, FactKind.WATTS, "maxPower"),
    POWER_NORM(R.string.f_power_norm, FactGroup.FORM, FactKind.WATTS, "normPower", "normalizedPower"),
    TSS(R.string.f_tss, FactGroup.FORM, FactKind.WHOLE, "trainingStressScore"),
    INTENSITY(R.string.f_intensity, FactGroup.FORM, FactKind.DECIMAL, "intensityFactor"),

    SETS(R.string.f_sets, FactGroup.STRENGTH, FactKind.WHOLE, "activeSets"),
    REPS(R.string.f_reps, FactGroup.STRENGTH, FactKind.WHOLE, "totalReps"),
    LENGTHS(R.string.f_lengths, FactGroup.STRENGTH, FactKind.WHOLE, "activeLengths", "numberOfActiveLengths"),
    STROKES(R.string.f_strokes, FactGroup.STRENGTH, FactKind.WHOLE, "strokes", "totalNumberOfStrokes"),
    SWOLF(R.string.f_swolf, FactGroup.STRENGTH, FactKind.WHOLE, "averageSwolf", "averageSWOLF"),

    DESCENT(R.string.f_descent, FactGroup.PLACE, FactKind.HEIGHT, "elevationLoss"),
    HIGH(R.string.f_high, FactGroup.PLACE, FactKind.HEIGHT, "maxElevation"),
    LOW(R.string.f_low, FactGroup.PLACE, FactKind.HEIGHT, "minElevation"),
    TEMPERATURE(R.string.f_temp, FactGroup.PLACE, FactKind.CELSIUS, "averageTemperature"),
    TEMPERATURE_LOW(R.string.f_temp_low, FactGroup.PLACE, FactKind.CELSIUS, "minTemperature"),
    TEMPERATURE_HIGH(R.string.f_temp_high, FactGroup.PLACE, FactKind.CELSIUS, "maxTemperature"),

    BEST_1K(R.string.f_best_1k, FactGroup.BEST, FactKind.TIME, "fastestSplit_1000"),
    BEST_MILE(R.string.f_best_mile, FactGroup.BEST, FactKind.TIME, "fastestSplit_1609"),
    BEST_5K(R.string.f_best_5k, FactGroup.BEST, FactKind.TIME, "fastestSplit_5000"),
    BEST_10K(R.string.f_best_10k, FactGroup.BEST, FactKind.TIME, "fastestSplit_10000"),
    BEST_HALF(R.string.f_best_half, FactGroup.BEST, FactKind.TIME, "fastestSplit_21098"),
    BEST_FULL(R.string.f_best_full, FactGroup.BEST, FactKind.TIME, "fastestSplit_42195"),
}
