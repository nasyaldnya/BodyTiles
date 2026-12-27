package io.github.nasyaldnya.gwidgets.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Bundle
import io.github.nasyaldnya.gwidgets.app
import io.github.nasyaldnya.gwidgets.data.EditTarget
import io.github.nasyaldnya.gwidgets.design.Templates
import io.github.nasyaldnya.gwidgets.localized
import kotlinx.coroutines.launch

/** The three picker entries differ only in size and starting template. Any design fits any of them. */
abstract class WidgetProvider(private val templateId: String) : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = background(context) {
        val repository = context.app.repository
        for (id in ids) {
            if (repository.load(EditTarget.Installed(id)) == null) repository.install(id, Templates[templateId]!!.design(context.localized()))
        }
        context.app.widgets.update(ids.toList())
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        background(context) { context.app.widgets.update(listOf(id)) }

    override fun onDeleted(context: Context, ids: IntArray) = background(context) { context.app.repository.uninstall(ids.toList()) }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_REFRESH -> background(context) {
                context.app.widgets.updateAll()
                context.app.scheduler.syncNow()
            }
            else -> super.onReceive(context, intent)
        }
    }

    private fun background(context: Context, work: suspend () -> Unit) {
        // Null when a test or the system calls the method outside a broadcast.
        val pending = runCatching { goAsync() }.getOrNull()
        context.app.scope.launch { try { work() } finally { pending?.finish() } }
    }

    companion object {
        const val ACTION_REFRESH = "io.github.nasyaldnya.gwidgets.REFRESH"
        val providers = listOf(SmallWidget::class.java, WideWidget::class.java, LargeWidget::class.java)
    }
}

class SmallWidget : WidgetProvider("tide")
class WideWidget : WidgetProvider("today")
class LargeWidget : WidgetProvider("morning")
