package io.github.nasyaldnya.bodytiles.design

import io.github.nasyaldnya.bodytiles.metrics.MetricDefinition
import io.github.nasyaldnya.bodytiles.metrics.Metrics
import io.github.nasyaldnya.bodytiles.metrics.Shape

/** An immutable editing session. Every accepted step can be undone, and no step can produce an invalid design. */
data class EditorState(
    val design: WidgetDesign,
    val selected: String? = null,
    private val past: List<WidgetDesign> = emptyList(),
    private val future: List<WidgetDesign> = emptyList(),
) {
    val element: Element? get() = design.elements.firstOrNull { it.id == selected }
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    fun select(id: String?) = copy(selected = id)

    /** Returns this same state when the change is empty or would break the design. */
    fun change(next: WidgetDesign, select: String? = selected): EditorState =
        if (next == design || DesignCodec.validate(next) != null) this
        else EditorState(next, select, (past + design).takeLast(LIMIT), emptyList())

    fun undo() = if (past.isEmpty()) this else copy(design = past.last(), past = past.dropLast(1), future = future + design)
    fun redo() = if (future.isEmpty()) this else copy(design = future.last(), future = future.dropLast(1), past = past + design)

    fun update(id: String, edit: (Element) -> Element) = change(design.copy(elements = design.elements.map { if (it.id == id) edit(it) else it }))

    /** Moves an element. Landing exactly on one other element trades places with it. */
    fun move(id: String, x: Int, y: Int): EditorState {
        val e = design.elements.firstOrNull { it.id == id } ?: return this
        val moved = e.copy(x = x.coerceIn(0, design.grid.columns - e.w), y = y.coerceIn(0, design.grid.rows - e.h))
        if (moved == e) return this
        val direct = update(id) { moved }
        if (direct !== this) return direct
        val hit = design.elements.singleOrNull { it.id != id && it overlaps moved } ?: return this
        val swapped = hit.copy(x = e.x.coerceAtMost(design.grid.columns - hit.w), y = e.y.coerceAtMost(design.grid.rows - hit.h))
        return change(design.copy(elements = design.elements.map { if (it.id == id) moved else if (it.id == hit.id) swapped else it }))
    }

    fun resize(id: String, w: Int, h: Int) = update(id) {
        it.copy(w = w.coerceIn(1, design.grid.columns - it.x), h = h.coerceIn(1, design.grid.rows - it.y))
    }

    fun remove(id: String) = change(design.copy(elements = design.elements.filter { it.id != id }), select = null)

    /** Places a new element in the first free space, shrinking it as needed. Null means the card is full. */
    fun add(type: ElementType, text: String): EditorState? {
        val used = design.metricIds
        val metric = if (type == ElementType.TEXT) null else Metrics.offered(cycle = false).filter(type::accepts).let { all -> all.firstOrNull { it.id !in used } ?: all.first() }
        val id = generateSequence(1) { it + 1 }.map { "e$it" }.first { id -> design.elements.none { it.id == id } }
        val (columns, rows) = design.grid
        var w = if (type in WIDE) columns else (columns / 2).coerceAtLeast(1)
        var h = if (type == ElementType.TEXT) 1 else (rows / 2).coerceAtLeast(1)
        while (true) {
            for (y in 0..rows - h) for (x in 0..columns - w) {
                val candidate = Element(id, type, metric?.id, x, y, w, h, text = if (type == ElementType.TEXT) text else null)
                if (design.elements.none { it overlaps candidate }) return change(design.copy(elements = design.elements + candidate), select = id).takeIf { it !== this }
            }
            if (w == 1 && h == 1) return null
            if (w >= h && w > 1) w-- else h--
        }
    }

    /** Changes the reading and, when the current drawing cannot show it, picks one that can. */
    fun setMetric(id: String, metric: MetricDefinition) = update(id) { e ->
        e.copy(metric = metric.id, type = if (e.type.accepts(metric)) e.type else shapesFor(metric).first())
    }

    fun setBackdrop(type: BackdropType?): EditorState {
        if (type == null) return change(design.copy(backdrop = null))
        val current = Metrics[design.backdrop?.metric]?.takeIf(type::accepts)
        val metric = current ?: design.elements.firstNotNullOfOrNull { it.definition?.takeIf(type::accepts) } ?: Metrics.all.first(type::accepts)
        return change(design.copy(backdrop = Backdrop(type, metric.id)))
    }

    companion object {
        private const val LIMIT = 60
        private val WIDE = setOf(ElementType.RIBBON, ElementType.LINE, ElementType.SKYLINE, ElementType.WORKOUT, ElementType.TEXT)

        fun shapesFor(metric: MetricDefinition): List<ElementType> {
            val all = ElementType.entries.filter { it.accepts(metric) }
            // For a metric that is not a plain number, its own drawing is the better default.
            return if (metric.shape == Shape.SCALAR) all else all.sortedBy { it == ElementType.VALUE || it == ElementType.ICON }
        }

        fun blank(name: String, columns: Int, rows: Int, palette: Palette) =
            WidgetDesign(name = name, grid = Grid(columns, rows), theme = Theme(light = palette.light, dark = palette.dark))
    }
}
