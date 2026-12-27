package io.github.nasyaldnya.bodytiles.design

import io.github.nasyaldnya.bodytiles.metrics.MetricDefinition
import io.github.nasyaldnya.bodytiles.metrics.Metrics
import io.github.nasyaldnya.bodytiles.metrics.Shape
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

const val SCHEMA_VERSION = 1

/**
 * The single description of a widget. Templates, installed widgets, dashboard cards and shared
 * files all use it. It holds layout and metric names only, never readings or credentials.
 *
 * Coordinates start at the physical top left in every language, so a shared design keeps its layout.
 */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class WidgetDesign(
    @EncodeDefault val schemaVersion: Int = SCHEMA_VERSION,
    val name: String,
    val grid: Grid,
    val theme: Theme = Theme(),
    /** Optional full-card drawing beneath the elements. It is the only layer allowed to overlap. */
    val backdrop: Backdrop? = null,
    val showHeader: Boolean = true,
    val elements: List<Element> = emptyList(),
) {
    val metricIds: Set<String> get() = (elements.mapNotNull { it.metric } + listOfNotNull(backdrop?.metric)).toSet()
}

@Serializable
data class Grid(val columns: Int, val rows: Int)

@Serializable
data class Theme(
    val mode: ThemeMode = ThemeMode.SYSTEM,
    val light: Map<String, String> = Palettes.graphite.light,
    val dark: Map<String, String> = Palettes.graphite.dark,
    /** Card opacity in percent. */
    val opacity: Int = 100,
)

@Serializable
enum class ThemeMode {
    @SerialName("system") SYSTEM,
    @SerialName("light") LIGHT,
    @SerialName("dark") DARK,
}

@Serializable
data class Backdrop(val type: BackdropType, val metric: String, val color: String? = null)

@Serializable
enum class BackdropType {
    /** The day's curve becomes the surface of a filled card. */
    @SerialName("tide") TIDE,
    /** Progress traced along the card's own outline. */
    @SerialName("contour") CONTOUR,
}

@Serializable
data class Element(
    val id: String,
    val type: ElementType,
    val metric: String? = null,
    val x: Int,
    val y: Int,
    val w: Int,
    val h: Int,
    /** Theme role such as "accent" or "energy". Null follows the metric's family. */
    val color: String? = null,
    val align: Align = Align.START,
    val showLabel: Boolean = true,
    val showUnit: Boolean = true,
    /** Percentage of the automatic text size. */
    val textScale: Int = 100,
    val text: String? = null,
    /** Days shown by history charts. */
    val days: Int = 7,
)

@Serializable
enum class Align {
    @SerialName("start") START,
    @SerialName("center") CENTER,
    @SerialName("end") END,
}

@Serializable
enum class ElementType(val shapes: Set<Shape>) {
    @SerialName("value") VALUE(setOf(Shape.SCALAR, Shape.SERIES, Shape.STAGES)),
    @SerialName("text") TEXT(emptySet()),
    @SerialName("icon") ICON(setOf(Shape.SCALAR, Shape.SERIES, Shape.STAGES, Shape.WORKOUT)),
    @SerialName("ring") RING(setOf(Shape.SCALAR)),
    @SerialName("bar") BAR(setOf(Shape.SCALAR)),
    /** A field of dots that fills with the value. */
    @SerialName("grain") GRAIN(setOf(Shape.SCALAR)),
    /** An instrument scale centred on the current value. */
    @SerialName("vernier") VERNIER(setOf(Shape.SCALAR)),
    /** A balance that tilts away from the personal baseline. */
    @SerialName("plumb") PLUMB(setOf(Shape.SCALAR)),
    /** Sleep stages as one ribbon whose thickness is depth. */
    @SerialName("ribbon") RIBBON(setOf(Shape.STAGES)),
    @SerialName("line") LINE(setOf(Shape.SERIES)),
    @SerialName("skyline") SKYLINE(setOf(Shape.SERIES)),
    @SerialName("workout") WORKOUT(setOf(Shape.WORKOUT)),
    ;

    fun accepts(metric: MetricDefinition): Boolean = metric.shape in shapes && when (this) {
        RING, BAR, GRAIN -> metric.canShowProgress
        PLUMB -> metric.hasBand
        else -> true
    }
}

fun BackdropType.accepts(metric: MetricDefinition): Boolean = when (this) {
    BackdropType.TIDE -> metric.shape == Shape.SERIES || (metric.shape == Shape.SCALAR && metric.canShowProgress)
    BackdropType.CONTOUR -> metric.shape == Shape.SCALAR && metric.canShowProgress
}

val Element.definition: MetricDefinition? get() = Metrics[metric]
