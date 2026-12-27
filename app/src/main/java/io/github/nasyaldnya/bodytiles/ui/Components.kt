package io.github.nasyaldnya.bodytiles.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.height
import io.github.nasyaldnya.bodytiles.metrics.MetricDefinition
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.nasyaldnya.bodytiles.R
import io.github.nasyaldnya.bodytiles.design.WidgetDesign
import io.github.nasyaldnya.bodytiles.metrics.Reading
import io.github.nasyaldnya.bodytiles.render.Glyph
import io.github.nasyaldnya.bodytiles.render.RenderRequest
import io.github.nasyaldnya.bodytiles.render.Rendered
import io.github.nasyaldnya.bodytiles.render.Renderer
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Readings and account state every drawing needs. */
data class Live(val readings: Map<String, Reading> = emptyMap(), val demo: Boolean = true, val now: Long = System.currentTimeMillis())
val LocalLive = staticCompositionLocalOf { Live() }

@Composable
fun GlyphIcon(glyph: Glyph, modifier: Modifier = Modifier, size: Dp = 22.dp, tint: Color = LocalInk.current.foreground, description: String? = null) {
    val path = remember(glyph) { glyph.path.asComposePath() }
    Box(
        modifier.size(size)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier)
            .drawBehind { scale(this.size.width / 24f, pivot = androidx.compose.ui.geometry.Offset.Zero) { drawPath(path, tint) } },
    )
}

/** Draws a design with the widget renderer at exactly the space given. */
@Composable
fun DesignImage(
    design: WidgetDesign,
    modifier: Modifier = Modifier,
    dark: Boolean = LocalInk.current.dark,
    refreshable: Boolean = false,
    radius: Dp = 26.dp,
    live: Live = LocalLive.current,
    onRendered: (Rendered) -> Unit = {},
) {
    val context = LocalContext.current
    val renderer = remember(context) { Renderer(context) }
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        var shown by remember { mutableStateOf<Rendered?>(null) }
        LaunchedEffect(design, live, w, h, dark, density.density, density.fontScale, renderer, refreshable) {
            if (w <= 0 || h <= 0) return@LaunchedEffect
            val request = RenderRequest(
                design, live.readings, w, h, density.density, density.fontScale, dark, with(density) { radius.toPx() },
                live.now, ZoneId.systemDefault(), demo = live.demo && refreshable, refreshable = refreshable,
            )
            shown = withContext(Dispatchers.Default) { renderer.render(request) }.also(onRendered)
        }
        shown?.let { Image(it.bitmap.asImageBitmap(), it.description, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds) }
            ?: Box(Modifier.fillMaxSize().clip(RoundedCornerShape(radius)).background(LocalInk.current.card))
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, glyph: Glyph? = null, enabled: Boolean = true, onClick: () -> Unit) =
    PillButton(text, modifier, glyph, enabled, LocalInk.current.accent, LocalInk.current.onAccent, onClick)

@Composable
fun QuietButton(text: String, modifier: Modifier = Modifier, glyph: Glyph? = null, enabled: Boolean = true, tint: Color = LocalInk.current.foreground, onClick: () -> Unit) =
    PillButton(text, modifier, glyph, enabled, LocalInk.current.raised, tint, onClick)

@Composable
private fun PillButton(text: String, modifier: Modifier, glyph: Glyph?, enabled: Boolean, background: Color, tint: Color, onClick: () -> Unit) {
    Row(
        modifier.alpha(if (enabled) 1f else 0.45f).clip(CircleShape).background(background)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).defaultMinSize(minHeight = 48.dp).padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) {
            GlyphIcon(glyph, size = 19.dp, tint = tint)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, color = tint, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun RoundButton(glyph: Glyph, description: String, modifier: Modifier = Modifier, enabled: Boolean = true, background: Color = LocalInk.current.raised, tint: Color = LocalInk.current.foreground, onClick: () -> Unit) {
    Box(
        modifier.size(48.dp).alpha(if (enabled) 1f else 0.35f).clip(CircleShape).background(background)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = description, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) { GlyphIcon(glyph, tint = tint) }
}

/** One choice from a few. Scrolls sideways when labels do not fit. */
@Composable
fun <T> Choices(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, glyph: (T) -> Glyph? = { null }, onSelect: (T) -> Unit) {
    val ink = LocalInk.current
    // Opens at the current choice, so a long list never hides what is selected.
    val list = rememberLazyListState(initialFirstVisibleItemIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0))
    LazyRow(modifier.fillMaxWidth(), list, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(options) { (value, label) ->
            val on = value == selected
            Row(
                Modifier.clip(CircleShape).background(if (on) ink.accent else ink.raised).selectable(on, role = Role.RadioButton) { onSelect(value) }
                    .defaultMinSize(minHeight = 44.dp).padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                glyph(value)?.let { GlyphIcon(it, size = 17.dp, tint = if (on) ink.onAccent else ink.muted) }
                Text(label, style = MaterialTheme.typography.labelLarge, color = if (on) ink.onAccent else ink.foreground, maxLines = 1)
            }
        }
    }
}

@Composable
fun Section(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = LocalInk.current.muted)
        content()
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(26.dp)).background(LocalInk.current.card).padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp), content = content)

@Composable
fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val ink = LocalInk.current
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(
            checked, onChange, Modifier.semantics { contentDescription = label },
            colors = SwitchDefaults.colors(checkedTrackColor = ink.accent, checkedThumbColor = ink.onAccent, uncheckedTrackColor = ink.raised, uncheckedBorderColor = ink.muted, uncheckedThumbColor = ink.muted),
        )
    }
}

@Composable
fun FactRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = LocalInk.current.muted)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun TopBar(title: String, onBack: () -> Unit, glyph: Glyph? = null, actions: @Composable () -> Unit = {}) {
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.clip(CircleShape).clickable(role = Role.Button, onClick = onBack)) {
            Box(Modifier.size(48.dp).background(LocalInk.current.raised), contentAlignment = Alignment.Center) {
                GlyphIcon(glyph ?: Glyph.BACK, Modifier.graphicsFlip(rtl && glyph == null), description = stringResource(if (glyph == null) R.string.back else R.string.close))
            }
        }
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

private fun Modifier.graphicsFlip(flip: Boolean) = if (flip) graphicsLayer { scaleX = -1f } else this

@Composable
fun Confirm(title: String, text: String, action: String, danger: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = { onDismiss(); onConfirm() }) { Text(action, color = if (danger) LocalInk.current.danger else LocalInk.current.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel), color = LocalInk.current.muted) } },
    )
}

/** Two columns on a phone held upright, four where there is room: landscape, foldables and tablets. */
@Composable
fun gridColumns(): Int = with(LocalDensity.current) { if (LocalWindowInfo.current.containerSize.width.toDp() >= 600.dp) 4 else 2 }

/** Keeps reading screens at a comfortable width on wide displays. */
@Composable
fun Readable(content: @Composable () -> Unit) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { Box(Modifier.widthIn(max = 640.dp)) { content() } }

/** Two short rows instead of one endless list: first the kind of reading, then the reading. */
@Composable
fun MetricChoices(options: List<MetricDefinition>, selected: String?, onSelect: (MetricDefinition) -> Unit) {
    val families = options.map { it.family }.distinct().sortedBy { it.ordinal }
    var family by remember(selected) { mutableStateOf(options.firstOrNull { it.id == selected }?.family ?: families.firstOrNull()) }
    Choices(families.map { it to stringResource(it.title) }, family) { family = it }
    val shown = options.filter { it.family == family }
    // A fresh list per family starts at its beginning.
    androidx.compose.runtime.key(family) {
        Choices(shown.map { it.id to stringResource(it.name) }, selected.orEmpty(), glyph = { id -> shown.firstOrNull { it.id == id }?.let { Renderer.glyph(it) } }) { id -> shown.firstOrNull { it.id == id }?.let(onSelect) }
    }
}

/** A share of a whole as a length. */
@Composable
fun Track(share: Float, hue: Color, modifier: Modifier = Modifier, height: Dp = 12.dp) =
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(hue.copy(alpha = 0.14f))) {
        Box(Modifier.fillMaxWidth(share.coerceIn(0.02f, 1f)).height(height).clip(CircleShape).background(hue))
    }
