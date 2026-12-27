package io.github.nasyaldnya.bodytiles.ui

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.nasyaldnya.bodytiles.R
import io.github.nasyaldnya.bodytiles.app
import io.github.nasyaldnya.bodytiles.data.AppTheme
import io.github.nasyaldnya.bodytiles.data.EditTarget
import io.github.nasyaldnya.bodytiles.data.SettingsState
import io.github.nasyaldnya.bodytiles.design.Cards
import io.github.nasyaldnya.bodytiles.localized
import io.github.nasyaldnya.bodytiles.render.Glyph

/** Screens are plain strings so the back stack survives process death without any navigation library. */
object Routes {
    const val TODAY = "today"
    const val WIDGETS = "widgets"
    const val SETTINGS = "settings"
    const val CONNECT = "connect"
    const val WORKOUTS = "workouts"
    fun metric(id: String) = "metric/$id"
    fun workout(id: Long) = "workout/$id"
    fun design(id: String) = "design/$id"
    fun template(id: String) = "template/$id"
    fun widget(id: String) = "widget/$id"
    val tabs = listOf(TODAY, WIDGETS, SETTINGS)
}

class Navigator(private val get: () -> List<String>, private val set: (List<String>) -> Unit) {
    val stack get() = get()
    fun open(route: String) = set(if (route in Routes.tabs) listOf(route) else get() + route)
    fun back() = set(get().dropLast(1).ifEmpty { listOf(Routes.TODAY) })
    fun replace(route: String) = set(get().dropLast(1) + route)
}

class MainActivity : ComponentActivity() {
    private val model: AppModel by viewModels()
    private var link by mutableStateOf<String?>(null)

    override fun attachBaseContext(base: Context) = super.attachBaseContext(base.localized())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) link = route(intent)
        setContent { AppFrame(this) { state -> Root(state) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        link = route(intent)
    }

    private fun route(intent: Intent?): String? = intent?.data?.takeIf { it.scheme == "bodytiles" }?.let {
        when (it.host) {
            "connect" -> Routes.CONNECT
            "widget" -> it.lastPathSegment?.toIntOrNull()?.let { id -> Routes.widget("$id") }
            else -> null
        }
    }

    @Composable
    private fun Root(state: SettingsState) {
        val live by model.live.collectAsStateWithLifecycle()
        var stack by rememberSaveable { mutableStateOf(listOf(Routes.TODAY)) }
        val nav = Navigator({ stack }, { stack = it })
        LifecycleResumeEffect(state.mode) {
            model.opened()
            onPauseOrDispose { }
        }
        LaunchedEffect(link) {
            val target = link ?: return@LaunchedEffect
            if (!state.onboarded) { link = null; return@LaunchedEffect }
            stack = if (target.startsWith("widget/")) {
                // A widget opens the story behind its main reading.
                val metric = target.substringAfter('/').toIntOrNull()?.let { model.repository.instance(it) }?.metricIds?.firstOrNull()
                when {
                    metric == null -> listOf(Routes.TODAY)
                    metric.startsWith("workout.") -> listOf(Routes.TODAY, Routes.WORKOUTS)
                    else -> listOf(Routes.TODAY, Routes.metric(Cards.historyOf.entries.firstOrNull { it.value == metric }?.key ?: metric))
                }
            } else listOf(Routes.TODAY, target)
            // Cleared last: it is this effect's key, and changing it cancels the lookup above.
            link = null
        }
        val shown = live ?: return
        CompositionLocalProvider(LocalLive provides shown) {
            if (!state.onboarded) {
                Readable { Welcome(model) }
                return@CompositionLocalProvider
            }
            BackHandler(stack.size > 1 || stack.last() != Routes.TODAY) { nav.back() }
            val holder = rememberSaveableStateHolder()
            AnimatedContent(
                stack.last(), Modifier.fillMaxSize(), label = "screen",
                transitionSpec = { (fadeIn() + scaleIn(initialScale = 0.985f)) togetherWith fadeOut() },
            ) { route ->
                holder.SaveableStateProvider(route) { Screen(route, state, nav) }
            }
        }
    }

    @Composable
    private fun Screen(route: String, state: SettingsState, nav: Navigator) {
        val argument = route.substringAfter('/', "")
        when (route.substringBefore('/')) {
            Routes.TODAY -> Tabs(route, nav) { TodayScreen(model, state, nav) }
            Routes.WIDGETS -> Tabs(route, nav) { StudioScreen(model, nav) }
            Routes.SETTINGS -> Tabs(route, nav) { Readable { SettingsScreen(model, state, nav, onLanguage = ::recreate) } }
            Routes.CONNECT -> Readable { ConnectScreen(model, onClose = nav::back, onDone = { nav.open(Routes.TODAY) }) }
            Routes.WORKOUTS -> Readable { WorkoutsScreen(nav) }
            "workout" -> Readable { WorkoutScreen(argument.toLongOrNull(), model, nav) }
            "metric" -> Readable { MetricScreen(argument, model, nav) }
            "template" -> Readable { TemplateScreen(argument, model, nav) }
            "design" -> EditorScreen(EditTarget.Library(argument), null, model, onClose = nav::back)
        }
    }

    @Composable
    private fun Tabs(route: String, nav: Navigator, content: @Composable () -> Unit) {
        val ink = LocalInk.current
        Box(Modifier.fillMaxSize()) {
            content()
            // Content fades out behind the clock and the tab bar instead of colliding with them.
            Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(ink.screen))
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(150.dp).background(Brush.verticalGradient(0f to ink.screen.copy(alpha = 0f), 0.65f to ink.screen)))
            Row(
                Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 12.dp).clip(CircleShape).background(ink.raised).padding(6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for ((tab, glyph, label) in listOf(
                    Triple(Routes.TODAY, Glyph.TODAY, R.string.tab_today), Triple(Routes.WIDGETS, Glyph.WIDGETS, R.string.tab_widgets), Triple(Routes.SETTINGS, Glyph.SETTINGS, R.string.tab_settings),
                )) {
                    val on = tab == route
                    Row(
                        Modifier.clip(CircleShape).background(if (on) ink.accent else ink.raised).selectable(on, role = Role.Tab) { if (!on) nav.open(tab) }
                            .defaultMinSize(minWidth = 56.dp, minHeight = 48.dp).padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
                    ) {
                        GlyphIcon(glyph, size = 21.dp, tint = if (on) ink.onAccent else ink.muted, description = if (on) null else stringResource(label))
                        if (on) Text(stringResource(label), style = MaterialTheme.typography.labelLarge, color = ink.onAccent)
                    }
                }
            }
        }
    }
}

/** Theme, language and system bars for both activities. */
@Composable
fun AppFrame(activity: ComponentActivity, content: @Composable (SettingsState) -> Unit) {
    val state by activity.app.settings.state.collectAsStateWithLifecycle()
    val dark = when (state.theme) {
        AppTheme.SYSTEM -> isSystemInDarkTheme()
        AppTheme.LIGHT -> false
        AppTheme.DARK -> true
    }
    LaunchedEffect(dark) {
        val clear = android.graphics.Color.TRANSPARENT
        val bars = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
        activity.enableEdgeToEdge(bars, bars)
    }
    GTheme(state.palette, dark) {
        CompositionLocalProvider(LocalContentColor provides LocalInk.current.foreground) {
            Column(Modifier.fillMaxSize().background(LocalInk.current.screen)) { content(state) }
        }
    }
}
