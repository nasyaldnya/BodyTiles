package io.github.nasyaldnya.gwidgets.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import io.github.nasyaldnya.gwidgets.R
import io.github.nasyaldnya.gwidgets.data.EditTarget
import io.github.nasyaldnya.gwidgets.design.Templates
import io.github.nasyaldnya.gwidgets.design.WidgetDesign
import io.github.nasyaldnya.gwidgets.localized
import io.github.nasyaldnya.gwidgets.render.Glyph
import kotlinx.coroutines.launch

/** Opened by the launcher: choose a design for a new widget, or edit the one it already has. */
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
        LaunchedEffect(Unit) { if (editing == null) editing = model.repository.load(target) != null }
        val scope = rememberCoroutineScope()
        val choose: (WidgetDesign) -> Unit = { design -> scope.launch { model.repository.save(target, design); done() } }
        when (editing) {
            null -> Unit
            true -> EditorScreen(target, aspect.takeIf { it > 0 }, model, onClose = ::finish, onSaved = done, onReplace = { editing = false })
            false -> Readable { Chooser(choose) }
        }
    }

    @Composable
    private fun Chooser(choose: (WidgetDesign) -> Unit) {
        val saved by model.designs.collectAsStateWithLifecycle()
        val templates = remember { Templates.all.map { it.design(this) } }
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(stringResource(R.string.choose_design), ::finish, Glyph.CLOSE)
            LazyColumn(contentPadding = PaddingValues(20.dp, 8.dp, 20.dp, 48.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items(saved.map { it.design } + templates) { design ->
                    val share = if (design.aspect > 1.4f || design.grid.rows > 6) 1f else 0.55f
                    DesignImage(design, Modifier.fillMaxWidth(share).aspectRatio(design.aspect.coerceIn(0.6f, 4f)).clip(RoundedCornerShape(26.dp)).clickable { choose(design) })
                }
            }
        }
    }
}
