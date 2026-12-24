package sixcalls

import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlin.js.Date

/**
 * What the posted guards did to the players who came next: [stops] ran into them and lost the call,
 * [detours] took the best lane left, which paid less.
 */
data class Entry(val name: String, val rating: Int, val at: Double, val stops: Int = 0, val detours: Int = 0)

/** Connects windows of the same browser. No server and no network. */
object Link {
    const val HELLO = "hello"
    const val SCORES = "scores"
    private val channel: dynamic =
        js("typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel('six-calls')")

    fun send(line: String) {
        if (channel != null) channel.postMessage(line)
    }

    /** One listener per window. */
    fun listen(action: (String) -> Unit) {
        if (channel != null) channel.onmessage = { event: dynamic -> action(event.data.toString()) }
        window.addEventListener("storage", { action(SCORES) })
    }
}

/** Today's leaderboard. Lives in this browser only, so it needs no network and no account. */
object Store {
    const val SIZE = 10
    private const val PREFIX = "six-calls/20"
    private var fallback = emptyList<Entry>()

    private fun key(): String {
        val now = Date()
        return "six-calls/${now.getFullYear()}-${now.getMonth() + 1}-${now.getDate()}"
    }

    /** Rows that cannot be read are skipped, so one damaged save does not empty the board or stop the game. */
    fun today(): List<Entry> = try {
        val raw = localStorage.getItem(key())
        if (raw == null) fallback.takeIf { !storageWorks }.orEmpty() else JSON.parse<Array<dynamic>>(raw)
            .mapNotNull(::readRow).sortedWith(ORDER).take(SIZE)
    } catch (_: Throwable) {
        fallback
    }

    fun qualifies(rating: Int) = rating > 0 && today().let { it.size < SIZE || rating > it.last().rating }

    fun add(entry: Entry) = write((today() + entry).sortedWith(ORDER).take(SIZE))

    /** The newest score under these initials gets the credit. */
    fun creditGuards(name: String, stopped: Boolean) {
        val rows = today()
        val newest = rows.filter { it.name == name }.maxByOrNull { it.at } ?: return
        write(rows.map {
            if (it != newest) it else if (stopped) it.copy(stops = it.stops + 1) else it.copy(detours = it.detours + 1)
        })
    }

    fun clear() = write(emptyList())

    private val ORDER = compareByDescending<Entry> { it.rating }.thenBy { it.at }

    private var storageWorks = true

    private fun readRow(row: dynamic): Entry? {
        val name = (row?.name as? String)?.takeIf { it.length == 3 } ?: return null
        val rating = (row.rating as? Number)?.toInt()?.takeIf { it in 1..1000 } ?: return null
        val at = (row.at as? Number)?.toDouble() ?: return null
        return Entry(name, rating, at, count(row.stops), count(row.detours))
    }

    private fun count(value: dynamic) = (value as? Number)?.toInt()?.coerceAtLeast(0) ?: 0

    private fun write(entries: List<Entry>) {
        fallback = entries
        storageWorks = try {
            val rows = entries.map { entry ->
                val row: dynamic = js("({})")
                row.name = entry.name
                row.rating = entry.rating
                row.at = entry.at
                row.stops = entry.stops
                row.detours = entry.detours
                row
            }
            localStorage.setItem(key(), JSON.stringify(rows.toTypedArray()))
            dropOtherDays()
            true
        } catch (_: Throwable) {
            false
        }
        Link.send(Link.SCORES)
    }

    private fun dropOtherDays() {
        (0 until localStorage.length).mapNotNull { localStorage.key(it) }
            .filter { it.startsWith(PREFIX) && it != key() }
            .forEach { localStorage.removeItem(it) }
    }
}
