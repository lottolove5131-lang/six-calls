package sixcalls

import kotlinx.browser.document
import org.w3c.dom.Element
import org.w3c.dom.HTMLElement

fun el(id: String) = document.getElementById(id) as HTMLElement

fun make(tag: String, value: String = "", style: String = ""): HTMLElement =
    (document.createElement(tag) as HTMLElement).also {
        it.textContent = value
        if (style.isNotEmpty()) it.className = style
    }

/** Touches the page only when the words change, so it can be called on every frame. */
fun say(id: String, value: String) {
    val element = el(id)
    if (element.textContent != value) element.textContent = value
}

fun fillPips(list: Element, session: Session) {
    list.textContent = ""
    repeat(ROUNDS) { round ->
        val record = session.records.getOrNull(round)
        list.appendChild(
            when {
                record == null -> make("li", "${round + 1}", if (round == session.state.round) "now" else "")
                record.outcome.taken -> make("li", "✓", "won")
                else -> make("li", "✕", "lost")
            },
        )
    }
}

fun fillTop(list: Element, fresh: Entry? = null) {
    list.textContent = ""
    val entries = Store.today()
    if (entries.isEmpty()) list.appendChild(make("li", "No scores yet today. Set the first one.", "none"))
    entries.forEachIndexed { index, entry ->
        val row = make("li", style = if (entry == fresh) "fresh" else "")
        row.append(
            make("span", "${index + 1}"),
            make("span", entry.name),
            make("span", "${entry.rating}"),
            make(
                "small",
                listOf(
                    if (entry.read.isEmpty()) "" else "read ${entry.read}",
                    if (entry.fooled == 0) "" else "fooled ${entry.fooled}"
                ).filter { it.isNotEmpty() }.joinToString()
            )
        )
        list.appendChild(row)
    }
}

/** The evidence for the seventh tap: which lane each pull points at now, and how often the rival went that way. */
fun fillClues(list: Element, study: Study) {
    list.textContent = ""
    study.clues.forEach { clue ->
        val row = make("li")
        val dots = make("span", style = "dots")
        dots.setAttribute("aria-hidden", "true")
        repeat(clue.of) { dots.appendChild(make("i", style = if (it < clue.times) "on" else "")) }
        row.append(
            make("span", clue.pull.title.replaceFirstChar { it.uppercase() }),
            dots,
            make("b", "${clue.times} of ${clue.of}"),
            make("em", "Lane ${clue.lane + 1}"),
            make("strong", "+${clue.bonus}")
        )
        list.appendChild(row)
    }
}

/** The six calls and the seventh tap. */
fun fillCalls(list: Element, session: Session, read: Int, note: (RoundRecord) -> String) {
    list.textContent = ""
    fun tile(points: Int, won: Boolean, small: String) =
        make("li", if (won) "+$points" else "0", if (won) "won" else "").also {
            it.appendChild(make("small", small))
            list.appendChild(it)
        }
    session.records.forEach { tile(it.outcome.points, it.outcome.taken, note(it)) }
    tile(read, read > 0, if (read > 0) "Read" else "Not read").classList.add("seventh")
}
