package io.github.nasyaldnya.bodytiles.design

import io.github.nasyaldnya.bodytiles.metrics.MetricDefinition
import io.github.nasyaldnya.bodytiles.metrics.Metrics
import io.github.nasyaldnya.bodytiles.metrics.Shape

/** Dashboard card footprints. Two small cards share a row. */
enum class CardSize(val full: Boolean, val aspect: Float) { SMALL(false, 1f), WIDE(true, 2.05f), LARGE(true, 1.12f) }

/** Chooses the drawing that explains a metric best at a given size. */
object Cards {
    /** Metric whose 28-day history accompanies a daily value. */
    val historyOf = mapOf(
        "bodyBattery.latest" to "bodyBattery.days", "bodyBattery.day" to "bodyBattery.days", "steps.today" to "steps.days",
        "heart.resting" to "resting.days", "heart.day" to "resting.days", "stress.average" to "stress.days", "calories.active" to "calories.days",
        "sleep.score" to "sleepScore.days", "sleep.duration" to "sleep.days", "sleep.stages" to "sleep.days", "hrv.night" to "hrv.days", "hrv.week" to "hrv.days",
        "oxygen.average" to "oxygen.days", "oxygen.day" to "oxygen.days", "breathing.average" to "breathing.days", "hydration.today" to "hydration.days",
        "food.calories" to "food.days",
    )

    /** Readings whose page also lists these. Each appears only when Garmin sent it. */
    fun related(id: String): List<String> = when (id.substringBefore('.')) {
        "bodyBattery" -> listOf("bodyBattery.charged", "bodyBattery.drained", "bodyBattery.wake")
        "steps", "distance", "floors", "intensity", "active", "sedentary" -> listOf("steps.today", "distance.today", "floors.today", "active.time", "sedentary.time", "intensity.today")
        "calories" -> listOf("calories.active", "calories.total", "food.calories")
        "heart", "resting" -> listOf("heart.resting", "heart.max", "heart.min", "sleep.heart")
        "stress" -> listOf("stress.max", "stress.rest", "sleep.stress")
        "sleep", "sleepScore" -> listOf("sleep.nap", "sleep.awakenings", "sleep.heart", "sleep.stress", "sleep.breathing", "sleep.oxygen", "sleep.need", "sleep.bedtime")
        "hrv" -> listOf("hrv.week", "hrv.peak")
        "oxygen", "altitude" -> listOf("oxygen.average", "oxygen.low", "sleep.oxygen", "oxygen.week", "altitude.average")
        "breathing" -> listOf("sleep.breathing", "snapshot.breathing")
        "weight" -> listOf("weight.goal", "weight.fat", "weight.muscle", "weight.water", "weight.bone", "weight.bmi", "weight.visceral", "weight.metabolicAge")
        "food" -> listOf("food.protein", "food.carbs", "food.fat", "calories.total")
        "snapshot" -> listOf("snapshot.heart", "snapshot.hrv", "snapshot.stress", "snapshot.breathing", "snapshot.oxygen")
        "cycle" -> listOf("cycle.next")
        else -> emptyList()
    }.filter { it != id }

    /** Not every account or watch has these, so an empty one stays off the page instead of showing a blank card. */
    val optional = setOf("food.calories", "food.protein", "food.carbs", "food.fat", "oxygen.day", "oxygen.week", "weight.goal", "weight.fat", "weight.muscle", "weight.water", "weight.bone", "weight.bmi", "weight.visceral", "weight.metabolicAge", "snapshot.heart", "snapshot.hrv", "snapshot.stress", "snapshot.breathing", "snapshot.oxygen", "sleep.nap", "altitude.average", "cycle.day", "cycle.next")

    /** Metrics offered as cards. Pure history metrics appear through the wide form of their daily metric. */
    val offered: List<MetricDefinition> = Metrics.all.filter { !it.id.endsWith(".days") && it.id !in setOf("hrv.week", "workout.distance", "workout.duration", "workout.heart") }

    /** Cards that arrived after the first release, added once to dashboards arranged before them. */
    const val VERSION = 2
    val added = listOf("active.time", "sleep.bedtime", "food.calories", "oxygen.day", "weight.fat", "snapshot.heart")

    val defaults: List<Pair<String, CardSize>> = listOf(
        "bodyBattery.latest" to CardSize.SMALL, "steps.today" to CardSize.SMALL,
        "sleep.score" to CardSize.WIDE,
        "hrv.night" to CardSize.SMALL, "heart.resting" to CardSize.SMALL,
        "heart.day" to CardSize.WIDE,
        "workout.latest" to CardSize.WIDE,
        "stress.average" to CardSize.SMALL, "calories.active" to CardSize.SMALL,
        "floors.today" to CardSize.SMALL, "hydration.today" to CardSize.SMALL,
        "distance.today" to CardSize.SMALL, "intensity.today" to CardSize.SMALL,
        "vo2max.latest" to CardSize.SMALL, "fitnessAge.latest" to CardSize.SMALL,
        "oxygen.average" to CardSize.SMALL, "breathing.average" to CardSize.SMALL,
        "active.time" to CardSize.SMALL, "sleep.bedtime" to CardSize.SMALL,
        "weight.latest" to CardSize.WIDE,
        "food.calories" to CardSize.WIDE,
        "oxygen.day" to CardSize.WIDE,
        "weight.fat" to CardSize.SMALL, "snapshot.heart" to CardSize.SMALL,
    )

    fun design(metric: MetricDefinition, size: CardSize, name: String, palette: Palette, rtl: Boolean = false): WidgetDesign {
        val history = historyOf[metric.id]
        val days = if (size == CardSize.LARGE) 28 else 7
        fun e(id: String, type: ElementType, of: String, x: Int, y: Int, w: Int, h: Int, label: Boolean = true) =
            Element(id, type, of, x, y, w, h, days = days, showLabel = label)
        fun single(type: ElementType, of: String = metric.id) = listOf(e("a", type, of, 0, 0, 4, 4))
        var backdrop: Backdrop? = null
        val elements: List<Element> = when {
            metric.shape == Shape.WORKOUT -> single(ElementType.WORKOUT)
            metric.id in setOf("sleep.score", "sleep.duration", "sleep.stages") && size != CardSize.SMALL -> {
                val top = listOf(
                    e("a", ElementType.VALUE, "sleep.score", 0, 0, 3, 2), e("b", ElementType.VALUE, "sleep.duration", 3, 0, 5, 2),
                    e("c", ElementType.RIBBON, "sleep.stages", 0, 2, 8, 2, label = false),
                )
                if (size == CardSize.LARGE) top + e("d", ElementType.SKYLINE, "sleep.days", 0, 4, 8, 4) else top
            }
            metric.id == "food.calories" && size == CardSize.WIDE -> listOf(
                e("a", ElementType.VALUE, metric.id, 0, 0, 3, 6),
                e("b", ElementType.BAR, "food.protein", 3, 0, 5, 2), e("c", ElementType.BAR, "food.carbs", 3, 2, 5, 2), e("d", ElementType.BAR, "food.fat", 3, 4, 5, 2),
            )
            metric.id == "snapshot.heart" && size != CardSize.SMALL -> listOf(
                e("a", ElementType.VALUE, "snapshot.heart", 0, 0, 4, 2), e("b", ElementType.VALUE, "snapshot.hrv", 4, 0, 4, 2),
                e("c", ElementType.VALUE, "snapshot.stress", 0, 2, 4, 2), e("d", ElementType.VALUE, "snapshot.breathing", 4, 2, 4, 2),
            )
            metric.shape == Shape.STAGES -> single(ElementType.RIBBON)
            metric.id == "bodyBattery.latest" && size == CardSize.SMALL -> {
                backdrop = Backdrop(BackdropType.TIDE, "bodyBattery.day")
                listOf(e("a", ElementType.VALUE, metric.id, 0, 0, 4, 2))
            }
            metric.id == "bodyBattery.latest" && size == CardSize.WIDE -> single(ElementType.LINE, "bodyBattery.day")
            metric.shape == Shape.SERIES -> single(ElementType.LINE)
            size == CardSize.SMALL && metric.hasGoal && metric.id == "steps.today" -> {
                backdrop = Backdrop(BackdropType.CONTOUR, metric.id)
                single(ElementType.VALUE)
            }
            size == CardSize.SMALL && metric.hasBand -> single(ElementType.PLUMB)
            size == CardSize.SMALL && metric.id == "heart.resting" -> single(ElementType.VERNIER)
            size == CardSize.SMALL && metric.canShowProgress -> if (metric.hasGoal) listOf(e("a", ElementType.RING, metric.id, 0, 0, 4, 4).copy(align = Align.CENTER)) else single(ElementType.GRAIN)
            metric.id == "calories.active" && size == CardSize.SMALL ->
                listOf(e("a", ElementType.VALUE, metric.id, 0, 0, 4, 2, label = false), e("b", ElementType.SKYLINE, "calories.days", 0, 2, 4, 2, label = false))
            // Today's reading leads; its history stands below as context.
            size != CardSize.SMALL && history != null -> {
                val chart = if (metric.hasBand || metric.id in setOf("heart.resting", "oxygen.average", "breathing.average")) ElementType.LINE else ElementType.SKYLINE
                if (size == CardSize.LARGE) listOf(e("a", ElementType.VALUE, metric.id, 0, 0, 8, 3), e("b", chart, history, 0, 3, 8, 5, label = false))
                else listOf(e("a", ElementType.VALUE, metric.id, 0, 0, 3, 4), e("b", chart, history, 3, 0, 5, 4, label = false))
            }
            else -> single(ElementType.VALUE)
        }
        val columns = elements.maxOf { it.x + it.w }
        val rows = elements.maxOf { it.y + it.h }.coerceAtLeast(4)
        // When the first of several readings names itself, a title would only repeat it.
        val header = elements.size == 1 || !elements[0].showLabel
        return WidgetDesign(name = name, showHeader = header, grid = Grid(columns, rows), theme = Theme(light = palette.light, dark = palette.dark), backdrop = backdrop,
            // Shared designs never mirror, but an automatic card starts where its reader starts.
            elements = if (rtl) elements.map { it.copy(x = columns - it.x - it.w) } else elements)
    }
}
