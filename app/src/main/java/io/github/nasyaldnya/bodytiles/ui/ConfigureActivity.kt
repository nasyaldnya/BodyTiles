package io.github.nasyaldnya.bodytiles.ui

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nasyaldnya.bodytiles.R
import io.github.nasyaldnya.bodytiles.data.EditTarget
import io.github.nasyaldnya.bodytiles.design.Templates
import io.github.nasyaldnya.bodytiles.design.WidgetDesign
import io.github.nasyaldnya.bodytiles.localized
import io.github.nasyaldnya.bodytiles.render.Glyph
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import io.github.nasyaldnya.bodytiles.design.CardSize
import io.github.nasyaldnya.bodytiles.design.Cards
import io.github.nasyaldnya.bodytiles.metrics.Family
import io.github.nasyaldnya.bodytiles.metrics.Metrics
import kotlinx.coroutines.launch

/** Opened by the launcher and from the studio: choose what a widget shows, or edit the design it already has. */
class ConfigureActivity : ComponentActivity() {
    private val model: AppModel by viewModels()

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.localized())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        // Leaving without choosing must not leave an empty widget behind.
        setResult(RESULT_CANCELED, result)
        // The activity is exported, so any app can send any number. Only our own widgets are accepted.
        val info = AppWidgetManager.getInstance(this).getAppWidgetInfo(id)
        if (info == null || info.provider.packageName != packageName) return finish()
        val aspect = aspect(id)
        setContent {
            AppFrame(this) {
                val live by model.live.collectAsStateWithLifecycle()
                CompositionLocalProvider(LocalLive provides (live ?: return@AppFrame)) {
                    Screen(id, aspect) {
                        setResult(RESULT_OK, result)
                        finish()
                    }
                }
            }
        }
    }

    private fun aspect(id: Int): Float {
        val options = AppWidgetManager.getInstance(this).getAppWidgetOptions(id)
        val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
        val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
        return if (w > 0 && h > 0) (w.toFloat() / h).coerceIn(0.4f, 5f) else 0f
    }

    @Composable
    private fun Screen(id: Int, aspect: Float, done: () -> Unit) {
        val target = remember { EditTarget.Installed(id) }
        var editing by rememberSaveable { mutableStateOf<Boolean?>(null) }
        var current by remember { mutableStateOf<WidgetDesign?>(null) }
        LaunchedEffect(Unit) {
            // A widget that still shows its first design was never asked what it should show, so there is nothing to edit yet.
            current = model.repository.load(target)?.takeIf { design -> Templates.all.none { it.design(this@ConfigureActivity) == design } }
            if (editing == null) editing = false
        }
        val scope = rememberCoroutineScope()
        val choose: (WidgetDesign) -> Unit = { design -> scope.launch { model.repository.save(target, design); done() } }
        when (editing) {
            null -> Unit
            true -> EditorScreen(target, aspect.takeIf { it > 0 }, model, onClose = ::finish, onSaved = done, onReplace = { editing = false })
            false -> Chooser(aspect, onEdit = { editing = true }.takeIf { current != null }, choose)
        }
    }

    /** Every choice is drawn with the user's own reading, so the list already shows the answer. */
    @Composable
    private fun Chooser(aspect: Float, onEdit: (() -> Unit)?, choose: (WidgetDesign) -> Unit) {
        val saved by model.designs.collectAsStateWithLifecycle()
        val live = LocalLive.current
        val materials = palette(LocalPaletteId.current)
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val size = when {
            aspect > 1.4f -> CardSize.WIDE
            AppWidgetManager.getInstance(this).getAppWidgetOptions(intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)).getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) >= 240 -> CardSize.LARGE
            else -> CardSize.SMALL
        }
        var filter by rememberSaveable { mutableStateOf(ALL) }
        val designs = remember(filter, saved, size, materials, rtl) {
            fun metrics(family: Family?) = Metrics.offered(model.settings.now.cycle).filter { m -> Cards.offered.any { it.id == m.id } && (family == null || m.family == family) }
                // What the user actually has comes first.
                .sortedBy { live.readings[it.id] == null }.map { Cards.design(it, size, getString(it.shortName), materials, rtl) }
            when (filter) {
                ALL -> metrics(null)
                MINE -> saved.map { it.design }
                READY -> Templates.all.map { it.design(this) }
                else -> metrics(Family.valueOf(filter))
            }
        }
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(stringResource(R.string.pick_title), ::finish, Glyph.CLOSE)
            val filters = listOf(ALL to stringResource(R.string.pick_all)) + Family.entries.map { it.name to stringResource(it.title) } +
                (READY to stringResource(R.string.pick_ready)) + listOfNotNull((MINE to stringResource(R.string.pick_mine)).takeIf { saved.isNotEmpty() })
            Choices(filters, filter, Modifier.padding(start = 16.dp, bottom = 8.dp)) { filter = it }
            LazyVerticalGrid(
                GridCells.Fixed(gridColumns()), contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 48.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (onEdit != null) item(span = { GridItemSpan(maxLineSpan) }) { QuietButton(stringResource(R.string.pick_edit), Modifier.fillMaxWidth(), Glyph.EDIT, onClick = onEdit) }
                items(designs, span = { GridItemSpan(if (it.aspect > 1.4f || it.grid.rows > 6 || size == CardSize.LARGE) 2 else 1) }) { design ->
                    // Drawn in the widget's own proportions, exactly as it will look.
                    val shape = if (filter == MINE || filter == READY || aspect == 0f) design.aspect.coerceIn(0.6f, 4f) else aspect
                    DesignImage(design, Modifier.fillMaxWidth().aspectRatio(shape).clip(RoundedCornerShape(26.dp)).clickable { choose(design) }.border(1.dp, LocalInk.current.muted.copy(alpha = 0.22f), RoundedCornerShape(26.dp)))
                }
            }
        }
    }

    companion object {
        private const val ALL = "all"
        private const val MINE = "mine"
        private const val READY = "ready"
    }
}
