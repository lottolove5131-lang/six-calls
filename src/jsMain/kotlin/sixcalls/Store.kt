package sixcalls

import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlin.js.Date

data class Entry(val name: String, val rating: Int, val at: Double)

/** Today's leaderboard. Lives in this browser only, so it needs no network and no account. */
object Store {
    const val SIZE = 10
    private var fallback = emptyList<Entry>()
    private val channel: dynamic = js("typeof BroadcastChannel === 'undefined' ? null : new BroadcastChannel('six-calls')")

    private fun key(): String {
        val now = Date()
        return "six-calls/${now.getFullYear()}-${now.getMonth() + 1}-${now.getDate()}"
    }

    fun today(): List<Entry> = try {
        val raw = localStorage.getItem(key())
        if (raw == null) fallback else JSON.parse<Array<dynamic>>(raw)
            .map { Entry(it.name.toString(), (it.rating as Number).toInt(), (it.at as Number).toDouble()) }
    } catch (_: Throwable) {
        fallback
    }

    fun qualifies(rating: Int) = rating > 0 && today().let { it.size < SIZE || rating > it.last().rating }

    fun add(entry: Entry) = write((today() + entry).sortedWith(compareByDescending<Entry> { it.rating }.thenBy { it.at }).take(SIZE))

    fun clear() = write(emptyList())

    private fun write(entries: List<Entry>) {
        fallback = entries
        try {
            val rows = entries.map { entry ->
                val row: dynamic = js("({})")
                row.name = entry.name
                row.rating = entry.rating
                row.at = entry.at
                row
            }
            localStorage.setItem(key(), JSON.stringify(rows.toTypedArray()))
        } catch (_: Throwable) {
        }
        announce("")
    }

    fun announce(live: String) {
        if (channel != null) channel.postMessage(live)
    }

    /** Runs [action] when another window changes the scores or reports a match in progress. */
    fun listen(action: (String) -> Unit) {
        if (channel != null) channel.onmessage = { event: dynamic -> action(event.data.toString()) }
        window.addEventListener("storage", { action("") })
    }
}
