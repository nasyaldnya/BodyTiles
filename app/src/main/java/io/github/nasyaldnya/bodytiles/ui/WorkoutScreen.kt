package io.github.nasyaldnya.bodytiles.ui

import android.provider.DocumentsContract
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.nasyaldnya.bodytiles.R
import io.github.nasyaldnya.bodytiles.data.GarminParser
import io.github.nasyaldnya.bodytiles.data.Mode
import io.github.nasyaldnya.bodytiles.metrics.ExerciseSet
import io.github.nasyaldnya.bodytiles.metrics.Fact
import io.github.nasyaldnya.bodytiles.metrics.FactGroup
import io.github.nasyaldnya.bodytiles.metrics.Family
import io.github.nasyaldnya.bodytiles.metrics.Formatter
import io.github.nasyaldnya.bodytiles.metrics.Level
import io.github.nasyaldnya.bodytiles.metrics.MetricUnit
import io.github.nasyaldnya.bodytiles.metrics.Plan
import io.github.nasyaldnya.bodytiles.metrics.Reading
import io.github.nasyaldnya.bodytiles.metrics.Workout
import io.github.nasyaldnya.bodytiles.render.Glyph
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Each kind of number gets the drawing that suits it. Plain tiles are left for numbers without a scale. */
@Composable
fun WorkoutScreen(id: Long?, model: AppModel, nav: Navigator) {
    val live = LocalLive.current
    val context = LocalContext.current
    val f = remember(context) { Formatter(context) }
    val ink = LocalInk.current
    val listed = live.readings["workout.latest"]?.workouts?.firstOrNull { it.id == id } ?: return LaunchedEffect(Unit) { nav.back() }
    val detail = live.readings[GarminParser.DETAIL + id]?.workouts?.firstOrNull()
    val w = if (detail == null) listed else listed.copy(
        facts = listed.facts + detail.facts, splits = detail.splits, plan = detail.plan, steps = detail.steps,
        place = listed.place ?: detail.place, effect = listed.effect ?: detail.effect,
    )
    val garmin = model.settings.now.mode == Mode.GARMIN
    var loading by remember { mutableStateOf(garmin && detail == null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (!loading) return@LaunchedEffect
        failed = model.workout(id!!) != null
        loading = false
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(f.workoutType(w.type), nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).navigationBarsPadding().padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Hero(w, f, today(live.now))
            if (loading) Text(stringResource(R.string.detail_loading), Modifier.padding(horizontal = 4.dp), color = ink.muted, style = MaterialTheme.typography.bodyMedium)
            if (failed) Text(stringResource(R.string.detail_failed), Modifier.padding(horizontal = 4.dp), color = ink.muted, style = MaterialTheme.typography.bodyMedium)
            if (w.zones.any { it > 0 }) Zones(w.zones, zoneFloors(live.readings, w.type), f)
            Effect(w, f)
            Pace(w, f)
            if (w.splits.isNotEmpty()) Splits(w, f)
            if (w.steps.isNotEmpty()) PlanPanel(w, f)
            if (w.sets.isNotEmpty()) Exercises(w.sets, f)
            Facts(FactGroup.STRENGTH, w, f, skip = if (w.sets.isEmpty()) emptySet() else setOf(Fact.SETS, Fact.REPS))
            Facts(FactGroup.EFFORT, w, f, skip = setOf(Fact.AEROBIC, Fact.ANAEROBIC, Fact.RPE, Fact.STAMINA, Fact.STAMINA_LOW))
            Facts(FactGroup.FORM, w, f)
            Facts(FactGroup.BEST, w, f)
            Facts(FactGroup.PLACE, w, f)
            if (garmin) SaveFile(id!!, model)
        }
    }
}

/** The one number people remember stands alone; the rest sit under it as small marks. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Hero(w: Workout, f: Formatter, today: LocalDate) {
    val ink = LocalInk.current
    val move = ink.family(Family.MOVE.role)
    val heart = ink.family(Family.HEART.role)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(ink.card)
            .background(Brush.verticalGradient(listOf(move.copy(alpha = if (ink.dark) 0.2f else 0.16f), move.copy(alpha = 0f)))).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            WorkoutMark(w)
            Column {
                Text(w.name ?: f.workoutType(w.type), style = MaterialTheme.typography.titleLarge)
                Text(listOfNotNull(workoutDay(w, f, today), w.place).joinToString(" · "), color = ink.muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        val main = w.distance?.let { f.parts(it, MetricUnit.METERS) } ?: w.duration?.let { f.parts(it, MetricUnit.SECONDS) }
        if (main != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            main.forEach { part ->
                Text(part.number, Modifier.alignByBaseline(), fontFamily = Readex, fontSize = 60.sp, lineHeight = 70.sp, fontWeight = FontWeight.Light)
                if (part.unit.isNotEmpty()) Text(part.unit, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge, color = ink.muted)
            }
        }
        val effect = f.effect(w.effect)
        if (effect != null || w.record) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (w.record) Tag(stringResource(R.string.record), Glyph.TROPHY, move)
            if (effect != null) Tag(effect, Glyph.CHART, ink.foreground)
        }
        Tiles(
            listOfNotNull(
                w.duration?.takeIf { w.distance != null }?.let { Tile(Glyph.TIMER, f.plain(it, MetricUnit.SECONDS), stringResource(R.string.s_duration), move) },
                w.heart?.let { Tile(Glyph.HEART, f.plain(it, MetricUnit.BPM), stringResource(R.string.s_heart), heart) },
                w.maxHeart?.let { Tile(Glyph.RECOVERY, f.plain(it, MetricUnit.BPM), stringResource(R.string.max_heart), heart) },
                w.calories?.let { Tile(Glyph.FLAME, f.plain(it, MetricUnit.KCAL), stringResource(R.string.m_calories), move) },
                w.climb?.takeIf { it > 0 }?.let { Tile(Glyph.CLIMB, f.plain(it, MetricUnit.ALTITUDE), stringResource(R.string.climb), move) },
                w.load?.let { Tile(Glyph.STRENGTH, f.whole(it), stringResource(R.string.load), ink.family(Family.RECOVERY.role)) },
            ),
        )
    }
}

@Composable
private fun Tag(text: String, glyph: Glyph, tint: Color) =
    Row(Modifier.clip(CircleShape).background(LocalInk.current.raised).padding(12.dp, 7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlyphIcon(glyph, size = 18.dp, tint = tint)
        Text(text, style = MaterialTheme.typography.labelLarge)
    }

private class Tile(val glyph: Glyph, val value: String, val label: String, val tint: Color)

@Composable
private fun Tiles(tiles: List<Tile>) = tiles.chunked(2).forEach { pair ->
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        pair.forEach { tile ->
            Row(Modifier.weight(1f).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(tile.tint.copy(alpha = 0.14f)), contentAlignment = Alignment.Center) { GlyphIcon(tile.glyph, size = 21.dp, tint = tile.tint) }
                Column {
                    Text(tile.value, style = MaterialTheme.typography.titleMedium)
                    Text(tile.label, style = MaterialTheme.typography.bodySmall, color = LocalInk.current.muted)
                }
            }
        }
        if (pair.size == 1) Box(Modifier.weight(1f))
    }
}

@Composable
private fun Title(text: String) = Text(text, style = MaterialTheme.typography.titleMedium)

@Composable
private fun Facts(group: FactGroup, w: Workout, f: Formatter, skip: Set<Fact> = emptySet()) {
    val tiles = Fact.entries.filter { it.group == group && it !in skip }.mapNotNull { fact ->
        w.facts[fact.name]?.let { Tile(glyph(fact), f.fact(fact, it, w.type), stringResource(fact.title), tint(fact)) }
    }
    if (tiles.isEmpty()) return
    Panel {
        Title(stringResource(group.title))
        Tiles(tiles)
    }
}

private fun glyph(fact: Fact): Glyph = when (fact) {
    Fact.SPEED, Fact.MAX_SPEED, Fact.VO2, Fact.INTENSITY -> Glyph.VO2
    Fact.FLAT_SPEED -> Glyph.DISTANCE
    Fact.MOVING, Fact.ELAPSED, Fact.CONTACT -> Glyph.TIMER
    Fact.STEPS, Fact.CADENCE -> Glyph.STEPS
    Fact.AEROBIC, Fact.ANAEROBIC, Fact.TSS -> Glyph.CHART
    Fact.BATTERY, Fact.STAMINA, Fact.STAMINA_LOW, Fact.POWER, Fact.POWER_MAX, Fact.POWER_NORM -> Glyph.ENERGY
    Fact.RPE, Fact.SETS -> Glyph.STRENGTH
    Fact.RECOVERY, Fact.THRESHOLD -> Glyph.RECOVERY
    Fact.BREATHING -> Glyph.BREATH
    Fact.STRESS -> Glyph.STRESS
    Fact.OXYGEN -> Glyph.OXYGEN
    Fact.SWEAT -> Glyph.DROP
    Fact.STRIDE -> Glyph.DISTANCE
    Fact.OSCILLATION, Fact.RATIO -> Glyph.STRIDE
    Fact.REPS, Fact.LENGTHS -> Glyph.REPEAT
    Fact.STROKES, Fact.SWOLF -> Glyph.SWIM
    Fact.DESCENT, Fact.LOW -> Glyph.DESCEND
    Fact.HIGH -> Glyph.CLIMB
    Fact.TEMPERATURE, Fact.TEMPERATURE_LOW, Fact.TEMPERATURE_HIGH -> Glyph.THERMOMETER
    Fact.BEST_1K, Fact.BEST_MILE, Fact.BEST_5K, Fact.BEST_10K, Fact.BEST_HALF, Fact.BEST_FULL -> Glyph.TROPHY
}

@Composable
private fun tint(fact: Fact): Color = LocalInk.current.family(
    when (fact) {
        Fact.RECOVERY, Fact.THRESHOLD -> Family.HEART
        Fact.BATTERY -> Family.ENERGY
        Fact.STRESS -> Family.CALM
        Fact.VO2 -> Family.RECOVERY
        Fact.BREATHING, Fact.OXYGEN, Fact.SWEAT, Fact.TEMPERATURE, Fact.TEMPERATURE_LOW, Fact.TEMPERATURE_HIGH -> Family.BODY
        else -> Family.MOVE
    }.role,
)

/** Cool to hot, in the order every heart rate chart uses. */
@Composable
private fun zoneColor(index: Int): Color = LocalInk.current.let { ink -> if (index == 0) ink.muted else ink.level(Level.entries[(index - 1).coerceIn(0, 3)]) }

@Composable
private fun Zones(zones: List<Double>, floors: List<Double?>?, f: Formatter) {
    val ink = LocalInk.current
    val most = zones.max()
    Panel {
        Title(stringResource(R.string.zones))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.Bottom) {
            zones.forEachIndexed { i, seconds ->
                val floor = floors?.getOrNull(i)
                val name = stringResource(R.string.zone, i + 1).let { zone -> floor?.let { stringResource(R.string.zone_from, zone, f.plain(it, MetricUnit.BPM)) } ?: zone }
                val spoken = "$name: ${f.plain(seconds, MetricUnit.SECONDS)}"
                Column(Modifier.weight(1f).clearAndSetSemantics { contentDescription = spoken }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(f.time(seconds), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    Box(Modifier.fillMaxWidth().height((120 * (seconds / most)).toFloat().dp.coerceAtLeast(6.dp)).clip(RoundedCornerShape(12.dp)).background(zoneColor(i)))
                    Text("${i + 1}", style = MaterialTheme.typography.titleSmall)
                    if (floor != null) Text("\u2066${f.whole(floor)}+\u2069", style = MaterialTheme.typography.bodySmall, color = ink.muted, maxLines = 1)
                }
            }
        }
    }
}

/** Garmin rates training effect from 0 to 5, so an arc shows it better than a number alone. */
@Composable
private fun Effect(w: Workout, f: Formatter) {
    val ink = LocalInk.current
    val aerobic = w.facts[Fact.AEROBIC.name]
    val anaerobic = w.facts[Fact.ANAEROBIC.name]
    val stamina = w.facts[Fact.STAMINA.name]
    val lowest = w.facts[Fact.STAMINA_LOW.name]
    val rpe = w.facts[Fact.RPE.name]
    if (aerobic == null && anaerobic == null && stamina == null && rpe == null) return
    Panel {
        Title(stringResource(R.string.training_effect))
        if (aerobic != null || anaerobic != null) Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            aerobic?.let { Gauge(it, stringResource(R.string.f_aerobic), ink.family(Family.HEART.role), f, Modifier.weight(1f)) }
            anaerobic?.let { Gauge(it, stringResource(R.string.f_anaerobic), ink.family(Family.RECOVERY.role), f, Modifier.weight(1f)) }
        }
        if (stamina != null) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val hue = ink.family(Family.ENERGY.role)
            Text(stringResource(R.string.stamina), style = MaterialTheme.typography.bodyLarge)
            // The strong part was spent; the pale part was left at the lowest point.
            val top = (stamina / 100).toFloat().coerceIn(0.02f, 1f)
            Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(ink.raised)) {
                Box(Modifier.fillMaxWidth(top).height(14.dp).clip(CircleShape).background(hue))
                if (lowest != null) Box(Modifier.fillMaxWidth((lowest / 100).toFloat().coerceIn(0f, top)).height(14.dp).background(ink.card.copy(alpha = 0.62f)))
            }
            Row {
                if (lowest != null) Text(stringResource(R.string.stamina_to, f.plain(lowest, MetricUnit.PERCENT)), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = ink.muted)
                Text(stringResource(R.string.stamina_from, f.plain(stamina, MetricUnit.PERCENT)), style = MaterialTheme.typography.bodySmall, color = ink.muted)
            }
        }
        if (rpe != null) Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row {
                Text(stringResource(R.string.f_rpe), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(f.fact(Fact.RPE, rpe, w.type), style = MaterialTheme.typography.titleMedium)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(10) { i ->
                    val level = when { i < 3 -> Level.BEST; i < 5 -> Level.GOOD; i < 8 -> Level.FAIR; else -> Level.POOR }
                    Box(Modifier.weight(1f).height(14.dp).clip(RoundedCornerShape(5.dp)).background(if (i < rpe / 10) ink.level(level) else ink.raised))
                }
            }
        }
    }
}

@Composable
private fun Gauge(value: Double, label: String, hue: Color, f: Formatter, modifier: Modifier) {
    val ink = LocalInk.current
    val words = listOf(R.string.tw_0, R.string.tw_1, R.string.tw_2, R.string.tw_3, R.string.tw_4, R.string.tw_5)
    Column(modifier.semantics(mergeDescendants = true) {}, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(118.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().padding(6.dp)) {
                val stroke = Stroke(11.dp.toPx(), cap = StrokeCap.Round)
                drawArc(hue.copy(alpha = 0.16f), 135f, 270f, false, style = stroke)
                if (value > 0) drawArc(hue, 135f, 270f * (value / 5).toFloat().coerceIn(0.01f, 1f), false, style = stroke)
            }
            Text(f.decimal(value, 1), fontFamily = Readex, fontSize = 32.sp, fontWeight = FontWeight.Light)
        }
        Text(label, style = MaterialTheme.typography.titleSmall)
        Text(stringResource(words[value.toInt().coerceIn(0, 5)]), style = MaterialTheme.typography.bodySmall, color = ink.muted)
    }
}

/** Bars share one scale, the best speed, so the gap between usual and best is visible. */
@Composable
private fun Pace(w: Workout, f: Formatter) {
    val ink = LocalInk.current
    val hue = ink.family(Family.MOVE.role)
    val speeds = listOf(Fact.MAX_SPEED, Fact.FLAT_SPEED, Fact.SPEED).mapNotNull { fact -> w.facts[fact.name]?.let { fact to it } }
    val moving = w.facts[Fact.MOVING.name]
    val elapsed = w.facts[Fact.ELAPSED.name]
    val steps = w.facts[Fact.STEPS.name]
    if (speeds.isEmpty() && moving == null && steps == null) return
    val top = speeds.maxOfOrNull { it.second } ?: 1.0
    Panel {
        Title(stringResource(FactGroup.PACE.title))
        speeds.forEach { (fact, speed) -> Bar(stringResource(fact.title), null, f.speed(speed, w.type), (speed / top).toFloat(), hue.copy(alpha = if (fact == Fact.SPEED) 1f else 0.55f)) }
        if (moving != null && elapsed != null && elapsed >= moving) {
            val paused = elapsed - moving
            Bar(stringResource(R.string.f_moving), if (paused >= 1) stringResource(R.string.rest_time, f.time(paused)) else null, f.time(moving), (moving / elapsed).toFloat(), ink.family(Family.CALM.role))
        } else moving?.let { Tiles(listOf(Tile(Glyph.TIMER, f.time(it), stringResource(R.string.f_moving), hue))) }
        if (steps != null) Tiles(listOf(Tile(Glyph.STEPS, f.whole(steps), stringResource(R.string.f_steps), hue)))
    }
}

/** A named length: words above, the bar below. */
@Composable
private fun Bar(title: String, note: String?, value: String?, share: Float?, hue: Color) {
    Column(Modifier.semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            if (value != null) Text(value, style = MaterialTheme.typography.titleMedium)
        }
        if (share != null) Track(share, hue)
        if (!note.isNullOrEmpty()) Text(note, style = MaterialTheme.typography.bodySmall, color = LocalInk.current.muted)
    }
}

/** What a stretch asks of the body, by its name in Garmin. */
@Composable
private fun effortColor(code: String?): Color {
    val ink = LocalInk.current
    return when {
        code == null -> ink.muted
        "WARMUP" in code || "COOLDOWN" in code -> ink.level(Level.BEST)
        "REST" in code || "RECOVERY" in code || "STAND" in code || "WALK" in code -> ink.level(Level.GOOD)
        else -> ink.family(Family.MOVE.role)
    }
}

@Composable
private fun Splits(w: Workout, f: Formatter) {
    val fastest = w.splits.mapNotNull { it.speed }.maxOrNull()
    val longest = w.splits.mapNotNull { it.duration }.maxOrNull() ?: 1.0
    Panel {
        Title(stringResource(R.string.splits))
        for (split in w.splits) Bar(
            f.part(split.type) + if ((split.count ?: 1) > 1) " \u2066\u00d7 ${split.count}\u2069" else "",
            listOfNotNull(split.distance?.let { f.plain(it, MetricUnit.METERS) }, split.duration?.let(f::time), split.heart?.let { f.plain(it, MetricUnit.BPM) }).joinToString(" · "),
            split.speed?.let { f.speed(it, w.type) },
            (if (fastest != null) (split.speed ?: 0.0) / fastest else (split.duration ?: 0.0) / longest).toFloat(), effortColor(split.type),
        )
    }
}

/** The whole plan at a glance: width is time, height is effort, and every repeat is written out. */
@Composable
private fun PlanPanel(w: Workout, f: Formatter) {
    val ink = LocalInk.current
    val blocks = remember(w.steps) { Plan.blocks(w.steps, w.facts[Fact.SPEED.name]) }
    Panel {
        Title(w.plan?.let { "\u2068$it\u2069" } ?: stringResource(R.string.plan))
        // Time runs from left to right in every chart of the app.
        if (blocks.size > 1) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Row(Modifier.fillMaxWidth().height(84.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(if (blocks.size > 30) 1.dp else 3.dp), verticalAlignment = Alignment.Bottom) {
            for (block in blocks) {
                val code = block.step.intensity
                val height = when {
                    code == null -> 0.7f
                    "WARMUP" in code || "COOLDOWN" in code -> 0.5f
                    "REST" in code || "RECOVERY" in code -> 0.3f
                    else -> 1f
                }
                Box(Modifier.weight(block.seconds.toFloat().coerceAtLeast(20f)).fillMaxHeight(height).clip(RoundedCornerShape(if (blocks.size > 30) 3.dp else 7.dp)).background(effortColor(code)))
            }
        } }
        for (step in w.steps) {
            if (step.ends?.startsWith("REPEAT") == true) {
                // Garmin places the repeat after the steps it repeats.
                val times = step.zone?.takeIf { step.ends == "REPEAT_UNTIL_STEPS_CMPLT" } ?: continue
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlyphIcon(Glyph.REPEAT, size = 18.dp, tint = ink.muted)
                    Text(stringResource(R.string.repeat, f.whole(times)), style = MaterialTheme.typography.labelLarge, color = ink.muted)
                }
            } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.padding(horizontal = 5.dp).size(8.dp, 30.dp).clip(CircleShape).background(effortColor(step.intensity)))
                Column {
                    Text(step.name?.let(f::humanize) ?: f.part(step.intensity), style = MaterialTheme.typography.bodyLarge)
                    f.step(step, w.type).takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = ink.muted) }
                }
            }
        }
    }
}

/** Bars compare how much was lifted in all; without weights they compare repetitions. */
@Composable
private fun Exercises(sets: List<ExerciseSet>, f: Formatter) {
    val hue = LocalInk.current.family(Family.MOVE.role)
    val most = sets.mapNotNull { it.volume }.maxOrNull()
    val reps = sets.mapNotNull { it.reps }.maxOrNull() ?: 1
    Panel {
        Title(stringResource(R.string.exercises))
        for (set in sets) {
            val count = if (set.sets != null && set.reps != null) stringResource(R.string.sets_reps, "${set.sets}", "${set.reps}") else set.reps?.let { stringResource(R.string.reps_count, "$it") }
            val share = if (most != null) set.volume?.div(most) else (set.reps ?: 0) / reps.toDouble()
            Bar(
                "\u2068${f.humanize(set.name)}\u2069", listOfNotNull(count, set.volume?.let { stringResource(R.string.volume, f.plain(it, MetricUnit.KILOGRAMS)) }).joinToString(" · "),
                set.maxWeight?.let { stringResource(R.string.up_to, f.plain(it, MetricUnit.KILOGRAMS)) }, share?.toFloat(), hue,
            )
        }
    }
}

/** Zones set for this sport, or the general ones. They are today's settings, not a record of that day's. */
private fun zoneFloors(readings: Map<String, Reading>, type: String?): List<Double?>? {
    val key = type.orEmpty()
    val sport = when { "run" in key -> "RUNNING"; "cycl" in key || "bik" in key -> "CYCLING"; "swim" in key -> "SWIMMING"; "row" in key -> "ROWING"; else -> "DEFAULT" }
    return (readings[GarminParser.ZONES + sport] ?: readings[GarminParser.ZONES + "DEFAULT"])?.series
}

/** The user picks where the file goes. The app keeps no copy, because a route shows where someone lives. */
@Composable
private fun SaveFile(id: Long, model: AppModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    val writer = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        busy = true
        scope.launch {
            val message = withContext(Dispatchers.IO) {
                try {
                    val bytes = model.repository.workoutFile(id)
                    if (bytes == null) R.string.file_none else {
                        context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(bytes) }
                        R.string.file_saved
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    R.string.file_failed
                }.also { if (it != R.string.file_saved) runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) } }
            }
            busy = false
            Toast.makeText(context, message, Toast.LENGTH_LONG).show()
        }
    }
    QuietButton(stringResource(R.string.save_file), Modifier.fillMaxWidth(), Glyph.DOWNLOAD, enabled = !busy) { writer.launch("garmin-$id.zip") }
}
