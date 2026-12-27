package io.github.nasyaldnya.bodytiles

import android.app.Application
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.github.nasyaldnya.bodytiles.metrics.Formatter
import io.github.nasyaldnya.bodytiles.metrics.MetricUnit
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [35])
class LanguagesTest {
    private val formatter get() = Formatter(ApplicationProvider.getApplicationContext<Context>())
    private val date = LocalDate.of(2026, 12, 27)

    @Test @Config(qualifiers = "zh") fun chinese() = check("2026年12月27日", "12月27日 星期日", "12/27", "7 时 05 分")
    @Test @Config(qualifiers = "ja") fun japanese() = check("2026年12月27日", "12月27日 日曜日", "12/27", "7 時間 05 分")
    @Test @Config(qualifiers = "en") fun english() = check("27 December 2026", "Sunday 27 December", "27/12", "7 h 05 m")

    /** No Traditional Chinese translation exists, so those phones get English rather than Simplified. */
    @Test @Config(qualifiers = "b+zh+Hant+TW") fun traditionalChinese() = assertEquals("Steps", formatter.text(R.string.m_steps))

    /** A widget placed in one language follows the app to the next, but a name typed by the user stays. */
    @Test @Config(qualifiers = "ar") fun placedTitles() {
        assertEquals(formatter.text(R.string.t_week), formatter.templateTitle("Week"))
        assertEquals("My week", formatter.templateTitle("My week"))
    }

    private fun check(full: String, title: String, short: String, sleep: String) {
        assertEquals(full, formatter.date(date, "d MMMM yyyy"))
        assertEquals(title, formatter.date(date, "EEEE d MMMM"))
        assertEquals(short, formatter.date(date, "d/M"))
        assertEquals(sleep, formatter.plain(25_500.0, MetricUnit.SECONDS))
    }
}
