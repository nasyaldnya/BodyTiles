package io.github.nasyaldnya.bodytiles.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.nasyaldnya.bodytiles.app
import io.github.nasyaldnya.bodytiles.data.Card
import io.github.nasyaldnya.bodytiles.data.GarminException
import io.github.nasyaldnya.bodytiles.data.Mode
import io.github.nasyaldnya.bodytiles.data.SavedDesign
import io.github.nasyaldnya.bodytiles.data.SyncError
import io.github.nasyaldnya.bodytiles.data.SyncResult
import io.github.nasyaldnya.bodytiles.data.SyncRules
import io.github.nasyaldnya.bodytiles.design.CardSize
import io.github.nasyaldnya.bodytiles.design.WidgetDesign
import io.github.nasyaldnya.bodytiles.metrics.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.UUID

/** What a pull to refresh achieved. Silence would look like a broken gesture. */
data class SyncNote(val kind: Kind, val error: SyncError? = null, val seconds: Int = 0, val at: Long = System.currentTimeMillis()) {
    enum class Kind { FRESH, SAME, SOON, ERROR }

    companion object {
        /** [wait] is how long the previous full request still blocked this one, in milliseconds. */
        fun of(error: SyncError?, changed: Boolean, wait: Long) = when {
            error != null -> SyncNote(Kind.ERROR, error)
            changed -> SyncNote(Kind.FRESH)
            wait in 1..SyncRules.MANUAL_GAP -> SyncNote(Kind.SOON, seconds = ((wait + 999) / 1000).toInt())
            else -> SyncNote(Kind.SAME)
        }
    }
}

/** State shared by every screen. */
class AppModel(application: Application) : AndroidViewModel(application) {
    private val app = application.app
    val repository = app.repository
    val settings = app.settings

    /** Reading ages and the current day move on even when no new data arrives. */
    private val clock = flow { while (true) { emit(System.currentTimeMillis()); delay(5 * 60 * 1000L) } }

    val live: StateFlow<Live?> = combine(repository.readings, settings.state, clock) { readings, state, _ ->
        Live(readings, state.mode == Mode.DEMO, System.currentTimeMillis())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val cards: StateFlow<List<Card>?> = repository.cards.map { it }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val designs: StateFlow<List<SavedDesign>> = repository.designs.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val syncing = MutableStateFlow(false)

    fun sync(manual: Boolean, extra: Set<Source> = emptySet()) {
        // Without an account the status line already says so.
        if (settings.now.mode != Mode.GARMIN) return
        // A request made during a round (a new key, a new card) runs right after it.
        waiting = ((waiting?.first ?: false) || manual) to (waiting?.second.orEmpty() + extra)
        if (syncing.value) return
        syncing.value = true
        viewModelScope.launch {
            try {
                while (true) {
                    val (force, sources) = waiting ?: break
                    waiting = null
                    if (!force) { repository.sync(false, includeApp = true, sources); continue }
                    note.value = null
                    val left = SyncRules.MANUAL_GAP - (System.currentTimeMillis() - settings.now.lastForced)
                    val before = measurements()
                    val result = repository.sync(true, includeApp = true, sources)
                    val error = (result as? SyncResult.Failed)?.error ?: settings.now.error.takeIf { it == SyncError.KEY_REJECTED }
                    note.value = SyncNote.of(error, measurements() != before, left)
                }
            } finally { syncing.value = false }
        }
    }

    val note = MutableStateFlow<SyncNote?>(null)

    /** Readings without the times they were fetched, so that only real changes count as new. */
    private suspend fun measurements() = repository.currentReadings().mapValues { it.value.copy(syncedAt = null, fetchedAt = 0) }

    /** Main thread only. */
    private var waiting: Pair<Boolean, Set<Source>>? = null

    /** Opening the app repeatedly within a few minutes costs nothing. */
    fun opened() {
        val state = settings.now
        val recent = System.currentTimeMillis() - state.lastAttempt in 0 until 5 * 60 * 1000L
        if (!recent) sync(manual = false)
    }

    // region dashboard

    fun saveCards(cards: List<Card>) = viewModelScope.launch {
        repository.saveCards(cards)
        sync(manual = false)
    }

    fun resetCards() = viewModelScope.launch { repository.resetCards() }

    fun addDesignCard(design: WidgetDesign) = viewModelScope.launch {
        val size = when {
            design.grid.columns > design.grid.rows * 1.4 -> CardSize.WIDE
            design.grid.rows > 6 -> CardSize.LARGE
            else -> CardSize.SMALL
        }
        repository.saveCards(listOf(Card(UUID.randomUUID().toString(), size, null, design)) + cards.value.orEmpty())
        sync(manual = false)
    }

    // endregion
    fun save(design: WidgetDesign) = viewModelScope.launch { repository.saveDesign(design) }
    fun delete(id: String) = viewModelScope.launch { repository.deleteDesign(id) }

    // region account

    /** Returns null on success. */
    suspend fun connect(key: String, expiry: LocalDate?): SyncError? = try {
        // Outlives the screen, so leaving cannot stop between verifying the key and storing it.
        app.scope.async { repository.connect(key, expiry) }.await()
        sync(manual = false)
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: GarminException) {
        when (e) {
            is GarminException.KeyRejected, is GarminException.NotConnected -> SyncError.KEY_REJECTED
            is GarminException.RateLimited -> SyncError.LIMITED
            is GarminException.Offline -> SyncError.OFFLINE
            is GarminException.Server -> SyncError.SERVER
        }
    }

    suspend fun workout(id: Long): SyncError? = repository.workout(id)

    fun showCycle(on: Boolean) = viewModelScope.launch {
        app.scope.async { repository.showCycle(on) }.await()
        if (on) sync(manual = false)
    }

    fun useDemo() = settings.update { it.copy(onboarded = true, mode = Mode.DEMO) }
    // These outlive the screen: stopping halfway could leave readings behind without their key.
    fun disconnect() = app.scope.launch { repository.disconnect(Mode.OFF) }
    fun showDemo() = app.scope.launch { repository.disconnect(Mode.DEMO) }
    fun erase(done: () -> Unit) = viewModelScope.launch { app.scope.launch { repository.eraseEverything() }.join(); done() }
    fun redrawWidgets() = app.scope.launch { app.widgets.updateAll() }
    // endregion
}
