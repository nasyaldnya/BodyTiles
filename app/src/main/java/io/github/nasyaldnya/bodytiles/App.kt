package io.github.nasyaldnya.bodytiles

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import androidx.room.Room
import io.github.nasyaldnya.bodytiles.data.AppDatabase
import io.github.nasyaldnya.bodytiles.data.AppTheme
import io.github.nasyaldnya.bodytiles.data.GarminClient
import io.github.nasyaldnya.bodytiles.data.KeystoreCredentialStore
import io.github.nasyaldnya.bodytiles.data.Repository
import io.github.nasyaldnya.bodytiles.data.Settings
import io.github.nasyaldnya.bodytiles.data.SyncEngine
import io.github.nasyaldnya.bodytiles.widget.WidgetUpdater
import io.github.nasyaldnya.bodytiles.work.Scheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.Locale
import java.util.concurrent.TimeUnit

class App : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val settings by lazy { Settings(this) }
    private val database by lazy { Room.databaseBuilder(this, AppDatabase::class.java, "bodytiles.db").build() }
    private val credentials by lazy { KeystoreCredentialStore(this) }
    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).callTimeout(45, TimeUnit.SECONDS).build()
    }
    private val engine by lazy { SyncEngine(database.dao(), settings, credentials, GarminClient(credentials, http)) }
    val scheduler by lazy { Scheduler(this) }
    val widgets by lazy { WidgetUpdater(this) }
    val repository by lazy { Repository(this, database.dao(), settings, engine) }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            repository.offerNewCards()
            repository.refreshSchedule()
            widgets.refreshPreviews()
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Theme, language or text size changed: redraw from stored readings, without any request.
        scope.launch { widgets.updateAll() }
    }
}

val Context.app: App get() = applicationContext as App

/** Applies the language chosen inside the app. Null follows the phone. */
fun Context.localized(): Context {
    val language = app.settings.now.language ?: return this
    // Only the language is overridden; a zero font scale means "inherit".
    val config = Configuration().apply { fontScale = 0f }
    val locale = Locale.forLanguageTag(language)
    config.setLocale(locale)
    return createConfigurationContext(config)
}

fun Context.isDark(): Boolean = when (app.settings.now.theme) {
    AppTheme.LIGHT -> false
    AppTheme.DARK -> true
    AppTheme.SYSTEM -> systemDark()
}

fun Context.systemDark() = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
