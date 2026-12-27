package io.github.nasyaldnya.bodytiles.metrics

/** How a reading compares with its own scale, best first. Colour repeats this; words always say it too. */
enum class Level(val role: String) { BEST("level1"), GOOD("level2"), FAIR("level3"), POOR("level4") }

/** Only readings with a real better and worse have levels. Distance or weight never do. */
object Levels {
    /** Values where each level ends, from the bottom of the scale up. */
    private val stress = listOf(25.0 to Level.BEST, 50.0 to Level.GOOD, 75.0 to Level.FAIR, 100.0 to Level.POOR)
    private val energy = listOf(25.0 to Level.POOR, 50.0 to Level.FAIR, 75.0 to Level.GOOD, 100.0 to Level.BEST)
    /** Garmin's own words: poor below 60, fair below 80, good below 90. */
    private val sleep = listOf(59.0 to Level.POOR, 79.0 to Level.FAIR, 89.0 to Level.GOOD, 100.0 to Level.BEST)

    fun scale(id: String): List<Pair<Double, Level>>? = when (id) {
        "stress.average", "stress.max", "stress.days", "sleep.stress", "snapshot.stress" -> stress
        "bodyBattery.latest", "bodyBattery.wake", "bodyBattery.day", "bodyBattery.days" -> energy
        "sleep.score", "sleepScore.days" -> sleep
        else -> null
    }

    /** The level of [value], which may be any sample of [reading]. */
    fun of(metric: MetricDefinition, value: Double?, reading: Reading?): Level? {
        value ?: return null
        scale(metric.id)?.let { steps -> return steps.firstOrNull { value <= it.first }?.second ?: steps.last().second }
        return when (metric.id) {
            "hrv.night", "hrv.week" -> when (reading?.status) {
                "BALANCED" -> Level.GOOD
                "UNBALANCED" -> Level.FAIR
                "LOW", "POOR" -> Level.POOR
                else -> null
            }
            // A single night outside the usual range is a hint, not a verdict.
            "hrv.days" -> if (reading?.low == null || reading.high == null) null else if (value in reading.low..reading.high) Level.GOOD else Level.FAIR
            else -> null
        }
    }
}
