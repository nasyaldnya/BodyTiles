package io.github.nasyaldnya.gwidgets.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

enum class Mode { DEMO, GARMIN, OFF }
enum class SyncError { OFFLINE, LIMITED, SERVER, KEY_REJECTED }
enum class AppTheme { SYSTEM, LIGHT, DARK }

data class SettingsState(
    val onboarded: Boolean,
    val mode: Mode,
    val language: String?,
    val theme: AppTheme,
    val palette: String,
    val keyExpiryDay: Long?,
    /** The expiry day the user was already notified about. */
    val remindedDay: Long?,
    val blockedUntil: Long,
    val lastSuccess: Long,
    val lastAttempt: Long,
    val error: SyncError?,
    /** What the launcher's widget list currently shows. */
    val previewKey: String?,
)

/** Preferences are read while an Activity attaches, which needs a synchronous store. No secrets live here. */
class Settings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val flow = MutableStateFlow(load())
    val state: StateFlow<SettingsState> = flow
    val now: SettingsState get() = flow.value

    @Synchronized
    fun update(change: (SettingsState) -> SettingsState) {
        val next = change(flow.value)
        prefs.edit {
            putBoolean("onboarded", next.onboarded)
            putString("mode", next.mode.name)
            putString("language", next.language)
            putString("theme", next.theme.name)
            putString("palette", next.palette)
            putLong("keyExpiryDay", next.keyExpiryDay ?: Long.MIN_VALUE)
            putLong("remindedDay", next.remindedDay ?: Long.MIN_VALUE)
            putLong("blockedUntil", next.blockedUntil)
            putLong("lastSuccess", next.lastSuccess)
            putLong("lastAttempt", next.lastAttempt)
            putString("previewKey", next.previewKey)
            putString("error", next.error?.name)
        }
        flow.value = next
    }

    private fun load() = SettingsState(
        onboarded = prefs.getBoolean("onboarded", false),
        mode = pick(prefs.getString("mode", null), Mode.DEMO),
        language = prefs.getString("language", null),
        theme = pick(prefs.getString("theme", null), AppTheme.SYSTEM),
        palette = prefs.getString("palette", null) ?: "graphite",
        keyExpiryDay = prefs.getLong("keyExpiryDay", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE },
        remindedDay = prefs.getLong("remindedDay", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE },
        blockedUntil = prefs.getLong("blockedUntil", 0),
        lastSuccess = prefs.getLong("lastSuccess", 0),
        lastAttempt = prefs.getLong("lastAttempt", 0),
        previewKey = prefs.getString("previewKey", null),
        error = SyncError.entries.firstOrNull { it.name == prefs.getString("error", null) },
    )

    private inline fun <reified T : Enum<T>> pick(name: String?, fallback: T): T = enumValues<T>().firstOrNull { it.name == name } ?: fallback
}
