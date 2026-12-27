package io.github.nasyaldnya.gwidgets.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import io.github.nasyaldnya.gwidgets.app
import kotlinx.coroutines.launch

/** The three picker entries differ only in size and starting template. Any design fits any of them. */
abstract class WidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = background(context) {
        for (id in ids) context.app.repository.installDefault(id, templates.getValue(javaClass))
        context.app.widgets.update(ids.toList())
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        background(context) { context.app.widgets.update(listOf(id)) }

    override fun onDeleted(context: Context, ids: IntArray) = background(context) { context.app.repository.uninstall(ids.toList()) }

    companion object {
        private val templates: Map<Class<out WidgetProvider>, String> =
            mapOf(SmallWidget::class.java to "tide", WideWidget::class.java to "today", LargeWidget::class.java to "morning")

        /** Ids of widgets on the home screen, each with the template its picker entry starts from. */
        fun installed(context: Context): Map<Int, String> = AppWidgetManager.getInstance(context).let { manager ->
            templates.flatMap { (provider, template) -> manager.getAppWidgetIds(ComponentName(context, provider)).map { it to template } }.toMap()
        }
    }
}

class SmallWidget : WidgetProvider()
class WideWidget : WidgetProvider()
class LargeWidget : WidgetProvider()

/** Separate from the providers, which must be exported, so that other apps cannot start requests. */
class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = background(context) {
        context.app.widgets.updateAll()
        context.app.scheduler.syncNow()
    }
}

private fun BroadcastReceiver.background(context: Context, work: suspend () -> Unit) {
    // Null when a test or the system calls the method outside a broadcast.
    val pending = runCatching { goAsync() }.getOrNull()
    context.app.scope.launch { try { work() } finally { pending?.finish() } }
}
