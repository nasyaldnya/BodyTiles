package io.github.nasyaldnya.bodytiles.design

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import io.github.nasyaldnya.bodytiles.R
import java.util.Locale

/** A built-in starting point. [cellsWide] and [cellsHigh] are the home-screen size it is drawn for. */
data class Template(val id: String, @StringRes val name: Int, val cellsWide: Int, val cellsHigh: Int, private val base: WidgetDesign) {
    fun design(context: Context) = base.copy(name = context.getString(name))
}

object Templates {
    private fun theme(p: Palette) = Theme(light = p.light, dark = p.dark)
    private fun e(id: String, type: ElementType, metric: String, x: Int, y: Int, w: Int, h: Int, align: Align = Align.START, days: Int = 7, label: Boolean = true, scale: Int = 100, unit: Boolean = true) =
        Element(id, type, metric, x, y, w, h, align = align, days = days, showLabel = label, textScale = scale, showUnit = unit)

    val all: List<Template> = listOf(
        Template(
            "tide", R.string.t_tide, 2, 2,
            WidgetDesign(
                name = "tide", grid = Grid(4, 4), theme = theme(Palettes.abyss),
                backdrop = Backdrop(BackdropType.TIDE, "bodyBattery.day"),
                elements = listOf(e("a", ElementType.VALUE, "bodyBattery.latest", 0, 0, 4, 2)),
            ),
        ),
        Template(
            "contour", R.string.t_contour, 2, 2,
            WidgetDesign(
                name = "contour", grid = Grid(4, 4), theme = theme(Palettes.sand),
                backdrop = Backdrop(BackdropType.CONTOUR, "steps.today"),
                elements = listOf(e("a", ElementType.VALUE, "steps.today", 0, 0, 4, 4)),
            ),
        ),
        Template(
            "today", R.string.t_today, 4, 2,
            WidgetDesign(
                name = "today", grid = Grid(8, 4), theme = theme(Palettes.graphite),
                elements = listOf(
                    e("a", ElementType.RING, "bodyBattery.latest", 0, 0, 3, 4, Align.CENTER),
                    e("b", ElementType.BAR, "steps.today", 3, 0, 5, 2),
                    e("c", ElementType.VERNIER, "heart.resting", 3, 2, 5, 2),
                ),
            ),
        ),
        Template(
            "night", R.string.t_night, 4, 2,
            WidgetDesign(
                name = "night", grid = Grid(8, 4), theme = theme(Palettes.dusk),
                elements = listOf(
                    e("a", ElementType.VALUE, "sleep.score", 0, 0, 3, 2),
                    e("b", ElementType.VALUE, "hrv.night", 3, 0, 5, 2),
                    e("c", ElementType.RIBBON, "sleep.stages", 0, 2, 8, 2, label = false),
                ),
            ),
        ),
        Template(
            "balance", R.string.t_balance, 2, 2,
            WidgetDesign(
                name = "balance", grid = Grid(4, 4), theme = theme(Palettes.dusk),
                elements = listOf(e("a", ElementType.PLUMB, "hrv.night", 0, 0, 4, 4)),
            ),
        ),
        Template(
            "calm", R.string.t_calm, 2, 2,
            WidgetDesign(
                name = "calm", grid = Grid(4, 4), theme = theme(Palettes.graphite),
                elements = listOf(e("a", ElementType.GRAIN, "stress.average", 0, 0, 4, 4)),
            ),
        ),
        Template(
            "workout", R.string.t_workout, 4, 2,
            WidgetDesign(
                name = "workout", grid = Grid(8, 4), theme = theme(Palettes.sand),
                elements = listOf(e("a", ElementType.WORKOUT, "workout.latest", 0, 0, 8, 4)),
            ),
        ),
        Template(
            "pulse", R.string.t_pulse, 4, 2,
            WidgetDesign(
                name = "pulse", grid = Grid(8, 4), theme = theme(Palettes.rose),
                elements = listOf(e("a", ElementType.LINE, "heart.day", 0, 0, 8, 4)),
            ),
        ),
        Template(
            "morning", R.string.t_morning, 4, 4,
            WidgetDesign(
                name = "morning", grid = Grid(8, 8), theme = theme(Palettes.graphite),
                elements = listOf(
                    e("a", ElementType.VALUE, "sleep.score", 0, 0, 3, 2),
                    e("b", ElementType.VALUE, "sleep.duration", 3, 0, 5, 2),
                    e("c", ElementType.RIBBON, "sleep.stages", 0, 2, 8, 3, label = false),
                    e("d", ElementType.PLUMB, "hrv.night", 0, 5, 4, 3),
                    e("f", ElementType.GRAIN, "bodyBattery.latest", 4, 5, 4, 3),
                ),
            ),
        ),
        Template(
            "week", R.string.t_week, 4, 4,
            WidgetDesign(
                name = "week", grid = Grid(8, 8), theme = theme(Palettes.graphite),
                elements = listOf(
                    e("a", ElementType.SKYLINE, "steps.days", 0, 0, 8, 4),
                    e("b", ElementType.SKYLINE, "sleep.days", 0, 4, 4, 4),
                    e("c", ElementType.LINE, "hrv.days", 4, 4, 4, 4),
                ),
            ),
        ),
    )

    private var titles: Map<String, Int>? = null

    /** A placed design keeps the name it was given. A built-in name is shown in the language of today, not of that day. */
    fun title(context: Context, name: String): String {
        val known = titles ?: listOf("en", "ar", "zh", "ja").flatMap { tag ->
            val config = Configuration(context.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
            val localized = context.createConfigurationContext(config)
            all.map { localized.getString(it.name) to it.name }
        }.toMap().also { titles = it }
        return known[name]?.let(context::getString) ?: name
    }

    operator fun get(id: String?): Template? = all.firstOrNull { it.id == id }
}
