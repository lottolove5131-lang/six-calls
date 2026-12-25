package sixcalls

import kotlinx.browser.localStorage
import kotlinx.browser.window
import kotlin.js.Date

/** [read] is who this player read with the seventh tap. [fooled] counts the later players who read them wrong. */
data class Entry(val name: String, val rating: Int, val at: Double, val read: String = "", val fooled: Int = 0)

/** A finished match, kept so that the players who come later can be asked about it. */
data class SavedGame(val name: String, val seed: Int, val calls: List<LoggedCall>)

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
    private const val GAMES = 12
    private const val PREFIX = "six-calls/20"
    private var fallback = emptyList<Entry>()
    private var fallbackGames = emptyList<SavedGame>()

    private fun key(): String {
        val now = Date()
        return "six-calls/${now.getFullYear()}-${now.getMonth() + 1}-${now.getDate()}"
    }

    private fun gamesKey() = key() + "/games"

    /** Finished matches of today, newest first. */
    fun games(): List<SavedGame> = try {
        val raw = localStorage.getItem(gamesKey())
        if (raw == null) fallbackGames.takeIf { !storageWorks }.orEmpty()
        else JSON.parse<Array<dynamic>>(raw).mapNotNull(::readGame).take(GAMES)
    } catch (_: Throwable) {
        fallbackGames
    }

    fun keep(game: SavedGame) = writeGames((listOf(game) + games()).take(GAMES))

    /** The newest match gets its player's initials as soon as they are entered. */
    fun nameNewestGame(name: String) =
        writeGames(games().mapIndexed { index, game -> if (index == 0) game.copy(name = name) else game })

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
    fun creditFooled(name: String) {
        val rows = today()
        val newest = rows.filter { it.name == name }.maxByOrNull { it.at } ?: return
        write(rows.map { if (it == newest) it.copy(fooled = it.fooled + 1) else it })
    }

    fun clear() {
        writeGames(emptyList())
        write(emptyList())
    }

    private val ORDER = compareByDescending<Entry> { it.rating }.thenBy { it.at }

    private var storageWorks = true

    private fun readRow(row: dynamic): Entry? {
        val name = (row?.name as? String)?.takeIf { it.length == 3 } ?: return null
        val rating = (row.rating as? Number)?.toInt()?.takeIf { it in 1..1000 } ?: return null
        val at = (row.at as? Number)?.toDouble() ?: return null
        val read = (row.read as? String)?.takeIf(::isPlayerName) ?: ""
        return Entry(name, rating, at, read, (row.fooled as? Number)?.toInt()?.coerceAtLeast(0) ?: 0)
    }

    private fun readGame(row: dynamic): SavedGame? = try {
        SavedGame(
            (row.name as String).also { require(isPlayerName(it)) },
            (row.seed as Number).toInt(),
            decodeCalls(row.calls as String)
        )
    } catch (_: Throwable) {
        null
    }

    private fun save(key: String, rows: List<dynamic>) {
        storageWorks = try {
            localStorage.setItem(key, JSON.stringify(rows.toTypedArray()))
            dropOtherDays()
            true
        } catch (_: Throwable) {
            false
        }
    }

    private fun writeGames(games: List<SavedGame>) {
        fallbackGames = games
        save(gamesKey(), games.map { game ->
            val row: dynamic = js("({})")
            row.name = game.name
            row.seed = game.seed
            row.calls = encodeCalls(game.calls)
            row
        })
    }

    private fun write(entries: List<Entry>) {
        fallback = entries
        save(key(), entries.map { entry ->
            val row: dynamic = js("({})")
            row.name = entry.name
            row.rating = entry.rating
            row.at = entry.at
            row.read = entry.read
            row.fooled = entry.fooled
            row
        })
        Link.send(Link.SCORES)
    }

    private fun dropOtherDays() {
        (0 until localStorage.length).mapNotNull { localStorage.key(it) }
            .filter { it.startsWith(PREFIX) && it != key() && it != gamesKey() }
            .forEach { localStorage.removeItem(it) }
    }
}
