package io.github.nasyaldnya.bodytiles.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import io.github.nasyaldnya.bodytiles.R
import io.github.nasyaldnya.bodytiles.app
import io.github.nasyaldnya.bodytiles.data.Mode
import io.github.nasyaldnya.bodytiles.data.SyncError
import io.github.nasyaldnya.bodytiles.design.Templates
import io.github.nasyaldnya.bodytiles.design.ThemeMode
import io.github.nasyaldnya.bodytiles.design.WidgetDesign
import io.github.nasyaldnya.bodytiles.localized
import io.github.nasyaldnya.bodytiles.metrics.Reading
import io.github.nasyaldnya.bodytiles.render.RenderRequest
import io.github.nasyaldnya.bodytiles.render.Rendered
import io.github.nasyaldnya.bodytiles.render.Renderer
import io.github.nasyaldnya.bodytiles.ui.MainActivity
import io.github.nasyaldnya.bodytiles.ui.aspect
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Draws installed widgets from stored readings. It never touches the network. */
class WidgetUpdater(private val context: Context) {
    private val lock = Mutex()

    suspend fun updateAll() {
        update(context.app.repository.installedIds())
        refreshPreviews()
    }

    /**
     * Shows the user's own readings in the launcher's widget list (Android 15+).
     * Android allows about two changes an hour, so this runs only when the day, language or available readings change.
     */
    suspend fun refreshPreviews() = lock.withLock {
        if (Build.VERSION.SDK_INT < 35) return@withLock
        val state = context.app.settings.now
        val readings = context.app.repository.currentReadings()
        // Without readings the static picture says more than empty cards.
        if (state.mode == Mode.OFF || readings.isEmpty()) return@withLock
        val key = listOf(state.mode, state.language ?: context.resources.configuration.locales[0].language, LocalDate.now(), readings.size).joinToString("|")
        val manager = AppWidgetManager.getInstance(context)
        val providers = WidgetProvider.templates.mapKeys { ComponentName(context, it.key) }
        // After an app update Android keeps the previews but stops telling launchers about them.
        val announced = manager.getInstalledProvidersForPackage(context.packageName, null).all { it.generatedPreviewCategories and PREVIEW_PLACES == PREVIEW_PLACES }
        if (key == state.previewKey && announced) return@withLock
        val localized = context.localized()
        val renderer = Renderer(localized)
        val shown = providers.map { (provider, template) ->
            val design = Templates[template]!!.design(localized)
            val width = if (design.aspect > 1.4f || design.grid.rows > 6) 320f else 170f
            manager.setWidgetPreview(provider, PREVIEW_PLACES, views(PREVIEW, design, readings, renderer, localized, listOf(SizeF(width, width / design.aspect))))
        }
        // A refused preview is tried again on the next update.
        if (shown.all { it }) context.app.settings.update { it.copy(previewKey = key) }
    }

    /** Called when an account goes away, so its readings do not stay visible in the widget list. */
    suspend fun clearPreviews() = lock.withLock {
        if (Build.VERSION.SDK_INT < 35) return@withLock
        val manager = AppWidgetManager.getInstance(context)
        WidgetProvider.templates.keys.forEach { manager.removeWidgetPreview(ComponentName(context, it), PREVIEW_PLACES) }
        context.app.settings.update { it.copy(previewKey = null) }
    }

    suspend fun update(ids: List<Int>) = lock.withLock {
        if (ids.isEmpty()) return@withLock
        val manager = AppWidgetManager.getInstance(context)
        val readings = context.app.repository.currentReadings()
        val localized = context.localized()
        val renderer = Renderer(localized)
        for (id in ids) {
            val design = context.app.repository.instance(id) ?: continue
            manager.updateAppWidget(id, views(id, design, readings, renderer, localized, sizes(manager, id)))
        }
    }

    /** What the launcher shows while asking the user to place [design]. */
    suspend fun preview(design: WidgetDesign, width: Float, height: Float): RemoteViews {
        val localized = context.localized()
        return views(PREVIEW, design, context.app.repository.currentReadings(), Renderer(localized), localized, listOf(SizeF(width, height)))
    }

    /** Launchers normally report exact sizes. Those that do not still report a range, portrait first. */
    private fun sizes(manager: AppWidgetManager, id: Int): List<SizeF> {
        val options = manager.getAppWidgetOptions(id)
        @Suppress("DEPRECATION")
        options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            ?.filter { it.width >= 40 && it.height >= 40 }?.distinct()?.takeIf { it.isNotEmpty() }
            ?.let { list -> return list.sortedBy { it.width / it.height }.take(2) }
        val info = manager.getAppWidgetInfo(id)
        val density = context.resources.displayMetrics.density
        fun option(key: String, fallback: Int?) = options.getInt(key).takeIf { it > 0 }?.toFloat() ?: ((fallback ?: 0) / density).takeIf { it > 0 } ?: 160f
        val portrait = SizeF(option(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, info?.minWidth), option(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, info?.minHeight))
        val landscape = SizeF(option(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, info?.minWidth), option(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, info?.minHeight))
        return listOf(portrait, landscape).distinct()
    }

    private fun views(id: Int, design: WidgetDesign, readings: Map<String, Reading>, renderer: Renderer, localized: Context, wanted: List<SizeF>): RemoteViews {
        val metrics = context.resources.displayMetrics
        // Android swaps a light and a dark bitmap by itself when the theme changes.
        val themes = when (design.theme.mode) {
            ThemeMode.LIGHT -> listOf(false)
            ThemeMode.DARK -> listOf(true)
            ThemeMode.SYSTEM -> listOf(false, true)
        }
        // Android rejects updates whose bitmaps exceed 1.5 screens. Stay well below that.
        val budget = metrics.widthPixels.toLong() * metrics.heightPixels * 4 * 0.9
        fun cost(sizes: List<SizeF>) = sizes.sumOf { it.width.toDouble() * it.height } * metrics.density * metrics.density * 4 * themes.size
        val sizes = if (cost(wanted) > budget) wanted.take(1) else wanted
        val scale = sqrt(budget / cost(sizes)).coerceAtMost(1.0).toFloat()

        fun forSize(size: SizeF): RemoteViews {
            val drawn = themes.map { dark -> draw(design, readings, renderer, size, scale, dark, localized) }
            return RemoteViews(context.packageName, if (id == PREVIEW) R.layout.widget_preview else R.layout.widget).apply {
                if (drawn.size == 2) {
                    setIcon(R.id.image, "setImageIcon", Icon.createWithBitmap(drawn[0].bitmap), Icon.createWithBitmap(drawn[1].bitmap))
                } else {
                    setImageViewBitmap(R.id.image, drawn[0].bitmap)
                }
                setContentDescription(R.id.image, drawn[0].description)
                if (id == PREVIEW) return@apply
                setOnClickPendingIntent(R.id.image, open(id))
                val rtl = localized.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
                for ((view, shown) in listOf(R.id.refresh_left to rtl, R.id.refresh_right to !rtl)) {
                    setViewVisibility(view, if (shown && design.showHeader) View.VISIBLE else View.GONE)
                    setOnClickPendingIntent(view, refresh(id))
                    setContentDescription(view, localized.getString(R.string.refresh))
                }
            }
        }
        return if (sizes.size == 1) forSize(sizes[0]) else RemoteViews(sizes.associateWith(::forSize))
    }

    private fun draw(design: WidgetDesign, readings: Map<String, Reading>, renderer: Renderer, size: SizeF, scale: Float, dark: Boolean, localized: Context): Rendered {
        val density = context.resources.displayMetrics.density * scale
        val state = context.app.settings.now
        val notice = when {
            state.mode == Mode.OFF -> localized.getString(R.string.connect_first)
            state.mode == Mode.GARMIN && state.error == SyncError.KEY_REJECTED -> localized.getString(R.string.reconnect)
            else -> null
        }
        val radius = context.resources.getDimension(android.R.dimen.system_app_widget_background_radius) * scale
        return renderer.render(
            RenderRequest(
                design, readings, (size.width * density).roundToInt(), (size.height * density).roundToInt(), density,
                context.resources.configuration.fontScale, dark, radius, System.currentTimeMillis(), ZoneId.systemDefault(),
                demo = state.mode == Mode.DEMO, notice = notice,
            ),
        )
    }

    private fun open(id: Int): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).setData(Uri.parse("bodytiles://widget/$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun refresh(id: Int): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, RefreshReceiver::class.java).setData(Uri.parse("bodytiles://refresh/$id")),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private companion object {
        /** Not a widget id: Android starts them at 1. */
        const val PREVIEW = 0
        const val PREVIEW_PLACES = AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN or AppWidgetProviderInfo.WIDGET_CATEGORY_KEYGUARD
    }
}
