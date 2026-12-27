package io.github.nasyaldnya.gwidgets.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import io.github.nasyaldnya.gwidgets.app
import io.github.nasyaldnya.gwidgets.data.EditTarget
import io.github.nasyaldnya.gwidgets.design.WidgetDesign
import kotlinx.coroutines.launch
import java.util.UUID

/** Asks the launcher to place a design. The launcher reports the new widget id to [PinReceiver]. */
object Pinning {
    fun supported(context: Context) = AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    suspend fun request(context: Context, design: WidgetDesign): Boolean {
        val ticket = UUID.randomUUID().toString()
        // The design travels through local storage: launchers may drop large extras.
        context.app.repository.saveDraft(EditTarget.Library("pin-$ticket"), design)
        val ratio = design.grid.columns.toFloat() / design.grid.rows
        val provider = when {
            ratio > 1.4f -> WideWidget::class.java
            design.grid.rows > 6 -> LargeWidget::class.java
            else -> SmallWidget::class.java
        }
        val done = PendingIntent.getBroadcast(
            context, 0, Intent(context, PinReceiver::class.java).setData(Uri.parse("gwidgets://pin/$ticket")),
            // The launcher adds the widget id to this intent, so it must be mutable.
            (if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0) or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val width = if (ratio > 1.4f || design.grid.rows > 6) 320f else 170f
        val extras = Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, context.app.widgets.preview(design, width, width / ratio)) }
        return AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, provider), extras, done)
    }
}

class PinReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val ticket = intent.data?.lastPathSegment ?: return
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val pending = goAsync()
        context.app.scope.launch {
            try {
                val target = EditTarget.Library("pin-$ticket")
                context.app.repository.draft(target)?.let { context.app.repository.install(id, it) }
                context.app.repository.discardDraft(target)
            } finally {
                pending.finish()
            }
        }
    }
}
