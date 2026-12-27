package io.github.nasyaldnya.gwidgets.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import io.github.nasyaldnya.gwidgets.R
import io.github.nasyaldnya.gwidgets.data.EditTarget
import io.github.nasyaldnya.gwidgets.design.Align
import io.github.nasyaldnya.gwidgets.design.BackdropType
import io.github.nasyaldnya.gwidgets.design.DesignCodec
import io.github.nasyaldnya.gwidgets.design.EditorState
import io.github.nasyaldnya.gwidgets.design.Element
import io.github.nasyaldnya.gwidgets.design.ElementType
import io.github.nasyaldnya.gwidgets.design.Grid
import io.github.nasyaldnya.gwidgets.design.Palettes
import io.github.nasyaldnya.gwidgets.design.ThemeMode
import io.github.nasyaldnya.gwidgets.design.WidgetDesign
import io.github.nasyaldnya.gwidgets.design.accepts
import io.github.nasyaldnya.gwidgets.design.definition
import io.github.nasyaldnya.gwidgets.metrics.Family
import io.github.nasyaldnya.gwidgets.metrics.Metrics
import io.github.nasyaldnya.gwidgets.metrics.Shape
import io.github.nasyaldnya.gwidgets.render.Glyph
import io.github.nasyaldnya.gwidgets.render.Rendered
import io.github.nasyaldnya.gwidgets.render.Renderer
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Direct editing on the real drawing. [aspect] is the installed widget's shape, when there is one. */
@Composable
fun EditorScreen(target: EditTarget, aspect: Float?, model: AppModel, onClose: () -> Unit, onSaved: () -> Unit = onClose, onReplace: (() -> Unit)? = null) {
    val context = LocalContext.current
    val repository = model.repository
    val scope = rememberCoroutineScope()
    var original by remember { mutableStateOf<WidgetDesign?>(null) }
    var state by remember { mutableStateOf<EditorState?>(null) }
    LaunchedEffect(target.key) {
        val saved = repository.load(target) ?: return@LaunchedEffect onClose()
        val draft = repository.draft(target)?.takeIf { it != saved }
        original = saved
        state = EditorState(draft ?: saved)
        if (draft != null) Toast.makeText(context, R.string.draft_restored, Toast.LENGTH_SHORT).show()
    }
    val now = state ?: return
    val changed = now.design != original
    // Autosave: a call or a dead battery must not cost the user their work.
    LaunchedEffect(now.design) {
        if (!changed) return@LaunchedEffect repository.discardDraft(target)
        delay(400)
        repository.saveDraft(target, now.design)
    }
    var leaving by remember { mutableStateOf(false) }
    val save = { scope.launch { repository.save(target, now.design); onSaved() }; Unit }
    val leave = { if (changed) leaving = true else onClose() }
    BackHandler { leave() }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val ink = LocalInk.current

    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(16.dp, 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RoundButton(Glyph.CLOSE, stringResource(R.string.close), onClick = leave)
            RoundButton(Glyph.UNDO, stringResource(R.string.undo), enabled = now.canUndo) { state = now.undo() }
            RoundButton(Glyph.REDO, stringResource(R.string.redo), enabled = now.canRedo) { state = now.redo() }
            Box(Modifier.weight(1f))
            PrimaryButton(stringResource(R.string.save), glyph = Glyph.CHECK, onClick = save)
        }
        // Side by side when the screen is wider than tall; stacked otherwise.
        val window = LocalWindowInfo.current.containerSize
        val stage: @Composable (Modifier) -> Unit = { at -> Stage(now, aspect ?: now.design.aspect, at) { state = it; if (it.selected != null && it.selected != now.selected) tab = 0 } }
        val panel: @Composable (Modifier) -> Unit = { at -> Column(at.clip(RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)).background(ink.card)) {
            Choices(
                listOf(0 to stringResource(R.string.ed_element), 1 to stringResource(R.string.ed_add), 2 to stringResource(R.string.ed_style)), tab, Modifier.padding(16.dp, 16.dp, 16.dp, 4.dp),
                glyph = { listOf(Glyph.EDIT, Glyph.ADD, Glyph.PALETTE)[it] },
            ) { tab = it }
            Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(22.dp)) {
                when (tab) {
                    0 -> now.element?.let { ElementPanel(it, now) { next -> state = next } }
                        ?: Text(stringResource(R.string.ed_tap), color = ink.muted, style = MaterialTheme.typography.bodyLarge)
                    1 -> AddPanel(now) { next -> state = next; tab = 0 }
                    else -> StylePanel(now, onReplace) { next -> state = next }
                }
            }
        } }
        if (window.width > window.height) Row(Modifier.weight(1f)) {
            stage(Modifier.weight(1f).fillMaxHeight())
            panel(Modifier.weight(1f).fillMaxHeight())
        } else {
            stage(Modifier.fillMaxWidth().weight(0.9f))
            panel(Modifier.fillMaxWidth().weight(1.1f))
        }
    }
    if (leaving) AlertDialog(
        onDismissRequest = { leaving = false },
        title = { Text(stringResource(R.string.unsaved_title), style = MaterialTheme.typography.titleLarge) },
        text = { Text(stringResource(R.string.unsaved_text), style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton({ leaving = false; save() }) { Text(stringResource(R.string.save), color = ink.accent) } },
        dismissButton = { TextButton({ leaving = false; scope.launch { repository.discardDraft(target); onClose() } }) { Text(stringResource(R.string.discard), color = ink.danger) } },
    )
}

/** The widget itself, with the grid, the selection and the finger on top of it. */
@Composable
private fun Stage(state: EditorState, aspect: Float, modifier: Modifier, onChange: (EditorState) -> Unit) {
    val ink = LocalInk.current
    val haptics = LocalHapticFeedback.current
    val current by rememberUpdatedState(state)
    val change by rememberUpdatedState(onChange)
    var drawn by remember { mutableStateOf<Rendered?>(null) }
    var ghost by remember { mutableStateOf<Element?>(null) }
    BoxWithConstraints(modifier.padding(horizontal = 24.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        val width = min(maxWidth, maxHeight * aspect).let { if (aspect < 1.4f) min(it, maxWidth * 0.72f) else it }
        // Physical coordinates: the grid never mirrors with the language.
        Box(Modifier.size(width, width / aspect)) {
            DesignImage(state.design, Modifier.fillMaxSize(), dark = when (state.design.theme.mode) { ThemeMode.SYSTEM -> ink.dark; ThemeMode.LIGHT -> false; ThemeMode.DARK -> true }, refreshable = true, onRendered = { drawn = it })
            Canvas(
                Modifier.fillMaxSize()
                    .pointerInput(Unit) {
                        detectTapGestures { at -> change(current.select(drawn?.hit(at, current))) }
                    }
                    .pointerInput(Unit) {
                        var start: Element? = null
                        var resizing = false
                        var moved = Offset.Zero
                        fun finish(apply: Boolean) {
                            val e = start
                            val g = ghost
                            if (apply && e != null && g != null) {
                                val next = if (resizing) current.resize(e.id, g.w, g.h) else current.move(e.id, g.x, g.y)
                                if (next === current && g != e) haptics.performHapticFeedback(HapticFeedbackType.LongPress) else change(next)
                            }
                            start = null
                            ghost = null
                        }
                        detectDragGestures(
                            onDragStart = { at ->
                                moved = Offset.Zero
                                val r = drawn
                                val selected = current.element
                                val corner = selected?.let { r?.box(it) }
                                resizing = corner != null && (at - Offset(corner.right, corner.bottom)).getDistance() < 30.dp.toPx()
                                start = if (resizing) selected else r?.hit(at, current)?.let { id -> current.design.elements.first { it.id == id } }
                                start?.let { if (it.id != current.selected) change(current.select(it.id)) }
                            },
                            onDragEnd = { finish(true) },
                            onDragCancel = { finish(false) },
                            onDrag = { event, amount ->
                                event.consume()
                                moved += amount
                                val e = start ?: return@detectDragGestures
                                val r = drawn ?: return@detectDragGestures
                                val dx = (moved.x / r.pitchX).roundToInt()
                                val dy = (moved.y / r.pitchY).roundToInt()
                                val grid = current.design.grid
                                val next = if (resizing) e.copy(w = (e.w + dx).coerceIn(1, grid.columns - e.x), h = (e.h + dy).coerceIn(1, grid.rows - e.y))
                                else e.copy(x = (e.x + dx).coerceIn(0, grid.columns - e.w), y = (e.y + dy).coerceIn(0, grid.rows - e.h))
                                if (next != ghost) {
                                    ghost = next
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            },
                        )
                    },
            ) {
                val r = drawn ?: return@Canvas
                val round = CornerRadius(10.dp.toPx())
                val tone = if (ink.dark) Color.White else Color.Black
                if (ghost != null) {
                    for (x in 0..state.design.grid.columns) for (y in 0..state.design.grid.rows) drawCircle(tone.copy(alpha = 0.28f), 1.4.dp.toPx(), Offset(r.content.left + x * r.pitchX, r.content.top + y * r.pitchY))
                }
                state.element?.let { e ->
                    val b = r.box(e)
                    drawRoundRect(ink.accent, Offset(b.left, b.top) - Offset(4.dp.toPx(), 4.dp.toPx()), Size(b.width() + 8.dp.toPx(), b.height() + 8.dp.toPx()), round, style = Stroke(1.8.dp.toPx()))
                    drawCircle(ink.accent, 9.dp.toPx(), Offset(b.right, b.bottom))
                    drawCircle(ink.onAccent, 3.5.dp.toPx(), Offset(b.right, b.bottom))
                }
                ghost?.let { g ->
                    val b = r.box(g)
                    drawRoundRect(ink.accent.copy(alpha = 0.22f), Offset(b.left, b.top), Size(b.width(), b.height()), round)
                    drawRoundRect(ink.accent, Offset(b.left, b.top), Size(b.width(), b.height()), round, style = Stroke(2.dp.toPx()))
                }
            }
        }
    }
}

private fun Rendered.box(e: Element) = android.graphics.RectF(
    content.left + e.x * pitchX, content.top + e.y * pitchY,
    (content.left + (e.x + e.w) * pitchX).coerceAtMost(content.right), (content.top + (e.y + e.h) * pitchY).coerceAtMost(content.bottom),
)

private fun Rendered.hit(at: Offset, state: EditorState): String? = state.design.elements.firstOrNull { box(it).contains(at.x, at.y) }?.id

private val typeNames = mapOf(
    ElementType.VALUE to R.string.ty_value, ElementType.TEXT to R.string.ty_text, ElementType.ICON to R.string.ty_icon, ElementType.RING to R.string.ty_ring,
    ElementType.BAR to R.string.ty_bar, ElementType.GRAIN to R.string.ty_grain, ElementType.VERNIER to R.string.ty_vernier, ElementType.PLUMB to R.string.ty_plumb,
    ElementType.RIBBON to R.string.ty_ribbon, ElementType.LINE to R.string.ty_line, ElementType.SKYLINE to R.string.ty_skyline, ElementType.WORKOUT to R.string.ty_workout,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ElementPanel(e: Element, state: EditorState, onChange: (EditorState) -> Unit) {
    val metric = e.definition
    fun edit(change: (Element) -> Element) = onChange(state.update(e.id, change))
    if (e.type == ElementType.TEXT) {
        LongField(stringResource(R.string.ed_text), e.text.orEmpty()) { text -> edit { it.copy(text = text) } }
    } else {
        Section(stringResource(R.string.ed_reading)) {
            Choices(Metrics.all.map { it.id to stringResource(it.name) }, e.metric.orEmpty(), glyph = { Metrics[it]?.let { m -> Renderer.glyph(m) } }) { id -> onChange(state.setMetric(e.id, Metrics[id]!!)) }
        }
        if (metric != null) Section(stringResource(R.string.ed_shape)) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                for (type in EditorState.shapesFor(metric)) ShapeTile(type, metric.id, state.design, Modifier.width(104.dp), selected = type == e.type) { edit { it.copy(type = type) } }
            }
        }
    }
    Section(stringResource(R.string.ed_layout)) {
        // Arrows point at physical directions, so their order never mirrors.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) { Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            fun step(dx: Int, dy: Int) = onChange(state.move(e.id, e.x + dx, e.y + dy))
            fun grow(dw: Int, dh: Int) = onChange(state.resize(e.id, e.w + dw, e.h + dh))
            RoundButton(Glyph.LEFT, stringResource(R.string.ed_left)) { step(-1, 0) }
            RoundButton(Glyph.RIGHT, stringResource(R.string.ed_right)) { step(1, 0) }
            RoundButton(Glyph.UP, stringResource(R.string.ed_up)) { step(0, -1) }
            RoundButton(Glyph.DOWN, stringResource(R.string.ed_down)) { step(0, 1) }
        } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            fun grow(dw: Int, dh: Int) = onChange(state.resize(e.id, e.w + dw, e.h + dh))
            QuietButton(stringResource(R.string.ed_wider)) { grow(1, 0) }
            QuietButton(stringResource(R.string.ed_narrower)) { grow(-1, 0) }
            QuietButton(stringResource(R.string.ed_taller)) { grow(0, 1) }
            QuietButton(stringResource(R.string.ed_shorter)) { grow(0, -1) }
        }
    }
    Section(stringResource(R.string.ed_color)) { Hues(e.color, state.design) { role -> edit { it.copy(color = role) } } }
    Section(stringResource(R.string.ed_align)) {
        Choices(listOf(Align.START to stringResource(R.string.al_start), Align.CENTER to stringResource(R.string.al_center), Align.END to stringResource(R.string.al_end)), e.align) { a -> edit { it.copy(align = a) } }
    }
    Section(stringResource(R.string.ed_text_size)) {
        Choices(listOf(70, 85, 100, 120, 150).map { it to "\u2066$it%\u2069" }, e.textScale) { s -> edit { it.copy(textScale = s) } }
    }
    if (metric != null && metric.shape == Shape.SERIES && metric.id.endsWith(".days")) Section(stringResource(R.string.ed_range)) {
        Choices(listOf(7, 14, 28).map { it to "$it" }, e.days) { d -> edit { it.copy(days = d) } }
    }
    if (e.type != ElementType.TEXT) Section(stringResource(R.string.ed_details)) {
        ToggleRow(stringResource(R.string.ed_label), e.showLabel) { on -> edit { it.copy(showLabel = on) } }
        ToggleRow(stringResource(R.string.ed_unit), e.showUnit) { on -> edit { it.copy(showUnit = on) } }
    }
    QuietButton(stringResource(R.string.delete), Modifier.fillMaxWidth(), Glyph.DELETE, tint = LocalInk.current.danger) { onChange(state.remove(e.id)) }
}

@Composable
private fun AddPanel(state: EditorState, onChange: (EditorState) -> Unit) {
    val context = LocalContext.current
    val text = stringResource(R.string.ty_text)
    // Plain rows: FlowRow asks for intrinsic sizes, which live previews cannot give.
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (row in ElementType.entries.chunked(3)) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            for (type in row) ShapeTile(type, samples[type], state.design, Modifier.weight(1f)) {
                val next = state.add(type, text)
                if (next == null) Toast.makeText(context, R.string.ed_no_room, Toast.LENGTH_SHORT).show() else onChange(next)
            }
            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

/** The metric that shows each shape at its best. */
private val samples = mapOf(
    ElementType.VALUE to "steps.today", ElementType.ICON to "heart.resting", ElementType.RING to "bodyBattery.latest", ElementType.BAR to "steps.today",
    ElementType.GRAIN to "stress.average", ElementType.VERNIER to "heart.resting", ElementType.PLUMB to "hrv.night", ElementType.RIBBON to "sleep.stages",
    ElementType.LINE to "heart.day", ElementType.SKYLINE to "steps.days", ElementType.WORKOUT to "workout.latest",
)

/** Shows a shape by drawing it with the user's own reading and colours. */
@Composable
private fun ShapeTile(type: ElementType, metric: String?, design: WidgetDesign, modifier: Modifier, selected: Boolean = false, onClick: () -> Unit) {
    val ink = LocalInk.current
    val name = stringResource(typeNames.getValue(type))
    val mini = remember(type, metric, design.theme, name) {
        WidgetDesign(
            name = name, grid = Grid(1, 1), theme = design.theme.copy(opacity = 100, mode = ThemeMode.SYSTEM), showHeader = false,
            elements = listOf(Element("a", type, metric, 0, 0, 1, 1, align = Align.CENTER, showLabel = false, showUnit = false, text = "Aa".takeIf { type == ElementType.TEXT })),
        )
    }
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button, onClickLabel = name, onClick = onClick).padding(3.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        DesignImage(
            mini, Modifier.fillMaxWidth().aspectRatio(1.35f).border(if (selected) 2.5.dp else 1.dp, if (selected) ink.accent else ink.muted.copy(alpha = 0.3f), RoundedCornerShape(20.dp)).clearAndSetSemantics { },
            radius = 20.dp,
        )
        Text(name, style = MaterialTheme.typography.labelMedium, color = if (selected) ink.foreground else ink.muted, maxLines = 1)
    }
}

@Composable
private fun StylePanel(state: EditorState, onReplace: (() -> Unit)?, onChange: (EditorState) -> Unit) {
    val design = state.design
    val theme = design.theme
    val ink = LocalInk.current
    if (onReplace != null) QuietButton(stringResource(R.string.choose_design), Modifier.fillMaxWidth(), Glyph.WIDGETS, onClick = onReplace)
    Section(stringResource(R.string.ed_material)) {
        Materials(Palettes.all.firstOrNull { it.light == theme.light && it.dark == theme.dark }?.id) { id -> onChange(state.change(design.copy(theme = theme.copy(light = palette(id).light, dark = palette(id).dark)))) }
    }
    Section(stringResource(R.string.ed_backdrop)) {
        Choices(listOf(null to stringResource(R.string.bd_none), BackdropType.TIDE to stringResource(R.string.bd_tide), BackdropType.CONTOUR to stringResource(R.string.bd_contour)), design.backdrop?.type) { onChange(state.setBackdrop(it)) }
        design.backdrop?.let { b ->
            Choices(Metrics.all.filter(b.type::accepts).map { it.id to stringResource(it.name) }, b.metric, glyph = { Metrics[it]?.let { m -> Renderer.glyph(m) } }) { id -> onChange(state.change(design.copy(backdrop = b.copy(metric = id)))) }
        }
    }
    Section(stringResource(R.string.ed_mode)) {
        Choices(listOf(ThemeMode.SYSTEM to stringResource(R.string.th_system), ThemeMode.LIGHT to stringResource(R.string.th_light), ThemeMode.DARK to stringResource(R.string.th_dark)), theme.mode) { onChange(state.change(design.copy(theme = theme.copy(mode = it)))) }
    }
    Section(stringResource(R.string.ed_opacity)) {
        // Committed on release, so one gesture is one undo step.
        var value by remember(theme.opacity) { mutableFloatStateOf(theme.opacity.toFloat()) }
        val label = stringResource(R.string.ed_opacity)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Slider(
                value, { value = it }, Modifier.weight(1f).semantics { contentDescription = label }, valueRange = 0f..100f,
                onValueChangeFinished = { onChange(state.change(design.copy(theme = theme.copy(opacity = value.roundToInt())))) },
                colors = SliderDefaults.colors(thumbColor = ink.accent, activeTrackColor = ink.accent, inactiveTrackColor = ink.raised),
            )
            Text("\u2066${value.roundToInt()}%\u2069", Modifier.width(48.dp), style = MaterialTheme.typography.labelLarge)
        }
    }
    ToggleRow(stringResource(R.string.ed_header), design.showHeader) { onChange(state.change(design.copy(showHeader = it))) }
    LongField(stringResource(R.string.ed_name), design.name) { if (it.isNotBlank()) onChange(state.change(design.copy(name = it))) }
}

@Composable
private fun LongField(label: String, value: String, onChange: (String) -> Unit) {
    var text by remember { mutableStateOf(value) }
    OutlinedTextField(text, { text = it.take(DesignCodec.MAX_TEXT); onChange(text) }, Modifier.fillMaxWidth(), label = { Text(label) }, singleLine = true, shape = RoundedCornerShape(18.dp))
}

@Composable
fun Materials(selected: String?, onSelect: (String) -> Unit) {
    val ink = LocalInk.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (p in Palettes.all) {
            val on = p.id == selected
            val colors = if (ink.dark) p.dark else p.light
            Column(
                Modifier.clip(RoundedCornerShape(20.dp)).selectable(on, role = Role.RadioButton) { onSelect(p.id) }.padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(
                    Modifier.size(62.dp).clip(RoundedCornerShape(20.dp)).background(parse(colors.getValue("surface"))).border(if (on) 2.5.dp else 1.dp, if (on) ink.accent else ink.muted.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) { Box(Modifier.size(22.dp).clip(CircleShape).background(parse(colors.getValue("accent")))) }
                Text(stringResource(p.name), style = MaterialTheme.typography.labelMedium, color = if (on) ink.foreground else ink.muted)
            }
        }
    }
}

@Composable
private fun Hues(selected: String?, design: WidgetDesign, onSelect: (String?) -> Unit) {
    val ink = LocalInk.current
    val auto = stringResource(R.string.co_auto)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Choices(listOf(null to auto), selected.takeIf { it == null } ?: "", Modifier.width(120.dp)) { onSelect(null) }
        for (role in Family.entries.map { it.role } + listOf("accent", "foreground", "muted")) {
            val on = role == selected
            Box(Modifier.size(48.dp).clip(CircleShape).selectable(on, role = Role.RadioButton) { onSelect(role) }.semantics { contentDescription = role }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(parse(Palettes.resolve(design.theme, ink.dark, role))).border(if (on) 3.dp else 1.dp, if (on) ink.foreground else ink.muted.copy(alpha = 0.3f), CircleShape))
            }
        }
    }
}
