package io.github.nasyaldnya.gwidgets.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import io.github.nasyaldnya.gwidgets.R
import io.github.nasyaldnya.gwidgets.design.CardSize
import io.github.nasyaldnya.gwidgets.design.Cards
import io.github.nasyaldnya.gwidgets.metrics.Family
import io.github.nasyaldnya.gwidgets.metrics.Formatter
import io.github.nasyaldnya.gwidgets.metrics.MetricDefinition
import io.github.nasyaldnya.gwidgets.metrics.MetricUnit
import io.github.nasyaldnya.gwidgets.metrics.Metrics
import io.github.nasyaldnya.gwidgets.metrics.Reading
import io.github.nasyaldnya.gwidgets.metrics.Workout
import io.github.nasyaldnya.gwidgets.render.Renderer
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** The story behind one reading: today, its history, and what it means. */
@Composable
fun MetricScreen(id: String, model: AppModel, nav: Navigator) {
    val metric = Metrics[id] ?: return LaunchedEffect(Unit) { nav.back() }
    val live = LocalLive.current
    val context = LocalContext.current
    val f = remember(context) { Formatter(context) }
    val ink = LocalInk.current
    val palette = palette(LocalPaletteId.current).lifted()
    val historyId = Cards.historyOf[id] ?: id.takeIf { it.endsWith(".days") }
    // A page may need a history that no card or widget has asked for yet.
    LaunchedEffect(id) { model.sync(manual = false, extra = setOfNotNull(metric.source, Metrics[historyId]?.source)) }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(stringResource(metric.name), nav::back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            val size = if (metric.family == Family.NIGHT) CardSize.WIDE else CardSize.SMALL
            val shortName = stringResource(metric.shortName)
            val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
            val hero = remember(id, palette, shortName, rtl) { Cards.design(metric, size, shortName, palette, rtl) }
            DesignImage(hero, Modifier.fillMaxWidth().aspectRatio(1.75f))
            val history = historyId?.let { live.readings[it] }
            val historyMetric = Metrics[historyId]
            if (historyMetric != null) {
                Panel {
                    if (history == null || history.series.count { it != null } < 2) Text(stringResource(R.string.no_history), color = ink.muted, style = MaterialTheme.typography.bodyMedium)
                    else History(historyMetric, history, f)
                }
            }
            Panel {
                Text(stringResource(R.string.about), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(about(id)), style = MaterialTheme.typography.bodyLarge, color = ink.muted)
            }
        }
    }
}

private fun about(id: String): Int = when {
    id.startsWith("bodyBattery") -> R.string.about_energy
    id.startsWith("steps") -> R.string.about_steps
    id == "heart.resting" || id.startsWith("resting") -> R.string.about_resting
    id.startsWith("stress") -> R.string.about_stress
    id.startsWith("sleep") -> R.string.about_sleep
    id.startsWith("hrv") -> R.string.about_hrv
    id.startsWith("vo2max") -> R.string.about_vo2
    id.startsWith("fitnessAge") -> R.string.about_fitness
    else -> R.string.about_general
}

/** A chart that answers to a finger: touch any day to read it. Time always runs left to right. */
@Composable
private fun History(metric: MetricDefinition, reading: Reading, f: Formatter) {
    val ink = LocalInk.current
    val hue = ink.family(metric.family.role)
    var days by rememberSaveable { mutableIntStateOf(7) }
    val series = reading.series.takeLast(days)
    var picked by remember(days) { mutableStateOf<Int?>(null) }
    val end = runCatching { LocalDate.parse(reading.day) }.getOrDefault(today(LocalLive.current.now))
    fun date(i: Int) = end.minusDays(series.lastIndex - i.toLong())
    // An average of whole numbers does not deserve a decimal.
    fun plain(v: Double) = f.plain(if (metric.unit == MetricUnit.NONE) v.roundToInt().toDouble() else v, metric.unit)
    val known = series.filterNotNull()
    if (known.isEmpty()) return Text(stringResource(R.string.no_history), color = ink.muted)

    Text(stringResource(metric.name), style = MaterialTheme.typography.titleMedium)
    Column {
        val index = picked
        Text(
            if (index == null) stringResource(R.string.average) else f.date(date(index), "EEEE d MMMM"),
            color = ink.muted, style = MaterialTheme.typography.bodyMedium,
        )
        val value = if (index == null) known.average() else series.getOrNull(index)
        Text(value?.let(::plain) ?: stringResource(R.string.no_data), style = MaterialTheme.typography.headlineSmall)
    }
    Choices(listOf(7 to stringResource(R.string.days_7), 28 to stringResource(R.string.days_28)), days) { days = it }

    // Heart metrics never approach zero, so a line on a close scale tells more than bars.
    val bars = metric.id != "hrv.days" && metric.id != "resting.days"
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall
    val summary = "${stringResource(metric.name)}. ${stringResource(R.string.average)} ${plain(known.average())}, " +
        "${stringResource(R.string.lowest)} ${plain(known.min())}, ${stringResource(R.string.highest)} ${plain(known.max())}"
    Canvas(
        Modifier.fillMaxWidth().height(210.dp).semantics { contentDescription = summary }.pointerInput(days) {
            awaitEachGesture {
                fun pick(x: Float) { picked = (x / size.width * days).toInt().coerceIn(0, days - 1) }
                val down = awaitFirstDown()
                pick(down.position.x)
                horizontalDrag(down.id) { pick(it.position.x); it.consume() }
            }
        },
    ) {
        val bottom = size.height - 26.dp.toPx()
        val limits = known + listOfNotNull(reading.goal, reading.low.takeIf { metric.hasBand }, reading.high.takeIf { metric.hasBand })
        val span = (limits.max() - limits.min()).coerceAtLeast(limits.max() * 0.05 + 1)
        val floor = if (bars) 0.0 else limits.min() - span * 0.25
        val top = limits.max() + if (bars) limits.max() * 0.06 else span * 0.2
        fun y(v: Double) = bottom - ((v - floor) / (top - floor)).toFloat() * bottom
        val pitch = size.width / series.size
        fun x(i: Int) = pitch * (i + 0.5f)

        if (metric.hasBand && reading.low != null && reading.high != null) {
            drawRoundRect(hue.copy(alpha = 0.13f), Offset(0f, y(reading.high)), Size(size.width, y(reading.low) - y(reading.high)), CornerRadius(10.dp.toPx()))
        }
        picked?.let { drawLine(ink.muted.copy(alpha = 0.6f), Offset(x(it), 0f), Offset(x(it), bottom), 1.dp.toPx()) }
        if (bars) drawBars(series, picked, hue, pitch, bottom, ::y) else drawCurve(series, picked, hue, ink, ::x, ::y)
        reading.goal?.takeIf { metric.hasGoal && it > 0 }?.let {
            drawLine(ink.foreground.copy(alpha = 0.45f), Offset(0f, y(it)), Offset(size.width, y(it)), 1.2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())))
        }
        for (i in series.lastIndex downTo 0 step if (days == 7) 1 else 7) {
            val text = measurer.measure(if (days == 7) f.weekday(date(i)) else f.date(date(i), "d/M"), labelStyle.copy(color = if (i == picked || (picked == null && i == series.lastIndex)) ink.foreground else ink.muted))
            drawText(text, topLeft = Offset((x(i) - text.size.width / 2).coerceIn(0f, size.width - text.size.width), size.height - text.size.height))
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Stat(stringResource(R.string.lowest), plain(known.min()), Modifier.weight(1f))
        Stat(stringResource(R.string.highest), plain(known.max()), Modifier.weight(1f))
        when {
            metric.hasBand && reading.low != null && reading.high != null ->
                Stat(stringResource(R.string.usual_range), "\u2066${f.whole(reading.low)}\u2013${f.whole(reading.high)}\u2069", Modifier.weight(1.2f))
            metric.hasGoal && reading.goal != null -> Stat(stringResource(R.string.goal), f.plain(reading.goal, metric.unit), Modifier.weight(1f))
        }
    }
}

private fun DrawScope.drawBars(series: List<Double?>, picked: Int?, hue: Color, pitch: Float, bottom: Float, y: (Double) -> Float) {
    val width = (pitch * 0.62f).coerceAtMost(30.dp.toPx())
    series.forEachIndexed { i, v ->
        val x = pitch * (i + 0.5f)
        if (v == null) return@forEachIndexed drawCircle(hue.copy(alpha = 0.35f), 2.dp.toPx(), Offset(x, bottom - 3.dp.toPx()))
        val strong = i == (picked ?: series.lastIndex)
        val top = y(v).coerceAtMost(bottom - width / 2)
        drawRoundRect(hue.copy(alpha = if (strong) 1f else 0.38f), Offset(x - width / 2, top), Size(width, bottom - top), CornerRadius(minOf(width / 2, 8.dp.toPx())))
    }
}

private fun DrawScope.drawCurve(series: List<Double?>, picked: Int?, hue: Color, ink: Ink, x: (Int) -> Float, y: (Double) -> Float) {
    // A missing day breaks the line instead of being invented.
    for (i in 1..series.lastIndex) {
        val a = series[i - 1] ?: continue
        val b = series[i] ?: continue
        drawLine(hue, Offset(x(i - 1), y(a)), Offset(x(i), y(b)), 2.4.dp.toPx(), StrokeCap.Round)
    }
    series.forEachIndexed { i, v ->
        if (v == null) return@forEachIndexed
        val strong = i == (picked ?: series.indexOfLast { it != null })
        if (strong || series.size <= 7) {
            drawCircle(ink.card, (if (strong) 7 else 4).dp.toPx(), Offset(x(i), y(v)))
            drawCircle(hue, (if (strong) 5f else 2.6f).dp.toPx(), Offset(x(i), y(v)))
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = LocalInk.current.muted)
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun WorkoutsScreen(nav: Navigator) {
    val live = LocalLive.current
    val context = LocalContext.current
    val f = remember(context) { Formatter(context) }
    val ink = LocalInk.current
    val today = today(live.now)
    val workouts = live.readings["workout.latest"]?.workouts.orEmpty()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(stringResource(R.string.workouts), nav::back)
        if (workouts.isEmpty()) Text(stringResource(R.string.no_workouts), Modifier.padding(24.dp), color = ink.muted, style = MaterialTheme.typography.bodyLarge)
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(workouts) { w ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(ink.card).clickable { nav.open(Routes.workout(w.id)) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    WorkoutMark(w)
                    Column(Modifier.weight(1f)) {
                        Text(f.workoutType(w.type), style = MaterialTheme.typography.titleMedium)
                        Text(workoutDay(w, f, today), style = MaterialTheme.typography.bodyMedium, color = ink.muted)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        val main = w.distance?.let { f.plain(it, Metrics["workout.distance"]!!.unit) } ?: w.duration?.let { f.plain(it, Metrics["workout.duration"]!!.unit) }
                        if (main != null) Text(main, style = MaterialTheme.typography.titleMedium)
                        if (w.distance != null && w.duration != null) Text(f.plain(w.duration, Metrics["workout.duration"]!!.unit), style = MaterialTheme.typography.bodyMedium, color = ink.muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkoutMark(w: Workout) {
    val hue = LocalInk.current.family(Family.MOVE.role)
    Box(Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(hue.copy(alpha = 0.17f)), contentAlignment = Alignment.Center) { GlyphIcon(Renderer.workoutGlyph(w.type), size = 26.dp, tint = hue) }
}

private fun workoutDay(w: Workout, f: Formatter, today: LocalDate): String {
    val at = runCatching { LocalDateTime.parse(w.start) }.getOrNull() ?: return ""
    return "${f.day(at.toLocalDate().toString(), today)}  ${f.clock(at)}"
}

@Composable
fun WorkoutScreen(id: Long?, nav: Navigator) {
    val live = LocalLive.current
    val context = LocalContext.current
    val f = remember(context) { Formatter(context) }
    val ink = LocalInk.current
    val w = live.readings["workout.latest"]?.workouts?.firstOrNull { it.id == id } ?: return LaunchedEffect(Unit) { nav.back() }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(f.workoutType(w.type), nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    WorkoutMark(w)
                    Column {
                        Text(w.name ?: f.workoutType(w.type), style = MaterialTheme.typography.titleLarge)
                        Text(workoutDay(w, f, today(live.now)), color = ink.muted, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val unit = { key: String -> Metrics[key]!!.unit }
                val stats = listOfNotNull(
                    w.distance?.let { stringResource(R.string.s_distance) to f.plain(it, unit("workout.distance")) },
                    w.duration?.let { stringResource(R.string.s_duration) to f.plain(it, unit("workout.duration")) },
                    w.heart?.let { stringResource(R.string.s_heart) to f.plain(it, unit("workout.heart")) },
                    w.maxHeart?.let { stringResource(R.string.max_heart) to f.plain(it, unit("workout.heart")) },
                    w.calories?.let { stringResource(R.string.m_calories) to f.plain(it, unit("calories.active")) },
                    w.climb?.takeIf { it > 0 }?.let { stringResource(R.string.climb) to f.plain(it, unit("distance.today")) },
                    w.load?.let { stringResource(R.string.load) to f.whole(it) },
                )
                stats.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        pair.forEach { (label, value) -> Stat(label, value, Modifier.weight(1f)) }
                        if (pair.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
            val most = w.zones.maxOrNull() ?: 0.0
            if (most > 0) Panel {
                Text(stringResource(R.string.zones), style = MaterialTheme.typography.titleMedium)
                val hue = ink.family(Family.HEART.role)
                w.zones.forEachIndexed { i, seconds ->
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row {
                            Text(stringResource(R.string.zone, i + 1), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = ink.muted)
                            Text(f.plain(seconds, unitSeconds), style = MaterialTheme.typography.bodyMedium)
                        }
                        Box(Modifier.fillMaxWidth().height(10.dp).clip(CircleShape).background(hue.copy(alpha = 0.12f))) {
                            Box(Modifier.fillMaxWidth((seconds / most).toFloat().coerceIn(0.02f, 1f)).height(10.dp).clip(CircleShape).background(hue.copy(alpha = 0.4f + 0.15f * i)))
                        }
                    }
                }
            }
        }
    }
}

private val unitSeconds = MetricUnit.SECONDS
