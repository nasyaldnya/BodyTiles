package io.github.nasyaldnya.bodytiles.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toOffset
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nasyaldnya.bodytiles.R
import io.github.nasyaldnya.bodytiles.data.Card
import io.github.nasyaldnya.bodytiles.data.Mode
import io.github.nasyaldnya.bodytiles.data.SettingsState
import io.github.nasyaldnya.bodytiles.data.SyncError
import io.github.nasyaldnya.bodytiles.design.CardSize
import io.github.nasyaldnya.bodytiles.design.Cards
import io.github.nasyaldnya.bodytiles.design.WidgetDesign
import io.github.nasyaldnya.bodytiles.metrics.Formatter
import io.github.nasyaldnya.bodytiles.metrics.Metrics
import io.github.nasyaldnya.bodytiles.metrics.Shown
import io.github.nasyaldnya.bodytiles.metrics.show
import io.github.nasyaldnya.bodytiles.render.Glyph
import io.github.nasyaldnya.bodytiles.render.Renderer
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.style.TextDecoration
import io.github.nasyaldnya.bodytiles.metrics.Shape
import io.github.nasyaldnya.bodytiles.metrics.Source
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Everything the user cares about, in the order they chose. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun TodayScreen(model: AppModel, state: SettingsState, nav: Navigator) {
    val stored by model.cards.collectAsStateWithLifecycle()
    val syncing by model.syncing.collectAsStateWithLifecycle()
    var arranging by rememberSaveable { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    // A local copy keeps dragging smooth; it is written back once per gesture.
    var cards by remember { mutableStateOf(stored.orEmpty()) }
    LaunchedEffect(stored) { stored?.let { cards = it } }
    fun commit(next: List<Card>) {
        cards = next
        model.saveCards(next)
    }

    val grid = rememberLazyGridState()
    val haptics = LocalHapticFeedback.current
    var dragged by remember { mutableStateOf<String?>(null) }
    var center by remember { mutableStateOf(Offset.Zero) }
    /** Where inside the card the finger landed, so the card stays under it. */
    var grab by remember { mutableStateOf(Offset.Zero) }
    var edge by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(edge) {
        while (edge != 0f) {
            grid.scrollBy(edge)
            androidx.compose.runtime.withFrameNanos { }
        }
    }
    BackHandler(arranging) { arranging = false }

    val live = LocalLive.current
    val context = LocalContext.current
    val formatter = remember(context) { Formatter(context) }
    val now = today(live.now)
    // While arranging everything is listed, so a hidden card can still be moved or removed.
    val visible = if (arranging) cards else cards.filter { c -> c.metricId !in Cards.optional || show(c.metricId, live.readings[c.metricId], live.now, now, formatter) is Shown.Value }
    PullToRefreshBox(syncing, onRefresh = { model.sync(manual = true) }, Modifier.fillMaxSize()) {
        val insets = WindowInsets.safeDrawing.asPaddingValues()
        LazyVerticalGrid(
            GridCells.Fixed(gridColumns()),
            Modifier.fillMaxSize().then(
                if (!arranging) Modifier else Modifier.pointerInput(Unit) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { at ->
                            val scroll = grid.layoutInfo.viewportStartOffset
                            grid.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                item.key is String && item.key != HEADER && item.key != FOOTER && androidx.compose.ui.geometry.Rect(item.offset.toOffset(), item.size.toSize()).contains(at + Offset(0f, scroll.toFloat()))
                            }?.let {
                                dragged = it.key as String
                                center = at + Offset(0f, scroll.toFloat())
                                grab = center - it.offset.toOffset()
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        },
                        onDrag = { change, amount ->
                            val key = dragged ?: return@detectDragGesturesAfterLongPress
                            change.consume()
                            center += amount
                            val height = grid.layoutInfo.viewportSize.height
                            edge = when {
                                change.position.y < height * 0.12f -> -14f
                                change.position.y > height * 0.85f -> 14f
                                else -> 0f
                            }
                            val over = grid.layoutInfo.visibleItemsInfo.firstOrNull { item ->
                                item.key != key && item.key != HEADER && item.key != FOOTER && androidx.compose.ui.geometry.Rect(item.offset.toOffset(), item.size.toSize()).deflate(item.size.width * 0.12f).contains(center)
                            }
                            if (over != null) {
                                val from = cards.indexOfFirst { it.id == key }
                                val to = cards.indexOfFirst { it.id == over.key }
                                if (from >= 0 && to >= 0) {
                                    cards = cards.toMutableList().apply { add(to, removeAt(from)) }
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                }
                            }
                        },
                        onDragEnd = { dragged = null; edge = 0f; model.saveCards(cards) },
                        onDragCancel = { dragged = null; edge = 0f; model.saveCards(cards) },
                    )
                },
            ),
            state = grid,
            contentPadding = PaddingValues(16.dp, insets.calculateTopPadding() + 12.dp, 16.dp, insets.calculateBottomPadding() + 104.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(HEADER, span = { GridItemSpan(maxLineSpan) }) { Header(state, model, arranging, nav, onArrange = { arranging = !arranging }) }
            itemsIndexed(visible, key = { _, c -> c.id }, span = { _, c -> GridItemSpan(if (c.size.full) 2 else 1) }) { index, card ->
                val lifted = card.id == dragged
                CardView(
                    card,
                    (if (lifted) Modifier else Modifier.animateItem()).zIndex(if (lifted) 1f else 0f).graphicsLayer {
                        if (lifted) grid.layoutInfo.visibleItemsInfo.firstOrNull { it.key == card.id }?.let {
                            translationX = center.x - grab.x - it.offset.x
                            translationY = center.y - grab.y - it.offset.y
                        }
                        val scale = if (lifted) 1.04f else if (arranging) 0.97f else 1f
                        scaleX = scale
                        scaleY = scale
                        alpha = if (lifted) 0.88f else 1f
                    },
                    arranging = arranging,
                    onOpen = { openCard(card, nav) },
                    onHold = {
                        arranging = true
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onRemove = { commit(cards - card) },
                    onResize = {
                        val next = CardSize.entries[(card.size.ordinal + 1) % CardSize.entries.size]
                        commit(cards.map { if (it.id == card.id) it.copy(size = next) else it })
                    },
                    onMove = { step ->
                        val to = index + step
                        if (to in cards.indices) commit(cards.toMutableList().apply { add(to, removeAt(index)) })
                    },
                )
            }
            item(FOOTER, span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (cards.isEmpty() && stored != null) Text(stringResource(R.string.empty_dashboard), color = LocalInk.current.muted, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(24.dp))
                    if (arranging || cards.isEmpty()) {
                        PrimaryButton(stringResource(R.string.add_card), glyph = Glyph.ADD) { adding = true }
                        QuietButton(stringResource(R.string.reset_layout), glyph = Glyph.UNDO) { model.resetCards() }
                    } else QuietButton(stringResource(R.string.arrange), glyph = Glyph.EDIT) { arranging = true }
                }
            }
        }
    }

    if (adding) {
        ModalBottomSheet(onDismissRequest = { adding = false }, containerColor = LocalInk.current.screen) {
            AddCards(cards, model, state.cycle) { card ->
                commit(cards + card)
                adding = false
            }
        }
    }
}

private const val HEADER = "#header"
private const val FOOTER = "#footer"

private fun openCard(card: Card, nav: Navigator) {
    val metric = card.metricId ?: card.design?.metricIds?.firstOrNull() ?: return
    nav.open(if (metric.startsWith("workout.")) Routes.WORKOUTS else Routes.metric(Cards.historyOf.entries.firstOrNull { it.value == metric }?.key ?: metric))
}

@Composable
private fun Header(state: SettingsState, model: AppModel, arranging: Boolean, nav: Navigator, onArrange: () -> Unit) {
    val ink = LocalInk.current
    val live = LocalLive.current
    val context = LocalContext.current
    val f = remember(context) { Formatter(context) }
    val today = Instant.ofEpochMilli(live.now).atZone(ZoneId.systemDefault()).toLocalDate()
    fun verdict(id: String) = (show(id, live.readings[id], live.now, today, f) as? Shown.Value)?.takeIf { it.dateLabel == null }?.let { f.verdict(Metrics[id]!!, it.reading) }
    val sleep = verdict("sleep.score")
    val energy = verdict("bodyBattery.latest")
    val headline = when {
        sleep != null && energy != null -> stringResource(R.string.headline, sleep, energy.lowercase())
        sleep != null -> stringResource(R.string.headline_sleep, sleep)
        energy != null -> stringResource(R.string.headline_energy, energy)
        else -> stringResource(R.string.headline_none)
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(f.date(today, "EEEE d MMMM"), Modifier.weight(1f), color = ink.muted, style = MaterialTheme.typography.titleSmall)
            if (arranging) PrimaryButton(stringResource(R.string.done), glyph = Glyph.CHECK, onClick = onArrange)
        }
        if (arranging) {
            Text(stringResource(R.string.arrange), style = MaterialTheme.typography.headlineMedium)
            Text(stringResource(R.string.arrange_hint), color = ink.muted, style = MaterialTheme.typography.bodyMedium)
            return@Column
        }
        Text(headline, style = MaterialTheme.typography.headlineMedium)
        StatusLine(state, f, nav)
        val note by model.note.collectAsStateWithLifecycle()
        LaunchedEffect(note) {
            if (note != null) {
                delay(10_000)
                model.note.value = null
            }
        }
        AnimatedVisibility(note != null) {
            // Kept while it fades out, so the words do not vanish before their panel.
            var last by remember { mutableStateOf(note) }
            note?.let { last = it }
            last?.let {
                Text(
                    noteText(it, state, f),
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(ink.raised).semantics { liveRegion = LiveRegionMode.Polite }.padding(16.dp, 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private fun watchSync(live: Live) = live.readings.values.mapNotNull { it.syncedAt }.maxOrNull()

private fun moment(millis: Long, f: Formatter, today: LocalDate): String {
    val at = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val time = f.clock(at.toLocalDateTime())
    return if (at.toLocalDate() == today) time else "${f.day(at.toLocalDate().toString(), today)} $time"
}

@Composable
private fun noteText(note: SyncNote, state: SettingsState, f: Formatter): String {
    val live = LocalLive.current
    val today = today(live.now)
    return when (note.kind) {
        SyncNote.Kind.FRESH -> stringResource(R.string.note_fresh)
        SyncNote.Kind.SAME -> watchSync(live)?.let { stringResource(R.string.note_same, moment(it, f, today)) } ?: stringResource(R.string.note_same_unknown)
        SyncNote.Kind.SOON -> stringResource(R.string.note_soon, note.seconds)
        SyncNote.Kind.ERROR -> when (note.error) {
            SyncError.LIMITED -> stringResource(R.string.note_limited, moment(state.blockedUntil, f, today))
            SyncError.OFFLINE -> stringResource(R.string.err_offline)
            SyncError.KEY_REJECTED -> stringResource(R.string.err_rejected)
            else -> stringResource(R.string.err_server)
        }
    }
}

/** Numbers pass through three places, and only the first one is under the user's control. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HowUpdatesWork(state: SettingsState, synced: Long?, f: Formatter, today: LocalDate, onClose: () -> Unit) {
    val ink = LocalInk.current
    val context = LocalContext.current
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = ink.screen) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp, 0.dp, 20.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.how_title), style = MaterialTheme.typography.headlineSmall)
            for (step in listOf(R.string.how_1, R.string.how_2, R.string.how_3)) Text(stringResource(step), style = MaterialTheme.typography.bodyLarge)
            Panel {
                FactRow(stringResource(R.string.how_watch), synced?.let { moment(it, f, today) } ?: stringResource(R.string.st_never))
                FactRow(stringResource(R.string.how_app), if (state.lastSuccess > 0) moment(state.lastSuccess, f, today) else stringResource(R.string.st_never))
            }
            val garmin = remember { context.packageManager.getLaunchIntentForPackage("com.garmin.android.apps.connectmobile") }
            if (garmin != null) PrimaryButton(stringResource(R.string.how_open), Modifier.fillMaxWidth(), Glyph.OPEN) { onClose(); context.startActivity(garmin) }
        }
    }
}

@Composable
private fun StatusLine(state: SettingsState, f: Formatter, nav: Navigator) {
    val ink = LocalInk.current
    val live = LocalLive.current
    val zone = ZoneId.systemDefault()
    val today = Instant.ofEpochMilli(live.now).atZone(zone).toLocalDate()
    val expired = state.mode == Mode.GARMIN && state.keyExpiryDay?.let { it < today.toEpochDay() } == true
    val soon = state.mode == Mode.GARMIN && state.keyExpiryDay?.let { it - today.toEpochDay() in 0..7 } == true
    val synced = watchSync(live)
    val text = when {
        state.mode == Mode.DEMO -> stringResource(R.string.sync_demo)
        state.mode == Mode.OFF -> stringResource(R.string.sync_off)
        state.error == SyncError.KEY_REJECTED -> stringResource(if (expired) R.string.key_expired else R.string.err_rejected)
        state.error == SyncError.OFFLINE -> stringResource(R.string.err_offline)
        state.error == SyncError.LIMITED -> stringResource(R.string.note_limited, moment(state.blockedUntil, f, today))
        state.error == SyncError.SERVER -> stringResource(R.string.err_server)
        soon -> stringResource(R.string.reminder_title)
        synced == null -> stringResource(R.string.sync_waiting)
        else -> stringResource(R.string.sync_watch, moment(synced, f, today))
    }
    Text(text, color = ink.muted, style = MaterialTheme.typography.bodyMedium)
    if (state.mode == Mode.GARMIN) {
        var explaining by remember { mutableStateOf(false) }
        if (state.lastSuccess > 0) Text(stringResource(R.string.sync_app, moment(state.lastSuccess, f, today)), color = ink.muted, style = MaterialTheme.typography.bodyMedium)
        Text(
            stringResource(R.string.sync_how), Modifier.clip(RoundedCornerShape(12.dp)).clickable { explaining = true }.heightIn(min = 40.dp).wrapContentHeight(),
            style = MaterialTheme.typography.labelLarge, textDecoration = TextDecoration.Underline,
        )
        if (explaining) HowUpdatesWork(state, synced, f, today) { explaining = false }
    }
    val action = when {
        state.mode != Mode.GARMIN -> R.string.connect
        state.error == SyncError.KEY_REJECTED || soon -> R.string.new_key
        else -> null
    }
    if (action != null) QuietButton(stringResource(action), Modifier.padding(top = 4.dp), glyph = Glyph.KEY) { nav.open(Routes.CONNECT) }
}

/** The design a card draws: the user's own, or the best automatic one in the app's material. */
@Composable
fun cardDesign(card: Card): WidgetDesign? {
    card.design?.let { return it }
    val metric = Metrics[card.metricId] ?: return null
    val id = LocalPaletteId.current
    val name = stringResource(metric.shortName)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return remember(card.metricId, card.size, id, name, rtl) { Cards.design(metric, card.size, name, palette(id).lifted(), rtl) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CardView(card: Card, modifier: Modifier, arranging: Boolean, onOpen: () -> Unit, onHold: () -> Unit, onRemove: () -> Unit, onResize: () -> Unit, onMove: (Int) -> Unit) {
    val design = cardDesign(card) ?: return
    val remove = stringResource(R.string.remove)
    val resize = stringResource(R.string.resize)
    val up = stringResource(R.string.move_up)
    val down = stringResource(R.string.move_down)
    val arrange = stringResource(R.string.arrange)
    Box(modifier.fillMaxWidth().aspectRatio(card.size.aspect)) {
        DesignImage(
            design,
            // Content steps back while arranging, so the corner buttons read clearly.
            Modifier.fillMaxSize().alpha(if (arranging) 0.5f else 1f).clip(RoundedCornerShape(26.dp))
                .then(if (arranging) Modifier else Modifier.combinedClickable(onLongClickLabel = arrange, onLongClick = onHold, onClick = onOpen))
                .semantics {
                    // Dragging has a full equivalent for screen readers and switches.
                    if (arranging) customActions = listOf(
                        CustomAccessibilityAction(up) { onMove(-1); true }, CustomAccessibilityAction(down) { onMove(1); true },
                        CustomAccessibilityAction(resize) { onResize(); true }, CustomAccessibilityAction(remove) { onRemove(); true },
                    )
                },
        )
        AnimatedVisibility(arranging, Modifier.align(Alignment.BottomStart)) { CornerButton(Glyph.CLOSE, remove, onRemove) }
        AnimatedVisibility(arranging, Modifier.align(Alignment.BottomEnd)) { CornerButton(if (card.size == CardSize.LARGE) Glyph.SHRINK else Glyph.RESIZE, resize, onResize) }
    }
}

@Composable
private fun CornerButton(glyph: Glyph, label: String, onClick: () -> Unit) {
    val ink = LocalInk.current
    Box(Modifier.size(52.dp).clickable(onClickLabel = label, onClick = onClick), contentAlignment = Alignment.Center) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(ink.accent), contentAlignment = Alignment.Center) { GlyphIcon(glyph, size = 18.dp, tint = ink.onAccent, description = label) }
    }
}

@Composable
private fun AddCards(cards: List<Card>, model: AppModel, cycle: Boolean, onAdd: (Card) -> Unit) {
    val designs by model.designs.collectAsStateWithLifecycle()
    val left = Cards.offered.filter { metric -> (cycle || metric.source != Source.CYCLE) && cards.none { it.metricId == metric.id } }
    val live = LocalLive.current
    val context = LocalContext.current
    val f = remember(context) { Formatter(context) }
    val ink = LocalInk.current
    LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding(), contentPadding = PaddingValues(20.dp, 0.dp, 20.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        item { Text(stringResource(R.string.add_card), style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(bottom = 8.dp)) }
        if (left.isEmpty()) item { Text(stringResource(R.string.all_added), color = ink.muted) }
        for ((family, group) in left.groupBy { it.family }.toSortedMap()) {
        item(key = family) { Text(stringResource(family.title), style = MaterialTheme.typography.titleSmall, color = ink.muted, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)) }
        items(group, key = { it.id }) { metric ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable {
                    onAdd(Card(metric.id, Cards.defaults.firstOrNull { it.first == metric.id }?.second ?: CardSize.SMALL, metric.id, null))
                }.heightIn(min = 56.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                GlyphIcon(Renderer.glyph(metric), tint = ink.family(metric.family.role))
                Text(stringResource(metric.name), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                live.readings[metric.id]?.value?.takeIf { metric.shape != Shape.WORKOUT }?.let { Text(f.plain(it, metric.unit), style = MaterialTheme.typography.bodyMedium, color = ink.muted) }
                GlyphIcon(Glyph.ADD, size = 20.dp, tint = ink.muted)
            }
        }
        }
        if (designs.isNotEmpty()) item { Text(stringResource(R.string.my_designs), style = MaterialTheme.typography.titleSmall, color = ink.muted, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp)) }
        items(designs, key = { it.id }) { saved ->
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable { model.addDesignCard(saved.design) }.heightIn(min = 56.dp).padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                GlyphIcon(Glyph.PALETTE, tint = ink.accent)
                Text(saved.design.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                GlyphIcon(Glyph.ADD, size = 20.dp, tint = ink.muted)
            }
        }
    }
}

fun today(now: Long): LocalDate = Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate()
