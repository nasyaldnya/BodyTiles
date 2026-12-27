package io.github.nasyaldnya.gwidgets.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import io.github.nasyaldnya.gwidgets.R
import io.github.nasyaldnya.gwidgets.app
import io.github.nasyaldnya.gwidgets.data.Mode
import io.github.nasyaldnya.gwidgets.data.SyncError
import io.github.nasyaldnya.gwidgets.design.ThemeMode
import io.github.nasyaldnya.gwidgets.design.WidgetDesign
import io.github.nasyaldnya.gwidgets.localized
import io.github.nasyaldnya.gwidgets.metrics.Reading
import io.github.nasyaldnya.gwidgets.render.RenderRequest
import io.github.nasyaldnya.gwidgets.render.Rendered
import io.github.nasyaldnya.gwidgets.render.Renderer
import io.github.nasyaldnya.gwidgets.systemDark
import io.github.nasyaldnya.gwidgets.ui.MainActivity
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Draws installed widgets from stored readings. It never touches the network. */
class WidgetUpdater(private val context: Context) {
    private val lock = Mutex()

    suspend fun updateAll() = update(context.app.repository.installedIds())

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
        return views(0, design, context.app.repository.currentReadings(), Renderer(localized), localized, listOf(SizeF(width, height)))
    }

    /** Portrait first. Android 12 reports exact sizes, older versions a range. */
    private fun sizes(manager: AppWidgetManager, id: Int): List<SizeF> {
        val options = manager.getAppWidgetOptions(id)
        if (Build.VERSION.SDK_INT >= 31) {
            @Suppress("DEPRECATION")
            options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
                ?.filter { it.width >= 40 && it.height >= 40 }?.distinct()?.takeIf { it.isNotEmpty() }
                ?.let { list -> return list.sortedBy { it.width / it.height }.take(2) }
        }
        val info = manager.getAppWidgetInfo(id)
        val density = context.resources.displayMetrics.density
        fun option(key: String, fallback: Int?) = options.getInt(key).takeIf { it > 0 }?.toFloat() ?: ((fallback ?: 0) / density).takeIf { it > 0 } ?: 160f
        val portrait = SizeF(option(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, info?.minWidth), option(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, info?.minHeight))
        val landscape = SizeF(option(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, info?.minWidth), option(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, info?.minHeight))
        return listOf(portrait, landscape).distinct()
    }

    private fun views(id: Int, design: WidgetDesign, readings: Map<String, Reading>, renderer: Renderer, localized: Context, wanted: List<SizeF>): RemoteViews {
        val metrics = context.resources.displayMetrics
        // Android 12+ can swap a light and a dark bitmap by itself when the theme changes.
        val themes = when (design.theme.mode) {
            ThemeMode.LIGHT -> listOf(false)
            ThemeMode.DARK -> listOf(true)
            ThemeMode.SYSTEM -> if (Build.VERSION.SDK_INT >= 31) listOf(false, true) else listOf(context.systemDark())
        }
        // Android rejects updates whose bitmaps exceed 1.5 screens. Stay well below that.
        val budget = metrics.widthPixels.toLong() * metrics.heightPixels * 4 * 0.9
        fun cost(sizes: List<SizeF>) = sizes.sumOf { it.width.toDouble() * it.height } * metrics.density * metrics.density * 4 * themes.size
        val sizes = if (cost(wanted) > budget) wanted.take(1) else wanted
        val scale = sqrt(budget / cost(sizes)).coerceAtMost(1.0).toFloat()

        fun forSize(size: SizeF): RemoteViews {
            val drawn = themes.map { dark -> draw(design, readings, renderer, size, scale, dark, localized) }
            return RemoteViews(context.packageName, R.layout.widget).apply {
                if (drawn.size == 2 && Build.VERSION.SDK_INT >= 31) {
                    setIcon(R.id.image, "setImageIcon", Icon.createWithBitmap(drawn[0].bitmap), Icon.createWithBitmap(drawn[1].bitmap))
                } else {
                    setImageViewBitmap(R.id.image, drawn[0].bitmap)
                }
                setContentDescription(R.id.image, drawn[0].description)
                setOnClickPendingIntent(R.id.image, open(id))
                val rtl = localized.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
                for ((view, shown) in listOf(R.id.refresh_left to rtl, R.id.refresh_right to !rtl)) {
                    setViewVisibility(view, if (shown && design.showHeader) View.VISIBLE else View.GONE)
                    setOnClickPendingIntent(view, refresh(id))
                    setContentDescription(view, localized.getString(R.string.refresh))
                }
            }
        }
        return when {
            sizes.size == 1 -> forSize(sizes[0])
            Build.VERSION.SDK_INT >= 31 -> RemoteViews(sizes.associateWith(::forSize))
            else -> RemoteViews(forSize(sizes[1]), forSize(sizes[0]))
        }
    }

    private fun draw(design: WidgetDesign, readings: Map<String, Reading>, renderer: Renderer, size: SizeF, scale: Float, dark: Boolean, localized: Context): Rendered {
        val density = context.resources.displayMetrics.density * scale
        val state = context.app.settings.now
        val notice = when {
            state.mode == Mode.OFF -> localized.getString(R.string.connect_first)
            state.mode == Mode.GARMIN && state.error == SyncError.KEY_REJECTED -> localized.getString(R.string.reconnect)
            else -> null
        }
        val radius = if (Build.VERSION.SDK_INT >= 31) context.resources.getDimension(android.R.dimen.system_app_widget_background_radius) * scale else 24 * density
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
        Intent(context, MainActivity::class.java).setData(Uri.parse("gwidgets://widget/$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun refresh(id: Int): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, SmallWidget::class.java).setAction(WidgetProvider.ACTION_REFRESH).setData(Uri.parse("gwidgets://refresh/$id")),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}
