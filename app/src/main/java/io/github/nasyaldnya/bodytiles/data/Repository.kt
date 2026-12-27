package io.github.nasyaldnya.bodytiles.data

import android.content.Context
import io.github.nasyaldnya.bodytiles.app
import io.github.nasyaldnya.bodytiles.design.CardSize
import io.github.nasyaldnya.bodytiles.design.Cards
import io.github.nasyaldnya.bodytiles.design.DesignCodec
import io.github.nasyaldnya.bodytiles.design.DesignException
import io.github.nasyaldnya.bodytiles.design.Palettes
import io.github.nasyaldnya.bodytiles.design.Templates
import io.github.nasyaldnya.bodytiles.design.WidgetDesign
import io.github.nasyaldnya.bodytiles.localized
import io.github.nasyaldnya.bodytiles.metrics.Metrics
import io.github.nasyaldnya.bodytiles.metrics.Reading
import io.github.nasyaldnya.bodytiles.metrics.Source
import io.github.nasyaldnya.bodytiles.widget.WidgetProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.time.LocalDate
import java.util.UUID

data class SavedDesign(val id: String, val design: WidgetDesign)
data class Card(val id: String, val size: CardSize, val metricId: String?, val design: WidgetDesign?)

/** What the editor is changing. Drafts are stored under [key]. */
sealed class EditTarget(val key: String) {
    data class Library(val id: String) : EditTarget("design:$id")
    data class Installed(val widgetId: Int) : EditTarget("widget:$widgetId")
}

class Repository(private val context: Context, private val dao: AppDao, private val settings: Settings, private val engine: SyncEngine) {
    private val lenient = Json { ignoreUnknownKeys = true }

    // region readings

    val readings: Flow<Map<String, Reading>> = combine(dao.readings(), settings.state) { rows, state ->
        if (state.mode == Mode.DEMO) demo() else decode(rows)
    }

    suspend fun currentReadings(): Map<String, Reading> =
        if (settings.now.mode == Mode.DEMO) demo() else decode(dao.readingList())

    private fun demo() = DemoSource.readings(System.currentTimeMillis()).filterKeys { settings.now.cycle || Metrics[it]?.source != Source.CYCLE }

    private fun decode(rows: List<ReadingRow>) = rows.mapNotNull { row ->
        runCatching { row.metricId to lenient.decodeFromString(Reading.serializer(), row.json) }.getOrNull()
    }.toMap()

    /** Background rounds fetch only what installed widgets show. The open app also fetches its dashboard. */
    suspend fun sync(manual: Boolean, includeApp: Boolean, extra: Set<Source> = emptySet()): SyncResult {
        // The app also needs the account's units and heart zones, which rarely change.
        val asked = widgetSources() + extra + if (includeApp) cardSources() + setOf(Source.PROFILE, Source.HEART_ZONES) else emptySet()
        val wanted = if (settings.now.cycle) asked else asked - Source.CYCLE
        val result = engine.sync(wanted, manual)
        context.app.widgets.updateAll()
        // Last, because it cancels the periodic worker this may be running in.
        if (result == SyncResult.Failed(SyncError.KEY_REJECTED)) refreshSchedule()
        return result
    }

    private suspend fun widgetSources(): Set<Source> = installedIds().toSet().let { live ->
        dao.instanceList().filter { it.widgetId in live }.mapNotNull { design(it.json) }.flatMap { it.metricIds }.sources()
    }

    private suspend fun cardSources(): Set<Source> = cardsNow().flatMap { card ->
        val metric = Metrics[card.metricId]
        card.design?.metricIds ?: metric?.let { Cards.design(it, card.size, " ", Palettes.graphite).metricIds }.orEmpty()
    }.sources()

    private fun Iterable<String>.sources(): Set<Source> = mapNotNull { Metrics[it]?.source }.toSet()

    suspend fun workout(id: Long): SyncError? = engine.workout(id)
    suspend fun workoutFile(id: Long): ByteArray? = engine.file(id)

    suspend fun showCycle(on: Boolean) {
        settings.update { it.copy(cycle = on) }
        val cards = cardsNow()
        if (on) {
            if (cards.none { it.metricId == "cycle.day" }) saveCards(cards + Card("cycle.day", CardSize.SMALL, "cycle.day", null))
        } else {
            engine.forget(Source.CYCLE)
            if (cards.any { Metrics[it.metricId]?.source == Source.CYCLE }) saveCards(cards.filter { Metrics[it.metricId]?.source != Source.CYCLE })
            context.app.widgets.updateAll()
        }
    }

    suspend fun connect(apiKey: String, expiry: LocalDate?) {
        engine.connect(apiKey, UUID.randomUUID().toString(), expiry?.toEpochDay())
        context.app.widgets.clearPreviews()
        refreshSchedule()
    }

    suspend fun disconnect(next: Mode) {
        context.app.scheduler.cancelSync()
        engine.disconnect(next)
        context.app.widgets.clearPreviews()
        refreshSchedule()
        context.app.widgets.updateAll()
    }

    suspend fun eraseEverything() {
        disconnect(Mode.DEMO)
        dao.clearCards()
        dao.clearDesigns()
        dao.clearDrafts()
        dao.deleteInstances(dao.instanceList().map { it.widgetId })
        settings.update { it.copy(onboarded = false, language = null, theme = AppTheme.SYSTEM, palette = "graphite", units = Units.GARMIN, cycle = false) }
        // Widgets still on the home screen start over with their first design.
        WidgetProvider.installed(context).forEach { (id, template) -> installDefault(id, template) }
        context.app.widgets.updateAll()
    }

    /** [clockChanged] replaces the midnight redraw, whose delay was measured on the old clock. */
    suspend fun refreshSchedule(clockChanged: Boolean = false) {
        val state = settings.now
        val shown = state.mode == Mode.GARMIN && installedIds().isNotEmpty()
        context.app.scheduler.schedule(
            sync = shown && state.error != SyncError.KEY_REJECTED, midnight = shown, clockChanged,
            state.keyExpiryDay?.takeIf { state.mode == Mode.GARMIN && it != state.remindedDay },
        )
    }

    // endregion
    // region designs

    val designs: Flow<List<SavedDesign>> = dao.designs().map { rows -> rows.mapNotNull { row -> design(row.json)?.let { SavedDesign(row.id, it) } } }

    suspend fun saveDesign(design: WidgetDesign, id: String = UUID.randomUUID().toString()): String {
        dao.saveDesign(DesignRow(id, DesignCodec.encode(design), System.currentTimeMillis()))
        return id
    }

    suspend fun deleteDesign(id: String) {
        dao.deleteDesign(id)
        dao.deleteDraft(EditTarget.Library(id).key)
    }

    suspend fun load(target: EditTarget): WidgetDesign? = when (target) {
        is EditTarget.Library -> dao.design(target.id)?.let { design(it.json) }
        is EditTarget.Installed -> dao.instance(target.widgetId)?.let { design(it.json) }
    }

    suspend fun save(target: EditTarget, design: WidgetDesign) {
        when (target) {
            is EditTarget.Library -> saveDesign(design, target.id)
            is EditTarget.Installed -> install(target.widgetId, design)
        }
        dao.deleteDraft(target.key)
    }

    suspend fun draft(target: EditTarget): WidgetDesign? = dao.draft(target.key)?.let { design(it.json) }
    suspend fun saveDraft(target: EditTarget, design: WidgetDesign) = dao.saveDraft(DraftRow(target.key, DesignCodec.encode(design)))
    suspend fun discardDraft(target: EditTarget) = dao.deleteDraft(target.key)

    private fun design(json: String): WidgetDesign? = try { DesignCodec.decode(json) } catch (_: DesignException) { null }

    // endregion
    // region installed widgets

    fun installedIds(): List<Int> = WidgetProvider.installed(context).keys.toList()

    /** Widgets on the home screen with what they show, in the order they were added. */
    suspend fun installedDesigns(): List<Pair<Int, WidgetDesign>> = installedIds().sorted().mapNotNull { id -> instance(id)?.let { id to it } }

    suspend fun instance(widgetId: Int): WidgetDesign? = dao.instance(widgetId)?.let { design(it.json) }

    suspend fun install(widgetId: Int, design: WidgetDesign) {
        val before = widgetSources()
        dao.saveInstance(InstanceRow(widgetId, DesignCodec.encode(design)))
        installed(widgetId, design, before)
    }

    /** Never replaces a design the user chose, even when both arrive at the same moment. */
    suspend fun installDefault(widgetId: Int, templateId: String) {
        val design = Templates[templateId]!!.design(context.localized())
        val before = widgetSources()
        if (dao.addInstance(InstanceRow(widgetId, DesignCodec.encode(design))) != -1L) installed(widgetId, design, before)
    }

    private suspend fun installed(widgetId: Int, design: WidgetDesign, before: Set<Source>) {
        context.app.widgets.update(listOf(widgetId))
        refreshSchedule()
        // A colour change needs no request. A metric from a new source does.
        if ((design.metricIds.sources() - before).isNotEmpty()) context.app.scheduler.syncNow()
    }

    suspend fun uninstall(ids: List<Int>) {
        dao.deleteInstances(ids)
        ids.forEach { dao.deleteDraft(EditTarget.Installed(it).key) }
        refreshSchedule()
    }

    // endregion
    // region dashboard

    /** Until the user changes something, the dashboard follows the built-in arrangement. */
    val cards: Flow<List<Card>> = dao.cards().map(::toCards)
    private suspend fun cardsNow(): List<Card> = toCards(dao.cardList())

    private fun toCards(rows: List<CardRow>): List<Card> =
        if (rows.isEmpty()) Cards.defaults.map { (id, size) -> Card(id, size, id, null) }
        else rows.filter { it.id != EMPTY }.mapNotNull { row ->
            val size = CardSize.entries.firstOrNull { it.name == row.size } ?: CardSize.SMALL
            val design = row.designJson?.let(::design)
            if (row.metricId == null && design == null) null else Card(row.id, size, row.metricId, design)
        }

    suspend fun saveCards(cards: List<Card>) = dao.replaceCards(
        // An intentionally empty dashboard is remembered instead of springing back to the default.
        if (cards.isEmpty()) listOf(CardRow(EMPTY, 0, CardSize.SMALL.name, null, null))
        else cards.mapIndexed { i, c -> CardRow(c.id, i, c.size.name, c.metricId, c.design?.let(DesignCodec::encode)) },
    )

    /** New cards join the end of a page the user arranged. Removing them is final, because this runs once. */
    suspend fun offerNewCards() {
        if (settings.now.cardsVersion >= Cards.VERSION) return
        val rows = dao.cardList()
        if (rows.isNotEmpty() && rows.none { it.id == EMPTY }) {
            val cards = toCards(rows)
            saveCards(cards + Cards.defaults.filter { (id, _) -> id in Cards.added && cards.none { it.metricId == id } }.map { (id, size) -> Card(id, size, id, null) })
        }
        settings.update { it.copy(cardsVersion = Cards.VERSION) }
    }

    suspend fun resetCards() = dao.clearCards()
    // endregion

    private companion object { const val EMPTY = "empty" }
}
