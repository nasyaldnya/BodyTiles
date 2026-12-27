package io.github.nasyaldnya.bodytiles

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import io.github.nasyaldnya.bodytiles.data.DemoSource
import io.github.nasyaldnya.bodytiles.design.DesignCodec
import io.github.nasyaldnya.bodytiles.design.Templates
import io.github.nasyaldnya.bodytiles.render.RenderRequest
import io.github.nasyaldnya.bodytiles.render.Renderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneOffset
import java.time.ZonedDateTime

/** Draws every template to build/gallery so a design change can be reviewed by eye. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [35])
class GalleryTest {
    private val now = ZonedDateTime.of(2026, 12, 27, 18, 40, 0, 0, ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test @Config(qualifiers = "en-ldltr") fun english() = draw("en")
    @Test @Config(qualifiers = "ar-ldrtl") fun arabic() = draw("ar")
    @Test @Config(qualifiers = "zh-ldltr") fun chinese() = draw("zh")
    @Test @Config(qualifiers = "ja-ldltr") fun japanese() = draw("ja")

    /** Awkward cases: no data, old data, tiny and stretched sizes, and doubled text. */
    @Test @Config(qualifiers = "ar-ldrtl") fun edgeCases() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val renderer = Renderer(context)
        val density = 2.625f
        val sheet = Bitmap.createBitmap((1000 * density).toInt(), (1010 * density).toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet).apply { drawColor(Color.parseColor("#3A4046")) }
        val demo = DemoSource.readings(now, ZoneOffset.UTC)
        val old = demo.mapValues { it.value.copy(syncedAt = now - 9 * 3_600_000L) }
        val yesterday = demo.mapValues { it.value.copy(day = "2026-12-26", syncedAt = now - 20 * 3_600_000L) }
        val sizes = listOf(168 to 168, 110 to 110, 330 to 80, 160 to 330)
        var y = 10f
        for ((i, id) in listOf("tide", "today", "night", "contour", "balance", "workout").withIndex()) {
            var x = 10f
            for ((j, size) in (sizes + (168 to 168)).withIndex()) {
                val readings = when { j == 4 -> demo; i % 3 == 0 -> emptyMap(); i % 3 == 1 -> old; else -> yesterday }
                val h = minOf(size.second, 155)
                val request = RenderRequest(Templates[id]!!.design(context), readings, (size.first * density).toInt(), (h * density).toInt(), density, if (j == 4) 2f else 1f, i % 2 == 0, 26 * density, now, ZoneOffset.UTC)
                canvas.drawBitmap(renderer.render(request).bitmap, x * density, y * density, null)
                x += size.first + 10
            }
            y += 165
        }
        File("build/gallery").mkdirs()
        File("build/gallery/edges.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** The picture at the top of the README. */
    @Test fun icon() {
        val bitmap = Bitmap.createBitmap(288, 288, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.clipPath(android.graphics.Path().apply { addRoundRect(0f, 0f, 288f, 288f, 66f, 66f, android.graphics.Path.Direction.CW) })
        val icon = ApplicationProvider.getApplicationContext<Context>().getDrawable(R.mipmap.ic_launcher) as android.graphics.drawable.AdaptiveIconDrawable
        // A launcher shows the middle two thirds of each layer.
        for (layer in listOf(icon.background, icon.foreground)) layer.apply { setBounds(-72, -72, 360, 360) }.draw(canvas)
        File("build/gallery").mkdirs()
        File("build/gallery/icon.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun draw(language: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val renderer = Renderer(context)
        // Copied into res/drawable*-nodpi as the launcher's widget previews.
        for ((name, id, size) in listOf(Triple("small", "tide", 170 to 170), Triple("wide", "today", 340 to 170), Triple("large", "morning", 340 to 340))) {
            val q = RenderRequest(Templates[id]!!.design(context), DemoSource.readings(now, ZoneOffset.UTC), size.first * 2, size.second * 2, 2f, 1f, false, 48f, now, ZoneOffset.UTC)
            File("build/gallery").mkdirs()
            File("build/gallery/preview_$name-$language.png").outputStream().use { renderer.render(q).bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val density = 2.625f
        val cell = 84 * density
        val margin = 14 * density
        for (dark in listOf(false, true)) {
            val sheet = Bitmap.createBitmap((cell * 8 + margin * 5).toInt(), (cell * 14 + margin * 9).toInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(sheet)
            canvas.drawColor(Color.parseColor(if (dark) "#3A4046" else "#C9CDD0"))
            var x = margin
            var y = margin
            var rowHeight = 0f
            for (template in Templates.all) {
                val design = template.design(context)
                assertNull(template.id, DesignCodec.validate(design))
                assertEquals(design, DesignCodec.decode(DesignCodec.encode(design)))
                val w = template.cellsWide * cell
                val h = template.cellsHigh * cell
                if (x + w > sheet.width) { x = margin; y += rowHeight + margin; rowHeight = 0f }
                val out = renderer.render(RenderRequest(design, DemoSource.readings(now, ZoneOffset.UTC), w.toInt(), h.toInt(), density, 1f, dark, 26 * density, now, ZoneOffset.UTC))
                assertTrue(out.description.isNotBlank())
                canvas.drawBitmap(out.bitmap, x, y, null)
                x += w + margin
                rowHeight = maxOf(rowHeight, h)
            }
            File("build/gallery").mkdirs()
            File("build/gallery/$language-${if (dark) "dark" else "light"}.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
