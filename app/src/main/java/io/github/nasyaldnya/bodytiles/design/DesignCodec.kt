package io.github.nasyaldnya.bodytiles.design

import io.github.nasyaldnya.bodytiles.metrics.Metrics
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

enum class DesignProblem { TOO_LARGE, DAMAGED, NEWER_VERSION, BAD_GRID, TOO_MANY_ELEMENTS, OUTSIDE_GRID, OVERLAP, DUPLICATE_ID, BAD_VALUE, WRONG_METRIC }

class DesignException(val problem: DesignProblem) : Exception(problem.name)

/** Reads and writes design files. Import treats every file as untrusted. */
object DesignCodec {
    const val MAX_BYTES = 64 * 1024
    const val MAX_ELEMENTS = 24
    const val MAX_GRID = 8
    const val MAX_TEXT = 80

    // Unknown fields are refused so that a file cannot smuggle data the app does not understand.
    private val strict = Json { ignoreUnknownKeys = false }
    private val pretty = Json { prettyPrint = true }

    fun encode(design: WidgetDesign): String = pretty.encodeToString(WidgetDesign.serializer(), design)

    fun decode(text: String): WidgetDesign {
        if (text.toByteArray().size > MAX_BYTES) throw DesignException(DesignProblem.TOO_LARGE)
        // The JSON parser recurses, so nesting is bounded before it runs. A real design is four levels deep.
        if (nesting(text) > MAX_DEPTH) throw DesignException(DesignProblem.DAMAGED)
        val design = try {
            val root = Json.parseToJsonElement(text) as? JsonObject ?: throw DesignException(DesignProblem.DAMAGED)
            val version = root["schemaVersion"]?.jsonPrimitive?.intOrNull ?: throw DesignException(DesignProblem.DAMAGED)
            if (version > SCHEMA_VERSION) throw DesignException(DesignProblem.NEWER_VERSION)
            strict.decodeFromJsonElement(WidgetDesign.serializer(), root)
        } catch (_: SerializationException) {
            throw DesignException(DesignProblem.DAMAGED)
        } catch (_: IllegalArgumentException) {
            throw DesignException(DesignProblem.DAMAGED)
        }
        validate(design)?.let { throw DesignException(it) }
        return design
    }

    /** Returns the first problem, or null. Unknown metrics are allowed and draw as "not supported". */
    fun validate(design: WidgetDesign): DesignProblem? {
        val grid = design.grid
        if (grid.columns !in 1..MAX_GRID || grid.rows !in 1..MAX_GRID) return DesignProblem.BAD_GRID
        if (design.elements.size > MAX_ELEMENTS) return DesignProblem.TOO_MANY_ELEMENTS
        if (design.name.length !in 1..MAX_TEXT || design.theme.opacity !in 0..100) return DesignProblem.BAD_VALUE
        val colors = design.theme.light + design.theme.dark
        if (design.theme.light.size > 24 || design.theme.dark.size > 24 || colors.any { !HEX.matches(it.value) || it.key.length > 24 }) return DesignProblem.BAD_VALUE
        if (design.elements.map { it.id }.toSet().size != design.elements.size) return DesignProblem.DUPLICATE_ID
        design.backdrop?.let { b ->
            if (b.metric.length > MAX_TEXT) return DesignProblem.BAD_VALUE
            Metrics[b.metric]?.let { if (!b.type.accepts(it)) return DesignProblem.WRONG_METRIC }
        }
        for (e in design.elements) {
            if (e.w < 1 || e.h < 1 || e.x < 0 || e.y < 0 || e.x > grid.columns - e.w || e.y > grid.rows - e.h) return DesignProblem.OUTSIDE_GRID
            if (e.id.length !in 1..40 || (e.text?.length ?: 0) > MAX_TEXT || (e.metric?.length ?: 0) > MAX_TEXT) return DesignProblem.BAD_VALUE
            if (e.textScale !in 50..200 || e.days !in 2..28) return DesignProblem.BAD_VALUE
            if (e.type != ElementType.TEXT && e.metric == null) return DesignProblem.WRONG_METRIC
            e.definition?.let { if (!e.type.accepts(it)) return DesignProblem.WRONG_METRIC }
        }
        val overlaps = design.elements.indices.any { i -> (i + 1 until design.elements.size).any { j -> design.elements[i] overlaps design.elements[j] } }
        return if (overlaps) DesignProblem.OVERLAP else null
    }

    private fun nesting(text: String): Int {
        var depth = 0
        var deepest = 0
        for (c in text) when (c) {
            '{', '[' -> deepest = maxOf(deepest, ++depth)
            '}', ']' -> depth--
        }
        return deepest
    }

    private const val MAX_DEPTH = 32
    private val HEX = Regex("#[0-9A-Fa-f]{6}")
}

infix fun Element.overlaps(other: Element): Boolean =
    x < other.x + other.w && other.x < x + w && y < other.y + other.h && other.y < y + h
