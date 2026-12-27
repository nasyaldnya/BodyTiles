package io.github.nasyaldnya.bodytiles.ui

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nasyaldnya.bodytiles.R
import io.github.nasyaldnya.bodytiles.data.SavedDesign
import io.github.nasyaldnya.bodytiles.design.DesignCodec
import io.github.nasyaldnya.bodytiles.design.DesignException
import io.github.nasyaldnya.bodytiles.design.DesignProblem
import io.github.nasyaldnya.bodytiles.design.EditorState
import io.github.nasyaldnya.bodytiles.design.Templates
import io.github.nasyaldnya.bodytiles.design.WidgetDesign
import io.github.nasyaldnya.bodytiles.metrics.Metrics
import io.github.nasyaldnya.bodytiles.render.Glyph
import io.github.nasyaldnya.bodytiles.widget.Pinning
import android.appwidget.AppWidgetManager
import android.content.Intent
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val WidgetDesign.aspect get() = grid.columns.toFloat() / grid.rows

/** Reads at most one byte more than allowed, so a huge file never reaches memory. */
suspend fun readDesign(context: android.content.Context, uri: Uri): WidgetDesign = withContext(Dispatchers.IO) {
    val bytes = try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val buffer = ByteArray(DesignCodec.MAX_BYTES + 1)
            var length = 0
            while (length < buffer.size) {
                val n = input.read(buffer, length, buffer.size - length)
                if (n < 0) break
                length += n
            }
            buffer.copyOf(length)
        }
    } catch (_: Exception) {
        null
    } ?: throw DesignException(DesignProblem.DAMAGED)
    if (bytes.size > DesignCodec.MAX_BYTES) throw DesignException(DesignProblem.TOO_LARGE)
    DesignCodec.decode(bytes.decodeToString())
}

fun problemText(problem: DesignProblem): Int = when (problem) {
    DesignProblem.TOO_LARGE -> R.string.imp_large
    DesignProblem.DAMAGED -> R.string.imp_damaged
    DesignProblem.NEWER_VERSION -> R.string.imp_newer
    else -> R.string.imp_invalid
}

@Composable
private fun rememberPin(): (WidgetDesign) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    return { design ->
        scope.launch {
            val asked = Pinning.supported(context) && Pinning.request(context, design)
            if (!asked) Toast.makeText(context, R.string.pin_unsupported, Toast.LENGTH_LONG).show()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StudioScreen(model: AppModel, nav: Navigator) {
    val designs by model.designs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ink = LocalInk.current
    var opened by remember { mutableStateOf<SavedDesign?>(null) }
    var incoming by remember { mutableStateOf<WidgetDesign?>(null) }
    var creating by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try { incoming = readDesign(context, uri) } catch (e: DesignException) { Toast.makeText(context, problemText(e.problem), Toast.LENGTH_LONG).show() }
        }
    }
    var installed by remember { mutableStateOf(emptyList<Pair<Int, WidgetDesign>>()) }
    // Widgets change outside the app, so the list is read again on every return to it.
    LifecycleResumeEffect(Unit) {
        val job = scope.launch { installed = model.repository.installedDesigns() }
        onPauseOrDispose { job.cancel() }
    }
    val insets = WindowInsets.safeDrawing.asPaddingValues()
    LazyVerticalGrid(
        GridCells.Fixed(gridColumns()), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, insets.calculateTopPadding() + 12.dp, 16.dp, insets.calculateBottomPadding() + 104.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(stringResource(R.string.studio_title), style = MaterialTheme.typography.headlineMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton(stringResource(R.string.new_design), glyph = Glyph.ADD) { creating = true }
                    // Some file managers label JSON as plain text or binary.
                    QuietButton(stringResource(R.string.import_design), glyph = Glyph.DOWNLOAD) { picker.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }
                }
            }
        }
        if (installed.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(4.dp, 8.dp, 4.dp, 0.dp)) {
                    Text(stringResource(R.string.on_screen), style = MaterialTheme.typography.titleSmall, color = ink.muted)
                    Text(stringResource(R.string.on_screen_hint), style = MaterialTheme.typography.bodyMedium, color = ink.muted)
                }
            }
            items(installed, key = { "w-${it.first}" }, span = { GridItemSpan(if (it.second.aspect > 1.4f || it.second.grid.rows > 6) 2 else 1) }) { (id, design) ->
                // Names one reading in today's language, whichever language it was added in.
                val metric = design.elements.singleOrNull()?.let { Metrics[it.metric] }
                Tile(design, metric?.let { stringResource(it.name) } ?: io.github.nasyaldnya.bodytiles.design.Templates.title(androidx.compose.ui.platform.LocalContext.current, design.name)) {
                    context.startActivity(Intent(context, ConfigureActivity::class.java).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                }
            }
            if (designs.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(R.string.templates), Modifier.padding(4.dp, 8.dp, 4.dp, 0.dp), style = MaterialTheme.typography.titleSmall, color = ink.muted) }
        }
        if (designs.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(R.string.my_designs), Modifier.padding(4.dp, 8.dp, 4.dp, 0.dp), style = MaterialTheme.typography.titleSmall, color = ink.muted) }
            items(designs, key = { it.id }, span = { GridItemSpan(if (it.design.aspect > 1.4f || it.design.grid.rows > 6) 2 else 1) }) { saved -> Tile(saved.design) { opened = saved } }
            item(span = { GridItemSpan(maxLineSpan) }) { Text(stringResource(R.string.templates), Modifier.padding(4.dp, 8.dp, 4.dp, 0.dp), style = MaterialTheme.typography.titleSmall, color = ink.muted) }
        }
        items(Templates.all, key = { "t-" + it.id }, span = { GridItemSpan(if (it.cellsWide > 2) 2 else 1) }) { template ->
            val design = remember(template, context) { template.design(context) }
            Tile(design) { nav.open(Routes.template(template.id)) }
        }
    }

    opened?.let { saved ->
        ModalBottomSheet(onDismissRequest = { opened = null }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = ink.screen) { DesignActions(saved, model, nav) { opened = null } }
    }
    incoming?.let { design ->
        AlertDialog(
            onDismissRequest = { incoming = null },
            title = { Text(stringResource(R.string.import_title), style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(design.name, style = MaterialTheme.typography.titleMedium)
                    DesignImage(design, Modifier.fillMaxWidth().aspectRatio(design.aspect.coerceIn(0.6f, 4f)))
                }
            },
            confirmButton = { TextButton({ incoming = null; scope.launch { model.repository.saveDesign(design) } }) { Text(stringResource(R.string.import_add), color = ink.accent) } },
            dismissButton = { TextButton({ incoming = null }) { Text(stringResource(R.string.cancel), color = ink.muted) } },
        )
    }
    if (creating) {
        val name = stringResource(R.string.blank_name)
        val id = LocalPaletteId.current
        ModalBottomSheet(onDismissRequest = { creating = false }, containerColor = ink.screen) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(20.dp, 0.dp, 20.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.new_design), style = MaterialTheme.typography.headlineSmall)
                for ((label, columns, rows) in listOf(Triple("2 × 2", 4, 4), Triple("4 × 2", 8, 4), Triple("4 × 4", 8, 8))) {
                    QuietButton("\u2066$label\u2069", Modifier.fillMaxWidth()) {
                        creating = false
                        scope.launch { nav.open(Routes.design(model.repository.saveDesign(EditorState.blank(name, columns, rows, palette(id))))) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(design: WidgetDesign, name: String = design.name, onClick: () -> Unit) {
    Column(Modifier.clip(RoundedCornerShape(26.dp)).clickable(onClickLabel = name, onClick = onClick), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        // A hairline keeps a card visible on a screen of its own material.
        DesignImage(design, Modifier.fillMaxWidth().aspectRatio(design.aspect.coerceIn(0.6f, 4f)).border(1.dp, LocalInk.current.muted.copy(alpha = 0.22f), RoundedCornerShape(26.dp)))
        // A card with several readings already prints its own name.
        if (!design.showHeader || design.elements.size == 1) Text(name, Modifier.padding(horizontal = 10.dp).padding(bottom = 6.dp), style = MaterialTheme.typography.labelLarge, color = LocalInk.current.muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun DesignActions(saved: SavedDesign, model: AppModel, nav: Navigator, close: () -> Unit) {
    val context = LocalContext.current
    val pin = rememberPin()
    var deleting by remember { mutableStateOf(false) }
    val copyName = stringResource(R.string.copy_of, saved.design.name)
    val scope = rememberCoroutineScope()
    val writer = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(DesignCodec.encode(saved.design).toByteArray()) } }.isSuccess
            }
            Toast.makeText(context, if (ok) R.string.exported else R.string.export_failed, Toast.LENGTH_SHORT).show()
            close()
        }
    }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp, 0.dp, 20.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(saved.design.name, style = MaterialTheme.typography.headlineSmall)
        Preview(saved.design)
        PrimaryButton(stringResource(R.string.add_to_home), Modifier.fillMaxWidth(), Glyph.PIN) { pin(saved.design) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton(stringResource(R.string.edit), Modifier.weight(1f), Glyph.EDIT) { close(); nav.open(Routes.design(saved.id)) }
            QuietButton(stringResource(R.string.duplicate), Modifier.weight(1f), Glyph.COPY) { model.save(saved.design.copy(name = copyName.take(DesignCodec.MAX_TEXT))); close() }
        }
        QuietButton(stringResource(R.string.to_dashboard), Modifier.fillMaxWidth(), Glyph.TODAY) {
            model.addDesignCard(saved.design)
            Toast.makeText(context, R.string.added, Toast.LENGTH_SHORT).show()
            close()
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            QuietButton(stringResource(R.string.export), Modifier.weight(1f), Glyph.SHARE) { writer.launch(saved.design.name.replace(Regex("[^\\p{L}\\p{N} _-]"), "").ifBlank { "design" } + ".json") }
            QuietButton(stringResource(R.string.delete), Modifier.weight(1f), Glyph.DELETE, tint = LocalInk.current.danger) { deleting = true }
        }
        Text(stringResource(R.string.export_warning), style = MaterialTheme.typography.bodySmall, color = LocalInk.current.muted)
    }
    if (deleting) Confirm(stringResource(R.string.delete_title, saved.design.name), stringResource(R.string.delete_text), stringResource(R.string.delete), true, { deleting = false }) {
        model.delete(saved.id)
        close()
    }
}

/** A widget at roughly its home-screen size. */
@Composable
private fun Preview(design: WidgetDesign) {
    val share = if (design.aspect > 1.4f || design.grid.rows > 6) 1f else 0.52f
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        DesignImage(design, Modifier.fillMaxWidth(share).aspectRatio(design.aspect.coerceIn(0.6f, 4f)))
    }
}

@Composable
fun TemplateScreen(id: String, model: AppModel, nav: Navigator) {
    val context = LocalContext.current
    val template = Templates[id] ?: return LaunchedEffect(Unit) { nav.back() }
    val base = remember(template, context) { template.design(context) }
    var paletteId by rememberSaveable { mutableStateOf(io.github.nasyaldnya.bodytiles.design.Palettes.all.first { it.light == base.theme.light }.id) }
    val design = remember(base, paletteId) { base.copy(theme = base.theme.copy(light = palette(paletteId).light, dark = palette(paletteId).dark)) }
    val pin = rememberPin()
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        TopBar(base.name, nav::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Preview(design)
            Section(stringResource(R.string.ed_material)) { Materials(paletteId) { paletteId = it } }
        }
        Column(Modifier.navigationBarsPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PrimaryButton(stringResource(R.string.add_to_home), Modifier.fillMaxWidth(), Glyph.PIN) { pin(design) }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                QuietButton(stringResource(R.string.customize), Modifier.weight(1f), Glyph.EDIT) {
                    scope.launch { nav.replace(Routes.design(model.repository.saveDesign(design))) }
                }
                QuietButton(stringResource(R.string.to_dashboard), Modifier.weight(1f), Glyph.TODAY) {
                    model.addDesignCard(design)
                    Toast.makeText(context, R.string.added, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
