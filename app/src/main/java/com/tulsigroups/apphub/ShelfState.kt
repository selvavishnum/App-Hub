package com.tulsigroups.apphub

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One card of the shelf, as the screen sees it. Never changed: a change makes a new one, so the screen sees it. */
@Immutable
data class CardUi(
    val id: Long,
    val type: String,
    val value: String,
    val size: Int,
    val tone: Int,
    val pinned: Boolean,
    val time: Long,
    val hidden: Boolean,
) {
    fun toShelf(): Shelf.Card = Shelf.Card(type, value, size, tone).also {
        it.id = id
        it.pinned = pinned
        it.time = time
        it.hidden = hidden
    }

    val widgetId: Int? get() = if (type == Shelf.WIDGET) value.toIntOrNull() else null
}

fun Shelf.Card.toUi() = CardUi(id, type, value, size, tone, pinned, time, hidden)

/** Every card needs its own number: a card from the first shelf has none yet, and a double would break the list. */
fun List<CardUi>.withUniqueIds(): List<CardUi> {
    val used = HashSet<Long>()
    var next = System.currentTimeMillis()
    return map { card ->
        if (card.id > 0 && used.add(card.id)) card
        else {
            while (!used.add(next)) next++
            card.copy(id = next++)
        }
    }
}

/**
 * What the shelf shows, and every change to it. The cards are read at once (they are small). The apps of each group are
 * read off the screen thread, and the cards show placeholders until they come. Saves go to one writer, in order.
 */
class ShelfState(private val app: Context, private val scope: CoroutineScope) {
    val cards = mutableStateListOf<CardUi>()
    /** The apps of each group. A group that is not in the map is still being read. */
    val groupApps = mutableStateMapOf<String, List<ComponentName>>()
    var ready by mutableStateOf(false)
        private set
    var notifTick by mutableIntStateOf(0)
    var stepTick by mutableIntStateOf(0)
    var resumeTick by mutableIntStateOf(0)
    /** Set by the screen: lets go of the number of a widget of another app. */
    var deleteWidget: (Int) -> Unit = {}

    private val saves = Channel<List<Shelf.Card>>(Channel.CONFLATED)
    private var reloadJob: Job? = null

    init {
        scope.launch(Dispatchers.IO) { for (snapshot in saves) Shelf.save(app, snapshot) }
        val saved = app.getSharedPreferences("shelf", Context.MODE_PRIVATE).getString("cards", null)
        if (saved != null) {
            cards.addAll(Shelf.load(app).map { it.toUi() }.withUniqueIds())
            ready = true
            reload()
        } else {
            // The first start builds the first shelf, which asks the phone for its apps: off the screen thread.
            scope.launch {
                val first = withContext(Dispatchers.IO) { Shelf.load(app).map { it.toUi() }.withUniqueIds() }
                cards.addAll(first)
                save() // the first shelf is kept, with its numbers
                ready = true
                reload()
            }
        }
    }

    fun reload() {
        reloadJob?.cancel()
        reloadJob = scope.launch {
            val groups = cards.filter { it.type == Shelf.GROUP || it.type == Shelf.NOTES }.map { it.value }.distinct()
            for (group in groups) {
                val list = withContext(Dispatchers.IO) {
                    Apps.picked(app, group).mapNotNull { ComponentName.unflattenFromString(it) }
                        .filter { Apps.launchIntent(app, it) != null }
                }
                groupApps[group] = list
            }
        }
    }

    fun save() {
        saves.trySend(cards.map { it.toShelf() })
    }

    private fun nextId(): Long = maxOf(System.currentTimeMillis(), (cards.maxOfOrNull { it.id } ?: 0L) + 1)

    private fun indexOf(id: Long) = cards.indexOfFirst { it.id == id }

    fun card(id: Long): CardUi? = cards.firstOrNull { it.id == id }

    fun add(type: String, value: String, size: Int): Long {
        val card = CardUi(nextId(), type, value, size, 0, false, System.currentTimeMillis(), false)
        cards.add(card)
        save()
        reload()
        return card.id
    }

    private fun update(id: Long, change: (CardUi) -> CardUi) {
        val i = indexOf(id)
        if (i < 0) return
        cards[i] = change(cards[i])
        save()
    }

    fun resize(id: Long, size: Int) = update(id) { it.copy(size = size) }

    fun setHidden(id: Long, hidden: Boolean) = update(id) { it.copy(hidden = hidden) }

    fun remove(id: Long) {
        val i = indexOf(id)
        if (i < 0) return
        val gone = cards.removeAt(i)
        gone.widgetId?.let(deleteWidget)
        save()
    }

    /** Moves a card to a place in the whole list. [persist] false while a finger is dragging. */
    fun moveTo(id: Long, target: Int, persist: Boolean = true) {
        val i = indexOf(id)
        if (i < 0 || target < 0 || target >= cards.size || i == target) return
        cards.add(target, cards.removeAt(i))
        if (persist) save()
    }

    /** One step up or down the list, past the hidden cards or not. */
    fun moveBy(id: Long, delta: Int) {
        val i = indexOf(id)
        moveTo(id, (i + delta).coerceIn(0, cards.size - 1))
    }

    fun switchView(id: Long, type: String) {
        update(id) { it.copy(type = type, size = if (type == Shelf.NOTES && it.size == Shelf.HALF) Shelf.WIDE else it.size) }
        reload()
    }

    fun editNote(id: Long, text: String) = update(id) {
        val clean = text.trim().let { if (Notes.toPlain(it).trim().isEmpty()) "" else it }
        it.copy(value = clean, time = System.currentTimeMillis(), pinned = it.pinned && clean.isNotEmpty())
    }

    /** A slot of a usual widget becomes the real widget, in the same place and size. */
    fun fillSlot(id: Long, widgetId: Int) = update(id) { it.copy(type = Shelf.WIDGET, value = widgetId.toString(), time = System.currentTimeMillis()) }

    fun setValue(id: Long, value: String) = update(id) { it.copy(value = value, time = System.currentTimeMillis()) }

    fun toggleLine(id: Long, line: Int) = update(id) { it.copy(value = Notes.toggle(it.value, line), time = System.currentTimeMillis()) }

    fun togglePin(id: Long) {
        val card = card(id) ?: return
        update(id) { it.copy(pinned = !it.pinned, time = System.currentTimeMillis()) }
        if (!card.pinned) moveTo(id, 0) // a pinned note stands first on the shelf
    }

    fun reset() {
        scope.launch {
            val first = withContext(Dispatchers.IO) { Shelf.first(app).map { it.toUi() }.withUniqueIds() }
            cards.toList().forEach { c -> c.widgetId?.let(deleteWidget) }
            cards.clear()
            cards.addAll(first)
            save()
            reload()
        }
    }
}
