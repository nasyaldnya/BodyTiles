package io.github.nasyaldnya.bodytiles.render

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.View
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.ColorUtils
import io.github.nasyaldnya.bodytiles.R
import io.github.nasyaldnya.bodytiles.design.Align
import io.github.nasyaldnya.bodytiles.design.BackdropType
import io.github.nasyaldnya.bodytiles.design.Element
import io.github.nasyaldnya.bodytiles.design.ElementType
import io.github.nasyaldnya.bodytiles.design.Palettes
import io.github.nasyaldnya.bodytiles.design.WidgetDesign
import io.github.nasyaldnya.bodytiles.metrics.Formatter
import io.github.nasyaldnya.bodytiles.metrics.Level
import io.github.nasyaldnya.bodytiles.metrics.Levels
import io.github.nasyaldnya.bodytiles.metrics.MetricDefinition
import io.github.nasyaldnya.bodytiles.metrics.Metrics
import io.github.nasyaldnya.bodytiles.metrics.Part
import io.github.nasyaldnya.bodytiles.metrics.Reading
import io.github.nasyaldnya.bodytiles.metrics.Shape
import io.github.nasyaldnya.bodytiles.metrics.Shown
import io.github.nasyaldnya.bodytiles.metrics.show
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

data class RenderRequest(
    val design: WidgetDesign,
    val readings: Map<String, Reading>,
    val width: Int,
    val height: Int,
    val density: Float,
    val fontScale: Float,
    val dark: Boolean,
    /** Card corner radius in pixels. */
    val radius: Float,
    val now: Long,
    val zone: ZoneId,
    val demo: Boolean = false,
    /** Installed widgets show a refresh glyph; cards inside the app do not. */
    val refreshable: Boolean = true,
    /** Replaces the time in the header, for example "Reconnect Garmin". */
    val notice: String? = null,
)

/** [content] and the cell pitch let the editor translate a finger position into grid cells. */
class Rendered(val bitmap: Bitmap, val description: String, val bounds: Map<String, RectF>, val content: RectF, val pitchX: Float, val pitchY: Float)

/**
 * Draws a design. The editor, the dashboard and installed widgets all call this one function,
 * so a preview cannot drift from the widget it promises.
 */
class Renderer(private val context: Context) {
    private val typeface: Typeface = ResourcesCompat.getFont(context, R.font.readex_pro) ?: Typeface.DEFAULT

    fun render(request: RenderRequest): Rendered {
        val bitmap = Bitmap.createBitmap(max(1, request.width), max(1, request.height), Bitmap.Config.ARGB_8888)
        return Pass(Canvas(bitmap), request).run(bitmap)
    }

    private inner class Pass(val canvas: Canvas, val q: RenderRequest) {
        val dp = q.density
        val f = Formatter(context)
        val rtl = context.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val today: LocalDate = LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(q.now), q.zone).toLocalDate()
        val card = RectF(0f, 0f, q.width.toFloat(), q.height.toFloat())
        val short = min(card.width(), card.height())
        // Labels follow the system text size, bounded so that numbers keep their room.
        val textScale = q.fontScale.coerceIn(0.9f, 1.5f)
        val labelSize = (11.5f * dp * textScale).coerceAtMost(short * 0.115f)
        val background = color("background")
        val surface = color("surface")
        val foreground = color("foreground")
        val muted = color("muted")
        val spoken = mutableListOf<String>()
        /** With a single metric, its name is the title. Printing both would say the same thing twice. */
        val lead: Element? = q.design.elements.singleOrNull()
            ?.takeIf { q.design.showHeader && it.showLabel && it.type != ElementType.TEXT && it.type != ElementType.WORKOUT && Metrics[it.metric] != null }
        val bounds = mutableMapOf<String, RectF>()
        var pitchX = 1f
        var pitchY = 1f

        fun run(bitmap: Bitmap): Rendered {
            val clip = Path().apply { addRoundRect(card, q.radius, q.radius, Path.Direction.CW) }
            canvas.save()
            canvas.clipPath(clip)
            drawSurface()
            val contour = q.design.backdrop?.type == BackdropType.CONTOUR
            drawBackdrop()
            val pad = (short * 0.09f).coerceIn(10 * dp, 18 * dp) + if (contour) 5 * dp else 0f
            val content = RectF(card).apply { inset(pad, pad) }
            if (q.design.showHeader) content.top += drawHeader(content)
            drawElements(content)
            canvas.restore()
            return Rendered(bitmap, spoken.distinct().joinToString(". "), bounds, content, pitchX, pitchY)
        }

        // region card

        fun drawSurface() {
            val alpha = q.design.theme.opacity * 255 / 100
            val lift = if (q.dark) 0.9f else 1f
            paint.shader = LinearGradient(
                0f, 0f, card.width() * 0.35f, card.height(),
                withAlpha(ColorUtils.blendARGB(background, surface, lift), alpha), withAlpha(background, alpha), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(card, paint)
            // A single soft light from the upper corner gives the card depth without a shadow.
            paint.shader = RadialGradient(
                card.width() * 0.15f, -card.height() * 0.1f, max(card.width(), card.height()) * 0.75f,
                withAlpha(Color.WHITE, (if (q.dark) 16 else 110) * alpha / 255), withAlpha(Color.WHITE, 0), Shader.TileMode.CLAMP,
            )
            canvas.drawRect(card, paint)
            paint.shader = null
        }

        fun drawHeader(area: RectF): Float {
            val size = labelSize
            val glyph = if (q.refreshable) size * 1.15f else 0f
            val time = q.readings.filterKeys { it in q.design.metricIds }.values.maxOfOrNull { it.syncedAt ?: it.fetchedAt }?.takeIf { it > 0 }
            val status = when {
                q.notice != null -> q.notice
                q.demo -> f.text(R.string.demo)
                time == null || !q.refreshable -> ""
                Instant(time) == today -> f.time(time, q.zone)
                else -> f.day(Instant(time).toString(), today).orEmpty()
            }
            val leadMetric = lead?.let { Metrics[it.metric] }
            val title = leadMetric?.let(f::shortName) ?: f.templateTitle(q.design.name)
            val statusPaint = text(size * 0.92f, 400, if (q.notice != null) foreground else muted)
            val gap = 5 * dp
            // The metric's name outranks the sync time when there is no room for both.
            val crowded = q.notice == null && text(size * SQUEEZE, 500, muted).measureText(title) > area.width() - statusPaint.measureText(status) - glyph - gap * 3
            val statusWidth = if (crowded) 0f else statusPaint.measureText(status)
            val mid = area.top + size * 0.62f
            var end = if (rtl) area.left else area.right
            if (glyph > 0) {
                drawGlyph(Glyph.REFRESH, if (rtl) end + glyph / 2 else end - glyph / 2, mid, glyph, muted)
                end += (glyph + gap) * if (rtl) 1 else -1
            }
            if (!crowded) drawText(status, end, baseline(mid, statusPaint), statusPaint, Align.END)
            // A card about one family wears that family's hue in its title.
            val family = q.design.elements.mapNotNull { Metrics[it.metric] }.distinctBy { it.family }.singleOrNull()
            val titleColor = if (lead != null) hue(lead.color, leadMetric, false, q.readings[lead.metric], history(lead, leadMetric!!, q.readings[lead.metric])) else if (family != null) hue(null, family, false) else muted
            val titlePaint = text(size, 500, titleColor)
            val room = area.width() - statusWidth - glyph - gap * 3
            drawText(name(title, titlePaint, room), if (rtl) area.right else area.left, baseline(mid, titlePaint), titlePaint, Align.START)
            if (q.notice != null) spoken += q.notice
            if (q.demo) spoken += f.text(R.string.demo)
            if (!q.demo && status.isNotEmpty() && q.notice == null) spoken += f.text(R.string.updated_at, status)
            return size * 1.25f + (short * 0.045f).coerceIn(4 * dp, 10 * dp)
        }

        private fun Instant(millis: Long): LocalDate = java.time.Instant.ofEpochMilli(millis).atZone(q.zone).toLocalDate()

        fun drawBackdrop() {
            val b = q.design.backdrop ?: return
            val shown = show(b.metric, q.readings[b.metric], q.now, today, f)
            val metric = Metrics[b.metric]
            val hue = hue(b.color, metric, (shown as? Shown.Value)?.old == true, (shown as? Shown.Value)?.reading)
            when (b.type) {
                BackdropType.TIDE -> drawTide(metric, (shown as? Shown.Value)?.reading, hue)
                BackdropType.CONTOUR -> drawContour(metric, (shown as? Shown.Value)?.reading, hue)
            }
        }

        /** Body Battery style curve whose area fills the card up to the current level. */
        fun drawTide(metric: MetricDefinition?, r: Reading?, hue: Int) {
            if (metric == null || r == null) {
                stroke(withAlpha(muted, 90), 1.5f * dp, dash = 4 * dp)
                canvas.drawLine(0f, card.height() * 0.7f, card.width(), card.height() * 0.7f, paint)
                paint.pathEffect = null
                return
            }
            val scale = metric.scaleMax ?: r.goal?.takeIf { it > 0 } ?: r.series.filterNotNull().maxOrNull()?.times(1.1) ?: return
            fun y(v: Double) = card.height() * (1 - TIDE_HEIGHT * (v / scale).coerceIn(0.02, 1.0).toFloat())
            val points = if (metric.shape == Shape.SERIES) {
                val n = r.series.size
                r.series.mapIndexedNotNull { i, v -> v?.let { card.width() * i / (n - 1f) to y(it) } }
            } else {
                // A single value has no history, so it is drawn as calm water at that level.
                (0..32).map { i ->
                    val t = i / 32.0
                    card.width() * t.toFloat() to y(r.value ?: 0.0) + (sin(t * 2 * PI * 1.25 + 0.6) * short * 0.022).toFloat()
                }
            }
            if (points.isEmpty()) return
            val last = points.last()
            val first = points.first()
            val crest = smooth(points)
            val body = Path(crest).apply {
                lineTo(last.first, card.height())
                lineTo(first.first, card.height())
                close()
            }
            val top = points.minOf { it.second }
            paint.shader = LinearGradient(0f, top, 0f, card.height(), withAlpha(hue, if (q.dark) 120 else 105), withAlpha(hue, if (q.dark) 18 else 26), Shader.TileMode.CLAMP)
            canvas.drawPath(body, paint)
            paint.shader = null
            // The rest of the day is unknown, so nothing is drawn there.
            stroke(hue, max(1.6f * dp, short * 0.013f))
            canvas.drawPath(crest, paint)
            if (metric.shape == Shape.SERIES) {
                fill(withAlpha(hue, 60))
                canvas.drawCircle(last.first, last.second, 7 * dp, paint)
                fill(hue)
                canvas.drawCircle(last.first, last.second, 3.4f * dp, paint)
                if (short > 130 * dp) {
                    val p = text(labelSize * 0.8f, 400, muted)
                    p.textAlign = Paint.Align.CENTER
                    for (hour in listOf(6, 12, 18)) canvas.drawText("%02d".format(java.util.Locale.US, hour), card.width() * hour / 24f, card.height() - 8 * dp, p)
                }
            }
        }

        fun drawContour(metric: MetricDefinition?, r: Reading?, hue: Int) {
            val width = (short * 0.034f).coerceIn(3.5f * dp, 7 * dp)
            val inset = width / 2 + 5 * dp
            fun outline(extra: Float): Path {
                val box = RectF(card).apply { inset(inset + extra, inset + extra) }
                val rad = max(4 * dp, q.radius - inset - extra)
                // Starts at top centre and runs clockwise.
                return Path().apply {
                    moveTo(box.centerX(), box.top)
                    lineTo(box.right - rad, box.top)
                    arcTo(RectF(box.right - 2 * rad, box.top, box.right, box.top + 2 * rad), -90f, 90f)
                    lineTo(box.right, box.bottom - rad)
                    arcTo(RectF(box.right - 2 * rad, box.bottom - 2 * rad, box.right, box.bottom), 0f, 90f)
                    lineTo(box.left + rad, box.bottom)
                    arcTo(RectF(box.left, box.bottom - 2 * rad, box.left + 2 * rad, box.bottom), 90f, 90f)
                    lineTo(box.left, box.top + rad)
                    arcTo(RectF(box.left, box.top, box.left + 2 * rad, box.top + 2 * rad), 180f, 90f)
                    close()
                }
            }
            val fraction = progress(metric, r)
            stroke(withAlpha(hue, 36), width, dash = if (fraction == null) 6 * dp else 0f)
            canvas.drawPath(outline(0f), paint)
            paint.pathEffect = null
            if (fraction == null) return
            fun trace(share: Float, extra: Float, w: Float) {
                val measure = PathMeasure(outline(extra), true)
                val part = Path()
                measure.getSegment(0f, measure.length * share.coerceIn(0.005f, 1f), part, true)
                stroke(hue, w)
                canvas.drawPath(part, paint)
            }
            trace(min(1f, fraction), 0f, width)
            if (fraction > 1f) trace(min(1f, fraction - 1f), width * 1.5f, width * 0.45f)
        }

        // endregion
        // region elements

        fun drawElements(area: RectF) {
            val grid = q.design.grid
            val gap = (short * 0.05f).coerceIn(5 * dp, 10 * dp)
            // Finer grids have more gutters, so each one is narrower and elements add their own margin.
            val cw = (area.width() - gap * (grid.columns - 1)) / grid.columns
            val ch = (area.height() - gap * (grid.rows - 1)) / grid.rows
            pitchX = cw + gap
            pitchY = ch + gap
            for (e in q.design.elements) {
                val box = RectF(
                    area.left + e.x * (cw + gap), area.top + e.y * (ch + gap),
                    area.left + e.x * (cw + gap) + e.w * cw + (e.w - 1) * gap, area.top + e.y * (ch + gap) + e.h * ch + (e.h - 1) * gap,
                )
                bounds[e.id] = RectF(box)
                if (box.width() < 8 * dp || box.height() < 6 * dp) continue
                canvas.save()
                // Strokes and knobs may touch the edge, nothing may cover a neighbour.
                canvas.clipRect(box.left - gap / 2, box.top - gap / 2, box.right + gap / 2, box.bottom + gap / 2)
                // Neighbouring columns get a wider gutter so that their texts never read as one.
                val side = if (box.width() > 90 * dp) 5 * dp else 0f
                if (e.x > 0) box.left += side
                if (e.x + e.w < grid.columns) box.right -= side
                draw(e, box)
                canvas.restore()
            }
        }

        fun draw(e: Element, box: RectF) {
            if (e.type == ElementType.TEXT) {
                val p = text(min(box.height() * 0.72f, 17 * dp * textScale) * e.textScale / 100f, 500, e.color?.let(::color) ?: foreground)
                val value = fit(e.text.orEmpty(), p, box.width())
                drawText(value, anchor(box, e.align), baseline(box.centerY(), p), p, e.align)
                spoken += e.text.orEmpty()
                return
            }
            val metric = Metrics[e.metric]
            val shown = show(e.metric, q.readings[e.metric], q.now, today, f)
            if (metric == null || shown is Shown.Unsupported) {
                centered(f.text(R.string.unsupported), box)
                return
            }
            val value = shown as? Shown.Value
            val r = value?.reading
            val hue = hue(e.color, metric, value?.old == true, r, history(e, metric, r))
            if (e.type != ElementType.ICON) speak(metric, r, value?.dateLabel)
            when (e.type) {
                ElementType.VALUE -> drawValue(e, box, metric, r, hue, value?.dateLabel)
                ElementType.ICON -> drawGlyph(glyph(metric, r), anchorCentre(box, e.align, min(box.width(), box.height())), box.centerY(), min(min(box.width(), box.height()), 40 * dp) * e.textScale / 100f, hue)
                ElementType.RING -> drawRing(e, box, metric, r, hue)
                ElementType.BAR -> drawBar(e, box, metric, r, hue)
                ElementType.GRAIN -> drawGrain(e, box, metric, r, hue)
                ElementType.VERNIER -> drawVernier(e, box, metric, r, hue)
                ElementType.PLUMB -> drawPlumb(e, box, metric, r, hue, value?.dateLabel)
                ElementType.RIBBON -> drawRibbon(e, box, metric, r, hue)
                ElementType.LINE -> drawLine(e, box, metric, r, hue)
                ElementType.SKYLINE -> drawSkyline(e, box, metric, r, hue)
                ElementType.WORKOUT -> drawWorkout(box, r, hue, value?.dateLabel)
                ElementType.TEXT -> Unit
            }
        }

        fun drawValue(e: Element, box: RectF, m: MetricDefinition, r: Reading?, hue: Int, date: String?) {
            var top = box.top
            var bottom = box.bottom
            if (e !== lead && e.showLabel && box.height() <= labelSize * 2.6f) return inline(e, box, m, r, hue)
            if (e !== lead && e.showLabel && box.height() > labelSize * 2.6f) {
                val p = text(labelSize, 500, hue)
                drawText(name(f.shortName(m), p, box.width()), anchor(box, e.align), top + labelSize * 0.95f, p, e.align)
                top += labelSize * 1.45f
            }
            val note = if (r?.value == null) f.text(R.string.no_data) else listOfNotNull(f.verdict(m, r), date).joinToString(" · ").ifEmpty { null }
            if (note != null && e.showLabel && bottom - top > labelSize * 3.1f) {
                val p = text(labelSize, 400, muted)
                drawText(fit(note, p, box.width()), anchor(box, e.align), bottom - labelSize * 0.28f, p, e.align)
                bottom -= labelSize * 1.5f
            }
            val room = RectF(box.left, top, box.right, bottom)
            val largest = min(room.height() * 1.18f, short * 0.36f)
            drawNumber(room, m, r?.value, e, largest, atBottom = e.showLabel)
            // Slow metrics carry their own recent history. It fills the space above the number.
            val recent = r?.series.orEmpty()
            val sky = RectF(box.left, top + labelSize * 0.4f, box.right, bottom - largest - labelSize * 0.4f)
            if (m.shape == Shape.SCALAR && recent.count { it != null } >= 3 && sky.height() > labelSize * 1.6f) drawSpark(sky, recent, hue)
        }

        /** Name and number on one line, for boxes too short to stack them. */
        private fun inline(e: Element, box: RectF, m: MetricDefinition, r: Reading?, hue: Int) {
            val p = text(min(labelSize, box.height() * 0.6f), 500, hue)
            val label = if (e === lead) "" else name(f.shortName(m), p, box.width() * 0.5f)
            drawText(label, if (rtl) box.right else box.left, baseline(box.centerY(), p), p, Align.START)
            val used = if (label.isEmpty()) 0f else p.measureText(label) + 6 * dp
            val room = RectF(box).apply { if (rtl) right -= used else left += used }
            drawNumber(room, m, headline(e, m, r), e.copy(align = if (label.isEmpty()) Align.START else Align.END), min(box.height() * 1.1f, 24 * dp * textScale))
        }

        /** The number a chart leads with: the average of a history, otherwise the reading itself. */
        private fun headline(e: Element, m: MetricDefinition, r: Reading?): Double? =
            if (isHistory(m)) r?.series.orEmpty().takeLast(e.days).filterNotNull().takeIf { it.isNotEmpty() }?.average() else r?.value

        fun drawSpark(box: RectF, series: List<Double?>, hue: Int) {
            val low = series.filterNotNull().min()
            val span = (series.filterNotNull().max() - low).coerceAtLeast(low * 0.01 + 0.1)
            val dot = 2.8f * dp
            val points = series.mapIndexedNotNull { i, v ->
                v?.let { box.left + dot + (box.width() - 2 * dot) * i / (series.size - 1f) to box.bottom - dot - (box.height() - 2 * dot) * ((it - low) / span).toFloat() }
            }
            stroke(withAlpha(hue, 170), 1.8f * dp)
            canvas.drawPath(smooth(points), paint)
            fill(hue)
            canvas.drawCircle(points.last().first, points.last().second, dot, paint)
        }

        /** Draws a number and unit as large as the room allows. Returns the text size used. */
        fun drawNumber(room: RectF, m: MetricDefinition, value: Double?, e: Element, largest: Float, atBottom: Boolean = false, tint: Int = foreground): Float {
            val parts = value?.let { f.parts(it, m.unit) } ?: listOf(Part("—"))
            var size = largest * e.textScale / 100f
            fun paints(s: Float) = text(s, if (s > 24 * dp) 300 else 400, tint) to text(max(min(s * 0.36f, 15 * dp * textScale), min(labelSize * 0.95f, s * 0.6f)), 400, muted)
            fun width(s: Float): Float {
                val (n, u) = paints(s)
                return parts.sumOf { (n.measureText(it.number) + if (showUnit(e, it)) u.measureText(it.unit) + s * 0.1f else 0f).toDouble() }.toFloat() + (parts.size - 1) * s * 0.16f
            }
            // Capital height is about 0.72 of the text size.
            size = min(size, room.height() / 0.76f)
            val natural = width(size)
            if (natural > room.width()) size *= room.width() / natural
            while (size > 6 * dp && width(size) > room.width()) size *= 0.96f
            // The unit goes before the number does.
            if (size < 8.5f * dp && e.showUnit && parts.size == 1) return drawNumber(room, m, value, e.copy(showUnit = false), largest, atBottom, tint)
            if (size < 8.5f * dp) {
                centered(f.text(R.string.make_bigger), room)
                return size
            }
            val (n, u) = paints(size)
            val total = width(size)
            val y = if (atBottom) room.bottom - size * (if (parts.any { ',' in it.number }) 0.13f else 0.04f) else room.centerY() + size * 0.36f
            var x = when (e.align) {
                Align.CENTER -> room.centerX() - total / 2
                Align.START -> if (rtl) room.right - total else room.left
                Align.END -> if (rtl) room.left else room.right - total
            }
            n.textAlign = Paint.Align.LEFT
            u.textAlign = Paint.Align.LEFT
            // Parts read in the language direction: hours sit on the right in Arabic.
            for ((i, part) in (if (rtl) parts.reversed() else parts).withIndex()) {
                if (i > 0) x += size * 0.16f
                val unitWidth = if (showUnit(e, part)) u.measureText(part.unit) else 0f
                val space = if (unitWidth > 0) size * 0.1f else 0f
                if (rtl && unitWidth > 0) {
                    canvas.drawText(part.unit, x, y, u)
                    x += unitWidth + space
                }
                canvas.drawText(part.number, x, y, n)
                x += n.measureText(part.number)
                if (!rtl && unitWidth > 0) {
                    canvas.drawText(part.unit, x + space, y, u)
                    x += unitWidth + space
                }
            }
            return size
        }

        private fun showUnit(e: Element, p: Part) = e.showUnit && p.unit.isNotEmpty()

        fun drawRing(e: Element, box: RectF, m: MetricDefinition, r: Reading?, hue: Int) {
            val d = min(box.width(), box.height())
            val w = d * 0.085f
            val cx = anchorCentre(box, e.align, d)
            // The open base holds the label, so the arc is measured on a slightly larger circle.
            val oval = RectF(cx - d / 2 + w / 2, box.centerY() - d / 2 + w / 2, cx + d / 2 - w / 2, box.centerY() + d / 2 - w / 2)
            val start = 126f
            val sweep = 288f
            stroke(withAlpha(hue, 38), w)
            canvas.drawArc(oval, start, sweep, false, paint)
            progress(m, r)?.let { p ->
                stroke(hue, w)
                canvas.drawArc(oval, start, max(1f, sweep * min(1f, p)), false, paint)
                val angle = Math.toRadians((start + sweep * min(1f, p)).toDouble())
                fill(background)
                canvas.drawCircle(cx + (oval.width() / 2 * kotlin.math.cos(angle)).toFloat(), oval.centerY() + (oval.height() / 2 * sin(angle)).toFloat(), w * 0.24f, paint)
            }
            val inner = d - w * 2
            val room = RectF(cx - inner * 0.38f, box.centerY() - inner * 0.3f, cx + inner * 0.38f, box.centerY() + inner * 0.24f)
            drawNumber(room, m, r?.value, e.copy(align = Align.CENTER, showUnit = false), d * 0.32f)
            if (e.showLabel) {
                // When the card title already names the metric, the open base explains the number instead.
                val base = if (e !== lead) f.shortName(m) else r?.value?.let { v -> r.goal?.takeIf { m.hasGoal && v < it }?.let { g -> f.text(R.string.of_goal, f.plain(g, m.unit)) } ?: f.verdict(m, r) }
                val p = text(min(labelSize, d * 0.12f), if (e === lead) 400 else 500, if (e === lead) muted else hue)
                if (base != null) {
                    // The gap between the two ends of the arc. A longer name shrinks before it is cut.
                    val gap = d * 0.46f
                    val natural = p.measureText(base)
                    if (natural > gap) p.textSize *= max(0.7f, gap / natural * 0.99f)
                    drawText(fit(base, p, gap), cx, box.centerY() + d * 0.42f, p, Align.CENTER)
                }
            }
        }

        fun drawBar(e: Element, box: RectF, m: MetricDefinition, r: Reading?, hue: Int) {
            if (e.showLabel && box.height() < labelSize * 2.2f) return inline(e, box, m, r, hue)
            val h = min(9 * dp, box.height() * 0.3f)
            val textRoom = box.height() - h - 5 * dp
            val showText = textRoom > labelSize
            val y = if (showText) box.bottom - h else box.centerY() - h / 2
            val track = RectF(box.left, y, box.right, y + h)
            fill(withAlpha(hue, 38))
            canvas.drawRoundRect(track, h / 2, h / 2, paint)
            progress(m, r)?.let { p ->
                val length = max(h, track.width() * min(1f, p))
                fill(hue)
                val done = if (rtl) RectF(track.right - length, track.top, track.right, track.bottom) else RectF(track.left, track.top, track.left + length, track.bottom)
                canvas.drawRoundRect(done, h / 2, h / 2, paint)
            }
            if (!showText) return
            val row = RectF(box.left, box.top, box.right, y - 5 * dp)
            val number = RectF(row)
            if (e.showLabel) {
                val p = text(labelSize, 500, hue)
                val label = name(f.shortName(m), p, row.width() * 0.5f)
                drawText(label, if (rtl) row.right else row.left, row.bottom - labelSize * 0.2f, p, Align.START)
                val used = p.measureText(label) + 6 * dp
                if (rtl) number.right -= used else number.left += used
            }
            drawNumber(number, m, r?.value, e.copy(align = if (e.showLabel) Align.END else e.align), min(row.height() * 1.2f, 24 * dp * textScale), atBottom = true)
        }

        fun drawGrain(e: Element, box: RectF, m: MetricDefinition, r: Reading?, hue: Int) {
            val field = withCaption(e, box, m, r, hue)
            val rows = listOf(4, 5, 10).maxBy { min(field.width() * it / 100, field.height() / it) }
            val columns = 100 / rows
            val pitch = min(field.width() / columns, field.height() / rows)
            val dot = pitch * 0.31f
            val left = field.left + (field.width() - pitch * columns) / 2 + pitch / 2
            val bottom = field.bottom - (field.height() - pitch * rows) / 2 - pitch / 2
            val lit = progress(m, r)?.let { (min(1f, it) * 100).roundToInt() }
            for (i in 0 until 100) {
                val column = i / rows
                val x = left + column * pitch
                val y = bottom - i % rows * pitch
                when {
                    lit == null -> {
                        stroke(withAlpha(muted, 80), max(1f, 0.8f * dp))
                        canvas.drawCircle(x, y, dot * 0.7f, paint)
                    }
                    i < lit -> {
                        fill(ColorUtils.blendARGB(withAlpha(hue, 130), hue, column / (columns - 1f)))
                        canvas.drawCircle(x, y, dot, paint)
                    }
                    else -> {
                        fill(withAlpha(foreground, if (q.dark) 34 else 28))
                        canvas.drawCircle(x, y, dot * 0.72f, paint)
                    }
                }
            }
        }

        fun drawVernier(e: Element, box: RectF, m: MetricDefinition, r: Reading?, hue: Int) {
            val field = withCaption(e, box, m, r, hue)
            val usual = r?.low?.takeIf { it == r.high }
            val centre = (usual ?: r?.value ?: 60.0).roundToInt()
            val span = 10
            val pitch = field.width() / (span * 2 + 1)
            // A ruler without numbers explains nothing, so they come before height.
            val scale = field.height() > labelSize * 3f && r?.value != null
            if (scale) field.bottom -= labelSize * 1.3f
            val full = min(field.height(), 34 * dp)
            val base = field.bottom - max(0f, (field.height() - full) / 2)
            if (scale) {
                val p = text(labelSize * 0.84f, 400, muted)
                p.textAlign = Paint.Align.CENTER
                for (i in listOf(-span, 0, span)) canvas.drawText("${centre + i}", (field.centerX() + i * pitch).coerceIn(field.left + p.measureText("000") / 2, field.right - p.measureText("000") / 2), base + labelSize * 1.2f, p)
            }
            val value = r?.value?.roundToInt()?.coerceIn(centre - span, centre + span)
            for (i in -span..span) {
                val x = field.centerX() + i * pitch
                val v = centre + i
                val height = when {
                    v == value -> full
                    v % 5 == 0 -> full * 0.55f
                    else -> full * 0.32f
                }
                stroke(if (v == value) hue else withAlpha(foreground, if (v % 5 == 0) 120 else 60), if (v == value) 3.2f * dp else 1.5f * dp)
                canvas.drawLine(x, base - height, x, base, paint)
            }
            if (usual != null) {
                fill(muted)
                val s = 3.2f * dp
                canvas.drawPath(Path().apply { moveTo(field.centerX() - s, base - full); lineTo(field.centerX() + s, base - full); lineTo(field.centerX(), base - full + s * 1.5f); close() }, paint)
            }
        }

        /** Level inside the personal baseline, tilting toward the side the reading leans to. */
        fun drawPlumb(e: Element, box: RectF, m: MetricDefinition, r: Reading?, hue: Int, date: String?) {
            val field = withCaption(e, box, m, r, hue, date)
            val low = r?.low
            val high = r?.high
            val value = r?.value
            if (low != null && high != null && field.height() > labelSize * 3.6f) {
                val p = text(labelSize * 0.88f, 400, muted)
                val range = "\u2066${f.whole(low)}–${f.whole(high)}\u2069"
                val label = listOf(f.text(R.string.band_caption, range), range).first { it == range || p.measureText(it) <= field.width() }
                drawText(label, field.centerX(), field.bottom - labelSize * 0.25f, p, Align.CENTER)
                field.bottom -= labelSize * 1.5f
            }
            val cx = field.centerX()
            val cy = field.centerY()
            val half = field.width() / 2 * 0.94f
            // Flatten the angle in shallow boxes so the line never leaves its field.
            val limit = min(30f, Math.toDegrees(kotlin.math.atan2(field.height() * 0.42, half.toDouble())).toFloat())
            val edge = limit / 1.5f
            fun rise(angle: Float) = half * tan(Math.toRadians(angle.toDouble())).toFloat()
            if (low == null || high == null || value == null || high <= low) {
                stroke(withAlpha(muted, 130), 2.4f * dp, dash = 5 * dp)
                canvas.drawLine(cx - half, cy, cx + half, cy, paint)
                paint.pathEffect = null
                return
            }
            val dy = rise(edge)
            fill(withAlpha(hue, if (q.dark) 40 else 34))
            canvas.drawPath(Path().apply { moveTo(cx, cy); lineTo(cx - half, cy - dy); lineTo(cx - half, cy + dy); close(); moveTo(cx, cy); lineTo(cx + half, cy - dy); lineTo(cx + half, cy + dy); close() }, paint)
            val tilt = ((value - (low + high) / 2) / ((high - low) / 2)).coerceIn(-1.5, 1.5).toFloat() * edge
            val ty = rise(tilt)
            stroke(hue, (short * 0.03f).coerceIn(3 * dp, 6 * dp))
            canvas.drawLine(cx - half, cy + ty, cx + half, cy - ty, paint)
            fill(foreground)
            canvas.drawCircle(cx, cy, 6 * dp, paint)
            fill(background)
            canvas.drawCircle(cx, cy, 2.4f * dp, paint)
        }

        fun drawRibbon(e: Element, box: RectF, m: MetricDefinition, r: Reading?, hue: Int) {
            val field = if (e.showLabel && box.height() > labelSize * 5.4f) withCaption(e, box, m, r, hue) else RectF(box)
            val names = listOf(R.string.stage_deep, R.string.stage_light, R.string.stage_rem, R.string.stage_awake)
            val violet = color("recovery")
            val colors = listOf(hue, ColorUtils.blendARGB(hue, background, if (q.dark) 0.42f else 0.48f), violet, ColorUtils.blendARGB(muted, background, 0.35f))
            val order = listOf(0, 2, 1, 3)
            val segments = r?.segments?.takeIf { it.size == 4 && it.sum() > 0 }
            val legend = field.height() > labelSize * 4.2f && field.width() > labelSize * 13
            val band = RectF(field.left, field.top, field.right, field.bottom - if (legend) labelSize * 3f else 0f)
            val tallest = min(band.height(), 34 * dp)
            if (segments == null) {
                stroke(withAlpha(muted, 110), tallest * 0.3f, dash = 5 * dp)
                paint.strokeCap = Paint.Cap.BUTT
                canvas.drawLine(band.left, band.centerY(), band.right, band.centerY(), paint)
                paint.pathEffect = null
                return
            }
            val depth = listOf(1f, 0.62f, 0.4f, 0.14f)
            val present = order.filter { segments[it] > 0 }
            val minimum = band.width() * 0.05f
            val raw = present.map { max(minimum, (segments[it] / segments.sum()).toFloat() * band.width()) }
            val widths = raw.map { it * band.width() / raw.sum() }
            val cy = band.centerY()
            val join = min(tallest * 0.5f, minimum) / 2
            val halves = present.map { tallest * depth[it] / 2 }
            val edges = widths.runningFold(band.left) { x, w -> x + w }
            val round = min(halves.first(), widths.first() / 2)
            val tail = min(halves.last(), widths.last() / 2)
            // One tapering silhouette, cut into its stages: these are totals, not the course of the night.
            val ribbon = Path().apply {
                moveTo(band.left, cy)
                cubicTo(band.left, cy - halves[0], band.left, cy - halves[0], band.left + round, cy - halves[0])
                for (i in 0 until present.lastIndex) {
                    lineTo(edges[i + 1] - join, cy - halves[i])
                    cubicTo(edges[i + 1], cy - halves[i], edges[i + 1], cy - halves[i + 1], edges[i + 1] + join, cy - halves[i + 1])
                }
                lineTo(band.right - tail, cy - halves.last())
                cubicTo(band.right, cy - halves.last(), band.right, cy + halves.last(), band.right - tail, cy + halves.last())
                for (i in present.lastIndex - 1 downTo 0) {
                    lineTo(edges[i + 1] + join, cy + halves[i + 1])
                    cubicTo(edges[i + 1], cy + halves[i + 1], edges[i + 1], cy + halves[i], edges[i + 1] - join, cy + halves[i])
                }
                lineTo(band.left + round, cy + halves[0])
                cubicTo(band.left, cy + halves[0], band.left, cy + halves[0], band.left, cy)
                close()
            }
            fill(hue)
            canvas.save()
            // Stages are ordered, not timed, so they follow the reading direction like their legend.
            if (rtl) canvas.scale(-1f, 1f, band.centerX(), cy)
            present.forEachIndexed { i, stage ->
                val cut = 1.1f * dp
                canvas.save()
                canvas.clipRect(edges[i] + if (i > 0) cut else 0f, band.top, edges[i + 1] - if (i < present.lastIndex) cut else 0f, band.bottom)
                paint.color = colors[stage]
                canvas.drawPath(ribbon, paint)
                canvas.restore()
            }
            canvas.restore()
            spoken += segments.mapIndexed { i, s -> "${f.text(names[i])} ${f.plain(s, m.unit)}" }.joinToString(", ")
            if (!legend) return
            val cell = field.width() / 4
            for ((column, stage) in (if (rtl) order.reversed() else order).withIndex()) {
                val slot = RectF(field.left + column * cell, field.bottom - labelSize * 2.4f, field.left + (column + 1) * cell, field.bottom)
                val name = text(labelSize * 0.9f, 400, muted)
                val time = text(labelSize * 1.05f, 500, foreground)
                val dot = labelSize * 0.27f
                val edge = if (rtl) slot.right else slot.left
                fill(colors[stage])
                canvas.drawCircle(edge + if (rtl) -dot else dot, slot.top + labelSize * 0.52f, dot, paint)
                drawText(fit(f.text(names[stage]), name, cell - dot * 5), edge + (dot * 3.4f) * if (rtl) -1 else 1, slot.top + labelSize * 0.85f, name, Align.START)
                val minutes = (segments[stage] / 60).roundToInt()
                drawText("${minutes / 60}:${"%02d".format(java.util.Locale.US, minutes % 60)}", edge, slot.bottom - labelSize * 0.12f, time, Align.START)
            }
        }

        fun drawLine(e: Element, box: RectF, m: MetricDefinition, r: Reading?, hue: Int) {
            val field = withCaption(e, box, m, r, hue)
            val history = isHistory(m)
            val axis = field.height() > labelSize * 4 && field.width() > 90 * dp
            if (axis) field.bottom -= labelSize * 1.5f
            // Days line up with the bars of a neighbouring chart, foot to foot.
            if (history) field.top += 4 * dp else field.inset(3 * dp, 4 * dp)
            val series = r?.series.orEmpty().let { if (history) it.takeLast(e.days) else it }
            val known = series.filterNotNull()
            if (known.isEmpty()) {
                stroke(withAlpha(muted, 110), 1.5f * dp, dash = 4 * dp)
                canvas.drawLine(field.left, field.centerY(), field.right, field.centerY(), paint)
                paint.pathEffect = null
                return
            }
            var low = known.min()
            var high = known.max()
            val bandLow = r?.low?.takeIf { m.hasBand }
            val bandHigh = r?.high?.takeIf { m.hasBand }
            if (bandLow != null && bandHigh != null) { low = min(low, bandLow); high = max(high, bandHigh) }
            if (m.scaleMax != null && !history) { low = 0.0; high = m.scaleMax }
            val extremes = axis && !history && m.scaleMax == null && known.size > 3
            val space = ((high - low) * if (extremes) 0.3 else if (history) 0.22 else 0.12).coerceAtLeast(1.0)
            low -= space
            high += space
            fun y(v: Double) = field.bottom - field.height() * ((v - low) / (high - low)).toFloat()
            fun x(i: Int) = field.left + field.width() * if (history) (i + 0.5f) / series.size else if (series.size == 1) 0.5f else i / (series.size - 1f)
            if (bandLow != null && bandHigh != null) {
                fill(withAlpha(hue, if (q.dark) 34 else 28))
                canvas.drawRoundRect((if (history) 0f else 3 * dp).let { RectF(field.left - it, y(bandHigh), field.right + it, y(bandLow)) }, 8 * dp, 8 * dp, paint)
            }
            // On a scale with levels the line changes colour exactly where it crosses from one to the next.
            val levels = Levels.scale(m.id)?.takeIf { e.color == null }?.let { steps ->
                val colors = mutableListOf<Int>()
                val stops = mutableListOf<Float>()
                var from = low
                for ((end, level) in steps) {
                    for (v in listOf(from, end)) {
                        colors += color(level)
                        stops += ((y(v) - field.top) / field.height()).coerceIn(0f, 1f)
                    }
                    from = end
                }
                LinearGradient(0f, field.top, 0f, field.bottom, colors.reversed().toIntArray(), stops.reversed().toFloatArray(), Shader.TileMode.CLAMP)
            }
            // Split at gaps: a missing sample is a break in the line, not a dip to zero.
            val runs = mutableListOf<MutableList<Pair<Float, Float>>>()
            // Intraday sampling is sparse at night on some watches, so short holes are bridged.
            val bridge = if (history) 1 else 3
            var lastIndex = -99
            series.forEachIndexed { i, v ->
                if (v == null) return@forEachIndexed
                if (i - lastIndex > bridge) runs += mutableListOf<Pair<Float, Float>>()
                runs.last() += x(i) to y(v)
                lastIndex = i
            }
            // A day without a reading is crossed by dots, so the week still reads as one line.
            if (history) for ((before, after) in runs.zipWithNext()) {
                stroke(withAlpha(hue, 120), 1.8f * dp, dash = 3 * dp)
                canvas.drawLine(before.last().first, before.last().second, after.first().first, after.first().second, paint)
                paint.pathEffect = null
            }
            for (run in runs) {
                if (run.size == 1) {
                    fill(hue)
                    canvas.drawCircle(run[0].first, run[0].second, 2 * dp, paint)
                    continue
                }
                val path = smooth(run)
                if (bandLow == null) {
                    paint.style = Paint.Style.FILL
                    paint.shader = LinearGradient(0f, field.top, 0f, field.bottom, withAlpha(hue, 80), withAlpha(hue, 0), Shader.TileMode.CLAMP)
                    canvas.drawPath(Path(path).apply { lineTo(run.last().first, field.bottom); lineTo(run.first().first, field.bottom); close() }, paint)
                    paint.shader = null
                }
                stroke(hue, (if (history) 2.8f else 2.2f) * dp)
                paint.shader = levels
                canvas.drawPath(path, paint)
                paint.shader = null
                if (history && series.size <= 7) for ((px, py) in run) {
                    fill(background)
                    canvas.drawCircle(px, py, 4 * dp, paint)
                    fill(hue)
                    canvas.drawCircle(px, py, 2.6f * dp, paint)
                }
            }
            if (extremes) {
                // The day's highest and lowest points carry their values, which gives the curve its scale.
                val p = text(labelSize * 0.86f, 500, foreground)
                p.textAlign = Paint.Align.CENTER
                for ((v, above) in listOf(known.max() to true, known.min() to false)) {
                    val label = f.whole(v)
                    val at = x(series.indexOf(v)).coerceIn(field.left + p.measureText(label) / 2, field.right - p.measureText(label) / 2)
                    canvas.drawText(label, at, if (above) y(v) - 5 * dp else y(v) + labelSize * 1.15f, p)
                }
            }
            val end = runs.last().last()
            fill(background)
            canvas.drawCircle(end.first, end.second, 5 * dp, paint)
            fill(hue)
            canvas.drawCircle(end.first, end.second, 3.4f * dp, paint)
            if (axis) {
                val y = box.bottom - labelSize * 0.25f
                val p = text(labelSize * 0.86f, 400, muted)
                if (history) dayLabels(series.size, p, y, r, ::x)
                else for (hour in listOf(0, 6, 12, 18)) {
                    val at = field.left + field.width() * hour / 24f
                    p.textAlign = if (hour == 0) Paint.Align.LEFT else Paint.Align.CENTER
                    canvas.drawText("%02d".format(java.util.Locale.US, hour), at, y, p)
                }
            }
        }

        fun drawSkyline(e: Element, box: RectF, m: MetricDefinition, r: Reading?, hue: Int) {
            val field = withCaption(e, box, m, r, hue)
            val series = r?.series.orEmpty().takeLast(if (isHistory(m)) e.days else 96).let { s ->
                // Intraday series are grouped into hours to stay readable.
                if (isHistory(m)) s else s.chunked(4).map { c -> c.filterNotNull().takeIf { it.isNotEmpty() }?.average() }
            }
            val axis = field.height() > labelSize * 4
            val bottom = field.bottom - if (axis) labelSize * 1.5f else 0f
            if (series.isEmpty()) return centered(f.text(R.string.no_data), field)
            val goal = r?.goal?.takeIf { m.hasGoal }
            val known = series.filterNotNull()
            val top = max(known.maxOrNull() ?: 1.0, goal ?: 0.0).coerceAtLeast(1.0)
            // Bars for narrow ranges such as resting heart rate start above zero, which the shape makes plain.
            val floor = if (m.unit == io.github.nasyaldnya.bodytiles.metrics.MetricUnit.BPM) (known.minOrNull() ?: 0.0) * 0.85 else 0.0
            val pitch = field.width() / series.size
            val w = min(pitch * 0.64f, 44 * dp)
            fun height(v: Double) = ((v - floor) / (top - floor)).toFloat() * (bottom - field.top)
            series.forEachIndexed { i, v ->
                val cx = field.left + pitch * (i + 0.5f)
                if (v == null) {
                    // No reading: an empty place, too low and too pale to be taken for a value.
                    fill(withAlpha(muted, 60))
                    canvas.drawRoundRect(RectF(cx - w / 2, bottom - 3 * dp, cx + w / 2, bottom), 1.5f * dp, 1.5f * dp, paint)
                } else {
                    val h = max(w * 0.5f, height(v))
                    val rad = min(w * 0.3f, 10 * dp)
                    val level = if (e.color == null) Levels.of(m, v, r) else null
                    fill(
                        if (level != null) withAlpha(color(level), if (i == series.lastIndex) 255 else 185)
                        else if (i == series.lastIndex) hue else withAlpha(hue, if (goal != null && v >= goal) 165 else 88),
                    )
                    canvas.drawRoundRect(RectF(cx - w / 2, bottom - h, cx + w / 2, bottom), rad, rad, paint)
                }
            }
            if (goal != null) {
                stroke(withAlpha(foreground, 110), 1.1f * dp, dash = 3 * dp)
                canvas.drawLine(field.left, bottom - height(goal), field.right, bottom - height(goal), paint)
                paint.pathEffect = null
            }
            if (axis && isHistory(m)) dayLabels(series.size, text(labelSize * 0.86f, 400, muted), box.bottom - labelSize * 0.25f, r) { field.left + pitch * (it + 0.5f) }
        }

        fun dayLabels(count: Int, p: TextPaint, y: Float, r: Reading?, x: (Int) -> Float) {
            val end = runCatching { LocalDate.parse(r?.day) }.getOrDefault(today)
            p.textAlign = Paint.Align.CENTER
            val step = if (count <= 7) 1 else 7
            // The last label may not pass the drawing's own edge, where it would be cut.
            val edge = if (count > 1) x(count - 1) + (x(count - 1) - x(0)) / (count - 1) / 2 else card.width()
            for (i in count - 1 downTo 0 step step) {
                val date = end.minusDays(count - 1L - i)
                val label = if (count <= 7) f.weekday(date) else f.date(date, "d/M")
                if (i == count - 1) { p.color = foreground } else p.color = muted
                val half = p.measureText(label) / 2
                canvas.drawText(label, min(x(i), min(edge, card.width()) - half).coerceAtLeast(half), y, p)
            }
        }

        fun drawWorkout(box: RectF, r: Reading?, hue: Int, date: String?) {
            val w = r?.workouts?.firstOrNull() ?: return centered(f.text(R.string.no_data), box)
            val head = min(min(box.height() * 0.42f, 40 * dp), box.width() * 0.3f)
            val edge = if (rtl) box.right else box.left
            val side = if (rtl) -1 else 1
            fill(withAlpha(hue, if (q.dark) 46 else 38))
            canvas.drawRoundRect(RectF(min(edge, edge + side * head), box.top, max(edge, edge + side * head), box.top + head), head * 0.34f, head * 0.34f, paint)
            drawGlyph(workoutGlyph(w.type), edge + side * head / 2, box.top + head / 2, head * 0.6f, hue)
            val textEdge = edge + side * (head + 9 * dp)
            val room = box.width() - head - 9 * dp
            val name = text(labelSize * 1.18f, 500, foreground)
            val note = text(labelSize * 0.95f, 400, muted)
            drawText(fit(f.workoutType(w.type), name, room), textEdge, box.top + head / 2 - labelSize * 0.18f, name, Align.START)
            drawText(fit(date.orEmpty(), note, room), textEdge, box.top + head / 2 + labelSize * 1.1f, note, Align.START)
            val stats = listOfNotNull(
                w.distance?.let { Metrics["workout.distance"]!! to it },
                w.duration?.let { Metrics["workout.duration"]!! to it },
                w.heart?.let { Metrics["workout.heart"]!! to it },
            )
            val rest = RectF(box.left, box.top + head + 8 * dp, box.right, box.bottom)
            if (rest.height() < labelSize * 1.6f || stats.isEmpty()) return
            val shownStats = stats.take((rest.width() / (74 * dp)).toInt().coerceIn(1, 3))
            val gap = 10 * dp
            val cell = (rest.width() - gap * (shownStats.size - 1)) / shownStats.size
            shownStats.forEachIndexed { i, (metric, value) ->
                val slot = if (rtl) shownStats.lastIndex - i else i
                val c = RectF(rest.left + slot * (cell + gap), rest.top, rest.left + slot * (cell + gap) + cell, rest.bottom)
                val element = Element("stat", ElementType.VALUE, metric.id, 0, 0, 1, 1)
                if (c.height() > labelSize * 3.4f) {
                    val p = text(labelSize * 0.95f, 400, muted)
                    drawText(fit(f.shortName(metric), p, cell), if (rtl) c.right else c.left, c.bottom - labelSize * 0.25f, p, Align.START)
                    c.bottom -= labelSize * 1.5f
                }
                drawNumber(c, metric, value, element, min(c.height() * 1.15f, short * 0.2f), atBottom = true)
                spoken += "${f.shortName(metric)} ${f.plain(value, metric.unit)}"
            }
        }

        // endregion
        // region shared drawing

        /** Label and value above a chart. Returns the space left for the chart. */
        fun withCaption(e: Element, box: RectF, m: MetricDefinition, r: Reading?, hue: Int, date: String? = null): RectF {
            if (!e.showLabel) return RectF(box)
            if (box.height() < labelSize * 3.4f) {
                // Too short to stack: words take one half and the drawing the other.
                if (box.width() < labelSize * 13) {
                    // No room for both: the number stays and the drawing goes.
                    inline(e, box, m, r, hue)
                    canvas.clipRect(0, 0, 0, 0)
                    return RectF(box)
                }
                val half = box.width() * 0.52f
                inline(e, RectF(box).apply { if (rtl) left = right - half else right = left + half }, m, r, hue)
                return RectF(box).apply { if (rtl) right -= half + 8 * dp else left += half + 8 * dp }
            }
            if (e === lead) return leadCaption(e, box, m, r, date)
            val roomy = box.height() > labelSize * 6.5f && m.shape == Shape.SCALAR
            val row = if (roomy) labelSize * 2.5f else labelSize * 1.5f
            val number = min(row * 1.05f, short * 0.24f)
            val p = text(labelSize, 500, hue)
            val title = f.shortName(m)
            val verdict = r?.let { f.verdict(m, it) }
            val value = r?.value
            val area = RectF(box.left, box.top, box.right, box.top + row)
            val valueArea = RectF(area)
            if (rtl) valueArea.right = area.left + area.width() * 0.5f else valueArea.left = area.right - area.width() * 0.5f
            val average = isHistory(m) && value != null
            var nameRoom = box.width() * if (average) 0.38f else 0.48f
            if (average) {
                val small = text(labelSize, 500, foreground)
                val shownDays = r.series.takeLast(e.days).filterNotNull()
                val plain = if (shownDays.isEmpty()) "—" else f.plain(shownDays.average(), m.unit)
                // Drop the word before cutting the number or the metric's name.
                val taken = p.measureText(title) + labelSize * 0.8f
                val label = f.text(R.string.average_of, plain).takeIf { small.measureText(it) + taken <= box.width() } ?: plain
                nameRoom = max(nameRoom, box.width() - small.measureText(label) - labelSize * 0.8f)
                drawText(fit(label, small, max(box.width() * 0.6f, box.width() - taken)), if (rtl) box.left else box.right, area.top + labelSize * 0.95f, small, Align.END)
            } else {
                drawNumber(valueArea, m, value, e.copy(align = Align.END), number, atBottom = true)
            }
            if (roomy && (verdict != null || date != null)) {
                val note = text(labelSize * 0.95f, 400, muted)
                drawText(name(title, p, nameRoom), if (rtl) box.right else box.left, area.top + labelSize * 0.95f, p, Align.START)
                drawText(fit(listOfNotNull(verdict, date).joinToString(" · "), note, box.width() * 0.62f), if (rtl) box.right else box.left, area.top + labelSize * 2.3f, note, Align.START)
            } else {
                drawText(name(title, p, nameRoom), if (rtl) box.right else box.left, area.bottom - if (roomy) labelSize * 0.25f else labelSize * 0.5f, p, Align.START)
            }
            return RectF(box.left, area.bottom + labelSize * 0.6f, box.right, box.bottom)
        }

        /** The title already names the metric, so the number leads and its meaning sits beside it. */
        private fun leadCaption(e: Element, box: RectF, m: MetricDefinition, r: Reading?, date: String?): RectF {
            val row = min(box.height() * 0.36f, 44 * dp * textScale)
            val area = RectF(box.left, box.top, box.right, box.top + row)
            val value = headline(e, m, r)
            val note = listOfNotNull(r?.let { f.verdict(m, it) } ?: if (r == null) f.text(R.string.no_data) else if (isHistory(m)) f.text(R.string.average) else null, date.takeIf { !isHistory(m) }).joinToString(" · ")
            if (note.isNotEmpty() && box.height() > labelSize * 7.5f) {
                // The verdict is the message, so it sits right under its number.
                drawNumber(area, m, value, e.copy(align = Align.START), row * 1.1f, atBottom = true)
                val word = text(labelSize * 1.05f, 500, foreground)
                drawText(name(note, word, box.width()), if (rtl) box.right else box.left, area.bottom + labelSize * 1.35f, word, Align.START)
                return RectF(box.left, area.bottom + labelSize * 2.2f, box.right, box.bottom)
            }
            val p = text(labelSize, 400, muted)
            val noteText = fit(note, p, box.width() * 0.5f)
            val used = if (note.isEmpty()) 0f else p.measureText(noteText) + 8 * dp
            val numberArea = RectF(area).apply { if (rtl) left += used else right -= used }
            drawNumber(numberArea, m, value, e.copy(align = Align.START), row * 1.1f, atBottom = true)
            drawText(noteText, if (rtl) box.left else box.right, area.bottom - row * 0.05f, p, Align.END)
            return RectF(box.left, area.bottom + labelSize * 0.9f, box.right, box.bottom)
        }

        fun progress(m: MetricDefinition?, r: Reading?): Float? {
            val scale = m?.scaleMax ?: r?.goal?.takeIf { it > 0 } ?: return null
            return r?.value?.let { (it / scale).toFloat().coerceAtLeast(0f) }
        }

        /** Catmull-Rom curve, clamped so that it never overshoots the samples. */
        fun smooth(points: List<Pair<Float, Float>>): Path = Path().apply {
            moveTo(points[0].first, points[0].second)
            for (i in 0 until points.lastIndex) {
                val a = points[max(0, i - 1)]
                val b = points[i]
                val c = points[i + 1]
                val d = points[min(points.lastIndex, i + 2)]
                val low = min(b.second, c.second)
                val high = max(b.second, c.second)
                cubicTo(
                    b.first + (c.first - a.first) / 6, (b.second + (c.second - a.second) / 6).coerceIn(low, high),
                    c.first - (d.first - b.first) / 6, (c.second - (d.second - b.second) / 6).coerceIn(low, high),
                    c.first, c.second,
                )
            }
        }

        fun isHistory(m: MetricDefinition) = m.id.endsWith(".days")

        fun speak(m: MetricDefinition, r: Reading?, date: String?) {
            // A workout's value is its raw duration; its own parts are spoken separately.
            val value = if (m.shape == Shape.WORKOUT && r?.workouts?.isNotEmpty() == true) f.workoutType(r.workouts.first().type) else r?.value?.let { f.plain(it, m.unit) } ?: f.text(R.string.no_data)
            spoken += listOfNotNull("${f.name(m)}: $value", r?.let { f.verdict(m, it) }, date).joinToString(", ")
        }

        fun centered(message: String, box: RectF) {
            val p = text(labelSize, 400, muted)
            drawText(fit(message, p, box.width()), box.centerX(), baseline(box.centerY(), p), p, Align.CENTER)
            spoken += message
        }

        fun anchor(box: RectF, align: Align) = when (align) {
            Align.CENTER -> box.centerX()
            Align.START -> if (rtl) box.right else box.left
            Align.END -> if (rtl) box.left else box.right
        }

        fun anchorCentre(box: RectF, align: Align, size: Float) = when (align) {
            Align.CENTER -> box.centerX()
            Align.START -> if (rtl) box.right - size / 2 else box.left + size / 2
            Align.END -> if (rtl) box.left + size / 2 else box.right - size / 2
        }

        fun drawText(value: String, x: Float, y: Float, p: TextPaint, align: Align) {
            p.textAlign = when (align) {
                Align.CENTER -> Paint.Align.CENTER
                Align.START -> if (rtl) Paint.Align.RIGHT else Paint.Align.LEFT
                Align.END -> if (rtl) Paint.Align.LEFT else Paint.Align.RIGHT
            }
            canvas.drawText(value, x, y, p)
        }

        /** Shrinks a name a little before cutting it. */
        fun name(value: String, p: TextPaint, width: Float): String {
            val natural = p.measureText(value)
            if (natural > width && natural > 0) p.textSize *= max(SQUEEZE, width / natural * 0.99f)
            return fit(value, p, width)
        }

        fun fit(value: String, p: TextPaint, width: Float): String = TextUtils.ellipsize(value, p, max(0f, width), TextUtils.TruncateAt.END).toString()
        fun baseline(middle: Float, p: TextPaint) = middle - (p.descent() + p.ascent()) / 2

        fun text(size: Float, weight: Int, color: Int) = TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = this@Renderer.typeface
            textSize = size
            // Chinese and Japanese draw many shared characters differently.
            textLocale = f.locale
            fontVariationSettings = "'wght' $weight"
            fontFeatureSettings = "'tnum'"
            this.color = color
        }

        fun drawGlyph(glyph: Glyph, cx: Float, cy: Float, size: Float, color: Int) {
            val matrix = Matrix().apply {
                setScale(size / 24f, size / 24f)
                postTranslate(cx - size / 2, cy - size / 2)
            }
            fill(color)
            canvas.drawPath(Path(glyph.path).apply { transform(matrix) }, paint)
        }

        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fun fill(color: Int) {
            paint.style = Paint.Style.FILL
            paint.pathEffect = null
            paint.shader = null
            paint.color = color
        }

        fun stroke(color: Int, width: Float, dash: Float = 0f) {
            paint.style = Paint.Style.STROKE
            paint.shader = null
            paint.strokeWidth = width
            paint.strokeCap = Paint.Cap.ROUND
            paint.strokeJoin = Paint.Join.ROUND
            paint.color = color
            paint.pathEffect = if (dash > 0) DashPathEffect(floatArrayOf(dash, dash + width), 0f) else null
        }

        /** The number a drawing leads with: the average of the days it shows, or the reading itself. */
        private fun history(e: Element, m: MetricDefinition, r: Reading?): Double? =
            if (isHistory(m)) r?.series?.takeLast(e.days)?.filterNotNull()?.takeIf { it.isNotEmpty() }?.average() else r?.value

        fun color(level: Level): Int = Color.parseColor(Palettes.level(level.role, q.dark))
        fun color(role: String): Int = Color.parseColor(Palettes.resolve(q.design.theme, q.dark, role))
        /** A colour the user chose always wins. Otherwise a reading with levels takes the colour of its level. */
        fun hue(role: String?, metric: MetricDefinition?, old: Boolean, r: Reading? = null, value: Double? = r?.value): Int {
            val level = if (role == null && metric != null) Levels.of(metric, value, r) else null
            val c = level?.let(::color) ?: color(role ?: metric?.family?.role ?: "accent")
            return if (old) ColorUtils.blendARGB(c, muted, 0.6f) else c
        }

        fun withAlpha(color: Int, alpha: Int) = ColorUtils.setAlphaComponent(color, alpha.coerceIn(0, 255))
        // endregion
    }

    companion object {
        /** Share of the card the tide may fill. The rest stays clear for the number above it. */
        const val TIDE_HEIGHT = 0.47f
        /** How far a name may shrink before anything else gives way. */
        const val SQUEEZE = 0.82f

        fun workoutGlyph(type: String?): Glyph = when {
            type == null -> Glyph.WORKOUT
            "run" in type -> Glyph.RUN
            "cycl" in type || "bik" in type || "ride" in type -> Glyph.BIKE
            "swim" in type -> Glyph.SWIM
            "hik" in type -> Glyph.HIKE
            "walk" in type -> Glyph.STEPS
            "strength" in type -> Glyph.STRENGTH
            "yoga" in type || "pilates" in type -> Glyph.YOGA
            else -> Glyph.WORKOUT
        }

        fun glyph(metric: MetricDefinition, reading: Reading? = null): Glyph = when (metric.id.substringBefore('.')) {
            "bodyBattery" -> Glyph.ENERGY
            "steps" -> Glyph.STEPS
            "heart", "resting" -> Glyph.HEART
            "stress" -> Glyph.STRESS
            "calories", "food" -> Glyph.FLAME
            "distance" -> Glyph.DISTANCE
            "floors" -> Glyph.FLOORS
            "hydration" -> Glyph.DROP
            "intensity", "active", "sedentary" -> Glyph.TIMER
            "breathing" -> Glyph.BREATH
            "oxygen" -> Glyph.OXYGEN
            "sleep", "sleepScore" -> Glyph.MOON
            "hrv" -> Glyph.RECOVERY
            "vo2max" -> Glyph.VO2
            "fitnessAge" -> Glyph.AGE
            "altitude" -> Glyph.HIKE
            "snapshot" -> Glyph.CHART
            "cycle" -> Glyph.RING
            "weight" -> Glyph.WEIGHT
            else -> workoutGlyph(reading?.status)
        }
    }
}
